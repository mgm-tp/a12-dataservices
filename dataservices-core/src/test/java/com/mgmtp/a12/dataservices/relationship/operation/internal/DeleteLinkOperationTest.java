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
package com.mgmtp.a12.dataservices.relationship.operation.internal;

import java.util.List;

import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.testng.MockitoTestNGListener;
import org.testng.annotations.Listeners;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.common.anonymizing.Anonymizer;
import com.mgmtp.a12.dataservices.common.exception.NotFoundException;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.relationship.RelationshipLink;
import com.mgmtp.a12.dataservices.relationship.RelationshipLinkService;
import com.mgmtp.a12.dataservices.relationship.exception.RelationshipInvalidLinkException;
import com.mgmtp.a12.dataservices.relationship.exception.RelationshipValidationException;
import com.mgmtp.a12.dataservices.relationship.internal.DataServicesRelationshipLink;
import com.mgmtp.a12.dataservices.relationship.spec.LinkDescriptor;
import com.mgmtp.a12.dataservices.relationship.spec.RelationshipLinkSpec;
import com.mgmtp.a12.dataservices.relationship.spec.RelationshipRoleSpec;
import com.mgmtp.a12.dataservices.relationship.validation.RelationshipValidationSupport;
import com.mgmtp.a12.dataservices.rpc.RpcException;

import static org.testng.Assert.assertTrue;
import static org.testng.Assert.fail;

/**
 * Unit tests for {@link DeleteLinkOperation}.
 */
@Listeners(MockitoTestNGListener.class)
public class DeleteLinkOperationTest {

	private @Mock RelationshipLinkService relationshipLinkService;
	private @Mock Anonymizer anonymizer;
	private @Mock RelationshipValidationSupport relationshipValidationSupport;

	private @InjectMocks DeleteLinkOperation deleteLinkOperation;

	private RelationshipLinkSpec mockRelationshipLinkSpec(String id) {
		LinkDescriptor linkDescriptor = new LinkDescriptor(
			"testRelationshipModel",
			List.of(
				new RelationshipRoleSpec("sourceRole", new DocumentReference("Policy", "doc-001")),
				new RelationshipRoleSpec("targetRole", new DocumentReference("Insured", "doc-002"))
			)
		);
		return new RelationshipLinkSpec(linkDescriptor, id);
	}

	private RelationshipLink mockRelationshipLink(String id) {
		DataServicesRelationshipLink link = new DataServicesRelationshipLink("testRelationshipModel", null);
		link.setId(id);
		return link;
	}

	/**
	 * Verifies that the injected RelationshipValidationSupport is invoked before the link is deleted.
	 */
	@Test(enabled = true, description = "Should invoke the injected RelationshipValidationSupport before deleting the link")
	public void shouldInvokeInjectedValidationSupportBeforeDeletingLink() {
		// Given
		RelationshipLinkSpec relationshipLinkSpec = mockRelationshipLinkSpec("link-id");
		RelationshipLink linkToDelete = mockRelationshipLink("link-id");

		Mockito.when(relationshipLinkService.load("link-id")).thenReturn(linkToDelete);

		// When
		deleteLinkOperation.rpc(relationshipLinkSpec);

		// Then
		InOrder inOrder = Mockito.inOrder(relationshipValidationSupport, relationshipLinkService);
		inOrder.verify(relationshipValidationSupport).validateLinkCharacteristic(relationshipLinkSpec.getLinkDescriptor());
		inOrder.verify(relationshipValidationSupport).validateLink(linkToDelete, relationshipLinkSpec.getLinkDescriptor());
		inOrder.verify(relationshipLinkService).delete("link-id");
	}

	/**
	 * Verifies that validation and delete are skipped when the link to delete is not found (idempotent-delete behavior).
	 */
	@Test(enabled = true, description = "Should not invoke validation or delete when the link is not found")
	public void shouldNotInvokeValidationOrDeleteWhenLinkNotFound() {
		// Given
		RelationshipLinkSpec relationshipLinkSpec = mockRelationshipLinkSpec("missing-link-id");

		Mockito.when(relationshipLinkService.load("missing-link-id"))
			.thenThrow(new NotFoundException("relationshipLinkNotFound", "Relationship link not found"));

		// When
		deleteLinkOperation.rpc(relationshipLinkSpec);

		// Then
		Mockito.verifyNoInteractions(relationshipValidationSupport);
		Mockito.verify(relationshipLinkService, Mockito.never()).delete(Mockito.any());
	}

	/**
	 * Verifies that an exception thrown by the injected RelationshipValidationSupport propagates and that the link is not deleted.
	 */
	@Test(enabled = true, description = "Should propagate the exception and not delete the link when the injected RelationshipValidationSupport rejects the link")
	public void shouldPropagateExceptionAndNotDeleteWhenInjectedValidationSupportRejectsLink() {
		// Given
		RelationshipLinkSpec relationshipLinkSpec = mockRelationshipLinkSpec("link-id");
		RelationshipLink linkToDelete = mockRelationshipLink("link-id");

		Mockito.when(relationshipLinkService.load("link-id")).thenReturn(linkToDelete);
		Mockito.doThrow(new RelationshipInvalidLinkException(1))
			.when(relationshipValidationSupport).validateLinkCharacteristic(relationshipLinkSpec.getLinkDescriptor());

		// When / Then
		try {
			deleteLinkOperation.rpc(relationshipLinkSpec);
			fail("Expected an RpcException to be thrown");
		} catch (RpcException e) {
			// expected
		}

		Mockito.verify(relationshipLinkService, Mockito.never()).delete(Mockito.any());
	}

	/**
	 * Verifies that a request with only a link id passes the missing link descriptor to the validation support and does not delete the link
	 * when the validation support rejects it.
	 */
	@Test(description = "Should pass the missing link descriptor to the validation support and not delete the link when the validation support rejects it")
	public void shouldNotDeleteLinkWhenValidationSupportRejectsMissingLinkDescriptor() {
		// Given
		RelationshipLinkSpec relationshipLinkSpec = new RelationshipLinkSpec(null, "link-id");
		RelationshipLink linkToDelete = mockRelationshipLink("link-id");

		Mockito.when(relationshipLinkService.load("link-id")).thenReturn(linkToDelete);
		Mockito.doThrow(new RelationshipValidationException("error.link_validation", "Missing Link Descriptor", "The link descriptor is required."))
			.when(relationshipValidationSupport).validateLinkCharacteristic(null);

		// When / Then
		try {
			deleteLinkOperation.rpc(relationshipLinkSpec);
			fail("Expected an RpcException to be thrown");
		} catch (RpcException e) {
			assertTrue(e.getOperationError().getLongMessage().getDefaultMessage().contains("link descriptor"));
		}

		Mockito.verify(relationshipLinkService, Mockito.never()).delete(Mockito.any());
	}
}
