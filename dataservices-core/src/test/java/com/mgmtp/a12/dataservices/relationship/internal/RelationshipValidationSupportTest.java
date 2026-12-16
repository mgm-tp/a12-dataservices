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
package com.mgmtp.a12.dataservices.relationship.internal;

import java.util.List;
import java.util.Set;

import org.mockito.Mock;
import org.mockito.testng.MockitoTestNGListener;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Listeners;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.persistence.internal.AggregatedDocumentRepository;
import com.mgmtp.a12.dataservices.model.internal.DefaultModelTypeService;
import com.mgmtp.a12.dataservices.model.persistence.IModelLoader;
import com.mgmtp.a12.dataservices.relationship.exception.RelationshipInvalidLinkException;
import com.mgmtp.a12.dataservices.relationship.exception.RelationshipLinkDocumentMissingException;
import com.mgmtp.a12.dataservices.relationship.exception.RelationshipLinkEntityInvalidException;
import com.mgmtp.a12.dataservices.relationship.exception.RelationshipModelMismatchException;
import com.mgmtp.a12.dataservices.relationship.exception.RelationshipRoleMismatchException;
import com.mgmtp.a12.dataservices.relationship.exception.RelationshipValidationException;
import com.mgmtp.a12.dataservices.relationship.model.EntityCharacteristics;
import com.mgmtp.a12.dataservices.relationship.model.RelationshipModel;
import com.mgmtp.a12.dataservices.relationship.model.RelationshipModelContent;
import com.mgmtp.a12.dataservices.relationship.spec.LinkDescriptor;
import com.mgmtp.a12.dataservices.relationship.spec.RelationshipRoleSpec;
import com.mgmtp.a12.model.header.Header;

import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@Listeners(MockitoTestNGListener.class)
public class RelationshipValidationSupportTest {

	@Mock private IModelLoader<RelationshipModel> modelLoader;
	@Mock private AggregatedDocumentRepository aggregatedDocumentRepository;
	@Mock private DefaultModelTypeService modelTypeService;
	private DefaultRelationshipValidationSupport validationSupport;

	@BeforeMethod
	public void setUp() {
		validationSupport = new DefaultRelationshipValidationSupport(modelLoader, aggregatedDocumentRepository, modelTypeService);
	}

	/**
	 * Tests that existsByDocumentReference is called instead of loading the full document for role validation.
	 */
	@Test(description = "Should call existsByDocumentReference instead of full document load for role validation")
	public void shouldCallExistenceCheckInsteadOfFullDocumentLoadForRoleValidation() {
		// Given
		String relationshipModelName = "testRelationshipModel";
		String sourceRole = "policyRole";
		String targetRole = "insuredRole";
		String sourceModelName = "Policy";
		String targetModelName = "Insured";
		DocumentReference sourceDocRef = new DocumentReference(sourceModelName, "doc-001");
		DocumentReference targetDocRef = new DocumentReference(targetModelName, "doc-002");

		LinkDescriptor linkDescriptor = new LinkDescriptor(
			relationshipModelName,
			List.of(
				new RelationshipRoleSpec(sourceRole, sourceDocRef),
				new RelationshipRoleSpec(targetRole, targetDocRef)
			)
		);

		RelationshipModel relationshipModel = createMockRelationshipModel(
			relationshipModelName,
			sourceRole,
			sourceModelName,
			targetRole,
			targetModelName
		);

		when(modelLoader.loadModel(relationshipModelName)).thenReturn(relationshipModel);
		when(aggregatedDocumentRepository.existsByDocumentReference(sourceDocRef)).thenReturn(true);
		when(aggregatedDocumentRepository.existsByDocumentReference(targetDocRef)).thenReturn(true);
		when(modelTypeService.findModelNameAndAllSubtypes(sourceModelName)).thenReturn(Set.of(sourceModelName));
		when(modelTypeService.findModelNameAndAllSubtypes(targetModelName)).thenReturn(Set.of(targetModelName));

		// When
		validationSupport.validateLink(linkDescriptor, null);

		// Then
		verify(aggregatedDocumentRepository).existsByDocumentReference(sourceDocRef);
		verify(aggregatedDocumentRepository).existsByDocumentReference(targetDocRef);
	}

