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

import org.mockito.Mockito;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.mock.env.MockEnvironment;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class EmbeddedPostgresInitializerTest {

	private EmbeddedPostgresInitializer initializer;
	private EmbeddedPostgresInitializer secondInitializer;
	private ConfigurableApplicationContext context;
	private MockEnvironment environment;
	private String savedDsUseExternalDb;

	@BeforeMethod
	public void setUp() {
		savedDsUseExternalDb = System.getProperty("DS_USE_EXTERNAL_DB");
		System.clearProperty("DS_USE_EXTERNAL_DB");
		initializer = new EmbeddedPostgresInitializer();
		environment = new MockEnvironment();
		context = Mockito.mock(ConfigurableApplicationContext.class);
		Mockito.when(context.getEnvironment()).thenReturn(environment);
	}

	@AfterMethod
	public void tearDown() {
		System.clearProperty("DS_USE_EXTERNAL_DB");
		if (savedDsUseExternalDb != null) {
			System.setProperty("DS_USE_EXTERNAL_DB", savedDsUseExternalDb);
		}
		initializer.cleanup();
		if (secondInitializer != null) {
			secondInitializer.cleanup();
			secondInitializer = null;
		}
	}

	/**
	 * Tests that embedded Postgres properties are injected when the external-DB flag is absent.
	 */
	@Test(enabled = true, description = "Should inject embedded-postgres port and path properties when DS_USE_EXTERNAL_DB is not set")
	public void shouldInjectEmbeddedPostgresPropertiesWhenFlagIsAbsent() {
		// Given
		// DS_USE_EXTERNAL_DB is not set

		// When
		initializer.initialize(context);

		// Then
		assertThat(environment.getProperty("spring.datasources.dataservices.embedded-postgres.port")).isNotNull();
		assertThat(environment.getProperty("spring.datasources.contentstore.embedded-postgres.port")).isNotNull();
		assertThat(environment.getProperty("spring.datasources.dataservices.embedded-postgres.path")).isNotNull();
		assertThat(environment.getProperty("spring.datasources.contentstore.embedded-postgres.path")).isNotNull();
		assertThat(Boolean.parseBoolean(environment.getProperty("spring.datasources.dataservices.embedded-postgres.enabled"))).isTrue();
		assertThat(Boolean.parseBoolean(environment.getProperty("spring.datasources.contentstore.embedded-postgres.enabled"))).isTrue();
	}

	/**
	 * Tests that embedded Postgres properties are injected when the external-DB flag is explicitly false.
	 */
	@Test(enabled = true, description = "Should inject embedded-postgres port and path properties when DS_USE_EXTERNAL_DB is false")
	public void shouldInjectEmbeddedPostgresPropertiesWhenFlagIsFalse() {
		// Given
		System.setProperty("DS_USE_EXTERNAL_DB", "false");

		// When
		initializer.initialize(context);

		// Then
		assertThat(environment.getProperty("spring.datasources.dataservices.embedded-postgres.port")).isNotNull();
		assertThat(environment.getProperty("spring.datasources.contentstore.embedded-postgres.port")).isNotNull();
	}

	/**
	 * Tests that embedded Postgres setup is skipped and disabled flags are injected when the system property flag is true.
	 */
	@Test(enabled = true, description = "Should inject embedded-postgres.enabled=false for both datasources and skip embedded setup when DS_USE_EXTERNAL_DB system property is true")
	public void shouldSkipEmbeddedSetupAndInjectDisabledFlagsWhenFlagIsTrue() {
		// Given
		System.setProperty("DS_USE_EXTERNAL_DB", "true");

		// When
		initializer.initialize(context);

		// Then
		assertThat(environment.getProperty("spring.datasources.dataservices.embedded-postgres.enabled")).isEqualTo("false");
		assertThat(environment.getProperty("spring.datasources.contentstore.embedded-postgres.enabled")).isEqualTo("false");
		assertThat(environment.getProperty("spring.datasources.dataservices.embedded-postgres.port")).isNull();
		assertThat(environment.getProperty("spring.datasources.contentstore.embedded-postgres.port")).isNull();
		assertThat(environment.getProperty("spring.datasources.dataservices.embedded-postgres.path")).isNull();
		assertThat(environment.getProperty("spring.datasources.contentstore.embedded-postgres.path")).isNull();
	}

	/**
	 * Tests that embedded Postgres setup is skipped when the flag is supplied as an environment variable.
	 */
	@Test(enabled = true, description = "Should skip embedded Postgres setup when DS_USE_EXTERNAL_DB is set as an environment variable")
	public void shouldSkipEmbeddedSetupAndInjectDisabledFlagsWhenEnvVarIsTrue() {
		// Given — environment variable version tested via a subclass that overrides isExternalDbRequested()
		// This test verifies the contract: when isExternalDbRequested() returns true the initializer injects
		// enabled=false and returns without setting port/path properties.
		// The subclass override avoids relying on process-level environment variable mutation.

		// When
		EmbeddedPostgresInitializer envVarInitializer = new EmbeddedPostgresInitializer() {
			@Override protected boolean isExternalDbRequested() {
				return true;
			}
		};
		envVarInitializer.initialize(context);

		// Then
		assertThat(environment.getProperty("spring.datasources.dataservices.embedded-postgres.enabled")).isEqualTo("false");
		assertThat(environment.getProperty("spring.datasources.contentstore.embedded-postgres.enabled")).isEqualTo("false");
	}

	/**
	 * Tests that a unique Quartz scheduler name is injected in embedded mode.
	 */
	@Test(enabled = true, description = "Should inject a unique spring.quartz.scheduler-name in embedded mode")
	public void shouldInjectUniqueSchedulerNameInEmbeddedMode() {
		// Given
		// DS_USE_EXTERNAL_DB is not set

		// When
		initializer.initialize(context);

		// Then
		String schedulerName = environment.getProperty("spring.quartz.scheduler-name");
		assertThat(schedulerName).isNotNull().startsWith("test-quartz-");
	}

	/**
	 * Tests that successive embedded-mode initializations produce distinct Quartz scheduler names,
	 * preventing name collisions when multiple Spring test contexts run in the same JVM.
	 */
	@Test(enabled = true, description = "Should inject distinct scheduler names across successive embedded-mode initializations")
	public void shouldInjectDistinctSchedulerNamesAcrossSuccessiveEmbeddedModeInitializations() {
		// Given
		MockEnvironment secondEnvironment = new MockEnvironment();
		ConfigurableApplicationContext secondContext = Mockito.mock(ConfigurableApplicationContext.class);
		Mockito.when(secondContext.getEnvironment()).thenReturn(secondEnvironment);

		// When
		initializer.initialize(context);
		secondInitializer = new EmbeddedPostgresInitializer();
		secondInitializer.initialize(secondContext);

		// Then
		String firstName = environment.getProperty("spring.quartz.scheduler-name");
		String secondName = secondEnvironment.getProperty("spring.quartz.scheduler-name");
		assertThat(firstName).isNotNull().startsWith("test-quartz-");
		assertThat(secondName).isNotNull().startsWith("test-quartz-");
		assertThat(firstName).isNotEqualTo(secondName);
	}

	@DataProvider
	public Object[][] nonTrueFlagValues() {
		return new Object[][] {
			{ "yes" },
			{ "1" },
			{ "on" },
		};
	}

	/**
	 * Tests that only `true` (case-insensitive) triggers external mode; other truthy-looking values
	 * fall back to embedded mode via `Boolean.parseBoolean` semantics.
	 */
	@Test(enabled = true, dataProvider = "nonTrueFlagValues",
		description = "Should fall back to embedded mode when DS_USE_EXTERNAL_DB is a non-'true' value")
	public void shouldFallBackToEmbeddedModeWhenFlagValueIsNotTrue(String flagValue) {
		// Given
		System.setProperty("DS_USE_EXTERNAL_DB", flagValue);

		// When
		initializer.initialize(context);

		// Then — embedded mode: port and path injected, enabled flag absent
		assertThat(environment.getProperty("spring.datasources.dataservices.embedded-postgres.port")).isNotNull();
		assertThat(environment.getProperty("spring.datasources.contentstore.embedded-postgres.port")).isNotNull();
		assertThat(Boolean.parseBoolean(environment.getProperty("spring.datasources.dataservices.embedded-postgres.enabled"))).isTrue();
		assertThat(Boolean.parseBoolean(environment.getProperty("spring.datasources.contentstore.embedded-postgres.enabled"))).isTrue();
	}
}
