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

import static com.mgmtp.a12.dataservices.autoconfigure.ServiceFactoryConfiguration.ATTACHMENTS;
import static com.mgmtp.a12.dataservices.autoconfigure.ServiceFactoryConfiguration.CLEAN_UP_DIRTY_ATTACHMENTS_JOB;
import static com.mgmtp.a12.dataservices.autoconfigure.ServiceFactoryConfiguration.CLEAN_UP_REQUEST_ID_JOB;
import static com.mgmtp.a12.dataservices.autoconfigure.ServiceFactoryConfiguration.CLEAN_UP_STALE_ATTACHMENTS_JOB;
import static com.mgmtp.a12.dataservices.autoconfigure.ServiceFactoryConfiguration.DEFRAGMENT_RANKS_JOB;
import static com.mgmtp.a12.dataservices.autoconfigure.ServiceFactoryConfiguration.LINKS;
import static com.mgmtp.a12.dataservices.autoconfigure.ServiceFactoryConfiguration.REQUESTS;

import java.util.List;

import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.springframework.context.ApplicationContext;
import org.springframework.context.event.ContextRefreshedEvent;

import com.mgmtp.a12.dataservices.attachment.internal.CleanUpDirtyAttachmentsJob;
import com.mgmtp.a12.dataservices.attachment.internal.CleanUpStaleAttachmentsJob;
import com.mgmtp.a12.dataservices.common.events.CommonDataServicesEventListener;
import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;
import com.mgmtp.a12.dataservices.relationship.internal.ranks.DefragmentRanksJob;
import com.mgmtp.a12.dataservices.rpc.CleanUpRequestIdJob;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Deletes leftover Quartz job data owned by Data Services once its jobs are disabled.
 *
 * `mgmtp.a12.dataservices.jobs.enabled=false` only skips registering the `JobDetail`/`Trigger` beans for the
 * current run. With the JDBC job store (the default), job and trigger rows written to the `QRTZ_*` tables during
 * an earlier run where jobs were enabled are left untouched and keep firing on subsequent restarts, even though
 * the flag is now `false`. This listener deletes exactly the fixed set of job identities Data Services itself
 * registers (see {@link CleanUpDirtyAttachmentsJob}, {@link CleanUpStaleAttachmentsJob}, {@link CleanUpRequestIdJob},
 * {@link DefragmentRanksJob}), leaving any job registered by an extension on the same shared scheduler untouched.
 */
@RequiredArgsConstructor
@Slf4j
public class DataServicesQuartzJobReconciler {

	private static final List<JobKey> DATASERVICES_JOB_KEYS = List.of(
		JobKey.jobKey(CLEAN_UP_DIRTY_ATTACHMENTS_JOB, ATTACHMENTS),
		JobKey.jobKey(CLEAN_UP_STALE_ATTACHMENTS_JOB, ATTACHMENTS),
		JobKey.jobKey(CLEAN_UP_REQUEST_ID_JOB, REQUESTS),
		JobKey.jobKey(DEFRAGMENT_RANKS_JOB, LINKS));

	private final ApplicationContext applicationContext;
	private final Scheduler scheduler;
	private final DataServicesCoreProperties dataServicesCoreProperties;

	/**
	 * Deletes Data Services' own leftover Quartz jobs once `mgmtp.a12.dataservices.jobs.enabled` is `false`.
	 *
	 * @param event The context refresh event; never `null`.
	 * @throws SchedulerException if checking for or deleting a job fails.
	 */
	@CommonDataServicesEventListener public void onApplicationInitialization(ContextRefreshedEvent event) throws SchedulerException {
		if (!applicationContext.equals(event.getApplicationContext()) || dataServicesCoreProperties.getJobs().isEnabled()) {
			return;
		}
		for (JobKey jobKey : DATASERVICES_JOB_KEYS) {
			if (scheduler.checkExists(jobKey)) {
				scheduler.deleteJob(jobKey);
				log.info("Deleted leftover Quartz job {} because mgmtp.a12.dataservices.jobs.enabled=false.", jobKey);
			}
		}
	}
}
