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
package com.mgmtp.a12.dataservices.client.rpc;

import java.util.List;

import org.skyscreamer.jsonassert.JSONAssert;
import org.testng.Assert;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.client.AbstractSpringContextIT;
import com.mgmtp.a12.dataservices.client.rpc.internal.JsonRpc2RequestBuilder;
import com.mgmtp.a12.dataservices.document.operation.CoreOperationConstants;
import com.mgmtp.a12.dataservices.rpc.JsonRpc2Response;

import tools.jackson.databind.JsonNode;

public class JsonRpc2ClientDocumentIT extends AbstractSpringContextIT {

	private static final String INSURANCE_CLAIM_SUPER_MODEL_NAME = "InsuranceClaimSuper";
	private static final String INSURANCE_CLAIM_SUPER_MODEL_FILE = "models/document/InsuranceClaimSuper.json";
	private static final String PROPERTY_CLAIM_MODEL_NAME = "PropertyClaim";
	private static final String PROPERTY_CLAIM_MODEL_FILE = "models/document/PropertyClaim.json";

	@BeforeMethod public void setUp() {
		createModelFromFile(CONTRACT_MODEL_FILE);
	}

	@AfterMethod public void cleanUp() {
		cleanUpByDocumentModel(CONTRACT_MODEL_NAME);
	}

	@Test public void createDocumentTest() {
		String documentFileContent = readFile(CONTRACT_DOCUMENT);
		JsonRpc2RequestBuilder rpcRequest = requestBuilderFactory.newJsonRpc2RequestBuilder();

		rpcRequest
			.addMethodCall(CoreOperationConstants.ADD_DOCUMENT_OPERATION)
			.id("AddDocument")
			.putParameter("documentModelName", CONTRACT_MODEL_NAME)
			.putParameter("locale", "en")
			.putParameter("document", objectMapper.readTree(documentFileContent));

		rpcRequest
			.addMethodCall(CoreOperationConstants.GET_DOCUMENT_OPERATION)
			.id("GetDocument")
			.putParameter("docRef", "#{#AddDocument.metadata.docRef}");

		List<JsonRpc2Response> responseList = rpcOperationsClient.invoke(rpcRequest.build());

		responseList.forEach(res -> {
			Assert.assertNull(res.getError(), "Response [%s] should not contain error".formatted(res.getId()));
			Assert.assertNotNull(res.getResult(), "Response [%s] should contain result".formatted(res.getId()));
		});

		responseList.stream().filter(e -> "GetDocument".equals(e.getId())).findFirst().ifPresent(e -> {
			JSONAssert.assertEquals(documentFileContent, e.getResult().get("document").toPrettyString(), false);
		});
	}

	@Test(description = "Should pass extraDetails with constraintName and modelName to the client when a unique constraint is violated")
	public void extraDetailsPropagatedOnUniqueConstraintViolationTest() {
		createModelFromFile(INSURANCE_CLAIM_SUPER_MODEL_FILE);
		createModelFromFile(PROPERTY_CLAIM_MODEL_FILE);

		try {
			JsonNode claimDocument = objectMapper.readTree(
				"""
				{"InsuranceClaimRoot":{
					"ClaimDetails":{"ClaimNumber":"CLAIM-UNIQUE-001"},
					"PolicyInfo":{"PolicyHolderId":"PH-001"},
					"PropertyDetails":{"PropertyAddress":"123 Main St"}
				}}
				""");

			JsonRpc2RequestBuilder firstAddDocument = requestBuilderFactory.newJsonRpc2RequestBuilder();
			firstAddDocument
				.addMethodCall(CoreOperationConstants.ADD_DOCUMENT_OPERATION)
				.id("AddDocument")
				.putParameter("documentModelName", PROPERTY_CLAIM_MODEL_NAME)
				.putParameter("document", claimDocument);
			List<JsonRpc2Response> firstResponseList = rpcOperationsClient.invoke(firstAddDocument.build());
			Assert.assertTrue(firstResponseList.getFirst().isSuccess(), "First ADD_DOCUMENT must succeed");

			JsonRpc2RequestBuilder secondAddDocument = requestBuilderFactory.newJsonRpc2RequestBuilder();
			secondAddDocument
				.addMethodCall(CoreOperationConstants.ADD_DOCUMENT_OPERATION)
				.id("AddDocument")
				.putParameter("documentModelName", PROPERTY_CLAIM_MODEL_NAME)
				.putParameter("document", claimDocument);
			List<JsonRpc2Response> secondResponseList = rpcOperationsClient.invoke(secondAddDocument.build());

			JsonRpc2Response secondResponse = secondResponseList.getFirst();
			Assert.assertFalse(secondResponse.isSuccess(), "Second ADD_DOCUMENT with duplicate ClaimNumber must fail");

			JsonNode extraDetails = secondResponse.getError().getData().at("/extraDetails");
			Assert.assertFalse(extraDetails.isMissingNode(), "extraDetails should be present in the client-received error data");
			Assert.assertEquals(extraDetails.path("constraintName").asText(), "uniqueByClaimNumber");
			Assert.assertEquals(extraDetails.path("modelName").asText(), INSURANCE_CLAIM_SUPER_MODEL_NAME);
		} finally {
			cleanUpByDocumentModel(PROPERTY_CLAIM_MODEL_NAME);
			modelsClient.deleteModel(INSURANCE_CLAIM_SUPER_MODEL_NAME);
		}
	}
}
