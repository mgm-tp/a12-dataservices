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
package com.mgmtp.a12.dataservices.relationship.operation;

import java.io.StringWriter;
import java.util.List;

import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import tools.jackson.databind.JsonNode;
import com.mgmtp.a12.dataservices.common.exception.NotFoundException;
import com.mgmtp.a12.dataservices.constants.DocumentModelConstants.FieldConstants;
import com.mgmtp.a12.dataservices.constants.RelationshipModelConstants;
import com.mgmtp.a12.dataservices.constants.RelationshipModelConstants.RoleConstants;
import com.mgmtp.a12.dataservices.document.DataServicesDocument;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.DocumentService;
import com.mgmtp.a12.dataservices.exception.ExceptionKeys;
import com.mgmtp.a12.dataservices.relationship.OffsetBasedPageRequest;
import com.mgmtp.a12.dataservices.relationship.RelationshipLink;
import com.mgmtp.a12.dataservices.relationship.operation.internal.ReplaceLinkDocumentOperation;
import com.mgmtp.a12.dataservices.relationship.persistence.RelationshipLinkRepository;
import com.mgmtp.a12.dataservices.relationship.spec.LinkDescriptor;
import com.mgmtp.a12.dataservices.relationship.spec.RelationshipLinkSpec;
import com.mgmtp.a12.dataservices.relationship.spec.RelationshipRoleSpec;

/**
 * Integration tests of the `REPLACE_LINK_DOCUMENT` operation, the successor of the legacy `MODIFY_LINK` operation.
 */
public class ReplaceLinkDocumentOperationIT extends AbstractListITBase {

	@Autowired private ReplaceLinkDocumentOperation replaceLinkDocumentOperation;
	@Autowired private RelationshipLinkRepository relationshipLinkRepository;
	@Autowired private DocumentService documentService;

	@DataProvider(name = "provideReplaceDataForSuccessTest")
	public Object[][] provideReplaceDataForSuccessTest() {
		return new Object[][] {
			{ contractDocRef2, partnerDocRef1, "Constantin" },
			{ contractDocRef2, partnerDocRef2, "Michael" }
		};
	}

	@Test(dataProvider = "provideReplaceDataForSuccessTest", description = "Should replace the link document when the link exists")
	public void shouldReplaceLinkDocumentWhenLinkExists(DocumentReference contractDocRef, DocumentReference partnerDocRef, String coInsuredName) {
		JsonNode linkDocument = createLinkDocument(coInsuredName);
		replaceLinkDocumentOperation.rpc(createReplaceLinkDocumentParameter(contractDocRef, partnerDocRef), linkDocument);
		checkIfEntityWasUpdated(contractDocRef, partnerDocRef, coInsuredName);
	}

	protected RelationshipLinkSpec createReplaceLinkDocumentParameter(DocumentReference docRef1, DocumentReference docRef2) {
		List<? extends RelationshipLink> byEntities = findLinks(docRef1, docRef2);
		LinkDescriptor linkDescriptor = LinkDescriptor.builder()
			.relationshipModel(RelationshipModelConstants.CONTRACT_COINSURED_BUSINESS_PARTNER_MODEL)
			.sourceRole(new RelationshipRoleSpec(RoleConstants.CONTRACT_ROLE, docRef1))
			.targetRole(new RelationshipRoleSpec(RoleConstants.PARTNER_ROLE, docRef2))
			.build();
		return RelationshipLinkSpec.builder().linkDescriptor(linkDescriptor).id(byEntities.getFirst().getId().toString()).build();
	}

	private void checkIfEntityWasUpdated(DocumentReference docRef1, DocumentReference docRef2, String expectedValue) {
		List<? extends RelationshipLink> entities = findLinks(docRef1, docRef2);
		StringWriter sw = new StringWriter();
		DataServicesDocument document = documentService.load(entities.getFirst().getLinkDocumentDocRef())
			.orElseThrow(() -> new NotFoundException(ExceptionKeys.DOCUMENT_NOT_FOUND_ERROR_KEY, "Document [%s] not found".formatted(entities.getFirst().getLinkDocumentDocRef())));
		documentSupport.convertDocumentToJSON(document.getKernelDocument(), sw);

		JSONObject coInsuredRoot = new JSONObject(sw.toString()).getJSONObject(FieldConstants.CO_INSURED_ADDITIONAL_FIELDS_ROOT);
		Assert.assertEquals(coInsuredRoot.getString("Name"), expectedValue);
		Assert.assertEquals(coInsuredRoot.getString("ID"), "0000-0000-0000-0000");
	}

	private List<? extends RelationshipLink> findLinks(DocumentReference docRef1, DocumentReference docRef2) {
		return relationshipLinkRepository.findByRelationshipModelNameAndSourceAndTarget(
			RelationshipModelConstants.CONTRACT_COINSURED_BUSINESS_PARTNER_MODEL,
			RoleConstants.CONTRACT_ROLE,
			docRef1,
			RoleConstants.PARTNER_ROLE,
			docRef2,
			OffsetBasedPageRequest.unpaged()
		).getContent();
	}

}
