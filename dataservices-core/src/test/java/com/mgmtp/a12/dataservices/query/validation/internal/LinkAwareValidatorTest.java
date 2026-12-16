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
package com.mgmtp.a12.dataservices.query.validation.internal;

import java.util.List;
import java.util.Set;

import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;
import com.mgmtp.a12.dataservices.model.internal.DefaultModelTypeService;
import com.mgmtp.a12.dataservices.query.LinkAware;
import com.mgmtp.a12.dataservices.query.QueryContext;
import com.mgmtp.a12.dataservices.query.constraint.matching.HasOperator;
import com.mgmtp.a12.dataservices.query.enrichement.Enrichments;
import com.mgmtp.a12.dataservices.query.topology.QueryLink;
import com.mgmtp.a12.dataservices.query.validation.ValidationItem;
import com.mgmtp.a12.dataservices.relationship.internal.RelationshipUtils;
import com.mgmtp.a12.dataservices.relationship.model.EntityCharacteristics;
import com.mgmtp.a12.dataservices.relationship.model.RelationshipModel;
import com.mgmtp.a12.dataservices.relationship.model.RelationshipModelContent;
import com.mgmtp.a12.model.header.Header;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;

/**
 * Unit tests for {@link LinkAwareValidator}, focused on `maxDepth`: it is skipped for
 * {@link HasOperator} only, because the `has` operator is not recursive.
 */
public class LinkAwareValidatorTest {

	private static final String RECURSIVE_RM = "NodeHierarchy";
	private static final String NON_RECURSIVE_RM = "ContractPartner";
	private static final String NODE_DM = "Node";
	private static final String CONTRACT_DM = "Contract";
	private static final String PARTNER_DM = "Partner";
	private static final String PARENT_ROLE = "Parent";
	private static final String CHILD_ROLE = "Child";
	private static final String CONTRACT_ROLE = "ContractRole";
	private static final String PARTNER_ROLE = "PartnerRole";
	private static final String[] PATH = { "$", "links", "[0]" };

	private static final String MISSING_MAX_DEPTH_MESSAGE = "Max depth must be provided for recursive relationships.";
	private static final String EXCEEDED_MAX_DEPTH_MESSAGE = "Max depth cannot be greater than hard limit of 10.";

	private DefaultModelTypeService modelTypeService;
	private QueryContext queryContext;
	private Enrichments enrichments;
	private LinkAwareValidator linkAwareValidator;

	@BeforeMethod
	public void setUp() {
		modelTypeService = mock(DefaultModelTypeService.class);
		when(modelTypeService.findModelNameAndAllSubtypes(NODE_DM)).thenReturn(Set.of(NODE_DM));
		when(modelTypeService.findModelNameAndAllSubtypes(CONTRACT_DM)).thenReturn(Set.of(CONTRACT_DM));
		when(modelTypeService.findModelNameAndAllSubtypes(PARTNER_DM)).thenReturn(Set.of(PARTNER_DM));

		// The models are built up front: creating their Header mocks inside thenReturn would nest stubbings.
		RelationshipModel recursiveModel = relationshipModel(RECURSIVE_RM, PARENT_ROLE, NODE_DM, CHILD_ROLE, NODE_DM);
		RelationshipModel nonRecursiveModel = relationshipModel(NON_RECURSIVE_RM, CONTRACT_ROLE, CONTRACT_DM, PARTNER_ROLE, PARTNER_DM);

		enrichments = new Enrichments();
		queryContext = mock(QueryContext.class);
		when(queryContext.getEnrichments()).thenReturn(enrichments);
		when(queryContext.getRelationshipModel(RECURSIVE_RM)).thenReturn(recursiveModel);
		when(queryContext.getRelationshipModel(NON_RECURSIVE_RM)).thenReturn(nonRecursiveModel);

		linkAwareValidator = new LinkAwareValidator(modelTypeService, new DataServicesCoreProperties(), new RelationshipUtils(modelTypeService));
	}

	@Test(description = "Should not require maxDepth for a has operator on a self-referencing relationship model")
	public void shouldSkipMaxDepthValidationWhenHasOperatorWithoutMaxDepthOnRecursiveRelationship() {
		HasOperator hasOperator = HasOperator.builder()
			.relationshipModel(RECURSIVE_RM)
			.targetRole(CHILD_ROLE)
			.build();

		ValidationResult result = validate(hasOperator, NODE_DM);

		assertFalse(result.hasErrors(), "maxDepth is not evaluated for the has operator: " + result.getErrors());
	}

