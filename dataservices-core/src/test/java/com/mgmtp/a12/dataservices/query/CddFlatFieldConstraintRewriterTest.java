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
import java.util.List;

import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.KernelTestSupport;
import com.mgmtp.a12.dataservices.TestResourcesDocumentModelResolver;
import com.mgmtp.a12.dataservices.query.constraint.FieldAwareOperator;
import com.mgmtp.a12.dataservices.query.constraint.ILogicOperator;
import com.mgmtp.a12.dataservices.query.constraint.internal.FieldsAwareOperator;
import com.mgmtp.a12.dataservices.query.constraint.logical.AndOperator;
import com.mgmtp.a12.dataservices.query.constraint.logical.NotOperator;
import com.mgmtp.a12.dataservices.query.constraint.logical.OrOperator;
import com.mgmtp.a12.dataservices.query.constraint.matching.ExactMatchOperator;
import com.mgmtp.a12.dataservices.query.constraint.matching.HasOperator;
import com.mgmtp.a12.dataservices.query.constraint.matching.SimpleSearchOperator;
import com.mgmtp.a12.dataservices.query.operation.events.QueryBeforeOperationEvent;
import com.mgmtp.a12.dataservices.query.projection.internal.CddProjectionImplementation;
import com.mgmtp.a12.dataservices.query.topology.QueryRoot;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertSame;
import static org.testng.Assert.assertTrue;

/**
 * Tests for {@link CddFlatFieldConstraintRewriter} using real models from `dataservices-test-resources`.
 *
 * ContractCDM (models/cdm/ContractCDM.json):
 *
 * - ContractRoot — direct group (ContractName, …)
 * - ContractBusinessPartner — cdm.relationship=ContractBusinessPartner, cdm.targetRole=Partner,
 * cdm.targetDocumentModel=BusinessPartnerSuper
 * - - PartnerAddresses — cdm.relationship=PartnerAddresses, cdm.targetRole=Address,
 * cdm.targetDocumentModel=Address
 * - - PartnerPostalAddress — cdm.relationship=PartnerPostalAddress, cdm.targetRole=Address,
 * cdm.targetDocumentModel=Address
 * - ContractCoInsuredPartner — cdm.relationship=ContractCoInsuredPartner, cdm.targetRole=Partner,
 * cdm.targetDocumentModel=BusinessPartnerSuper
 * - - relationship — link document group of ContractCoInsuredPartner, holds CoInsuredAdditionalFields
 *
 * BusinessPartnerSuper (models/document/BusinessPartnerSuper.json):
 *
 * - BusinessPartnerRoot — direct group (Name, Industry, …)
 *
 * CoInsuredAdditionalFields (models/document/CoInsuredAdditionalFields.json):
 *
 * - CoInsuredRoot — direct group (Name, Role, Percentage, …)
 *
 * These tests cover the Query API constructs the rewriter builds. The path traversal itself is covered by
 * {@link com.mgmtp.a12.dataservices.query.internal.CdmFlatPathResolverTest}.
 */
public class CddFlatFieldConstraintRewriterTest {

	private static final String CDM_NAME = "ContractCDM";

	private final CddFlatFieldConstraintRewriter rewriter =
		new CddFlatFieldConstraintRewriter(new TestResourcesDocumentModelResolver(KernelTestSupport.getInstance()));

