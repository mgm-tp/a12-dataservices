/*
 * SPDX-License-Identifier: EUPL-1.2 OR LicenseRef-commercial
 *
 * Copyright (c) 2012-2026 mgm technology partners GmbH
 *
 * Dual License
 * ------------
 * This source file is part of the mgm A12 Platform and available under
 * a choice of two different licenses:
 *
 * 1. Open-Source License – EUPL v1.2
 *    You may redistribute and/or modify this file under the terms of the
 *    European Union Public License, version 1.2 - see https://eupl.eu/.
 *
 * 2. Commercial License
 *    Alternatively, you may obtain a commercial license from
 *    mgm technology partners GmbH, that permits use of this software
 *    under different terms (including support and maintenance services).
 *
 *    Please contact a12-license@mgm-tp.com for more information.
 *
 * You must select and comply with exactly one of the above license options.
 *
 * Warranty Disclaimer (applies to either option)
 * ----------------------------------------------
 * THIS SOFTWARE IS PROVIDED “AS IS” AND WITHOUT WARRANTY OF ANY KIND,
 * WHETHER EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES
 * OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
 * NON-INFRINGEMENT, EXCEPT WHERE SUCH DISCLAIMERS ARE HELD TO BE
 * LEGALLY INVALID. SEE THE RESPECTIVE LICENSE TEXT FOR DETAILS.
 */
package com.mgmtp.a12.dataservices.configuration;

import static com.mgmtp.a12.dataservices.autoconfigure.ServiceFactoryConfiguration.ATTACHMENTS;
import static com.mgmtp.a12.dataservices.autoconfigure.ServiceFactoryConfiguration.CLEAN_UP_DIRTY_ATTACHMENTS_JOB;
import static com.mgmtp.a12.dataservices.autoconfigure.ServiceFactoryConfiguration.CLEAN_UP_REQUEST_ID_JOB;
import static com.mgmtp.a12.dataservices.autoconfigure.ServiceFactoryConfiguration.CLEAN_UP_STALE_ATTACHMENTS_JOB;
import static com.mgmtp.a12.dataservices.autoconfigure.ServiceFactoryConfiguration.DEFRAGMENT_RANKS_JOB;
import static com.mgmtp.a12.dataservices.autoconfigure.ServiceFactoryConfiguration.LINKS;
import static com.mgmtp.a12.dataservices.autoconfigure.ServiceFactoryConfiguration.REQUESTS;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.UUID;

import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.util.TestSocketUtils;
import org.testng.Assert;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.InitialITConfiguration;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

/**
 * Integration test verifying the full application restart scenario: when the application is
 * restarted with `mgmtp.a12.dataservices.jobs.enabled=false` after a previous run where jobs
 * were enabled, `DataServicesQuartzJobReconciler` must automatically delete all Data Services
 * job identities from the JDBC job store during context startup.
 *
 * The test boots TWO real Spring Boot application contexts against a shared embedded Postgres
 * instance whose lifecycle is managed externally (survives context closure between the two
 * boots). This is necessary because Spring Test's `EmbeddedPostgresInitializer` creates a
 * fresh database per context (clean-data-directory=true, random port), which makes cross-context
 * data sharing impossible via the standard `@SpringBootTest` mechanism.
 *
 * Sequence:
 * <ol>
 *   <li>Shared Postgres started manually (lives across both boots)</li>
 *   <li>Context 1 (jobs.enabled=true): DS jobs registered in QRTZ_JOB_DETAILS by Quartz</li>
 *   <li>Context 1 closed (Postgres keeps running)</li>
 *   <li>Context 2 (jobs.enabled=false, same DB): Liquibase skips applied changesets,
 *       Quartz connects and sees the existing job rows, reconciler deletes them on
 *       ContextRefreshedEvent</li>
 *   <li>Assert: no DS job keys present in scheduler</li>
 * </ol>
 *
 * @see com.mgmtp.a12.dataservices.autoconfigure.internal.quartz.DataServicesQuartzJobReconciler
 */
public class DataServicesQuartzJobReconcilerIT {

	/**
	 * Fixed Quartz scheduler name used for both contexts. Both contexts must use the same name
	 * so they see the same partition of QRTZ_JOB_DETAILS (which is keyed by SCHED_NAME).
	 */
	private static final String QUARTZ_SCHEDULER_NAME = "quartz-reconciler-it";

	private static final List<JobKey> DS_JOB_KEYS = List.of(
		JobKey.jobKey(CLEAN_UP_DIRTY_ATTACHMENTS_JOB, ATTACHMENTS),
		JobKey.jobKey(CLEAN_UP_STALE_ATTACHMENTS_JOB, ATTACHMENTS),
		JobKey.jobKey(CLEAN_UP_REQUEST_ID_JOB, REQUESTS),
		JobKey.jobKey(DEFRAGMENT_RANKS_JOB, LINKS));

