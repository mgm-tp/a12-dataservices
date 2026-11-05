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
package com.mgmtp.a12.dataservices.query;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;

import com.mgmtp.a12.dataservices.cdd.CddConstants;
import com.mgmtp.a12.dataservices.common.events.CommonDataServicesEventListener;
import com.mgmtp.a12.dataservices.model.persistence.IModelLoader;
import com.mgmtp.a12.dataservices.query.constraint.FieldAwareOperator;
import com.mgmtp.a12.dataservices.query.constraint.ILogicOperator;
import com.mgmtp.a12.dataservices.query.constraint.NestingOperator;
import com.mgmtp.a12.dataservices.query.constraint.VariadicOperator;
import com.mgmtp.a12.dataservices.query.constraint.internal.FieldsAwareOperator;
import com.mgmtp.a12.dataservices.query.constraint.logical.OrOperator;
import com.mgmtp.a12.dataservices.query.constraint.matching.HasOperator;
import com.mgmtp.a12.dataservices.query.operation.events.QueryBeforeOperationEvent;
import com.mgmtp.a12.dataservices.query.topology.QueryRoot;
import com.mgmtp.a12.kernel.md.model.api.IDocumentModel;
import com.mgmtp.a12.kernel.md.model.api.IGroup;
import com.mgmtp.a12.model.header.Annotation;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import static com.mgmtp.a12.dataservices.model.ModelConstants.FIELD_SEPARATOR;
import static com.mgmtp.a12.dataservices.query.projection.internal.CddProjectionImplementation.PROJECTION_NAME;

/**
 * `before query` event listener that lets clients use a `cdd` projection query with fields of linked documents
 * referenced _directly_ via their path inside the composite document model (CDM) structure, instead of having to
 * specify nested {@link HasOperator} constraints or {@link RelationshipOrder} sort entries manually.
 *
 * Background
 * ----------
 * A `cdd` projection targets a CDM. In a CDM, links to other documents are modeled as groups carrying the
 * relationship annotations `cdm.relationship`, `cdm.targetRole` and `cdm.targetDocumentModel`. The query engine,
 * however, can only filter or sort on linked documents through a {@link HasOperator} / {@link RelationshipOrder}
 * that names the relationship model and target role explicitly. A field-based operator or
 * {@link com.mgmtp.a12.dataservices.query.DirectFieldOrder} whose path crosses such a relationship group is therefore
 * _not_ valid and would be rejected.
 *
 * What this listener does
 * -----------------------
 * For every QUERY operation that uses the `cdd` projection it:
 *
 * - Walks each {@link FieldAwareOperator} constraint (single field, e.g. `exact_match`) against the CDM structure
 * and rewrites a cross-relationship path into a nested {@link HasOperator}.
 * - Walks each {@link FieldsAwareOperator} constraint (multiple fields, e.g. `simple_search`) against the CDM
 * structure. Fields that cross the same relationship path are grouped into a single nested {@link HasOperator}, and
 * groups that resolve into different relationship paths (or stay in the root model) are combined with {@link OrOperator},
 * since a `simple_search` matches if any of its fields matches.
 * - Walks each {@link com.mgmtp.a12.dataservices.query.DirectFieldOrder} sort entry against the CDM structure and
 * rewrites cross-relationship paths into nested {@link RelationshipOrder}s.
 *
 * Paths that resolve entirely within the root model are left untouched. Chained relationships produce nested wrappers.
 *
 * Example (constraint): given a CDM whose relationship group `r_location` links to a `Location` relationship model
 * (target role `address`), a client may filter using the flat path `r_location/address/city`:
 *
 * ----
 * { "operator": "exact_match", "field": "r_location/address/city", "value": "Berlin" }
 * ----
 *
 * which this listener rewrites into:
 *
 * ----
 * { "operator": "has", "relationshipModel": "Location", "targetRole": "address",
 * "constraint": { "operator": "exact_match", "field": "/address/city", "value": "Berlin" } }
 * ----
 *
 * Example (sort): the same path used as a sort field:
 *
 * ----
 * { "field": "r_location/address/city", "direction": "ASC" }
 * ----
 *
 * is rewritten into:
 *
 * ----
 * { "relationshipModel": "Location", "targetRole": "address",
 * "sortBy": { "field": "/address/city", "direction": "ASC" } }
 * ----
 *
 * The rewrite happens on {@link QueryBeforeOperationEvent}, i.e. before the query is validated and executed.
 *
 * Known limitations
 * -----------------
 * - Flat CDM field paths nested inside an explicit {@link HasOperator} constraint are not rewritten, since
 * {@link HasOperator} is neither a {@link FieldAwareOperator} nor a {@link FieldsAwareOperator}.
 * - Flat CDM field paths used inside aggregation constraints are not supported.
 */