	@DataProvider(name = "rewriteCases")
	public Object[][] rewriteCases() {
		return new Object[][] {
			// single relationship crossing: ContractCDM → BusinessPartnerSuper
			{
				ExactMatchOperator.<String>builder().field("/ContractBusinessPartner/BusinessPartnerRoot/Name").value("ACME").build(),
				HasOperator.builder()
					.relationshipModel("ContractBusinessPartner").targetRole("Partner")
					.constraint(ExactMatchOperator.<String>builder().field("/BusinessPartnerRoot/Name").value("ACME").build())
					.build()
			},
			// direct field — no relationship crossing, rewriter adds leading slash only
			{
				ExactMatchOperator.<String>builder().field("/ContractRoot/ContractName").value("Policy-123").build(),
				ExactMatchOperator.<String>builder().field("/ContractRoot/ContractName").value("Policy-123").build()
			},
			// NOT wrapping a relationship field
			{
				NotOperator.builder()
					.operand(ExactMatchOperator.<String>builder().field("/ContractBusinessPartner/BusinessPartnerRoot/Industry").value("IT").build())
					.build(),
				NotOperator.builder()
					.operand(HasOperator.builder()
						.relationshipModel("ContractBusinessPartner").targetRole("Partner")
						.constraint(ExactMatchOperator.<String>builder().field("/BusinessPartnerRoot/Industry").value("IT").build())
						.build())
					.build()
			},
			// AND wrapping two fields from the same relationship group
			{
				AndOperator.builder()
					.operands(List.of(
						ExactMatchOperator.<String>builder().field("/ContractBusinessPartner/BusinessPartnerRoot/Name").value("ACME").build(),
						ExactMatchOperator.<String>builder().field("/ContractBusinessPartner/BusinessPartnerRoot/Industry").value("IT").build()))
					.build(),
				AndOperator.builder()
					.operands(List.of(
						HasOperator.builder().relationshipModel("ContractBusinessPartner").targetRole("Partner")
							.constraint(ExactMatchOperator.<String>builder().field("/BusinessPartnerRoot/Name").value("ACME").build()).build(),
						HasOperator.builder().relationshipModel("ContractBusinessPartner").targetRole("Partner")
							.constraint(ExactMatchOperator.<String>builder().field("/BusinessPartnerRoot/Industry").value("IT").build()).build()))
					.build()
			},
			// OR combining two different relationship roles
			{
				OrOperator.builder()
					.operands(List.of(
						ExactMatchOperator.<String>builder().field("/ContractBusinessPartner/BusinessPartnerRoot/Name").value("ACME").build(),
						ExactMatchOperator.<String>builder().field("/ContractCoInsuredPartner/BusinessPartnerRoot/Name").value("XYZ").build()))
					.build(),
				OrOperator.builder()
					.operands(List.of(
						HasOperator.builder().relationshipModel("ContractBusinessPartner").targetRole("Partner")
							.constraint(ExactMatchOperator.<String>builder().field("/BusinessPartnerRoot/Name").value("ACME").build()).build(),
						HasOperator.builder().relationshipModel("ContractCoInsuredPartner").targetRole("Partner")
							.constraint(ExactMatchOperator.<String>builder().field("/BusinessPartnerRoot/Name").value("XYZ").build()).build()))
					.build()
			},
			// AND mixing a relationship field with a direct field
			{
				AndOperator.builder()
					.operands(List.of(
						ExactMatchOperator.<String>builder().field("/ContractBusinessPartner/BusinessPartnerRoot/Name").value("ACME").build(),
						ExactMatchOperator.<String>builder().field("/ContractRoot/ContractName").value("Policy-123").build()))
					.build(),
				AndOperator.builder()
					.operands(List.of(
						HasOperator.builder().relationshipModel("ContractBusinessPartner").targetRole("Partner")
							.constraint(ExactMatchOperator.<String>builder().field("/BusinessPartnerRoot/Name").value("ACME").build()).build(),
						ExactMatchOperator.<String>builder().field("/ContractRoot/ContractName").value("Policy-123").build()))
					.build()
			},
			// two levels of relationship crossing: ContractCDM → BusinessPartner → Address (via PartnerPostalAddress)
			{
				ExactMatchOperator.<String>builder().field("/ContractBusinessPartner/PartnerPostalAddress/AddressRoot/Country").value("Vietnam").build(),
				HasOperator.builder()
					.relationshipModel("ContractBusinessPartner").targetRole("Partner")
					.constraint(HasOperator.builder()
						.relationshipModel("PartnerPostalAddress").targetRole("Address")
						.constraint(ExactMatchOperator.<String>builder().field("/AddressRoot/Country").value("Vietnam").build())
						.build())
					.build()
			},
			// simple_search: direct field only — no relationship crossing, rewriter adds leading slash only
			{
				SimpleSearchOperator.builder().fields(List.of("/ContractRoot/ContractName")).value("Policy-123").build(),
				SimpleSearchOperator.builder().fields(List.of("/ContractRoot/ContractName")).value("Policy-123").build()
			},
			// simple_search: single relationship crossing field
			{
				SimpleSearchOperator.builder().fields(List.of("/ContractBusinessPartner/BusinessPartnerRoot/Name")).value("ACME").build(),
				HasOperator.builder()
					.relationshipModel("ContractBusinessPartner").targetRole("Partner")
					.constraint(SimpleSearchOperator.builder().fields(List.of("/BusinessPartnerRoot/Name")).value("ACME").build())
					.build()
			},
			// simple_search: two fields crossing the SAME relationship are merged into a single HasOperator
			{
				SimpleSearchOperator.builder()
					.fields(List.of("/ContractBusinessPartner/BusinessPartnerRoot/Name", "/ContractBusinessPartner/BusinessPartnerRoot/Industry"))
					.value("ACME").build(),
				HasOperator.builder()
					.relationshipModel("ContractBusinessPartner").targetRole("Partner")
					.constraint(SimpleSearchOperator.builder()
						.fields(List.of("/BusinessPartnerRoot/Name", "/BusinessPartnerRoot/Industry"))
						.value("ACME").build())
					.build()
			},
			// simple_search: fields split between the root model and one relationship are combined with OR
			{
				SimpleSearchOperator.builder()
					.fields(List.of("/ContractRoot/ContractName", "/ContractBusinessPartner/BusinessPartnerRoot/Name"))
					.value("ACME").build(),
				OrOperator.builder()
					.operands(List.of(
						SimpleSearchOperator.builder().fields(List.of("/ContractRoot/ContractName")).value("ACME").build(),
						HasOperator.builder().relationshipModel("ContractBusinessPartner").targetRole("Partner")
							.constraint(SimpleSearchOperator.builder().fields(List.of("/BusinessPartnerRoot/Name")).value("ACME").build())
							.build()))
					.build()
			},
			// simple_search: fields crossing two different relationships are combined with OR
			{
				SimpleSearchOperator.builder()
					.fields(List.of("/ContractBusinessPartner/BusinessPartnerRoot/Name", "/ContractCoInsuredPartner/BusinessPartnerRoot/Name"))
					.value("ACME").build(),
				OrOperator.builder()
					.operands(List.of(
						HasOperator.builder().relationshipModel("ContractBusinessPartner").targetRole("Partner")
							.constraint(SimpleSearchOperator.builder().fields(List.of("/BusinessPartnerRoot/Name")).value("ACME").build())
							.build(),
						HasOperator.builder().relationshipModel("ContractCoInsuredPartner").targetRole("Partner")
							.constraint(SimpleSearchOperator.builder().fields(List.of("/BusinessPartnerRoot/Name")).value("ACME").build())
							.build()))
					.build()
			},
			// link document field: the path enters the 'relationship' group and becomes a linkDocumentConstraint
			{
				ExactMatchOperator.<String>builder().field("/ContractCoInsuredPartner/relationship/CoInsuredRoot/Name").value("Smith").build(),
				HasOperator.builder()
					.relationshipModel("ContractCoInsuredPartner").targetRole("Partner")
					.linkDocumentConstraint(ExactMatchOperator.<String>builder().field("/CoInsuredRoot/Name").value("Smith").build())
					.build()
			},
			// AND of a target document field and a link document field of the same relationship
			{
				AndOperator.builder()
					.operands(List.of(
						ExactMatchOperator.<String>builder().field("/ContractCoInsuredPartner/BusinessPartnerRoot/Name").value("ACME").build(),
						ExactMatchOperator.<String>builder().field("/ContractCoInsuredPartner/relationship/CoInsuredRoot/Role").value("Owner").build()))
					.build(),
				AndOperator.builder()
					.operands(List.of(
						HasOperator.builder().relationshipModel("ContractCoInsuredPartner").targetRole("Partner")
							.constraint(ExactMatchOperator.<String>builder().field("/BusinessPartnerRoot/Name").value("ACME").build()).build(),
						HasOperator.builder().relationshipModel("ContractCoInsuredPartner").targetRole("Partner")
							.linkDocumentConstraint(ExactMatchOperator.<String>builder().field("/CoInsuredRoot/Role").value("Owner").build()).build()))
					.build()
			},
			// simple_search: two link document fields of the same relationship are merged into one linkDocumentConstraint
			{
				SimpleSearchOperator.builder()
					.fields(List.of("/ContractCoInsuredPartner/relationship/CoInsuredRoot/Name",
						"/ContractCoInsuredPartner/relationship/CoInsuredRoot/Role"))
					.value("ACME").build(),
				HasOperator.builder()
					.relationshipModel("ContractCoInsuredPartner").targetRole("Partner")
					.linkDocumentConstraint(SimpleSearchOperator.builder()
						.fields(List.of("/CoInsuredRoot/Name", "/CoInsuredRoot/Role"))
						.value("ACME").build())
					.build()
			},
			// simple_search: a target document field and a link document field of the same relationship are combined with OR
			{
				SimpleSearchOperator.builder()
					.fields(List.of("/ContractCoInsuredPartner/BusinessPartnerRoot/Name",
						"/ContractCoInsuredPartner/relationship/CoInsuredRoot/Name"))
					.value("ACME").build(),
				OrOperator.builder()
					.operands(List.of(
						HasOperator.builder().relationshipModel("ContractCoInsuredPartner").targetRole("Partner")
							.constraint(SimpleSearchOperator.builder().fields(List.of("/BusinessPartnerRoot/Name")).value("ACME").build())
							.build(),
						HasOperator.builder().relationshipModel("ContractCoInsuredPartner").targetRole("Partner")
							.linkDocumentConstraint(SimpleSearchOperator.builder().fields(List.of("/CoInsuredRoot/Name")).value("ACME").build())
							.build()))
					.build()
			}
		};
	}

