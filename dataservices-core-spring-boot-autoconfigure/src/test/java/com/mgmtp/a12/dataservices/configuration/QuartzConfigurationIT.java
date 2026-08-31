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

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.AbstractSpringContextIT;

/**
 * Verifies that critical Quartz JDBC configuration properties are correctly loaded
 * from `dataservices-quartz-jdbc.properties` when using JDBC job store (the default),
 * and that JDBC-specific properties are never set unconditionally in postgres profile files.
 *
 * The JDBC-specific properties (`isClustered`, `driverDelegateClass`, `instanceId`) are
 * loaded conditionally via `@PropertySource` on `QuartzConfiguration`, which is only
 * active when `spring.quartz.job-store-type=jdbc`. This ensures they do not interfere
 * with the in-memory job store (`RAMJobStore`), which does not support these properties.
 *
 * Setting `spring.quartz.properties.org.quartz.jobStore.driverDelegateClass` directly in
 * a profile file (e.g. `application-dataservices-embedded_postgres.properties`) would
 * cause `RAMJobStore` startup failure because profile properties are applied regardless
 * of the job store type.
 *
 * @see com.mgmtp.a12.dataservices.autoconfigure.DataServicesRepositoryConfiguration.QuartzConfiguration
 */
@SpringBootTest
public class QuartzConfigurationIT extends AbstractSpringContextIT {

	@Autowired
	private Environment environment;

	@Test(description = "Should configure PostgreSQLDelegate as Quartz jobStore driver delegate class")
	public void shouldConfigurePostgreSQLDelegateAsDriverDelegateClass() {
		Assert.assertEquals(
			environment.getProperty("spring.quartz.properties.org.quartz.jobStore.driverDelegateClass"),
			"org.quartz.impl.jdbcjobstore.PostgreSQLDelegate");
	}

	@Test(description = "Should configure isClustered=true when using JDBC job store")
	public void shouldConfigureIsClusteredWhenUsingJdbcJobStore() {
		Assert.assertEquals(
			environment.getProperty("spring.quartz.properties.org.quartz.jobStore.isClustered"),
			"true");
	}

	@Test(description = "Should configure instanceId=AUTO when using JDBC job store")
	public void shouldConfigureInstanceIdAutoWhenUsingJdbcJobStore() {
		Assert.assertEquals(
			environment.getProperty("spring.quartz.properties.org.quartz.scheduler.instanceId"),
			"AUTO");
	}

	@DataProvider
	public Object[][] postgresProfileFiles() {
		return new Object[][] {
			{ "application-dataservices-embedded_postgres.properties" },
			{ "application-dataservices-external_postgres.properties" }
		};
	}

	@Test(dataProvider = "postgresProfileFiles",
		description = "Should not set driverDelegateClass in postgres profile files — "
			+ "it must be only in dataservices-quartz-jdbc.properties to avoid RAMJobStore startup failures")
	public void shouldNotSetDriverDelegateClassInPostgresProfileFiles(String profileFile) throws IOException {
		Properties props = new Properties();
		try (InputStream stream = getClass().getClassLoader().getResourceAsStream(profileFile)) {
			Assert.assertNotNull(stream, "Profile file not found on classpath: " + profileFile);
			props.load(stream);
		}
		Assert.assertNull(
			props.getProperty("spring.quartz.properties.org.quartz.jobStore.driverDelegateClass"),
			"driverDelegateClass must not be set in " + profileFile
				+ " — it must only appear in dataservices-quartz-jdbc.properties "
				+ "(loaded conditionally when spring.quartz.job-store-type=jdbc). "
				+ "Setting it unconditionally in a profile file causes RAMJobStore startup failures.");
	}
}
