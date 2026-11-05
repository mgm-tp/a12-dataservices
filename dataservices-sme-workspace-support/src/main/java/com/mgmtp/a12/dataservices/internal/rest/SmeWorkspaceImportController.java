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
package com.mgmtp.a12.dataservices.internal.rest;

import java.io.IOException;
import java.io.InputStream;

import org.apache.commons.lang3.time.StopWatch;
import org.springframework.context.annotation.Conditional;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.mgmtp.a12.dataservices.common.exception.UnexpectedException;
import com.mgmtp.a12.dataservices.internal.condition.SmeWorkspaceImportEnabledCondition;
import com.mgmtp.a12.dataservices.internal.service.SmeWorkspaceImportService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * This API provides the ability to import workspace data.
 *
 * @title Internal SME Workspace Import REST API
 * @topic Workspace (SME API): For testing and demo purposes only. Not intended for production use.
 */
@Slf4j
@RequiredArgsConstructor
@RequestMapping("#{@dataServicesCoreProperties.server.contextPath}/sme/workspace")
@Conditional(SmeWorkspaceImportEnabledCondition.class)
@RestController public class SmeWorkspaceImportController {

	private final SmeWorkspaceImportService workspaceImportService;

	/**
	 * Endpoint allowing import SME Workspace, encapsulated within tar compressed with gzip archive
	 * **Crucially, the directories and their contents within the archive
	 * must strictly adhere to a predefined processing order** to ensure
	 * correct data dependencies and integrity during import. Folder example:
	 *
	 * - /data/meta/workspacedata_items.json
	 * - /data/models/Contract.json
	 * - /data/models/BusinessPartner.json
	 * - /data/models/ContractBusinessPartner.json
	 * - /data/attachments/e4csdw43-6a00-418a-a7d6-d9f5b7f82df2.jpg
	 * - /data/attachments/e4cbe2wa-2efd-418a-12ed-d9f5b7fd3wf0.cert
	 * - /data/documents/Contract/8ed0be43-bd0c-438c-a0de-c8e8712c83b1.json
	 * - /data/documents/BusinessPartner/8ed0b2eds-2csa-2wsa-asf2-c8e8712c83b1.json
	 * - /data/links/ContractBusinessPartner/8fd0b2eds-2csa-2wsa-asf2-c8e8712c83b2.json
	 * - /data/links/ContractBusinessPartner/8ad0b2eds-2csa-2wsa-asf2-c8e8712c83b3.json
	 * - /data/user/users.yaml
	 *
	 * The archive does not have to describe a complete workspace. It may carry only a subset of the models
	 * (`/data/models/...`), in which case the import performs a partial model sync: every model contained in the
	 * archive is created if it does not exist yet and unconditionally overwritten if it does, while all models that
	 * are absent from the archive remain untouched. Overwriting is always applied and cannot be disabled by
	 * configuration.
	 *
	 * Importing documents, links and attachments is still specifically designed for empty databases. Attempting to
	 * import those into a non-empty database may result in unexpected errors or data corruption, because link and
	 * document rank values from the archive are restored as-is and may collide with existing ones. A model-only
	 * archive is not affected by this and may be imported into a populated database.
	 *
	 * Partial (delta) model archives are not validated for completeness — assembling a consistent subset is the
	 * responsibility of the client that produces the archive. In particular:
	 *
	 * - **Missing includes:** if a model in the archive references an `include` that is neither part of the archive nor
	 *   already resolvable in the target database, the conversion of that model fails; there is no best-effort fallback.
	 * - **Incomplete same-type dependencies:** shipping only some models of a related group can leave the remaining
	 *   models of that group inconsistent with the updated ones.
	 * - **Broken cross-type dependencies:** updating one model type without its dependents can desynchronize related
	 *   model types — for example UI models no longer matching a changed document model, or documents becoming
	 *   unreadable because document or relationship models no longer describe them correctly.
	 *
	 * Every regular file found below `resources/fonts` and `resources/static-images` in the archive is additionally copied into the correspondingly
	 * configured resource directory, preserving relative sub-paths.
	 *
	 * @param content the compressed archive of the SME Workspace
	 * @title Import Workspace as Stream
	 * @responseSuccess 204 No Content:: Import workspace data successfully.
	 */
	@PostMapping(path = "/import", produces = { MediaType.APPLICATION_JSON_VALUE })
	public ResponseEntity<Void> importWorkspace(@RequestBody InputStreamResource content) {
		log.debug("Importing workspace data");
		try (InputStream is = content.getInputStream()) {
			StopWatch sw = StopWatch.createStarted();
			workspaceImportService.importData(is);
			log.info("workspace data imported in {}", sw.formatTime());
			return ResponseEntity.noContent().build();
		} catch (IOException e) {
			throw new UnexpectedException("Cannot import workspace data", e);
		}
	}
}
