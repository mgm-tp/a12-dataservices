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

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.apache.commons.lang3.time.StopWatch;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;

import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;
import com.mgmtp.a12.dataservices.model.ModelService;
import com.mgmtp.a12.dataservices.model.persistence.IModelLoader;
import com.mgmtp.a12.dataservices.utils.internal.ModelUtils;
import com.mgmtp.a12.kernel.md.model.api.IDocumentModel;
import com.mgmtp.a12.kernel.md.model.api.IDocumentUniquenessCriterion;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import static com.mgmtp.a12.dataservices.model.ModelConstants.DOCUMENT_MODEL_TYPE;
import static com.mgmtp.a12.dataservices.model.internal.ModelCacheManager.MODEL_HIERARCHY_CACHE;

/**
 * Service responsible for resolving unique constraint–related model hierarchy information.
 *
 * Specifically, it resolves the topmost model in the inheritance hierarchy that still defines
 * a given uniqueness constraint. This is constraint-domain logic, not generic model-graph logic,
 * which is why it lives here rather than in `ModelTypeService`.
 *
 * The parent map is optionally cached using the shared `MODEL_HIERARCHY_CACHE` cache, controlled
 * by `DataServicesCoreProperties.cache.modelGraph.enabled`.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UniqueConstraintHelper {

	private static final String PARENT_MAP_CACHE_KEY = "parentMap";

	private final ModelService modelService;
	private final IModelLoader<IDocumentModel> documentModelLoader;
	private final DataServicesCoreProperties dataServicesCoreProperties;
	private final Optional<CacheManager> cacheManager;

	/**
	 * Returns the topmost model in the inheritance hierarchy that still defines the given
	 * uniqueness constraint.
	 *
	 * Traverses the parent chain upward from `documentModelName`. At each step, checks whether
	 * the parent model also defines the named constraint. Stops when the parent does not define
	 * the constraint or no further parent exists. Returns the starting model if no ancestor
	 * defines the constraint.
	 *
	 * @param documentModelName the model to start traversal from.
	 * @param constraintName    the name of the uniqueness constraint to look up.
	 * @return the topmost ancestor that defines `constraintName`, or `documentModelName` itself
	 *         if no ancestor defines it.
	 */
	public String findTopmostModelName(String documentModelName, String constraintName) {
		return findTopmostModelNames(documentModelName, List.of(constraintName)).get(constraintName);
	}

	/**
	 * Resolves the topmost defining model for several constraints of one model in a single
	 * upward traversal.
	 *
	 * The parent map is fetched once and every ancestor model is loaded at most once, regardless
	 * of how many constraints are resolved. Traversal stops as soon as no constraint is defined by
	 * the next ancestor. Semantics per constraint are identical to
	 * {@link #findTopmostModelName(String, String)}.
	 *
	 * @param documentModelName the model to start traversal from.
	 * @param constraintNames   the names of the uniqueness constraints to look up.
	 * @return map of constraint name to topmost defining model name, in the order of
	 *         `constraintNames`; empty when `constraintNames` is empty.
	 */
	public Map<String, String> findTopmostModelNames(String documentModelName, Collection<String> constraintNames) {
		Map<String, String> topmost = new LinkedHashMap<>();
		constraintNames.forEach(name -> topmost.put(name, documentModelName));
		if (topmost.isEmpty()) {
			return topmost;
		}

		StopWatch stopWatch = StopWatch.createStarted();
		Map<String, String> parentMap = loadParentMapCached();
		// Constraints whose topmost model may still be higher up the chain.
		Set<String> unresolved = new LinkedHashSet<>(topmost.keySet());
		String current = documentModelName;
		while (!unresolved.isEmpty() && parentMap.containsKey(current)) {
			String parent = parentMap.get(current);
			Set<String> parentConstraints = constraintNamesOf(parent);
			unresolved.removeIf(name -> !parentConstraints.contains(name));
			unresolved.forEach(name -> topmost.put(name, parent));
			current = parent;
		}
		log.debug("Topmost models for constraints {} of [{}] resolved to {} in [{}] ms",
			constraintNames, documentModelName, topmost, stopWatch.getTime());
		return topmost;
	}

	private Map<String, String> loadParentMapCached() {
		return cacheManager
			.filter(x -> dataServicesCoreProperties.getCache().getModelGraph().isEnabled())
			.map(cm -> cm.getCache(MODEL_HIERARCHY_CACHE))
			.map(c -> c.get(PARENT_MAP_CACHE_KEY, this::loadParentMap))
			.orElseGet(this::loadParentMap);
	}

	/**
	 * Builds a map from child model name to direct parent model name (one level only).
	 * Used to traverse the inheritance hierarchy upward during topmost model resolution.
	 *
	 * @return map of child model name to direct parent model name.
	 */
	private Map<String, String> loadParentMap() {
		return ModelUtils.computeModelHeterogeneity(modelService.findAllHeadersByType(DOCUMENT_MODEL_TYPE))
			.entrySet().stream()
			.flatMap(entry -> entry.getValue().getDirectSubtypes().stream()
				.map(child -> Map.entry(child.getModelName(), entry.getKey())))
			.collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
	}

	/**
	 * Returns the names of all uniqueness criteria defined by the given model.
	 *
	 * @param modelName the model to inspect.
	 * @return set of constraint names; empty if the model defines none.
	 */
	private Set<String> constraintNamesOf(String modelName) {
		return documentModelLoader.loadModel(modelName).getContent()
			.getDocumentUniquenessCriteria().stream()
			.map(IDocumentUniquenessCriterion::getName)
			.collect(Collectors.toSet());
	}
}