@Slf4j
@RequiredArgsConstructor
public class CddFlatFieldConstraintRewriter {

	private final IModelLoader<IDocumentModel> documentModelLoader;

	/**
	 * Rewrites flat CDM field constraints and sort entries of `cdd` projection queries into {@link HasOperator}s and
	 * {@link RelationshipOrder}s respectively before the query is processed.
	 *
	 * @param event the before-query event carrying the query to be (possibly) rewritten; must not be null.
	 */
	@CommonDataServicesEventListener
	public void rewriteFlatCddQuery(QueryBeforeOperationEvent event) {
		QueryRoot query = event.getQuery();
		if (query == null || !PROJECTION_NAME.equals(query.getProjectionName()) || query.getTargetDocumentModel() == null) {
			return;
		}
		boolean hasConstraint = query.getConstraint() != null;
		boolean hasSort = !CollectionUtils.isEmpty(query.getSort());
		if (hasConstraint || hasSort) {
			IDocumentModel rootModel = documentModelLoader.loadModel(query.getTargetDocumentModel());
			if (hasConstraint) {
				query.setConstraint(rewriteRecursively(query.getConstraint(), rootModel));
			}
			if (hasSort) {
				query.setSort(query.getSort().stream()
					.map(order -> rewriteOrder(order, rootModel))
					.toList());
			}
		}
	}

	private Order rewriteOrder(Order order, IDocumentModel rootModel) {
		return switch (order) {
			case null -> null;
			case RelationshipOrder ro -> ro;
			case DirectFieldOrder dfo -> {
				if (StringUtils.isBlank(dfo.field())) {
					yield dfo;
				}
				IGroup startGroup = rootModel.getContent().getDocumentModelRoot();
				List<String> segments = splitPath(dfo.field());
				Function<List<String>, Order> buildTerminal = segs -> new DirectFieldOrder(
					FIELD_SEPARATOR + String.join(FIELD_SEPARATOR, segs),
					dfo.direction(), dfo.ignoreCase(), dfo.nullHandling()
				);
				BiFunction<CdmRelationship, Order, Order> wrapResult =
					(rel, result) -> new RelationshipOrder(rel.relationshipModel(), rel.targetRole(), result);
				yield traverseRelationships(startGroup, segments, segments, buildTerminal,
					(rel, child, tail) -> crossRelationship(rel, child, tail, "sort path", buildTerminal, wrapResult));
			}
		};
	}

	private ILogicOperator rewriteRecursively(ILogicOperator operator, IDocumentModel rootModel) {
		return switch (operator) {
			case null -> null;
			case VariadicOperator variadic -> {
				if (variadic.getOperands() != null) {
					variadic.setOperands(variadic.getOperands().stream()
						.map(operand -> rewriteRecursively(operand, rootModel))
						.toList());
				}
				yield variadic;
			}
			case NestingOperator nesting -> {
				nesting.setOperand(rewriteRecursively(nesting.getOperand(), rootModel));
				yield nesting;
			}
			// Dispatch on which property is actually populated, not just on declared type, since an operator may
			// implement both interfaces (single `field` xor `fields`, analogous to `ValueAware`/`ValuesAware`).
			case FieldAwareOperator fieldOperator when fieldOperator.getField() != null -> rewriteFieldAware(fieldOperator, rootModel);
			case FieldsAwareOperator fieldsOperator when !CollectionUtils.isEmpty(fieldsOperator.getFields()) -> rewriteFieldsAware(fieldsOperator, rootModel);
			default -> operator;
		};
	}

