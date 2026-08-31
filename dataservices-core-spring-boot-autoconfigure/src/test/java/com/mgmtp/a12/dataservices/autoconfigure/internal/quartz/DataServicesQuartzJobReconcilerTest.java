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
package com.mgmtp.a12.dataservices.autoconfigure.internal.quartz;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.springframework.context.ApplicationContext;
import org.springframework.context.event.ContextRefreshedEvent;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;

public class DataServicesQuartzJobReconcilerTest {

	private ApplicationContext applicationContext;
	private Scheduler scheduler;
	private DataServicesCoreProperties dataServicesCoreProperties;
	private DataServicesQuartzJobReconciler reconciler;

	@BeforeMethod
	public void setUp() {
		applicationContext = mock(ApplicationContext.class);
		scheduler = mock(Scheduler.class);
		dataServicesCoreProperties = new DataServicesCoreProperties();
		reconciler = new DataServicesQuartzJobReconciler(applicationContext, scheduler, dataServicesCoreProperties);
	}

	@Test(description = "Should delete every existing Data Services job when jobs are disabled")
	public void shouldDeleteExistingDataServicesJobsWhenJobsDisabled() throws SchedulerException {
		dataServicesCoreProperties.getJobs().setEnabled(false);
		when(scheduler.checkExists(any(JobKey.class))).thenReturn(true);

		reconciler.onApplicationInitialization(new ContextRefreshedEvent(applicationContext));

		verify(scheduler, times(4)).deleteJob(any(JobKey.class));
	}

	@Test(description = "Should not delete jobs that do not exist in the scheduler")
	public void shouldNotDeleteJobsThatDoNotExist() throws SchedulerException {
		dataServicesCoreProperties.getJobs().setEnabled(false);
		when(scheduler.checkExists(any(JobKey.class))).thenReturn(false);

		reconciler.onApplicationInitialization(new ContextRefreshedEvent(applicationContext));

		verify(scheduler, never()).deleteJob(any(JobKey.class));
	}

	@Test(description = "Should not touch the scheduler when jobs are enabled")
	public void shouldNotTouchSchedulerWhenJobsEnabled() throws SchedulerException {
		dataServicesCoreProperties.getJobs().setEnabled(true);

		reconciler.onApplicationInitialization(new ContextRefreshedEvent(applicationContext));

		verify(scheduler, never()).checkExists(any(JobKey.class));
		verify(scheduler, never()).deleteJob(any(JobKey.class));
	}

	@Test(description = "Should ignore context refresh events from a different application context")
	public void shouldIgnoreEventFromDifferentApplicationContext() throws SchedulerException {
		dataServicesCoreProperties.getJobs().setEnabled(false);
		ApplicationContext otherApplicationContext = mock(ApplicationContext.class);

		reconciler.onApplicationInitialization(new ContextRefreshedEvent(otherApplicationContext));

		verify(scheduler, never()).checkExists(any(JobKey.class));
		verify(scheduler, never()).deleteJob(any(JobKey.class));
	}
}