	@Test(dataProvider = "rewriteCases",
		description = "Should correctly rewrite ContractCDM flat field constraints into HasOperators")
	public void shouldRewriteFlatCddConstraints(ILogicOperator input, ILogicOperator expected) {
		QueryBeforeOperationEvent event = cddQueryEvent(CDM_NAME, input);

		rewriter.rewriteFlatCddQuery(event);

		assertEquals(event.getQuery().getConstraint(), expected);
	}

	@Test(description = "Should keep a blank field of a field-aware operator as the client sent it")
	public void shouldNotRewriteBlankFieldOfFieldAwareOperator() {
		ExactMatchOperator<String> constraint = ExactMatchOperator.<String>builder().field("").value("ACME").build();
		QueryBeforeOperationEvent event = cddQueryEvent(CDM_NAME, constraint);

		rewriter.rewriteFlatCddQuery(event);

		assertSame(event.getQuery().getConstraint(), constraint);
		assertEquals(constraint.getField(), "");
	}

	@Test(description = "Should keep a blank entry of a fields-aware operator as the client sent it")
	public void shouldNotRewriteBlankFieldOfFieldsAwareOperator() {
		SimpleSearchOperator constraint = SimpleSearchOperator.builder().fields(List.of("")).value("ACME").build();
		QueryBeforeOperationEvent event = cddQueryEvent(CDM_NAME, constraint);

		rewriter.rewriteFlatCddQuery(event);

		ILogicOperator result = event.getQuery().getConstraint();
		assertEquals(((FieldsAwareOperator) result).getFields(), List.of(""));
	}