	/**
	 * Tests that existsByDocumentReference is called instead of loading the full document for link document validation.
	 */
	@Test(description = "Should call existsByDocumentReference instead of full document load for link document validation")
	public void shouldCallExistenceCheckInsteadOfFullDocumentLoadForLinkDocumentValidation() {
		// Given
		String relationshipModelName = "testRelationshipModel";
		String sourceRole = "policyRole";
		String targetRole = "insuredRole";
		String sourceModelName = "Policy";
		String targetModelName = "Insured";
		String linkDocumentModel = "LinkDocument";
		DocumentReference sourceDocRef = new DocumentReference(sourceModelName, "doc-001");
		DocumentReference targetDocRef = new DocumentReference(targetModelName, "doc-002");
		DocumentReference linkDocRef = new DocumentReference(linkDocumentModel, "link-001");

		LinkDescriptor linkDescriptor = new LinkDescriptor(
			relationshipModelName,
			List.of(
				new RelationshipRoleSpec(sourceRole, sourceDocRef),
				new RelationshipRoleSpec(targetRole, targetDocRef)
			)
		);

		RelationshipModel relationshipModel = createMockRelationshipModel(
			relationshipModelName,
			sourceRole,
			sourceModelName,
			targetRole,
			targetModelName
		);
		relationshipModel.getContent().setLinkDocumentModel(linkDocumentModel);

		when(modelLoader.loadModel(relationshipModelName)).thenReturn(relationshipModel);
		when(aggregatedDocumentRepository.existsByDocumentReference(sourceDocRef)).thenReturn(true);
		when(aggregatedDocumentRepository.existsByDocumentReference(targetDocRef)).thenReturn(true);
		when(aggregatedDocumentRepository.existsByDocumentReference(linkDocRef)).thenReturn(true);
		when(modelTypeService.findModelNameAndAllSubtypes(sourceModelName)).thenReturn(Set.of(sourceModelName));
		when(modelTypeService.findModelNameAndAllSubtypes(targetModelName)).thenReturn(Set.of(targetModelName));

		// When
		validationSupport.validateLink(linkDescriptor, linkDocRef);

		// Then
		verify(aggregatedDocumentRepository).existsByDocumentReference(sourceDocRef);
		verify(aggregatedDocumentRepository).existsByDocumentReference(targetDocRef);
		verify(aggregatedDocumentRepository).existsByDocumentReference(linkDocRef);
	}

	/**
	 * Verifies that RelationshipValidationException is thrown instead of a NullPointerException when the link descriptor is null.
	 */
	@Test(expectedExceptions = RelationshipValidationException.class, description = "Should throw RelationshipValidationException when validateLinkCharacteristic is given a null link descriptor")
	public void shouldThrowRelationshipValidationExceptionWhenValidateLinkCharacteristicGivenNullLinkDescriptor() {
		// When / Then
		validationSupport.validateLinkCharacteristic(null);
	}

	/**
	 * Verifies that no exception is thrown when exactly two valid roles are provided.
	 */
	@Test(description = "Should not throw when validateLinkCharacteristic is given exactly two valid roles")
	public void shouldNotThrowWhenValidateLinkCharacteristicGivenExactlyTwoValidRoles() {
		// Given
		DocumentReference docRef1 = new DocumentReference("Model1", "doc-001");
		DocumentReference docRef2 = new DocumentReference("Model2", "doc-002");
		LinkDescriptor linkDescriptor = new LinkDescriptor(
			"testModel",
			List.of(
				new RelationshipRoleSpec("role1", docRef1),
				new RelationshipRoleSpec("role2", docRef2)
			)
		);

		// When / Then: no exception is thrown
		validationSupport.validateLinkCharacteristic(linkDescriptor);
	}

	/**
	 * Verifies that RelationshipInvalidLinkException is thrown when the link descriptor defines wrong number of entities.
	 */
	@Test(expectedExceptions = RelationshipInvalidLinkException.class, description = "Should throw RelationshipInvalidLinkException when validateLinkCharacteristic is given wrong number of entities")
	public void shouldThrowRelationshipInvalidLinkExceptionWhenValidateLinkCharacteristicGivenWrongNumberOfEntities() {
		// Given
		DocumentReference docRef1 = new DocumentReference("Model1", "doc-001");
		LinkDescriptor linkDescriptor = new LinkDescriptor(
			"testModel",
			List.of(new RelationshipRoleSpec("role1", docRef1))
		);

		// When / Then
		validationSupport.validateLinkCharacteristic(linkDescriptor);
	}

