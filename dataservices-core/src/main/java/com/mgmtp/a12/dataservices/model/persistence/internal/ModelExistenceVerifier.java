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
package com.mgmtp.a12.dataservices.model.persistence.internal;

import org.springframework.stereotype.Component;

import com.mgmtp.a12.dataservices.model.internal.ModelIdsCache;
import com.mgmtp.a12.dataservices.model.persistence.internal.jpa.repository.ModelHeaderJpaRepository;

import lombok.RequiredArgsConstructor;

/**
 * Checks model existence against {@link ModelIdsCache}, trusting a positive hit in the warm cache
 * as authoritative and falling back to exactly one database check for a negative.
 *
 * Kept as a separate bean from {@link ModelIdsCache} so that {@link #existsVerified(String)} calls
 * {@link ModelIdsCache#allIds()} through the injected Spring proxy -- a same-class call to an
 * `@Cacheable` method never goes through the AOP proxy, so it would always miss the cache and
 * re-run the projection query.
 */
@RequiredArgsConstructor
@Component public class ModelExistenceVerifier {

	private final ModelIdsCache modelIdsCache;
	private final ModelHeaderJpaRepository modelHeaderJpaRepository;

	/**
	 * Checks whether a model exists, trusting a positive hit in the warm cache as authoritative and
	 * falling back to exactly one database check for a negative, since the cache never trusts an
	 * absence on its own.
	 *
	 * @param modelId the model id to check; never `null`.
	 * @return `true` if the model exists, `false` otherwise.
	 */
	public boolean existsVerified(String modelId) {
		return modelIdsCache.allIds().contains(modelId) || modelHeaderJpaRepository.existsById(modelId);
	}
}