	@Test(description = "Should leave simple_search untouched when it has no fields specified")
	public void shouldNotRewriteSimpleSearchWithoutFields() {
		SimpleSearchOperator constraint = SimpleSearchOperator.builder().value("ACME").build();
		QueryBeforeOperationEvent event = cddQueryEvent(CDM_NAME, constraint);

		rewriter.rewriteFlatCddQuery(event);

		assertSame(event.getQuery().getConstraint(), constraint);
	}

	@Test(description = "Should rewrite the single field when a hybrid field/fields-aware operator has 'field' populated")
	public void shouldRewriteFieldForHybridOperatorWhenFieldIsPopulated() {
		HybridFieldOperator hybrid = new HybridFieldOperator();
		hybrid.setField("/ContractBusinessPartner/BusinessPartnerRoot/Name");
		QueryBeforeOperationEvent event = cddQueryEvent(CDM_NAME, hybrid);

		rewriter.rewriteFlatCddQuery(event);

		ILogicOperator result = event.getQuery().getConstraint();
		assertTrue(result instanceof HasOperator, "Expected a HasOperator, got " + result);
		HasOperator has = (HasOperator) result;
		assertEquals(has.getRelationshipModel(), "ContractBusinessPartner");
		assertTrue(has.getConstraint() instanceof FieldAwareOperator, "Expected the nested constraint to be field-aware");
		assertEquals(((FieldAwareOperator) has.getConstraint()).getField(), "/BusinessPartnerRoot/Name");
	}

