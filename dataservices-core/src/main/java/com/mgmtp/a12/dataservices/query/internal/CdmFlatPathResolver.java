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
package com.mgmtp.a12.dataservices.query.internal;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;

import com.mgmtp.a12.dataservices.cdd.CddConstants;
import com.mgmtp.a12.dataservices.model.persistence.IModelLoader;
import com.mgmtp.a12.kernel.md.model.api.IDocumentModel;
import com.mgmtp.a12.kernel.md.model.api.IGroup;
import com.mgmtp.a12.model.header.Annotation;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import static com.mgmtp.a12.dataservices.model.ModelConstants.FIELD_SEPARATOR;

/**
 * Resolves a flat CDM field path against the CDM structure.
 *
 * A CDM models a link to another document as a group. The group carries the annotations `cdm.relationship`,
 * `cdm.targetRole` and `cdm.targetDocumentModel`. The same group holds the fields of the link document in a child
 * group with the fixed name `relationship` (`CddConstants.RELATIONSHIP_GROUP_NAME`).
 *
 * The resolver reports which relationships a path crosses and where it ends. It builds no Query API object.
 * {@link com.mgmtp.a12.dataservices.query.CddFlatFieldConstraintRewriter} builds the operators and the sort entries
 * from the {@link FieldResolution}.
 */
@Slf4j
@RequiredArgsConstructor
public class CdmFlatPathResolver {

	private final IModelLoader<IDocumentModel> documentModelLoader;

	/**
	 * Resolves one flat CDM field path to the chain of relationships it crosses and to its final path. The final path
	 * is relative to the target model of the last crossed relationship, to its link document model, or to the root
	 * model, if the path crosses no relationship.
	 *
	 * @param fieldPath the flat CDM field path; a leading separator is optional
	 * @param rootModel the CDM the query targets
	 * @return the crossed relationships, the model-relative field path, and the link document flag
	 */
	public FieldResolution resolve(String fieldPath, @NonNull IDocumentModel rootModel) {
		List<String> segments = splitPath(fieldPath);
		return traverse(rootModel.getContent().getDocumentModelRoot(), segments, segments);
	}

	/**
	 * Recursive traversal. `modelSegments` is the full path within the current model context and becomes the field path
	 * of the result; it resets to `remaining` whenever the traversal crosses into a new document model.
	 *
	 * @param current the CDM group whose children are searched for the first segment of `remaining`
	 * @param remaining path segments left to traverse in the current model context
	 * @param modelSegments full path within the current model context
	 */
	private FieldResolution traverse(@NonNull IGroup current, @NonNull List<String> remaining, List<String> modelSegments) {
		return Optional.of(remaining)
			.filter(CollectionUtils::isNotEmpty)
			.flatMap(r -> findChildGroup(current, r.getFirst()))
			.map(child -> {
				List<String> tail = List.copyOf(remaining.subList(1, remaining.size()));
				return relationshipOf(child)
					.map(rel -> crossRelationship(rel, child, tail))
					.orElseGet(() -> traverse(child, tail, modelSegments));
			})
			.orElseGet(() -> new FieldResolution(List.of(), fieldPath(modelSegments), false));
	}