	@Test(description = "Should not reject a has operator whose maxDepth exceeds the hard limit")
	public void shouldSkipMaxDepthValidationWhenHasOperatorExceedsHardLimit() {
		HasOperator hasOperator = HasOperator.builder()
			.relationshipModel(RECURSIVE_RM)
			.targetRole(CHILD_ROLE)
			.maxDepth(999)
			.build();

		ValidationResult result = validate(hasOperator, NODE_DM);

		assertFalse(result.hasErrors(), "maxDepth is not evaluated for the has operator: " + result.getErrors());
	}

	@Test(description = "Should still require maxDepth for a query link on a self-referencing relationship model")
	public void shouldReportMissingMaxDepthWhenQueryLinkOnRecursiveRelationship() {
		QueryLink queryLink = QueryLink.builder()
			.relationshipModel(RECURSIVE_RM)
			.targetRole(CHILD_ROLE)
			.build();

		ValidationResult result = validate(queryLink, NODE_DM);

		assertTrue(result.hasErrors());
		assertTrue(hasErrorMessage(result, MISSING_MAX_DEPTH_MESSAGE), "Expected error [%s] but got %s".formatted(MISSING_MAX_DEPTH_MESSAGE, result.getErrors()));
	}

	@Test(description = "Should still reject a query link whose maxDepth exceeds the hard limit")
	public void shouldReportExceededMaxDepthWhenQueryLinkAboveHardLimit() {
		QueryLink queryLink = QueryLink.builder()
			.relationshipModel(RECURSIVE_RM)
			.targetRole(CHILD_ROLE)
			.maxDepth(999)
			.build();

		ValidationResult result = validate(queryLink, NODE_DM);

		assertTrue(result.hasErrors());
		assertTrue(hasErrorMessage(result, EXCEEDED_MAX_DEPTH_MESSAGE),
			"Expected error [%s] but got %s".formatted(EXCEEDED_MAX_DEPTH_MESSAGE, result.getErrors()));
	}

	@Test(description = "Should accept a query link whose maxDepth is within the hard limit")
	public void shouldAcceptMaxDepthWhenQueryLinkWithinHardLimit() {
		QueryLink queryLink = QueryLink.builder()
			.relationshipModel(RECURSIVE_RM)
			.targetRole(CHILD_ROLE)
			.maxDepth(3)
			.build();

		ValidationResult result = validate(queryLink, NODE_DM);

		assertFalse(result.hasErrors(), String.valueOf(result.getErrors()));
	}

	@Test(description = "Should not require maxDepth for a query link on a non-recursive relationship model")
	public void shouldSkipMaxDepthValidationWhenQueryLinkOnNonRecursiveRelationship() {
		QueryLink queryLink = QueryLink.builder()
			.relationshipModel(NON_RECURSIVE_RM)
			.targetRole(PARTNER_ROLE)
			.build();

		ValidationResult result = validate(queryLink, PARTNER_DM);

		assertFalse(result.hasErrors(), String.valueOf(result.getErrors()));
	}

	private ValidationResult validate(LinkAware linkAware, String targetDocumentModel) {
		enrichments.setTargetDocumentModel(linkAware, targetDocumentModel);
		ValidationResult result = new ValidationResult();
		linkAwareValidator.validate(linkAware, PATH, queryContext, result, true);
		return result;
	}

	private static boolean hasErrorMessage(ValidationResult result, String message) {
		return result.getErrors().stream()
			.map(ValidationItem::message)
			.anyMatch(message::equals);
	}

	private static RelationshipModel relationshipModel(String name, String sourceRole, String sourceDocumentModel, String targetRole,
		String targetDocumentModel) {

		Header header = mock(Header.class);
		when(header.getId()).thenReturn(name);

		EntityCharacteristics source = new EntityCharacteristics();
		source.setRole(sourceRole);
		source.setDocumentModel(sourceDocumentModel);

		EntityCharacteristics target = new EntityCharacteristics();
		target.setRole(targetRole);
		target.setDocumentModel(targetDocumentModel);

		RelationshipModelContent content = new RelationshipModelContent();
		content.setEntityCharacteristics(List.of(source, target));

		RelationshipModel relationshipModel = new RelationshipModel();
		relationshipModel.setHeader(header);
		relationshipModel.setContent(content);
		return relationshipModel;
	}
}