	@Test(description = "Should rewrite the fields list when a hybrid field/fields-aware operator has 'fields' populated and 'field' is null")
	public void shouldRewriteFieldsForHybridOperatorWhenFieldIsNull() {
		HybridFieldOperator hybrid = new HybridFieldOperator();
		hybrid.setFields(List.of("/ContractBusinessPartner/BusinessPartnerRoot/Name"));
		QueryBeforeOperationEvent event = cddQueryEvent(CDM_NAME, hybrid);

		rewriter.rewriteFlatCddQuery(event);

		ILogicOperator result = event.getQuery().getConstraint();
		assertTrue(result instanceof HasOperator, "Expected a HasOperator, got " + result);
		HasOperator has = (HasOperator) result;
		assertEquals(has.getRelationshipModel(), "ContractBusinessPartner");
		assertTrue(has.getConstraint() instanceof FieldsAwareOperator, "Expected the nested constraint to be fields-aware");
		assertEquals(((FieldsAwareOperator) has.getConstraint()).getFields(), List.of("/BusinessPartnerRoot/Name"));
	}

	/**
	 * Test double implementing both {@link FieldAwareOperator} and {@link FieldsAwareOperator}, to verify that
	 * {@link CddFlatFieldConstraintRewriter} dispatches on whichever property is actually populated rather than on
	 * declared type alone.
	 */
	private static final class HybridFieldOperator extends FieldAwareOperator implements FieldsAwareOperator {

		private List<String> fields = new ArrayList<>();

		@Override public List<String> getFields() {
			return fields;
		}

		@Override public void setFields(List<String> fields) {
			this.fields = fields;
		}

		@Override public FieldsAwareOperator withFields(List<String> newFields) {
			HybridFieldOperator copy = new HybridFieldOperator();
			copy.setField(getField());
			copy.setFields(newFields);
			return copy;
		}
	}

	@Test(description = "Should ignore queries that do not use the cdd projection")
	public void shouldIgnoreNonCddProjectionQueries() {
		ExactMatchOperator<String> flatConstraint = ExactMatchOperator.<String>builder()
			.field("/ContractBusinessPartner/BusinessPartnerRoot/Name")
			.value("ACME")
			.build();
		QueryRoot query = QueryRoot.builder()
			.projectionName("flat")
			.targetDocumentModel(CDM_NAME)
			.constraint(flatConstraint)
			.build();
		QueryBeforeOperationEvent event = new QueryBeforeOperationEvent(query);

		rewriter.rewriteFlatCddQuery(event);

		assertSame(event.getQuery().getConstraint(), flatConstraint);
	}

	private QueryBeforeOperationEvent cddQueryEvent(String targetCdm, ILogicOperator constraint) {
		QueryRoot query = QueryRoot.builder()
			.projectionName(CddProjectionImplementation.PROJECTION_NAME)
			.targetDocumentModel(targetCdm)
			.constraint(constraint)
			.build();
		return new QueryBeforeOperationEvent(query);
	}

