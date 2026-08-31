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
package com.mgmtp.a12.dataservices;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.UUID;
import java.util.stream.Stream;

import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.util.TestSocketUtils;

import lombok.extern.slf4j.Slf4j;

/**
 * `ApplicationContextInitializer` that configures embedded Postgres for integration tests, or disables embedded mode if tests are run against external db.
 *
 * By default, allocates random TCP ports and temporary data directories for two embedded Postgres
 * instances (one for DataServices, one for the content store) and injects the corresponding
 * `spring.datasources.*` properties into the Spring environment.
 *
 * When the JVM system property or environment variable `DS_USE_EXTERNAL_DB` is set to `true`
 * (case-insensitive), the embedded setup is skipped. Instead,
 * `spring.datasources.dataservices.embedded-postgres.enabled=false` and
 * `spring.datasources.contentstore.embedded-postgres.enabled=false` are injected,
 * allowing tests to connect to an externally managed Postgres instance.
 */
@Slf4j public class EmbeddedPostgresInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {
	// Property keys to store allocated ports in the application context
	public static final String DS_PORT_PROPERTY = "test.embedded-postgres.ds.port";
	public static final String CS_PORT_PROPERTY = "test.embedded-postgres.cs.port";

	private File dsTempDir;
	private File csTempDir;

	@Override
	public void initialize(ConfigurableApplicationContext configurableApplicationContext) {
		if (isExternalDbRequested()) {
			TestPropertyValues.of(
					"spring.datasources.dataservices.embedded-postgres.enabled=false",
					"spring.datasources.contentstore.embedded-postgres.enabled=false")
				.applyTo(configurableApplicationContext.getEnvironment());
			log.info("External Postgres mode active (DS_USE_EXTERNAL_DB=true): skipping embedded Postgres setup");
			return;
		}
		TestPropertyValues.of(
				"spring.datasources.dataservices.embedded-postgres.enabled=true",
				"spring.datasources.contentstore.embedded-postgres.enabled=true")
			.applyTo(configurableApplicationContext.getEnvironment());

		int dsEmbeddedPostgresPort = TestSocketUtils.findAvailableTcpPort();
		int csEmbeddedPostgresPort = TestSocketUtils.findAvailableTcpPort();
		// Create unique temp directories for each Spring context to avoid conflicts on Jenkins
		String uniqueId = UUID.randomUUID().toString();
		dsTempDir = createTempDir("ds-postgres-" + uniqueId);
		csTempDir = createTempDir("cs-postgres-" + uniqueId);
		String dynamicSharedMemoryType = getDynamicSharedMemoryType();
		TestPropertyValues.of(
				"spring.datasources.dataservices.embedded-postgres.port=" + dsEmbeddedPostgresPort,
				"spring.datasources.contentstore.embedded-postgres.port=" + csEmbeddedPostgresPort,
				// Set unique data directories to avoid conflicts between parallel test runs
				"spring.datasources.dataservices.embedded-postgres.path=file:" + dsTempDir.getAbsolutePath(),
				"spring.datasources.contentstore.embedded-postgres.path=file:" + csTempDir.getAbsolutePath(),
				// Store ports as test properties so tests can access them
				DS_PORT_PROPERTY + "=" + dsEmbeddedPostgresPort,
				CS_PORT_PROPERTY + "=" + csEmbeddedPostgresPort,
				// Enable data directory cleaning in tests for isolation
				"spring.datasources.dataservices.embedded-postgres.clean-data-directory=true",
				"spring.datasources.contentstore.embedded-postgres.clean-data-directory=true",
				// Unique scheduler name prevents Quartz JVM-registry conflicts when multiple contexts coexist
				"spring.quartz.scheduler-name=test-quartz-" + uniqueId,
				// Increase startup wait to 60s to provide headroom on CI where I/O contention from parallel
				// Gradle modules and multiple cached Spring contexts may delay Postgres readiness.
				"spring.datasources.dataservices.embedded-postgres.pg-startup-wait=60s",
				"spring.datasources.contentstore.embedded-postgres.pg-startup-wait=60s",
				// Use OS specific shared memory type (mmap doesn't work on Windows)
				"spring.datasources.dataservices.embedded-postgres.postgres-config.dynamic_shared_memory_type=" + dynamicSharedMemoryType,
				"spring.datasources.contentstore.embedded-postgres.postgres-config.dynamic_shared_memory_type=" + dynamicSharedMemoryType)
			.applyTo(configurableApplicationContext.getEnvironment());
		log.info("Using embedded Postgres in {} ({}): DS={}@{}, CS={}@{} (clean data directory enabled)",
			configurableApplicationContext.getApplicationName(),
			configurableApplicationContext.getDisplayName(),
			dsEmbeddedPostgresPort, dsTempDir.getAbsolutePath(),
			csEmbeddedPostgresPort, csTempDir.getAbsolutePath());
	}

	private String getDynamicSharedMemoryType() {
		String os = System.getProperty("os.name").toLowerCase();
		if (os.contains("win")) {
			return "windows";
		} else {
			// Use mmap instead of posix to avoid /dev/shm exhaustion on CI
			return "mmap";
		}
	}

	/**
	 * Deletes the temporary data directories created during initialization.
	 * Call this in test teardown to reclaim disk space without waiting for JVM exit.
	 */
	public void cleanup() {
		deleteQuietly(dsTempDir);
		deleteQuietly(csTempDir);
	}

	private File createTempDir(String prefix) {
		try {
			File tempDir = Files.createTempDirectory(prefix).toFile();
			tempDir.deleteOnExit();
			return tempDir;
		} catch (IOException e) {
			throw new RuntimeException("Failed to create temp directory for embedded Postgres", e);
		}
	}

	private void deleteQuietly(File dir) {
		if (dir == null || !dir.exists()) {
			return;
		}
		try (Stream<Path> walk = Files.walk(dir.toPath())) {
			walk.sorted(Comparator.reverseOrder()).forEach(path -> {
				try {
					Files.deleteIfExists(path);
				} catch (IOException e) {
					log.warn("Failed to delete temp path during cleanup: {}", path, e);
				}
			});
		} catch (IOException e) {
			log.warn("Failed to walk temp directory for cleanup: {}", dir, e);
		}
	}

	/**
	 * Returns `true` when `DS_USE_EXTERNAL_DB` is set to `true` (case-insensitive) as a JVM system
	 * property or as an environment variable.
	 *
	 * Exposed as `protected` to allow overriding in tests.
	 *
	 * @return `true` when external Postgres mode is requested
	 */
	protected boolean isExternalDbRequested() {
		String value = System.getProperty("DS_USE_EXTERNAL_DB");
		if (value == null) {
			value = System.getenv("DS_USE_EXTERNAL_DB");
		}
		return Boolean.parseBoolean(value);
	}
}