	/**
	 * Verifies that RelationshipLinkEntityInvalidException is thrown when a role has a blank name.
	 */
	@Test(expectedExceptions = RelationshipLinkEntityInvalidException.class, description = "Should throw RelationshipLinkEntityInvalidException when validateLinkCharacteristic is given a role with blank name")
	public void shouldThrowRelationshipLinkEntityInvalidExceptionWhenValidateLinkCharacteristicGivenRoleWithBlankName() {
		// Given
		DocumentReference docRef1 = new DocumentReference("Model1", "doc-001");
		DocumentReference docRef2 = new DocumentReference("Model2", "doc-002");
		LinkDescriptor linkDescriptor = new LinkDescriptor(
			"testModel",
			List.of(
				new RelationshipRoleSpec("", docRef1),
				new RelationshipRoleSpec("role2", docRef2)
			)
		);

		// When / Then
		validationSupport.validateLinkCharacteristic(linkDescriptor);
	}

	/**
	 * Verifies that RelationshipLinkEntityInvalidException is thrown when a role has a null document reference.
	 */
	@Test(expectedExceptions = RelationshipLinkEntityInvalidException.class, description = "Should throw RelationshipLinkEntityInvalidException when validateLinkCharacteristic is given a role with null DocRef")
	public void shouldThrowRelationshipLinkEntityInvalidExceptionWhenValidateLinkCharacteristicGivenRoleWithNullDocRef() {
		// Given
		DocumentReference docRef1 = new DocumentReference("Model1", "doc-001");
		RelationshipRoleSpec mockRoleSpec = mock(RelationshipRoleSpec.class);
		when(mockRoleSpec.getRole()).thenReturn("role2");
		when(mockRoleSpec.getDocRef()).thenReturn(null);

		LinkDescriptor linkDescriptor = new LinkDescriptor(
			"testModel",
			List.of(
				new RelationshipRoleSpec("role1", docRef1),
				mockRoleSpec
			)
		);

		// When / Then
		validationSupport.validateLinkCharacteristic(linkDescriptor);
	}

	/**
	 * Verifies that no exception is thrown when relationship model and roles match.
	 */
	@Test(description = "Should not throw when validateLink is given matching relationship model and roles")
	public void shouldNotThrowWhenValidateLinkGivenMatchingRelationshipModelAndRoles() {
		// Given
		String relationshipModelName = "testModel";
		String role1 = "role1";
		String role2 = "role2";
		DocumentReference docRef1 = new DocumentReference("Model1", "doc-001");
		DocumentReference docRef2 = new DocumentReference("Model2", "doc-002");

		DataServicesRelationshipLink relationshipLink = new DataServicesRelationshipLink(relationshipModelName, null);
		relationshipLink.addRole(new DataServicesRelationshipRole(role1, docRef1, null));
		relationshipLink.addRole(new DataServicesRelationshipRole(role2, docRef2, null));

		LinkDescriptor linkDescriptor = new LinkDescriptor(
			relationshipModelName,
			List.of(
				new RelationshipRoleSpec(role1, docRef1),
				new RelationshipRoleSpec(role2, docRef2)
			)
		);

		// When / Then: no exception is thrown
		validationSupport.validateLink(relationshipLink, linkDescriptor);
	}