	@DataProvider(name = "sortRewriteCases")
	public Object[][] sortRewriteCases() {
		return new Object[][] {
			// single relationship crossing: ContractCDM → BusinessPartnerSuper
			{
				List.of(new DirectFieldOrder("/ContractBusinessPartner/BusinessPartnerRoot/Name", DirectFieldOrder.Direction.ASC)),
				List.of(new RelationshipOrder("ContractBusinessPartner", "Partner",
					new DirectFieldOrder("/BusinessPartnerRoot/Name", DirectFieldOrder.Direction.ASC, false, DirectFieldOrder.NullHandling.NATIVE)))
			},
			// direct field — no relationship crossing, rewriter adds leading slash only
			{
				List.of(new DirectFieldOrder("/ContractRoot/ContractName", DirectFieldOrder.Direction.DESC)),
				List.of(new DirectFieldOrder("/ContractRoot/ContractName", DirectFieldOrder.Direction.DESC, false, DirectFieldOrder.NullHandling.NATIVE))
			},
			// preserves direction, ignoreCase and nullHandling
			{
				List.of(new DirectFieldOrder("/ContractBusinessPartner/BusinessPartnerRoot/Industry",
					DirectFieldOrder.Direction.DESC, true, DirectFieldOrder.NullHandling.NULLS_LAST)),
				List.of(new RelationshipOrder("ContractBusinessPartner", "Partner",
					new DirectFieldOrder("/BusinessPartnerRoot/Industry",
						DirectFieldOrder.Direction.DESC, true, DirectFieldOrder.NullHandling.NULLS_LAST)))
			},
			// multiple sort entries: relationship + direct field mixed
			{
				List.of(
					new DirectFieldOrder("/ContractBusinessPartner/BusinessPartnerRoot/Name", DirectFieldOrder.Direction.ASC),
					new DirectFieldOrder("/ContractRoot/ContractName", DirectFieldOrder.Direction.ASC)),
				List.of(
					new RelationshipOrder("ContractBusinessPartner", "Partner",
						new DirectFieldOrder("/BusinessPartnerRoot/Name", DirectFieldOrder.Direction.ASC, false, DirectFieldOrder.NullHandling.NATIVE)),
					new DirectFieldOrder("/ContractRoot/ContractName", DirectFieldOrder.Direction.ASC, false, DirectFieldOrder.NullHandling.NATIVE))
			},
			// two sort entries from different relationships
			{
				List.of(
					new DirectFieldOrder("/ContractBusinessPartner/BusinessPartnerRoot/Name", DirectFieldOrder.Direction.ASC),
					new DirectFieldOrder("/ContractCoInsuredPartner/BusinessPartnerRoot/Name", DirectFieldOrder.Direction.DESC)),
				List.of(
					new RelationshipOrder("ContractBusinessPartner", "Partner",
						new DirectFieldOrder("/BusinessPartnerRoot/Name", DirectFieldOrder.Direction.ASC, false, DirectFieldOrder.NullHandling.NATIVE)),
					new RelationshipOrder("ContractCoInsuredPartner", "Partner",
						new DirectFieldOrder("/BusinessPartnerRoot/Name", DirectFieldOrder.Direction.DESC, false, DirectFieldOrder.NullHandling.NATIVE)))
			},
			// two levels of relationship crossing: ContractCDM → BusinessPartner → Address (via PartnerPostalAddress)
			{
				List.of(new DirectFieldOrder("/ContractBusinessPartner/PartnerPostalAddress/AddressRoot/Country", DirectFieldOrder.Direction.ASC)),
				List.of(new RelationshipOrder("ContractBusinessPartner", "Partner",
					new RelationshipOrder("PartnerPostalAddress", "Address",
						new DirectFieldOrder("/AddressRoot/Country", DirectFieldOrder.Direction.ASC, false, DirectFieldOrder.NullHandling.NATIVE))))
			},
			// already explicit RelationshipOrder — must pass through unchanged
			{
				List.of(new RelationshipOrder("ContractBusinessPartner", "Partner",
					new DirectFieldOrder("/BusinessPartnerRoot/Name", DirectFieldOrder.Direction.ASC))),
				List.of(new RelationshipOrder("ContractBusinessPartner", "Partner",
					new DirectFieldOrder("/BusinessPartnerRoot/Name", DirectFieldOrder.Direction.ASC)))
			},
			// link document sort path — the Query API has no link document order, therefore it stays unchanged
			{
				List.of(new DirectFieldOrder("/ContractCoInsuredPartner/relationship/CoInsuredRoot/Name", DirectFieldOrder.Direction.ASC)),
				List.of(new DirectFieldOrder("/ContractCoInsuredPartner/relationship/CoInsuredRoot/Name", DirectFieldOrder.Direction.ASC))
			}
		};
	}