	/**
	 * Crosses a relationship group: prepends the relationship to the chain of the recursively resolved field and
	 * recurses into the next model context.
	 *
	 * If the next path segment is the link document group, the rest of the path belongs to the link document and the
	 * traversal ends. If the next path segment is itself a CDM-level relationship group nested inside `cdmGroup`,
	 * navigation continues within `cdmGroup`'s children (handles nested CDM relationships). Otherwise it falls back to
	 * the target model root.
	 *
	 * @param rel CDM relationship metadata extracted from `cdmGroup`
	 * @param cdmGroup the CDM group that carries the relationship annotations; may contain nested CDM relationship
	 * groups and the link document group as children
	 * @param tail remaining path segments after the relationship group name
	 */
	private FieldResolution crossRelationship(@NonNull CdmRelationship rel, @NonNull IGroup cdmGroup, @NonNull List<String> tail) {
		log.debug("Resolving flat cdd path crossing relationship '{}' (target role '{}', target model '{}')",
			rel.relationshipModel(), rel.targetRole(), rel.targetDocumentModel());
		if (isLinkDocumentPath(cdmGroup, tail)) {
			return new FieldResolution(List.of(rel), fieldPath(tail.subList(1, tail.size())), true);
		}
		// Loaded only when the traversal really enters the target model; a nested CDM relationship stays in cdmGroup.
		Supplier<IGroup> targetRoot = () -> documentModelLoader.loadModel(rel.targetDocumentModel())
			.getContent().getDocumentModelRoot();
		IGroup nextStart = tail.isEmpty()
			? targetRoot.get()
			: findChildGroup(cdmGroup, tail.getFirst())
			.filter(next -> relationshipOf(next).isPresent())
			.map(ignored -> cdmGroup)
			.orElseGet(targetRoot);
		FieldResolution nested = traverse(nextStart, tail, tail);
		return new FieldResolution(Stream.concat(Stream.of(rel), nested.chain().stream()).toList(),
			nested.field(), nested.linkDocument());
	}

	/**
	 * Tells if `tail` enters the link document group of `cdmGroup`. The link document group has the fixed name
	 * `CddConstants.RELATIONSHIP_GROUP_NAME` and carries no annotation. At least one segment must follow it.
	 */
	private static boolean isLinkDocumentPath(IGroup cdmGroup, List<String> tail) {
		return tail.size() > 1
			&& CddConstants.RELATIONSHIP_GROUP_NAME.equals(tail.getFirst())
			&& findChildGroup(cdmGroup, CddConstants.RELATIONSHIP_GROUP_NAME).isPresent();
	}

	private static String fieldPath(List<String> segments) {
		return FIELD_SEPARATOR + String.join(FIELD_SEPARATOR, segments);
	}

	private static List<String> splitPath(String fieldPath) {
		return Optional.ofNullable(fieldPath)
			.map(x -> x.split(FIELD_SEPARATOR))
			.stream()
			.flatMap(Arrays::stream)
			.filter(segment -> !segment.isBlank())
			.toList();
	}

	private static Optional<IGroup> findChildGroup(IGroup group, String name) {
		return Stream.ofNullable(group)
			.map(IGroup::getElements)
			.flatMap(List::stream)
			.filter(IGroup.class::isInstance)
			.map(IGroup.class::cast)
			.filter(child -> name.equals(child.getName()))
			.findFirst();
	}

	private static Optional<CdmRelationship> relationshipOf(IGroup group) {
		Map<String, String> annotations = Stream.ofNullable(group.getAnnotations())
			.flatMap(List::stream)
			.collect(Collectors.toMap(Annotation::getName, Annotation::getValue, (first, second) -> first));
		return Optional.ofNullable(annotations.get(CddConstants.CDM_RELATIONSHIP_ANNOTATION))
			.filter(rel -> !StringUtils.isBlank(rel))
			.map(rel -> new CdmRelationship(rel,
				annotations.get(CddConstants.CDM_TARGET_ROLE_ANNOTATION),
				annotations.get(CddConstants.CDM_TARGET_DOCUMENT_MODEL_ANNOTATION)));
	}

	/**
	 * The result of one path resolution.
	 *
	 * @param chain the crossed relationships, from the outermost to the innermost; empty if the path stays in the root model
	 * @param field the path inside the model the resolution ends in, with a leading separator
	 * @param linkDocument `true` if the path ends in the link document of the last relationship
	 */
	public record FieldResolution(List<CdmRelationship> chain, String field, boolean linkDocument) {}

	/** CDM relationship metadata of one relationship group. */
	public record CdmRelationship(String relationshipModel, String targetRole, String targetDocumentModel) {}
}