	/**
	 * Rewrites a {@link FieldAwareOperator} (e.g. `exact_match`) whose single `field` may cross a CDM relationship.
	 *
	 * @param fieldOperator the operator whose field is rewritten in place
	 * @param rootModel the CDM document model the query targets
	 */
	private ILogicOperator rewriteFieldAware(FieldAwareOperator fieldOperator, IDocumentModel rootModel) {
		IGroup startGroup = rootModel.getContent().getDocumentModelRoot();
		List<String> segments = splitPath(fieldOperator.getField());
		Function<List<String>, ILogicOperator> buildTerminal = segs -> {
			fieldOperator.setField(FIELD_SEPARATOR + String.join(FIELD_SEPARATOR, segs));
			return fieldOperator;
		};
		BiFunction<CdmRelationship, ILogicOperator, ILogicOperator> wrapResult =
			(rel, result) -> HasOperator.builder()
				.relationshipModel(rel.relationshipModel())
				.targetRole(rel.targetRole())
				.constraint(result)
				.build();
		return traverseRelationships(startGroup, segments, segments, buildTerminal,
			(rel, child, tail) -> crossRelationship(rel, child, tail, "field path", buildTerminal, wrapResult));
	}

	/**
	 * Rewrites a {@link FieldsAwareOperator} (e.g. `simple_search`) whose `fields` may cross CDM relationships.
	 *
	 * Each field is resolved independently to the relationship chain it crosses (possibly none). Fields sharing the
	 * same chain are grouped into a single copy of `fieldsOperator` restricted to that group, then wrapped once
	 * through the shared chain of {@link HasOperator}s. Since `fieldsOperator` matches if any of its fields matches,
	 * distinct groups are combined with {@link OrOperator}.
	 *
	 * @param fieldsOperator the operator whose fields are rewritten; left untouched if it has no fields
	 * @param rootModel the CDM document model the query targets
	 */
	private ILogicOperator rewriteFieldsAware(FieldsAwareOperator fieldsOperator, IDocumentModel rootModel) {
		if (CollectionUtils.isEmpty(fieldsOperator.getFields())) {
			return fieldsOperator;
		}
		IGroup startGroup = rootModel.getContent().getDocumentModelRoot();
		Map<List<CdmRelationship>, List<String>> fieldsByChain = new LinkedHashMap<>();
		for (String field : fieldsOperator.getFields()) {
			FieldResolution resolution = resolveField(splitPath(field), startGroup);
			fieldsByChain.computeIfAbsent(resolution.chain(), ignored -> new ArrayList<>()).add(resolution.field());
		}
		List<ILogicOperator> branches = fieldsByChain.entrySet().stream()
			.map(entry -> wrapChain(entry.getKey(), fieldsOperator.withFields(entry.getValue())))
			.toList();
		return branches.size() == 1 ? branches.getFirst() : OrOperator.builder().operands(branches).build();
	}

	/**
	 * Resolves a single field path to the chain of CDM relationships it crosses and its final path relative to the
	 * last crossed relationship's target model (or the root model, if none is crossed).
	 */
	private FieldResolution resolveField(List<String> segments, IGroup rootGroup) {
		Function<List<String>, FieldResolution> buildTerminal = segs ->
			new FieldResolution(List.of(), FIELD_SEPARATOR + String.join(FIELD_SEPARATOR, segs));
		BiFunction<CdmRelationship, FieldResolution, FieldResolution> wrapResult = (rel, result) ->
			new FieldResolution(Stream.concat(Stream.of(rel), result.chain().stream()).toList(), result.field());
		return traverseRelationships(rootGroup, segments, segments, buildTerminal,
			(rel, child, tail) -> crossRelationship(rel, child, tail, "field(s) path", buildTerminal, wrapResult));
	}

	private static ILogicOperator wrapChain(List<CdmRelationship> chain, ILogicOperator innermost) {
		ILogicOperator result = innermost;
		for (int i = chain.size() - 1; i >= 0; i--) {
			CdmRelationship rel = chain.get(i);
			result = HasOperator.builder()
				.relationshipModel(rel.relationshipModel())
				.targetRole(rel.targetRole())
				.constraint(result)
				.build();
		}
		return result;
	}

