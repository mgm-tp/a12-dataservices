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
package com.mgmtp.a12.dataservices.configuration.internal;

import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.testng.Assert;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

public class MonitoredPropertiesDataTest {

	private static final AtomicBoolean CONNECTION_GETTER_INVOKED = new AtomicBoolean(false);

	private AnnotationConfigApplicationContext context;

	@BeforeMethod
	public void setUp() {
		CONNECTION_GETTER_INVOKED.set(false);
		context = new AnnotationConfigApplicationContext(TestConfig.class);
	}

	@AfterMethod
	public void tearDown() {
		context.close();
	}

	@Test(description = "Should not invoke getters of beans outside the monitored property namespace when extracting default properties")
	public void shouldNotInvokeGettersOfBeansOutsideMonitoredNamespaceWhenExtractingDefaultProperties() {
		new MonitoredPropertiesData(context, context.getEnvironment());

		Assert.assertFalse(CONNECTION_GETTER_INVOKED.get(),
			"getConnection() must not be invoked: its bean's prefix is outside the monitored property namespace, so the bean must never be instantiated or introspected");
	}

	@Test(description = "Should return correct monitored default values when configuration properties beans are present")
	public void shouldReturnCorrectMonitoredValuesWhenConfigurationPropertiesBeansArePresent() {
		MonitoredPropertiesData data = new MonitoredPropertiesData(context, context.getEnvironment());

		Assert.assertEquals(data.getMonitoredProperties().get("mgmtp.a12.dataservices.query.maxQueryDepth"), "4");
		Assert.assertEquals(data.getMonitoredProperties().get("mgmtp.a12.dataservices.query.maxLinksSize"), "8");
	}

	@Test(description = "Should not throw when a monitored bean has an unset, null-valued property")
	public void shouldNotThrowWhenMonitoredBeanHasNullValuedProperty() {
		// QueryProperties#label is intentionally left unset (null) by TestConfig, so its default
		// extraction yields a null value: extraction must tolerate this rather than fail startup.
		MonitoredPropertiesData data = new MonitoredPropertiesData(context, context.getEnvironment());

		Assert.assertEquals(data.getMonitoredProperties().get("mgmtp.a12.dataservices.query.maxQueryDepth"), "4");
	}

	@Configuration
	static class TestConfig {

		@Bean
		QueryProperties queryProperties() {
			return new QueryProperties();
		}

		@Bean
		DangerousProperties dangerousProperties() {
			return new DangerousProperties();
		}
	}

	@ConfigurationProperties(prefix = "mgmtp.a12.dataservices.query")
	public static class QueryProperties {

		private int maxQueryDepth = 4;
		private int maxLinksSize = 8;
		private String label;

		public int getMaxQueryDepth() {
			return maxQueryDepth;
		}

		public void setMaxQueryDepth(int maxQueryDepth) {
			this.maxQueryDepth = maxQueryDepth;
		}

		public int getMaxLinksSize() {
			return maxLinksSize;
		}

		public void setMaxLinksSize(int maxLinksSize) {
			this.maxLinksSize = maxLinksSize;
		}

		public String getLabel() {
			return label;
		}

		public void setLabel(String label) {
			this.label = label;
		}
	}

	/**
	 * Simulates Boot's auto-configured `HikariDataSource` bean: a `DataSource`-like class, outside
	 * the monitored property namespace, whose `getConnection()` is matched by
	 * `java.beans.Introspector` as a plain JavaBean getter (no arguments, `get`-prefixed) even
	 * though it carries a real, production side effect.
	 */
	@ConfigurationProperties(prefix = "test.dangerous")
	public static class DangerousProperties {

		public Object getConnection() {
			CONNECTION_GETTER_INVOKED.set(true);
			throw new IllegalStateException("dataSource or dataSourceClassName or jdbcUrl is required");
		}
	}
}
