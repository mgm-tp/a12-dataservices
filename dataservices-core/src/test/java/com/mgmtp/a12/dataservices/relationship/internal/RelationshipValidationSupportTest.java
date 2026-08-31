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

import com.mgmtp.a12.dataservices.common.exception.NotFoundException;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.persistence.internal.AggregatedDocumentRepository;
import com.mgmtp.a12.dataservices.model.internal.DefaultModelTypeService;
import com.mgmtp.a12.dataservices.model.persistence.IModelLoader;
import com.mgmtp.a12.dataservices.relationship.exception.RelationshipRoleDocumentNotFoundException;
import com.mgmtp.a12.dataservices.relationship.model.EntityCharacteristics;
import com.mgmtp.a12.dataservices.relationship.model.RelationshipModel;
import com.mgmtp.a12.dataservices.relationship.model.RelationshipModelContent;
import com.mgmtp.a12.dataservices.relationship.spec.LinkDescriptor;
import com.mgmtp.a12.dataservices.relationship.spec.RelationshipRoleSpec;
import com.mgmtp.a12.model.header.Header;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.testng.Assert.fail;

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

		EntityCharacteristics sourceChar = new EntityCharacteristics();
		sourceChar.setRole(sourceRole);
		sourceChar.setDocumentModel(sourceModelName);

		EntityCharacteristics targetChar = new EntityCharacteristics();
		targetChar.setRole(targetRole);
		targetChar.setDocumentModel(targetModelName);

		RelationshipModelContent content = new RelationshipModelContent();
		content.setEntityCharacteristics(List.of(sourceChar, targetChar));

		Header header = mock(Header.class);
		when(header.getId()).thenReturn(relationshipModelName);

		RelationshipModel model = new RelationshipModel(header, content);
		when(modelLoader.loadModel(relationshipModelName)).thenReturn(model);
		when(aggregatedDocumentRepository.existsByDocumentReference(sourceDocRef)).thenReturn(true);
		when(aggregatedDocumentRepository.existsByDocumentReference(targetDocRef)).thenReturn(true);
		when(modelTypeService.findModelNameAndAllSubtypes(sourceModelName)).thenReturn(Set.of(sourceModelName));
		when(modelTypeService.findModelNameAndAllSubtypes(targetModelName)).thenReturn(Set.of(targetModelName));

		// When
		validationSupport.validateLink(linkDescriptor, null);

		// Then
		verify(aggregatedDocumentRepository, times(2)).existsByDocumentReference(any());
		verify(aggregatedDocumentRepository, never()).getByDocumentReference(any());
	}

	/**
	 * Tests that RelationshipRoleDocumentNotFoundException is thrown when the role document does not exist.
	 */
	@Test(description = "Should throw RelationshipRoleDocumentNotFoundException when role document does not exist")
	public void shouldThrowRoleDocumentNotFoundExceptionWhenDocumentDoesNotExist() {
		// Given
		String relationshipModelName = "testRelationshipModel";
		String sourceRole = "policyRole";
		String targetRole = "insuredRole";
		DocumentReference sourceDocRef = new DocumentReference("Policy", "doc-001");
		DocumentReference targetDocRef = new DocumentReference("Insured", "doc-002");

		LinkDescriptor linkDescriptor = new LinkDescriptor(
			relationshipModelName,
			List.of(
				new RelationshipRoleSpec(sourceRole, sourceDocRef),
				new RelationshipRoleSpec(targetRole, targetDocRef)
			)
		);

		EntityCharacteristics sourceChar = new EntityCharacteristics();
		sourceChar.setRole(sourceRole);
		sourceChar.setDocumentModel("Policy");

		EntityCharacteristics targetChar = new EntityCharacteristics();
		targetChar.setRole(targetRole);
		targetChar.setDocumentModel("Insured");

		RelationshipModelContent content = new RelationshipModelContent();
		content.setEntityCharacteristics(List.of(sourceChar, targetChar));

		Header header = mock(Header.class);
		when(header.getId()).thenReturn(relationshipModelName);

		RelationshipModel model = new RelationshipModel(header, content);
		when(modelLoader.loadModel(relationshipModelName)).thenReturn(model);
		when(aggregatedDocumentRepository.existsByDocumentReference(sourceDocRef)).thenReturn(false);

		// When / Then
		try {
			validationSupport.validateLink(linkDescriptor, null);
			fail("Expected RelationshipRoleDocumentNotFoundException to be thrown");
		} catch (RelationshipRoleDocumentNotFoundException e) {
			// expected
		}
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
		String linkDocModelName = "LinkDocument";
		DocumentReference sourceDocRef = new DocumentReference(sourceModelName, "doc-001");
		DocumentReference targetDocRef = new DocumentReference(targetModelName, "doc-002");
		DocumentReference linkDocRef = new DocumentReference(linkDocModelName, "link-001");

		LinkDescriptor linkDescriptor = new LinkDescriptor(
			relationshipModelName,
			List.of(
				new RelationshipRoleSpec(sourceRole, sourceDocRef),
				new RelationshipRoleSpec(targetRole, targetDocRef)
			)
		);

		EntityCharacteristics sourceChar = new EntityCharacteristics();
		sourceChar.setRole(sourceRole);
		sourceChar.setDocumentModel(sourceModelName);

		EntityCharacteristics targetChar = new EntityCharacteristics();
		targetChar.setRole(targetRole);
		targetChar.setDocumentModel(targetModelName);

		RelationshipModelContent content = new RelationshipModelContent();
		content.setEntityCharacteristics(List.of(sourceChar, targetChar));
		content.setLinkDocumentModel(linkDocModelName);

		Header header = mock(Header.class);
		when(header.getId()).thenReturn(relationshipModelName);

		RelationshipModel model = new RelationshipModel(header, content);
		when(modelLoader.loadModel(relationshipModelName)).thenReturn(model);
		when(aggregatedDocumentRepository.existsByDocumentReference(sourceDocRef)).thenReturn(true);
		when(aggregatedDocumentRepository.existsByDocumentReference(targetDocRef)).thenReturn(true);
		when(aggregatedDocumentRepository.existsByDocumentReference(linkDocRef)).thenReturn(true);
		when(modelTypeService.findModelNameAndAllSubtypes(sourceModelName)).thenReturn(Set.of(sourceModelName));
		when(modelTypeService.findModelNameAndAllSubtypes(targetModelName)).thenReturn(Set.of(targetModelName));

		// When
		validationSupport.validateLink(linkDescriptor, linkDocRef);

		// Then
		verify(aggregatedDocumentRepository, times(3)).existsByDocumentReference(any());
		verify(aggregatedDocumentRepository, never()).getByDocumentReference(any());
	}

	/**
	 * Tests that NotFoundException is thrown when the link document does not exist.
	 */
	@Test(description = "Should throw NotFoundException when link document does not exist")
	public void shouldThrowNotFoundExceptionWhenLinkDocumentDoesNotExist() {
		// Given
		String relationshipModelName = "testRelationshipModel";
		String sourceRole = "policyRole";
		String targetRole = "insuredRole";
		String sourceModelName = "Policy";
		String targetModelName = "Insured";
		String linkDocModelName = "LinkDocument";
		DocumentReference sourceDocRef = new DocumentReference(sourceModelName, "doc-001");
		DocumentReference targetDocRef = new DocumentReference(targetModelName, "doc-002");
		DocumentReference linkDocRef = new DocumentReference(linkDocModelName, "link-001");

		LinkDescriptor linkDescriptor = new LinkDescriptor(
			relationshipModelName,
			List.of(
				new RelationshipRoleSpec(sourceRole, sourceDocRef),
				new RelationshipRoleSpec(targetRole, targetDocRef)
			)
		);

		EntityCharacteristics sourceChar = new EntityCharacteristics();
		sourceChar.setRole(sourceRole);
		sourceChar.setDocumentModel(sourceModelName);

		EntityCharacteristics targetChar = new EntityCharacteristics();
		targetChar.setRole(targetRole);
		targetChar.setDocumentModel(targetModelName);

		RelationshipModelContent content = new RelationshipModelContent();
		content.setEntityCharacteristics(List.of(sourceChar, targetChar));
		content.setLinkDocumentModel(linkDocModelName);

		Header header = mock(Header.class);
		when(header.getId()).thenReturn(relationshipModelName);

		RelationshipModel model = new RelationshipModel(header, content);
		when(modelLoader.loadModel(relationshipModelName)).thenReturn(model);
		when(aggregatedDocumentRepository.existsByDocumentReference(sourceDocRef)).thenReturn(true);
		when(aggregatedDocumentRepository.existsByDocumentReference(targetDocRef)).thenReturn(true);
		when(aggregatedDocumentRepository.existsByDocumentReference(linkDocRef)).thenReturn(false);
		when(modelTypeService.findModelNameAndAllSubtypes(sourceModelName)).thenReturn(Set.of(sourceModelName));
		when(modelTypeService.findModelNameAndAllSubtypes(targetModelName)).thenReturn(Set.of(targetModelName));

		// When / Then
		try {
			validationSupport.validateLink(linkDescriptor, linkDocRef);
			fail("Expected NotFoundException to be thrown");
		} catch (NotFoundException e) {
			// expected
		}
	}
}
