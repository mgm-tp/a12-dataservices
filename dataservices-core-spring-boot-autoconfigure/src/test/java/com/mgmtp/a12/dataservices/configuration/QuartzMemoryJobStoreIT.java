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

import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.testng.Assert;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.AbstractSpringContextIT;

/**
 * Smoke test verifying that the application context starts successfully when Quartz is configured
 * to use the in-memory job store (`RAMJobStore`).
 *
 * Before the fix for this bug, `driverDelegateClass` was set unconditionally in postgres profile
 * files. `RAMJobStore` does not support that property and throws on startup when it is present,
 * crashing the application context. The fix moved the property to `dataservices-quartz-jdbc.properties`,
 * which is loaded only when `spring.quartz.job-store-type=jdbc` (via `@PropertySource` on
 * {@link com.mgmtp.a12.dataservices.autoconfigure.DataServicesRepositoryConfiguration.QuartzConfiguration}).
 *
 * This test overrides the job-store-type to `memory` and verifies that the scheduler is started
 * without errors, proving that no JDBC-only Quartz properties leak into the memory-store path.
 *
 * @see QuartzConfigurationIT
 * @see com.mgmtp.a12.dataservices.autoconfigure.DataServicesRepositoryConfiguration.QuartzConfiguration
 */
@SpringBootTest(properties = { "spring.quartz.job-store-type=memory" })
public class QuartzMemoryJobStoreIT extends AbstractSpringContextIT {

	@Autowired
	private Scheduler scheduler;

	@Test(description = "Should start Quartz scheduler without errors when using in-memory job store")
	public void shouldStartSchedulerWithMemoryJobStore() throws SchedulerException {
		Assert.assertNotNull(scheduler, "Scheduler bean must be present");
		Assert.assertTrue(scheduler.isStarted(), "Scheduler must be started");
	}
}