	private static EmbeddedPostgres sharedDsPostgres;
	private static String sharedDsJdbcUrl;

	@BeforeClass(alwaysRun = true)
	public static void startSharedDsPostgres() throws IOException {
		sharedDsPostgres = EmbeddedPostgres.builder()
			.setPort(TestSocketUtils.findAvailableTcpPort())
			.setServerConfig("dynamic_shared_memory_type", dynamicSharedMemoryType())
			.start();
		sharedDsJdbcUrl = "jdbc:postgresql://localhost:" + sharedDsPostgres.getPort() + "/postgres";
	}

	@AfterClass(alwaysRun = true)
	public static void stopSharedDsPostgres() throws IOException {
		if (sharedDsPostgres != null) {
			sharedDsPostgres.close();
		}
	}

	@Test(description = "Should delete all DS job identities from JDBC store when application restarts with jobs disabled")
	public void shouldDeleteLeftoverJobsFromJdbcStoreOnRestartWithJobsDisabled()
		throws SchedulerException, IOException {

		// Phase 1: boot with jobs.enabled=true — Quartz registers all DS jobs in the shared DB
		try (ConfigurableApplicationContext ctx1 = startContext("true")) {
			Scheduler scheduler1 = ctx1.getBean(Scheduler.class);
			for (JobKey key : DS_JOB_KEYS) {
				Assert.assertTrue(scheduler1.checkExists(key),
					"Baseline: expected DS job to be registered in JDBC store after boot with jobs.enabled=true: " + key);
			}
		}

		// Phase 2: restart with the same DB but jobs.enabled=false
		//          Liquibase skips already-applied changesets; Quartz sees leftover job rows;
		//          DataServicesQuartzJobReconciler fires on ContextRefreshedEvent and deletes them
		try (ConfigurableApplicationContext ctx2 = startContext("false")) {
			Scheduler scheduler2 = ctx2.getBean(Scheduler.class);
			for (JobKey key : DS_JOB_KEYS) {
				Assert.assertFalse(scheduler2.checkExists(key),
					"Expected DataServicesQuartzJobReconciler to delete DS job during startup "
						+ "with mgmtp.a12.dataservices.jobs.enabled=false: " + key);
			}
		}
	}

	private static ConfigurableApplicationContext startContext(String jobsEnabled) throws IOException {
		int csPort = TestSocketUtils.findAvailableTcpPort();
		File csTempDir = Files.createTempDirectory("cs-postgres-reconciler-" + UUID.randomUUID()).toFile();
		csTempDir.deleteOnExit();
		String dynamicSharedMemory = dynamicSharedMemoryType();

		return new SpringApplicationBuilder(InitialITConfiguration.class)
			.properties(
				// DS datasource: externally managed Postgres (lives across both boots)
				"spring.datasources.dataservices.embedded-postgres.enabled=false",
				"spring.datasources.dataservices.url=" + sharedDsJdbcUrl,
				"spring.datasources.dataservices.username=postgres",
				"spring.datasources.dataservices.password=",
				// CS datasource: embedded per-context (CS state is irrelevant to this test)
				"spring.datasources.contentstore.embedded-postgres.enabled=true",
				"spring.datasources.contentstore.embedded-postgres.port=" + csPort,
				"spring.datasources.contentstore.embedded-postgres.path=file:" + csTempDir.getAbsolutePath(),
				"spring.datasources.contentstore.embedded-postgres.clean-data-directory=true",
				"spring.datasources.contentstore.embedded-postgres.pg-startup-wait=60s",
				"spring.datasources.contentstore.embedded-postgres.postgres-config.dynamic_shared_memory_type=" + dynamicSharedMemory,
				// Fixed scheduler name — both contexts must agree to see the same QRTZ_JOB_DETAILS rows
				"spring.quartz.scheduler-name=" + QUARTZ_SCHEDULER_NAME,
				// Test target: jobs enabled/disabled
				"mgmtp.a12.dataservices.jobs.enabled=" + jobsEnabled,
				// Services version properties (normally loaded via @TestPropertySource)
				"a12DataservicesVersion=test",
				"a12ClassicVersion=test",
				"mgmtp.a12.dataservices.jsonRpc.enabled=true"
			)
			.run();
	}

	private static String dynamicSharedMemoryType() {
		return System.getProperty("os.name").toLowerCase().contains("win") ? "windows" : "mmap";
	}
}
