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
package com.mgmtp.a12.dataservices.model.internal;

import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

import com.mgmtp.a12.dataservices.query.indexing.internal.persistence.repository.ModelFieldsJpaRepository;
import com.mgmtp.a12.dataservices.query.indexing.internal.persistence.repository.ModelFieldsJpaRepository.FieldIdProjection;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@Component public class ModelFieldIdCache {

	private final ModelFieldsJpaRepository modelFieldsJpaRepository;

	/**
	 * Retrieves the field-type id of every persisted `ModelFieldEntity` of the given document model, keyed by field path.
	 *
	 * This method is cached per model (rather than per individual field) to avoid one cache entry per (model, field)
	 * pair, which previously exhausted the cache's size bound under models with many indexable fields.
	 *
	 * @param modelName the document model name to get field-type ids for
	 * @return an immutable map from field path to field-type id for the given model
	 */
	@Cacheable(value = ModelCacheManager.MODEL_INDEXED_FIELDS_CACHE, sync = true)
	public Map<String, Long> getFieldIds(String modelName) {
		return modelFieldsJpaRepository.findFieldIdsByModelName(modelName).stream()
			.collect(Collectors.toUnmodifiableMap(FieldIdProjection::getFieldName, FieldIdProjection::getId));
	}
}
