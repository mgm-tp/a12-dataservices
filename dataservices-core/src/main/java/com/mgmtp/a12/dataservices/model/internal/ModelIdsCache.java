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

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.mgmtp.a12.dataservices.common.events.CommonDataServicesEventListener;
import com.mgmtp.a12.dataservices.initialization.events.DataServicesInitializationFinishedEvent;
import com.mgmtp.a12.dataservices.model.persistence.internal.jpa.repository.ModelHeaderJpaRepository;
import com.mgmtp.a12.dataservices.model.persistence.internal.jpa.repository.ModelHeaderJpaRepository.ModelIdAndType;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import static com.mgmtp.a12.dataservices.model.internal.ModelCacheManager.MODEL_IDS_CACHE;

/**
 * Caches model ids grouped by model type, plus one entry holding every model id, so that model
 * listing and existence checks are served without repeated `model_headers` access.
 *
 * Holds only `Set<String>` values -- no `Header` or `ModelHeaderEntity` instance is ever stored
 * here. Every accessor derives its result from the single flat `id, model_type` projection
 * {@link ModelHeaderJpaRepository#findAllIdsAndTypes()}, so no per-type query shape ever reaches
 * `model_headers` for id data.
 */
@Slf4j
@RequiredArgsConstructor
@Component public class ModelIdsCache {

	public static final String ALL_IDS_CACHE_KEY = "*";

	private final ModelHeaderJpaRepository modelHeaderJpaRepository;
	private final CacheManager cacheManager;

	/**
	 * Returns the ids of every model of the given type.
	 *
	 * A cache miss runs the same single flat projection the seed uses, so the other model types
	 * found in that result are opportunistically written into the cache as well -- a cold cache
	 * costs one projection per distinct type at most, not one per `idsByType()` call.
	 *
	 * @param modelType the model type to look up; never `null`.
	 * @return the ids of every model of `modelType`; never `null`, empty when the type is unknown.
	 */
	@Cacheable(value = MODEL_IDS_CACHE, key = "#modelType", sync = true) public Set<String> idsByType(String modelType) {
		Map<String, Set<String>> idsByType = loadIdsByType();
		Cache cache = cacheManager.getCache(MODEL_IDS_CACHE);
		if (cache != null) {
			// Populate the whole ids-by-type map with this single db access
			idsByType.forEach((type, ids) -> {
				if (!type.equals(modelType)) {
					cache.putIfAbsent(type, ids);
				}
			});
		}
		return idsByType.getOrDefault(modelType, Set.of());
	}

	/**
	 * Returns the ids of every model of the given type, always freshly derived from the persistent
	 * store, bypassing this cache entirely -- neither reading from it nor writing to it.
	 *
	 * Intended for callers running while
	 * {@link com.mgmtp.a12.dataservices.model.internal.BulkModelOperationContext#isCacheInvalidationEnabled()}
	 * is `false`, so that within-batch logic sees models created earlier in the same batch even
	 * though this cache is not kept up to date until the batch completes.
	 *
	 * @param modelType the model type to look up; never `null`.
	 * @return the ids of every model of `modelType`; never `null`, empty when the type is unknown.
	 */
	public Set<String> idsByTypeUncached(String modelType) {
		return loadIdsByType().getOrDefault(modelType, Set.of());
	}

	/**
	 * Returns the ids of every model, regardless of type.
	 *
	 * @return the ids of every model; never `null`.
	 */
	@Cacheable(value = MODEL_IDS_CACHE, key = "T(com.mgmtp.a12.dataservices.model.internal.ModelIdsCache).ALL_IDS_CACHE_KEY", sync = true)
	public Set<String> allIds() {
		return extractIds(modelHeaderJpaRepository.findAllIdsAndTypes());
	}

	/**
	 * Seeds this cache synchronously, before any asynchronous cache preloader runs, from a single
	 * `id, model_type` projection query.
	 *
	 * If the named cache is not registered with the {@link CacheManager} -- for example when
	 * caching is disabled -- this method logs a warning and returns without issuing any query.
	 * The `@Cacheable` accessors above remain correct on their own as a per-call fallback in that
	 * case.
	 *
	 * @param event the initialization-finished event; never `null`.
	 */
	@Order(Ordered.HIGHEST_PRECEDENCE)
	@Transactional(readOnly = true)
	@CommonDataServicesEventListener public void seedOnInitializationFinished(DataServicesInitializationFinishedEvent event) {
		Cache cache = cacheManager.getCache(MODEL_IDS_CACHE);
		if (cache == null) {
			log.warn("Cache [{}] is not registered with the CacheManager; skipping the model ids seed", MODEL_IDS_CACHE);
			return;
		}

		List<ModelIdAndType> idsAndTypes = modelHeaderJpaRepository.findAllIdsAndTypes();
		groupIdsByType(idsAndTypes).forEach(cache::put);
		cache.put(ALL_IDS_CACHE_KEY, extractIds(idsAndTypes));

		log.debug("Cache [{}] seeded from {} model header rows", MODEL_IDS_CACHE, idsAndTypes.size());
	}

	/**
	 * Issues the single flat projection and groups its rows by model type. One query per call, so
	 * callers that also need the ungrouped ids should reuse one
	 * {@link ModelHeaderJpaRepository#findAllIdsAndTypes()} result instead of calling this.
	 *
	 * @return the ids of every model grouped by model type; never `null`, and holding no entry for
	 *         a type that has no models.
	 */
	private Map<String, Set<String>> loadIdsByType() {
		return groupIdsByType(modelHeaderJpaRepository.findAllIdsAndTypes());
	}

	private static Map<String, Set<String>> groupIdsByType(List<ModelIdAndType> idsAndTypes) {
		return idsAndTypes.stream()
			.collect(Collectors.groupingBy(ModelIdAndType::modelType, Collectors.mapping(ModelIdAndType::id, Collectors.toUnmodifiableSet())));
	}

	private static Set<String> extractIds(List<ModelIdAndType> idsAndTypes) {
		return idsAndTypes.stream().map(ModelIdAndType::id).collect(Collectors.toUnmodifiableSet());
	}

}
