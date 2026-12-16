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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;

import com.mgmtp.a12.dataservices.common.events.CommonDataServicesEventListener;
import com.mgmtp.a12.dataservices.model.persistence.IModelLoader;
import com.mgmtp.a12.dataservices.query.constraint.FieldAwareOperator;
import com.mgmtp.a12.dataservices.query.constraint.ILogicOperator;
import com.mgmtp.a12.dataservices.query.constraint.NestingOperator;
import com.mgmtp.a12.dataservices.query.constraint.VariadicOperator;
import com.mgmtp.a12.dataservices.query.constraint.internal.FieldsAwareOperator;
import com.mgmtp.a12.dataservices.query.constraint.logical.OrOperator;
import com.mgmtp.a12.dataservices.query.constraint.matching.HasOperator;
import com.mgmtp.a12.dataservices.query.internal.CdmFlatPathResolver;
import com.mgmtp.a12.dataservices.query.internal.CdmFlatPathResolver.CdmRelationship;
import com.mgmtp.a12.dataservices.query.internal.CdmFlatPathResolver.FieldResolution;
import com.mgmtp.a12.dataservices.query.operation.events.QueryBeforeOperationEvent;
import com.mgmtp.a12.dataservices.query.topology.QueryRoot;
import com.mgmtp.a12.kernel.md.model.api.IDocumentModel;

import lombok.extern.slf4j.Slf4j;

import static com.mgmtp.a12.dataservices.query.projection.internal.CddProjectionImplementation.PROJECTION_NAME;

/**
 * `before query` event listener that lets clients use a `cdd` projection query with fields of linked documents
 * referenced _directly_ via their path inside the CDM structure, instead of having to
 * specify nested {@link HasOperator} constraints or {@link RelationshipOrder} sort entries manually.
 *
 * Background
 * ----------
 * A `cdd` projection targets a CDM. The query engine can filter or sort on a linked document only through a
 * {@link HasOperator} / {@link RelationshipOrder} that names the relationship model and the target role explicitly.
 * A field-based operator or a {@link com.mgmtp.a12.dataservices.query.DirectFieldOrder} whose path crosses a CDM
 * relationship group is therefore _not_ valid and would be rejected. The same holds for a path into the link document,
 * which the query engine accepts only in the `linkDocumentConstraint` of a {@link HasOperator}.
 *
 * {@link CdmFlatPathResolver} walks a flat path against the CDM structure. This listener turns the resolved path into
 * the matching Query API construct. The resolver is internal; it is not part of the public API.
 *
 * What this listener does
 * -----------------------
 * For every QUERY operation that uses the `cdd` projection it:
 *
 * - Walks each {@link FieldAwareOperator} constraint (single field, e.g. `exact_match`) and rewrites a
 * cross-relationship path into a nested {@link HasOperator}. A path that enters the link document group becomes the
 * `linkDocumentConstraint` of that {@link HasOperator}.
 * - Walks each {@link FieldsAwareOperator} constraint (multiple fields, e.g. `simple_search`). Fields that cross the
 * same relationship path are grouped into a single nested {@link HasOperator}, and groups that resolve into different
 * relationship paths (or stay in the root model) are combined with {@link OrOperator}, since a `simple_search` matches
 * if any of its fields matches. Link document fields form a separate group, because they use the
 * `linkDocumentConstraint` instead of the `constraint`.
 * - Walks each {@link com.mgmtp.a12.dataservices.query.DirectFieldOrder} sort entry and rewrites cross-relationship
 * paths into nested {@link RelationshipOrder}s.
 *
 * Paths that resolve entirely within the root model are left untouched. Chained relationships produce nested wrappers.
 * The CDD documentation shows the rewrite of a target document path, of a sort path and of a link document path.
 *
 * The rewrite happens on {@link QueryBeforeOperationEvent}, i.e. before the query is validated and executed.
 *
 * Known limitations
 * -----------------
 * - Flat CDM field paths nested inside an explicit {@link HasOperator} constraint are not rewritten, since
 * {@link HasOperator} is neither a {@link FieldAwareOperator} nor a {@link FieldsAwareOperator}.
 * - Flat CDM field paths used inside aggregation constraints are not supported.
 * - A sort entry that points into a link document stays unchanged. The Query API has no link document counterpart of
 * {@link RelationshipOrder}.
 *
 * @deprecated This class was published by a mistake and must never become part of the public API. It moves to
 * `com.mgmtp.a12.dataservices.query.internal` in the next breaking release. There is no replacement: the class is an
 * internal event listener, and no caller outside Data Services must reference it.
 */
// TODO A12S-7305: move this class to the internal package.
@Deprecated(since = "39.2.0")
@Slf4j
public class CddFlatFieldConstraintRewriter {

	private final IModelLoader<IDocumentModel> documentModelLoader;
	private final CdmFlatPathResolver pathResolver;

