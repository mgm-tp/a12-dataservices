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
package com.mgmtp.a12.dataservices.internal.service.importer;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import com.mgmtp.a12.dataservices.initialization.internal.ModelImportConfiguration;
import com.mgmtp.a12.dataservices.initialization.internal.RuntimeModelImporter;
import com.mgmtp.a12.dataservices.model.events.ModelsAfterImportEvent;
import com.mgmtp.a12.dataservices.model.internal.BulkModelOperationContext;
import com.mgmtp.a12.dataservices.wcf.domain.ModelTuple;
import com.mgmtp.a12.model.header.Header;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RequiredArgsConstructor
@Component public class ModelImporter {

	private final RuntimeModelImporter runtimeModelImporter;
	private final ApplicationEventPublisher eventPublisher;

	/**
	 * Builds the import configuration used for every SME workspace import.
	 *
	 * Models carried by an SME workspace archive are always overwritten: the modeler pushing the archive
	 * is the authority on the model content, so the server must end up with exactly the pushed version.
	 * The configuration is therefore created per call and deliberately *not* taken from the shared
	 * `ModelImportConfiguration` bean, which is derived from the
	 * `mgmtp.a12.dataservices.initialization.import.models.overwrite.++*++` properties and only governs the
	 * bootstrap/classpath model import. This mirrors the bulk model import of the `/v2/models` endpoint.
	 *
	 * @return an import configuration that unconditionally overwrites existing models.
	 */
	private static ModelImportConfiguration overwriteConfiguration() {
		return ModelImportConfiguration.builder()
			.overwriteModelsDefault(true)
			.overwriteDocumentModels(true)
			.build();
	}

	/**
	 * Imports models from in-memory workspace data by invoking
	 * {@link RuntimeModelImporter#importRuntimeModel(String, ModelImportConfiguration)} for each model.
	 * Models are created if absent and fully overwritten if already present; models that are not part of
	 * `models` are left untouched, so an archive carrying only a subset of the workspace models performs a
	 * partial update. Per-model failures are logged and skipped. A {@link ModelsAfterImportEvent} is
	 * published after all models have been processed.
	 *
	 * @param models map of model ID to `ModelTuple` containing header and JSON content
	 */
	public void importModels(Map<String, ModelTuple> models) {
		if (models.isEmpty()) {
			return;
		}
		ModelImportConfiguration configuration = overwriteConfiguration();
		BulkModelOperationContext.disable();
		try {
			Set<Header> importedHeaders = new HashSet<>();
			for (ModelTuple modelTuple : models.values()) {
				try {
					Header header = runtimeModelImporter.importRuntimeModel(modelTuple.getContent(), configuration);
					if (header != null) {
						importedHeaders.add(header);
					}
				} catch (Exception e) {
					log.warn("Failed to import model {}: {}", modelTuple.getHeader().getId(), e.getMessage(), e);
				}
			}
			if (!importedHeaders.isEmpty()) {
				eventPublisher.publishEvent(new ModelsAfterImportEvent(importedHeaders));
			}
		} finally {
			BulkModelOperationContext.enable();
		}
	}
}
