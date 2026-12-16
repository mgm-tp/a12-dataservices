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

import java.util.Optional;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.Spy;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.AbstractDataServicesCoreTest;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.persistence.internal.AggregatedDocumentRepository;
import com.mgmtp.a12.dataservices.model.internal.DefaultModelTypeService;
import com.mgmtp.a12.dataservices.model.persistence.IModelLoader;
import com.mgmtp.a12.dataservices.relationship.RelationshipLink;
import com.mgmtp.a12.dataservices.relationship.exception.RelationshipLinkDocumentMissingException;
import com.mgmtp.a12.dataservices.relationship.exception.RelationshipLinkDocumentNotAllowedException;
import com.mgmtp.a12.dataservices.relationship.model.RelationshipModel;
import com.mgmtp.a12.dataservices.relationship.model.RelationshipModelContent;
import com.mgmtp.a12.dataservices.relationship.persistence.RelationshipLinkRepository;
import com.mgmtp.a12.dataservices.relationship.spec.LinkDescriptor;
import com.mgmtp.a12.dataservices.relationship.spec.RelationshipRoleSpec;
import com.mgmtp.a12.dataservices.relationship.validation.RelationshipValidationSupport;

import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.testng.Assert.assertThrows;

public class DefaultRelationshipLinkServiceSimplificationTest extends AbstractDataServicesCoreTest {

	private static final String LINK_ID = "link-123";
	private static final String REL_MODEL_NAME = "testRelModel";

	private @Mock RelationshipLinkRepository repository;

	/**
	 * A real validation support instance is required because the assertions below expect the exceptions it throws.
	 * Its collaborators are mocked since none of them is touched by the validation methods used here.
	 */
	@SuppressWarnings("unchecked")
	private @Spy RelationshipValidationSupport relationshipValidationSupport = new DefaultRelationshipValidationSupport(
		mock(IModelLoader.class), mock(AggregatedDocumentRepository.class), mock(DefaultModelTypeService.class));

	private @InjectMocks DefaultRelationshipLinkService defaultRelationshipLinkService;

	@BeforeMethod
	public void setUp() {
		Mockito.reset(repository, relationshipModelLoader);
	}

	@Test(description = "Should throw RelationshipLinkDocumentNotAllowedException when a link document is provided but the model does not allow link documents")
	public void shouldFailWhenLinkDocumentIsProvidedButModelDoesNotAllowIt() {
		RelationshipModel model = new RelationshipModel();
		model.setContent(new RelationshipModelContent());
		LinkDescriptor descriptor = buildLinkDescriptor();

		doReturn(model).when(relationshipModelLoader).loadModel(REL_MODEL_NAME);
		doReturn(Optional.of(buildMatchingLink())).when(repository).findById(LINK_ID);

		assertThrows(RelationshipLinkDocumentNotAllowedException.class, () ->
			defaultRelationshipLinkService.replaceLinkDocument(LINK_ID, descriptor, "some-document-content")
		);
	}

	@Test(description = "Should throw RelationshipLinkDocumentMissingException when the model requires a link document but none is provided")
	public void shouldFailWhenLinkDocumentIsRequiredButNotProvided() {
		RelationshipModel model = new RelationshipModel();
		RelationshipModelContent content = new RelationshipModelContent();
		content.setLinkDocumentModel("SomeLinkDocumentModel");
		model.setContent(content);
		LinkDescriptor descriptor = buildLinkDescriptor();

		doReturn(model).when(relationshipModelLoader).loadModel(REL_MODEL_NAME);
		doReturn(Optional.of(buildMatchingLink())).when(repository).findById(LINK_ID);

		assertThrows(RelationshipLinkDocumentMissingException.class, () ->
			defaultRelationshipLinkService.replaceLinkDocument(LINK_ID, descriptor, null)
		);
	}

	private LinkDescriptor buildLinkDescriptor() {
		RelationshipRoleSpec source = new RelationshipRoleSpec("source", new DocumentReference("ModelA", "docA"));
		RelationshipRoleSpec target = new RelationshipRoleSpec("target", new DocumentReference("ModelB", "docB"));
		return new LinkDescriptor(REL_MODEL_NAME, source, target);
	}

	private RelationshipLink buildMatchingLink() {
		DataServicesRelationshipLink link = new DataServicesRelationshipLink(REL_MODEL_NAME);
		link.setId(LINK_ID);
		link.addRole(new DataServicesRelationshipRole("source", new DocumentReference("ModelA", "docA"), "0"));
		link.addRole(new DataServicesRelationshipRole("target", new DocumentReference("ModelB", "docB"), "0"));
		return link;
	}
}