	/**
	 * @param documentModelLoader loads the CDM a query targets and every model the resolver crosses
	 */
	public CddFlatFieldConstraintRewriter(IModelLoader<IDocumentModel> documentModelLoader) {
		this.documentModelLoader = documentModelLoader;
		this.pathResolver = new CdmFlatPathResolver(documentModelLoader);
	}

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
				FieldResolution resolution = pathResolver.resolve(dfo.field(), rootModel);
				if (resolution.linkDocument()) {
					log.debug("Keep the flat cdd sort path '{}' unchanged. A sort on a link document field is not supported.",
						dfo.field());
					yield dfo;
				}
				yield wrapOrderChain(resolution.chain(),
					new DirectFieldOrder(resolution.field(), dfo.direction(), dfo.ignoreCase(), dfo.nullHandling()));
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
	 * A blank field stays as the client sent it. The rewriter resolves paths; it does not repair an invalid field.
	 *
	 * @param fieldOperator the operator whose field is rewritten in place
	 * @param rootModel the CDM document model the query targets
	 */
	private ILogicOperator rewriteFieldAware(FieldAwareOperator fieldOperator, IDocumentModel rootModel) {
		if (StringUtils.isBlank(fieldOperator.getField())) {
			return fieldOperator;
		}
		FieldResolution resolution = pathResolver.resolve(fieldOperator.getField(), rootModel);
		fieldOperator.setField(resolution.field());
		return wrapConstraintChain(resolution.chain(), resolution.linkDocument(), fieldOperator);
	}

	/**
	 * Rewrites a {@link FieldsAwareOperator} (e.g. `simple_search`) whose `fields` may cross CDM relationships.
	 *
	 * Each field is resolved independently to the relationship chain it crosses (possibly none). Fields sharing the
	 * same chain are grouped into a single copy of `fieldsOperator` restricted to that group, then wrapped once
	 * through the shared chain of {@link HasOperator}s. A link document field uses the `linkDocumentConstraint` of the
	 * last {@link HasOperator}, therefore it forms a group of its own. Since `fieldsOperator` matches if any of its
	 * fields matches, distinct groups are combined with {@link OrOperator}.
	 *
	 * @param fieldsOperator the operator whose fields are rewritten; left untouched if it has no fields
	 * @param rootModel the CDM document model the query targets
	 */
	private ILogicOperator rewriteFieldsAware(FieldsAwareOperator fieldsOperator, IDocumentModel rootModel) {
		if (CollectionUtils.isEmpty(fieldsOperator.getFields())) {
			return fieldsOperator;
		}
		Map<RelationshipChain, List<String>> fieldsByChain = new LinkedHashMap<>();
		for (String field : fieldsOperator.getFields()) {
			// A blank field stays as the client sent it, in the root model group.
			FieldResolution resolution = StringUtils.isBlank(field)
				? new FieldResolution(List.of(), field, false)
				: pathResolver.resolve(field, rootModel);
			fieldsByChain.computeIfAbsent(new RelationshipChain(resolution.chain(), resolution.linkDocument()),
				ignored -> new ArrayList<>()).add(resolution.field());
		}
		List<ILogicOperator> branches = fieldsByChain.entrySet().stream()
			.map(entry -> wrapConstraintChain(entry.getKey().chain(), entry.getKey().linkDocument(),
				fieldsOperator.withFields(entry.getValue())))
			.toList();
		return branches.size() == 1 ? branches.getFirst() : OrOperator.builder().operands(branches).build();
	}

	/**
	 * Wraps `innermost` into one {@link HasOperator} per crossed relationship, from the innermost to the outermost.
	 *
	 * @param chain the relationships the field path crosses; an empty chain returns `innermost` unchanged
	 * @param linkDocument `true` if the field belongs to the link document of the last relationship
	 * @param innermost the operator that holds the model-relative field path
	 */
	private static ILogicOperator wrapConstraintChain(List<CdmRelationship> chain, boolean linkDocument, ILogicOperator innermost) {
		ILogicOperator result = innermost;
		for (int i = chain.size() - 1; i >= 0; i--) {
			result = hasOperator(chain.get(i), result, linkDocument && i == chain.size() - 1);
		}
		return result;
	}

	private static HasOperator hasOperator(CdmRelationship rel, ILogicOperator constraint, boolean linkDocument) {
		HasOperator has = HasOperator.builder()
			.relationshipModel(rel.relationshipModel())
			.targetRole(rel.targetRole())
			.build();
		if (linkDocument) {
			has.setLinkDocumentConstraint(constraint);
		} else {
			has.setConstraint(constraint);
		}
		return has;
	}

	/**
	 * Wraps `innermost` into one {@link RelationshipOrder} per crossed relationship, from the innermost to the outermost.
	 *
	 * @param chain the relationships the sort path crosses; an empty chain returns `innermost` unchanged
	 * @param innermost the order that holds the model-relative field path
	 */
	private static Order wrapOrderChain(List<CdmRelationship> chain, Order innermost) {
		Order result = innermost;
		for (int i = chain.size() - 1; i >= 0; i--) {
			CdmRelationship rel = chain.get(i);
			result = new RelationshipOrder(rel.relationshipModel(), rel.targetRole(), result);
		}
		return result;
	}

	/**
	 * Grouping key of {@link #rewriteFieldsAware}: fields of one chain and one constraint kind belong together.
	 */
	private record RelationshipChain(List<CdmRelationship> chain, boolean linkDocument) {}
}