	@Test(dataProvider = "sortRewriteCases",
		description = "Should correctly rewrite ContractCDM flat field sort entries into RelationshipOrders")
	public void shouldRewriteFlatCddSort(List<Order> input, List<Order> expected) {
		QueryBeforeOperationEvent event = cddSortQueryEvent(CDM_NAME, input);

		rewriter.rewriteFlatCddQuery(event);

		assertEquals(event.getQuery().getSort(), expected);
	}

	@Test(description = "Should ignore sort of queries that do not use the cdd projection")
	public void shouldIgnoreNonCddProjectionQueriesForSort() {
		List<Order> sort = List.of(new DirectFieldOrder("/ContractBusinessPartner/BusinessPartnerRoot/Name"));
		QueryRoot query = QueryRoot.builder()
			.projectionName("flat")
			.targetDocumentModel(CDM_NAME)
			.sort(sort)
			.build();
		QueryBeforeOperationEvent event = new QueryBeforeOperationEvent(query);

		rewriter.rewriteFlatCddQuery(event);

		assertSame(event.getQuery().getSort(), sort);
	}

	@Test(description = "Should not rewrite constraints when targetDocumentModel is absent")
	public void shouldNotRewriteConstraintsWhenTargetDocumentModelIsNull() {
		ExactMatchOperator<String> constraint = ExactMatchOperator.<String>builder()
			.field("/__meta/docRef")
			.value("some-ref")
			.build();
		QueryBeforeOperationEvent event = cddQueryEvent(null, constraint);

		rewriter.rewriteFlatCddQuery(event);

		assertSame(event.getQuery().getConstraint(), constraint);
	}

	@Test(description = "Should not rewrite sort when targetDocumentModel is absent")
	public void shouldNotRewriteSortWhenTargetDocumentModelIsNull() {
		List<Order> sort = List.of(new DirectFieldOrder("/__meta/docRef"));
		QueryBeforeOperationEvent event = cddSortQueryEvent(null, sort);

		rewriter.rewriteFlatCddQuery(event);

		assertSame(event.getQuery().getSort(), sort);
	}

	@Test(description = "Should pass through DirectFieldOrder with blank field without rewriting")
	public void shouldPassThroughDirectFieldOrderWithBlankField() {
		List<Order> sort = List.of(new DirectFieldOrder(null, DirectFieldOrder.Direction.ASC, false, DirectFieldOrder.NullHandling.NULLS_LAST));
		QueryBeforeOperationEvent event = cddSortQueryEvent(CDM_NAME, sort);

		rewriter.rewriteFlatCddQuery(event);

		assertSame(event.getQuery().getSort().get(0), sort.get(0));
	}

	private QueryBeforeOperationEvent cddSortQueryEvent(String targetCdm, List<Order> sort) {
		QueryRoot query = QueryRoot.builder()
			.projectionName(CddProjectionImplementation.PROJECTION_NAME)
			.targetDocumentModel(targetCdm)
			.sort(sort)
			.build();
		return new QueryBeforeOperationEvent(query);
	}
}