	private record FieldResolution(List<CdmRelationship> chain, String field) {}

	/**
	 * Recursive traversal. `modelSegments` is the full path within the current model context and is used to build the
	 * terminal result; it resets to `remaining` whenever the traversal crosses into a new document model.
	 *
	 * @param current the CDM group whose children are searched for the first segment of `remaining`
	 * @param remaining path segments left to traverse in the current model context
	 * @param modelSegments full path within the current model context; passed to `buildTerminal` when traversal ends
	 * @param buildTerminal produces the terminal result (e.g. adjusted {@link FieldAwareOperator} or new
	 * {@link DirectFieldOrder}) from the accumulated model-relative segments
	 * @param relationshipCrosser handles crossing a relationship group by recursing into the target document model context
	 */
	private <T> T traverseRelationships(@NonNull IGroup current, @NonNull List<String> remaining,
		List<String> modelSegments, Function<List<String>, T> buildTerminal, RelationshipCrosser<T> relationshipCrosser) {

		return Optional.of(remaining)
			.filter(CollectionUtils::isNotEmpty)
			.flatMap(r -> findChildGroup(current, r.getFirst()))
			.map(child -> {
				List<String> tail = List.copyOf(remaining.subList(1, remaining.size()));
				return relationshipOf(child)
					.map(rel -> relationshipCrosser.cross(rel, child, tail))
					.orElseGet(() -> traverseRelationships(child, tail, modelSegments, buildTerminal, relationshipCrosser));
			})
			.orElseGet(() -> buildTerminal.apply(modelSegments));
	}

	/**
	 * Crosses a relationship group: wraps the recursively built result with the relationship metadata and recurses into
	 * the next model context.
	 *
	 * If the next path segment is itself a CDM-level relationship group nested inside `cdmGroup`, navigation continues
	 * within `cdmGroup`'s children (handles nested CDM relationships). Otherwise it falls back to the target model root.
	 *
	 * @param rel CDM relationship metadata extracted from `cdmGroup`
	 * @param cdmGroup the CDM group that carries the relationship annotations; may contain nested CDM relationship
	 * groups as children
	 * @param tail remaining path segments after the relationship group name
	 * @param logContext short description used in debug log (e.g. `"field path"` or `"sort path"`)
	 * @param buildTerminal produces the terminal result when traversal ends without crossing another relationship
	 * @param wrapResult wraps the recursively built result with the relationship metadata (e.g. into a
	 * {@link HasOperator} or {@link RelationshipOrder})
	 */
	private <T> T crossRelationship(@NonNull CdmRelationship rel, @NonNull IGroup cdmGroup, @NonNull List<String> tail,
		String logContext, Function<List<String>, T> buildTerminal, BiFunction<CdmRelationship, T, T> wrapResult) {

		IDocumentModel targetModel = documentModelLoader.loadModel(rel.targetDocumentModel());
		log.debug("Rewriting flat cdd {} crossing relationship '{}' (target role '{}', target model '{}')",
			logContext, rel.relationshipModel(), rel.targetRole(), rel.targetDocumentModel());
		IGroup nextStart = tail.isEmpty()
			? targetModel.getContent().getDocumentModelRoot()
			: findChildGroup(cdmGroup, tail.getFirst())
			.filter(next -> relationshipOf(next).isPresent())
			.map(ignored -> cdmGroup)
			.orElseGet(() -> targetModel.getContent().getDocumentModelRoot());
		return wrapResult.apply(rel, traverseRelationships(nextStart, tail, tail, buildTerminal,
			(r, g, t) -> crossRelationship(r, g, t, logContext, buildTerminal, wrapResult)));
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

	private record CdmRelationship(String relationshipModel, String targetRole, String targetDocumentModel) {}

	@FunctionalInterface
	private interface RelationshipCrosser<T> {
		T cross(CdmRelationship rel, IGroup cdmGroup, List<String> tail);
	}
}