	/**
	 * Verifies that RelationshipModelMismatchException is thrown when relationship models don't match.
	 */
	@Test(expectedExceptions = RelationshipModelMismatchException.class, description = "Should throw RelationshipModelMismatchException when validateLink is given different relationship model")
	public void shouldThrowRelationshipModelMismatchExceptionWhenValidateLinkGivenDifferentRelationshipModel() {
		// Given
		DataServicesRelationshipLink relationshipLink = new DataServicesRelationshipLink("model1", null);
		relationshipLink.addRole(new DataServicesRelationshipRole("role1", new DocumentReference("Model1", "doc-001"), null));
		relationshipLink.addRole(new DataServicesRelationshipRole("role2", new DocumentReference("Model2", "doc-002"), null));

		LinkDescriptor linkDescriptor = new LinkDescriptor(
			"differentModel",
			List.of(
				new RelationshipRoleSpec("role1", new DocumentReference("Model1", "doc-001")),
				new RelationshipRoleSpec("role2", new DocumentReference("Model2", "doc-002"))
			)
		);

		// When / Then
		validationSupport.validateLink(relationshipLink, linkDescriptor);
	}

	/**
	 * Verifies that RelationshipRoleMismatchException is thrown when a role is not present in the link.
	 */
	@Test(expectedExceptions = RelationshipRoleMismatchException.class, description = "Should throw RelationshipRoleMismatchException when validateLink is given a role not present in link")
	public void shouldThrowRelationshipRoleMismatchExceptionWhenValidateLinkGivenRoleNotPresentInLink() {
		// Given
		String relationshipModelName = "testModel";
		DataServicesRelationshipLink relationshipLink = new DataServicesRelationshipLink(relationshipModelName, null);
		relationshipLink.addRole(new DataServicesRelationshipRole("role1", new DocumentReference("Model1", "doc-001"), null));
		relationshipLink.addRole(new DataServicesRelationshipRole("role2", new DocumentReference("Model2", "doc-002"), null));

		LinkDescriptor linkDescriptor = new LinkDescriptor(
			relationshipModelName,
			List.of(
				new RelationshipRoleSpec("role1", new DocumentReference("Model1", "doc-001")),
				new RelationshipRoleSpec("differentRole", new DocumentReference("Model2", "doc-002"))
			)
		);

		// When / Then
		validationSupport.validateLink(relationshipLink, linkDescriptor);
	}

	/**
	 * Verifies that validateLinkDocument does not throw for a blank document when the model has no link document model.
	 */
	@Test(enabled = true, description = "Should not throw when validateLinkDocument is given a blank document for a model without link document model")
	public void shouldNotThrowWhenValidateLinkDocumentGivenBlankDocumentForModelWithoutLinkDocumentModel() {
		// Given
		RelationshipModelContent content = new RelationshipModelContent();
		Header header = mock(Header.class);
		lenient().when(header.getId()).thenReturn("testRelationshipModel");
		RelationshipModel model = new RelationshipModel(header, content);

		// When
		validationSupport.validateLinkDocument(null, model);

		// Then: no exception is thrown
	}

	/**
	 * Verifies that RelationshipLinkDocumentMissingException is thrown for a blank document when the model requires one.
	 */
	@Test(enabled = true, expectedExceptions = RelationshipLinkDocumentMissingException.class, description = "Should throw RelationshipLinkDocumentMissingException when validateLinkDocument is given a blank document for a model requiring one")
	public void shouldThrowRelationshipLinkDocumentMissingExceptionWhenValidateLinkDocumentGivenBlankDocumentForModelRequiringOne() {
		// Given
		RelationshipModelContent content = new RelationshipModelContent();
		content.setLinkDocumentModel("LinkDocumentModel");
		Header header = mock(Header.class);
		lenient().when(header.getId()).thenReturn("testRelationshipModel");
		RelationshipModel model = new RelationshipModel(header, content);

		// When / Then
		validationSupport.validateLinkDocument(null, model);
	}

	private RelationshipModel createMockRelationshipModel(
		String relationshipModelName,
		String role1,
		String model1,
		String role2,
		String model2) {
		Header header = mock(Header.class);
		lenient().when(header.getId()).thenReturn(relationshipModelName);

		RelationshipModelContent content = new RelationshipModelContent();
		EntityCharacteristics characteristics1 = new EntityCharacteristics();
		characteristics1.setRole(role1);
		characteristics1.setDocumentModel(model1);

		EntityCharacteristics characteristics2 = new EntityCharacteristics();
		characteristics2.setRole(role2);
		characteristics2.setDocumentModel(model2);

		content.setEntityCharacteristics(List.of(characteristics1, characteristics2));

		return new RelationshipModel(header, content);
	}
}
