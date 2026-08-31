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
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

import org.apache.commons.collections4.SetUtils;

import com.mgmtp.a12.dataservices.authorization.ModelPermissionEvaluator;
import com.mgmtp.a12.dataservices.model.ModelService;
import com.mgmtp.a12.dataservices.model.ModelTypeService;
import com.mgmtp.a12.dataservices.utils.internal.ModelUtils;
import com.mgmtp.a12.model.Model;

import static com.mgmtp.a12.dataservices.model.ModelConstants.DOCUMENT_MODEL_TYPE;

/**
 * Abstract base class providing infrastructure-agnostic implementations of {@link ModelTypeService#findAllSubtypes(String)}
 * and {@link ModelTypeService#findDirectSubtypes(String)}.
 *
 * Subclasses may wrap these methods with caching or additional cross-cutting concerns.
 * Results are computed on every call in this base class — no caching is performed here.
 */
public abstract class AbstractModelTypeService implements ModelTypeService {

	private final ModelService modelService;
	private final ModelPermissionEvaluator<Model> modelPermissionEvaluator;

	protected AbstractModelTypeService(ModelService modelService, ModelPermissionEvaluator<Model> modelPermissionEvaluator) {
		this.modelService = modelService;
		this.modelPermissionEvaluator = modelPermissionEvaluator;
	}

	@Override public Set<String> findAllSubtypes(String documentModelName) {
		return Optional.of(computeAllSubtypes())
			.map(subtypesMap -> subtypesMap.get(documentModelName))
			.orElse(Set.of());
	}

	@Override public Set<String> findDirectSubtypes(String documentModelName) {
		return Optional.of(ModelUtils.computeModelHeterogeneity(modelService.findAllHeadersByType(DOCUMENT_MODEL_TYPE)))
			.map(subTypes -> remapModelsToSubtypes(subTypes, this::getDirectSubtypesWithReadPermission))
			.map(subtypesMap -> subtypesMap.get(documentModelName))
			.orElse(Set.of());
	}

	@Override public Set<String> findModelNameAndAllSubtypes(String documentModelName) {
		return SetUtils.union(findAllSubtypes(documentModelName), Set.of(documentModelName));
	}

	@Override public boolean isSubtype(String parentModelName, String testedModelName) {
		return findModelNameAndAllSubtypes(parentModelName).stream().anyMatch(m -> Objects.equals(m, testedModelName));
	}

	/**
	 * Computes the full subtype map for all document models.
	 * Results are not cached in this base implementation.
	 *
	 * @return Map of document model name to the set of all (deeply nested) subtypes with read permission.
	 */
	protected Map<String, Set<String>> computeAllSubtypes() {
		return remapModelsToSubtypes(ModelUtils.computeModelHeterogeneity(modelService.findAllHeadersByType(DOCUMENT_MODEL_TYPE)),
			this::getAllSubtypesWithReadPermission);
	}

	private Set<String> getDirectSubtypesWithReadPermission(ModelSubtypes value) {
		return value.getDirectSubtypes().stream()
			.map(ModelSubtypes::getModelName)
			.filter(modelPermissionEvaluator::hasModelReadPermission)
			.collect(Collectors.toSet());
	}


	private Set<String> getAllSubtypesWithReadPermission(ModelSubtypes modelInheritanceEntity) {
		return StreamSupport.stream(modelInheritanceEntity.spliterator(), false)
			.map(ModelSubtypes::getModelName)
			.filter(modelPermissionEvaluator::hasModelReadPermission)
			.collect(Collectors.toSet());
	}

	private Map<String, Set<String>> remapModelsToSubtypes(Map<String, ModelSubtypes> modeInheritanceEntity, Function<ModelSubtypes, Set<String>> transformer) {
		return modeInheritanceEntity.entrySet().stream()
			.collect(Collectors.toMap(Map.Entry::getKey, m -> transformer.apply(m.getValue())));
	}
}
