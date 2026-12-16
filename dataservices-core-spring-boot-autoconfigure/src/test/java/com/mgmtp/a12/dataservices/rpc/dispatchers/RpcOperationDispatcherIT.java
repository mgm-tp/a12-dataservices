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
package com.mgmtp.a12.dataservices.rpc.dispatchers;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.commons.io.FileUtils;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.testng.Assert;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.LinkTestUtils;
import com.mgmtp.a12.dataservices.constants.DocumentModelConstants;
import com.mgmtp.a12.dataservices.constants.PathConstants;
import com.mgmtp.a12.dataservices.constants.RelationshipModelConstants;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.internal.kernel.KernelDocumentService;
import com.mgmtp.a12.dataservices.document.operation.CoreOperationConstants;
import com.mgmtp.a12.dataservices.document.operation.internal.AddDocumentOperation;
import com.mgmtp.a12.dataservices.document.persistence.DocumentComputationStrategy;
import com.mgmtp.a12.dataservices.document.persistence.DocumentValidationStrategy;
import com.mgmtp.a12.dataservices.exception.ExceptionCodes;
import com.mgmtp.a12.dataservices.exception.ExceptionKeys;
import com.mgmtp.a12.dataservices.exception.ExceptionMessages;
import com.mgmtp.a12.dataservices.relationship.OffsetBasedPageRequest;
import com.mgmtp.a12.dataservices.relationship.operation.internal.AddLinkOperation;
import com.mgmtp.a12.dataservices.relationship.RelationshipLink;
import com.mgmtp.a12.dataservices.relationship.spec.RelationshipLinkSpec;
import com.mgmtp.a12.dataservices.rpc.JsonRpc2Response;
import com.mgmtp.a12.dataservices.rpc.JsonRpc2ResponseError;
import com.mgmtp.a12.dataservices.rpc.OperationError;
import com.mgmtp.a12.kernel.md.document.apiV2.immutable.DocumentV2;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.MissingNode;

import static com.mgmtp.a12.dataservices.rpc.internal.JsonRpcOperationDispatcher.RPC_ERROR_MESSAGE;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.testng.AssertJUnit.assertTrue;

public class RpcOperationDispatcherIT extends AbstractDispatcherClass {

	public static final String SPEL_ALLOWED_FIELD = "spelAllowed";
	public static final String ALLOWED_OPERATIONS_FIELD = "allowedOperations";
	public static final String OPERATIONS_FIELD = "operations";
	public static final String VALIDATION_ENABLED_BY_DEFAULT_FIELD = "validationEnabledByDefault";

	private static final String FIXED_DOCUMENT_ID = "fixed-document-id-1";
	private static final String PROPERTY_CLAIM_MODEL = "PropertyClaim";
	private static final String INSURANCE_CLAIM_SUPER_MODEL_PATH = "/models/document/InsuranceClaimSuper.json";
	private static final String PROPERTY_CLAIM_MODEL_PATH = "/models/document/PropertyClaim.json";

	@Autowired private AddDocumentOperation addDocumentOperation;
	@Autowired private AddLinkOperation addLinkOperation;
	@Autowired private KernelDocumentService kernelDocumentService;

	@BeforeClass
	public void setUpPropertyClaimModel() throws Exception {
		modelsFunctions.createModel(INSURANCE_CLAIM_SUPER_MODEL_PATH);
		modelsFunctions.createModel(PROPERTY_CLAIM_MODEL_PATH);
	}

	@DataProvider
	public static Object[][] docRefs() {
		return new Object[][] {
			{ "#addProductDocument.invalidValuePath" },
			{ "#invalidId.docRef" },
		};
	}

	@DataProvider
	public static Object[][] invalidCharactersInRequest() {
		return new Object[][] {
			{ "NUL char in param", "request-with-docref-containing-NUL-character.txt" },
			{ "NUL char in requestId", "request-with-id-containing-NUL-character.txt" }
		};
	}

	@DataProvider
	public static Object[][] validSpecialCharactersInRequest() {
		return new Object[][] {
			{ "Control char in param", "request-with-docref-containing-control-char-xc0x81.txt" },
			{ "Emoji in param", "request-with-docref-containing-emoji.txt" }
		};
	}

	@Test(dataProvider = "docRefs")
	public void dispatchRpcRequest(String docRef) throws IOException {
		JsonRpc2Response response = dispatchRpcRequestInternal(docRef).get(1);
		Assert.assertFalse(response.isSuccess());
		Assert.assertEquals(createOperationError(response).getShortMessage().getKey(), ExceptionKeys.RPC_OPERATION_ERROR_KEY);
		Assert.assertEquals(createOperationError(response).getShortMessage().getDefaultMessage(), RPC_ERROR_MESSAGE);
		Assert.assertEquals(createOperationError(response).getLongMessage().getDefaultMessage(), "SpEL evaluation error occurred!");
	}

	@Test
	public void validateInvalidPlaceholder() throws IOException {
		JsonRpc2Response response = dispatchRpcRequestInternal("#invalidPlaceholder").get(1);
		Assert.assertFalse(response.isSuccess());
		Assert.assertEquals(createOperationError(response).getShortMessage().getKey(), "rpc.operation.error");
		Assert.assertEquals(createOperationError(response).getShortMessage().getDefaultMessage(), "JSON-RPC Request failed and rollback was performed");
		Assert.assertEquals(createOperationError(response).getLongMessage().getKey(), "error.convert.json");
		Assert.assertEquals(createOperationError(response).getLongMessage().getDefaultMessage(), "Parameter deserialization error occurred!");
	}

	@Test(dataProvider = "invalidCharactersInRequest")
	public void notAllowedCharacters(String description, String fileName) throws IOException {
		ByteArrayOutputStream response = new ByteArrayOutputStream();
		rpcOperationDispatcher.handleRequest(FileUtils.openInputStream(new File("src/test/resources/rpc/dispatcher/" + fileName)), response);
		String output = response.toString();
		assertTrue(output != null && output.contains("NUL character is not allowed in requests"));
	}

	@Test(dataProvider = "validSpecialCharactersInRequest")
	public void allowedSpecialCharacters(String description, String fileName) throws IOException {
		ByteArrayOutputStream response = new ByteArrayOutputStream();
		rpcOperationDispatcher.handleRequest(FileUtils.openInputStream(new File("src/test/resources/rpc/dispatcher/" + fileName)), response);
		String output = response.toString();
		assertTrue(output != null && !output.contains("NUL character is not allowed in requests"));
	}

	@Test
	public void addDocumentAndReferenceItToDelete() throws IOException {
		String request = loadResourceFromClasspathAsString(PathConstants.RPC_PATH + "request_add_and_delete_document.json");
		List<JsonRpc2Response> responses = sendRpcRequest(request);
		JsonNode json = objectMapper.valueToTree(responses);
		assertTrue(json.isArray());
		assertThat(json.get(0).at("/error"), is(MissingNode.getInstance()));
		assertThat(json.get(0).at("/result/docRef").toString(), matchesPattern("\"Product/\\w{8}-\\w{4}-\\w{4}-\\w{4}-\\w{12}\""));
		assertThat(json.get(1).at("/error"), is(MissingNode.getInstance()));
	}

	@Transactional
	@Test public void checkAddLinkAndReferencedDocument() throws IOException {
		List<JsonRpc2Response> dispatcherResults = dispatchRpcRequestInternal("#addProductDocument.metadata.docRef");
		RelationshipLinkSpec link = objectMapper.treeToValue(dispatcherResults.get(1).getResult(), RelationshipLinkSpec.class);

		LinkTestUtils.assertProductCampaignLinkRef(RelationshipModelConstants.PRODUCT_CAMPAIGN_RM, link);
		Assert.assertEquals(link.getLinkDescriptor().getEntities().get(1).getDocRef(), campaign1DocRef);

		DocumentReference resultAddDocument =
			new DocumentReference(new JSONObject(dispatcherResults.getFirst().getResult().toString()).get("docRef").toString());
		List<? extends RelationshipLink> linksOfNewlyCreatedDocument = relationshipLinkRepository.findAllByRoleDocRef(
			List.of(resultAddDocument),
			OffsetBasedPageRequest.firstPage(100, Sort.unsorted())
		).getContent();

		Assert.assertEquals(linksOfNewlyCreatedDocument.size(), 1);

		Assert.assertEquals(linksOfNewlyCreatedDocument.getFirst().getRoles().get(RelationshipModelConstants.RoleConstants.PRODUCT_ROLE).getDocRef(),
			resultAddDocument);
		Assert.assertEquals(linksOfNewlyCreatedDocument.getFirst().getRoles().get(RelationshipModelConstants.RoleConstants.CAMPAIGN_ROLE).getDocRef(),
			campaign1DocRef);
	}

	private List<JsonRpc2Response> dispatchRpcRequestInternal(String replacedValue) throws IOException {
		String request = loadResourceFromClasspathAsString(PathConstants.RPC_PATH + "request_add_link_and_referenced_document.json");
		request = request.formatted("addProductDocument", replacedValue, campaign1DocRef);
		return sendRpcRequest(request);
	}

	@Test
	public void checkSpecificErrorHandling() throws Exception {
		String request = loadResourceFromClasspathAsString(PathConstants.RPC_PATH + "request_bad.json");
		request = request.formatted(product2DocRef.getDocumentId(), campaign1DocRef.getDocumentId(), product2DocRef.getDocumentId());
		JsonRpc2Response response = sendRpcRequest(request).getFirst();
		Assert.assertEquals(response.getError().getCode(), JsonRpc2ResponseError.METHOD_NOT_FOUND);
		Assert.assertEquals(response.getError().getMessage(), "method not found");
	}

	@Test
	public void assertSpelNotFiring() throws IOException {
		runWithFieldOverwritten(SPEL_ALLOWED_FIELD, false, rpcOperationDispatcher, () -> {
			JsonRpc2Response response = dispatchRpcRequestInternal("#addProductDocument.metadata.docRef").get(1);
			Assert.assertFalse(response.isSuccess());
			Assert.assertNotNull(response.getError());
		});
	}

	@Test
	public void assertOperationValidationFires() throws IOException {
		runWithFieldOverwritten(ALLOWED_OPERATIONS_FIELD, Collections.emptySet(), rpcOperationDispatcher, () ->
			runWithFieldOverwritten(OPERATIONS_FIELD, Collections.emptyMap(), rpcOperationDispatcher, () -> {
				List<JsonRpc2Response> responses = dispatchRpcRequestInternal("#addProductDocument.metadata.docRef");
				responses.forEach(e -> {
					Assert.assertFalse(e.isSuccess());
					Assert.assertEquals(e.getError().getMessage(), "method not found");
					Assert.assertEquals(e.getError().getCode(), JsonRpc2ResponseError.METHOD_NOT_FOUND);
				});
			}));
	}

	@Test
	public void assertAllowedOperationGroupAccessDenied() throws IOException {
		runWithFieldOverwritten(ALLOWED_OPERATIONS_FIELD, Set.of(CoreOperationConstants.A12_INTERNAL_OPERATIONS_GROUP), rpcOperationDispatcher,
			() -> runWithFieldOverwritten(OPERATIONS_FIELD, Collections.emptyMap(),
				rpcOperationDispatcher,
				() -> {
					List<JsonRpc2Response> responses = dispatchRpcRequestInternal("#addProductDocument.metadata.docRef");
					responses.forEach(e -> Assert.assertFalse(e.isSuccess()));
				}));
	}

	@Test
	public void assertAllowedOperationGroupAccessAllowed() throws IOException {
		runWithFieldOverwritten(ALLOWED_OPERATIONS_FIELD,
			Set.of(
				CoreOperationConstants.A12_INTERNAL_OPERATIONS_GROUP,
				CoreOperationConstants.DOCUMENT_OPERATIONS_GROUP,
				CoreOperationConstants.LINK_OPERATIONS_GROUP
			),
			rpcOperationDispatcher,
			() -> runWithFieldOverwritten(OPERATIONS_FIELD,
				Map.of(
					CoreOperationConstants.ADD_DOCUMENT_OPERATION, addDocumentOperation,
					CoreOperationConstants.ADD_LINK_OPERATION, addLinkOperation
				),
				rpcOperationDispatcher,
				() -> {
					List<JsonRpc2Response> responses = dispatchRpcRequestInternal("#addProductDocument.metadata.docRef");
					responses.forEach(e -> Assert.assertTrue(e.isSuccess()));
				}));
	}

	// "Product" fields have a minimum length of 3 characters (see DomainProduct.json), so a 2-character
	// value reliably triggers a document validation failure regardless of field requiredness. Document
	// validation is disabled by default for this test module's configuration, so the tests below
	// temporarily re-enable it via kernelDocumentService.
	private static final String TOO_SHORT_PRODUCT_NAME = "ab";

	@DataProvider
	public Object[][] invalidDocumentOperationRequests() {
		return new Object[][] {
			{
				"""
				[{"jsonrpc":"2.0","id":"addDocument","method":"ADD_DOCUMENT","params":{"document":{"Product":{"name":"%s"}},"documentModelName":"%s"}}]
				""".formatted(TOO_SHORT_PRODUCT_NAME, DocumentModelConstants.PRODUCT_MODEL_NAME)
			},
			{
				"""
				[{"jsonrpc":"2.0","id":"modifyDocument","method":"MODIFY_DOCUMENT","params":{"docRef":"%s","document":{"Product":{"name":"%s"}}}}]
				""".formatted(product2DocRef, TOO_SHORT_PRODUCT_NAME)
			},
			{
				"""
				[{"jsonrpc":"2.0","id":"partialModifyDocument","method":"PARTIAL_MODIFY_DOCUMENT","params":{"docRef":"%s","documentPart":[{"path":"/Product/name","value":"%s","repetitions":[1,1]}]}}]
				""".formatted(product2DocRef, TOO_SHORT_PRODUCT_NAME)
			},
		};
	}

	@Test(dataProvider = "invalidDocumentOperationRequests",
		description = "Should include extraDetails.documentValidationResults in error.data when a document operation rejects an invalid document")
	public void shouldIncludeDocumentValidationResultsForInvalidDocument(String request) throws IOException {
		runWithFieldOverwritten(VALIDATION_ENABLED_BY_DEFAULT_FIELD, true, kernelDocumentService, () -> {
			JsonRpc2Response response = sendRpcRequest(request).getFirst();

			Assert.assertFalse(response.isSuccess());
			JsonNode documentValidationResults = response.getError().getData().at("/extraDetails/documentValidationResults");
			Assert.assertFalse(documentValidationResults.isMissingNode());
		});
	}

	@Test(description = "Should serialize documentValidationResults entries with errorFieldPointer and severityType in extraDetails")
	public void shouldSerializeDocumentValidationResultFieldsInExtraDetails() throws IOException {
		runWithFieldOverwritten(VALIDATION_ENABLED_BY_DEFAULT_FIELD, true, kernelDocumentService, () -> {
			String request = """
				[{"jsonrpc":"2.0","id":"addDocument","method":"ADD_DOCUMENT","params":{"document":{"Product":{"name":"%s"}},"documentModelName":"%s"}}]
				""".formatted(TOO_SHORT_PRODUCT_NAME, DocumentModelConstants.PRODUCT_MODEL_NAME);
			JsonRpc2Response response = sendRpcRequest(request).getFirst();

			Assert.assertFalse(response.isSuccess());
			JsonNode results = response.getError().getData().at("/extraDetails/documentValidationResults");
			Assert.assertTrue(results.isArray());
			Assert.assertFalse(results.isEmpty());
			JsonNode first = results.get(0);
			Assert.assertFalse(first.path("errorFieldPointer").isMissingNode(), "errorFieldPointer must be present");
			Assert.assertTrue(first.path("errorFieldPointer").asText().contains("name"), "errorFieldPointer must reference the 'name' field");
			Assert.assertEquals(first.path("severityType").asText(), "ERROR");
		});
	}

	@Test(description = "Should include extraDetails.documentValidationResults in error.data when COPY_DOCUMENT copies an invalid document")
	public void shouldIncludeDocumentValidationResultsForInvalidCopy() throws IOException {
		runWithFieldOverwritten(VALIDATION_ENABLED_BY_DEFAULT_FIELD, true, kernelDocumentService, () -> {
			// COPY_DOCUMENT re-validates the source document, so the source must already be invalid.
			// It is stored bypassing validation (DocumentValidationStrategy.NO_VALIDATION) since every
			// document-modifying RPC operation enforces validation and would otherwise reject it upfront.
			DocumentV2 invalidProduct = documentSupport.convertJSONToDocument(DocumentModelConstants.PRODUCT_MODEL_NAME,
				new StringReader("""
					{"Product":{"name":"%s"}}
					""".formatted(TOO_SHORT_PRODUCT_NAME)));
			DocumentReference invalidProductDocRef = documentService
				.create(invalidProduct, null, DocumentValidationStrategy.NO_VALIDATION, DocumentComputationStrategy.DEFAULT_CONFIGURATION)
				.getMetadata().getDocRef();

			String request = """
				[{"jsonrpc":"2.0","id":"copyDocument","method":"COPY_DOCUMENT","params":{"docRef":"%s"}}]
				""".formatted(invalidProductDocRef);

			JsonRpc2Response response = sendRpcRequest(request).getFirst();

			Assert.assertFalse(response.isSuccess());
			JsonNode documentValidationResults = response.getError().getData().at("/extraDetails/documentValidationResults");
			Assert.assertFalse(documentValidationResults.isMissingNode());
		});
	}

	@Test(description = "Should leave error.data extraDetails absent for a relationship operation that raises no structured exception")
	public void shouldLeaveRelationshipOperationErrorDataUnchanged() throws IOException {
		JsonRpc2Response response = dispatchRpcRequestInternal("#invalidId.docRef").get(1);

		Assert.assertFalse(response.isSuccess());
		Assert.assertTrue(response.getError().getData().at("/extraDetails").isMissingNode());
	}

	@Test(description = "Should not include extraDetails when an InvalidInputException is raised via RPC")
	public void shouldOmitExtraDetailsForInvalidInputException() throws IOException {
		JsonRpc2Response response = dispatchRpcRequestInternal("#addProductDocument.invalidValuePath").get(1);

		Assert.assertFalse(response.isSuccess());
		Assert.assertTrue(response.getError().getData().at("/extraDetails").isMissingNode());
	}

	@Test(description = "Should include extraDetails with constraintName and modelName when a unique constraint is violated via RPC")
	public void shouldIncludeUniqueConstraintDetailsInExtraDetails() throws IOException {
		String request = """
			[{"jsonrpc":"2.0","id":"addDocument","method":"ADD_DOCUMENT","params":{
				"document":{"InsuranceClaimRoot":{"ClaimDetails":{"ClaimNumber":"CLAIM-UNIQUE-001"}}},
				"documentModelName":"%s"
			}}]
			""".formatted(PROPERTY_CLAIM_MODEL);

		JsonRpc2Response firstResponse = sendRpcRequest(request).getFirst();
		Assert.assertTrue(firstResponse.isSuccess(), "First ADD_DOCUMENT must succeed");

		JsonRpc2Response secondResponse = sendRpcRequest(request).getFirst();
		Assert.assertFalse(secondResponse.isSuccess());
		JsonNode extraDetails = secondResponse.getError().getData().at("/extraDetails");
		Assert.assertFalse(extraDetails.isMissingNode());
		Assert.assertEquals(extraDetails.path("constraintName").asText(), "uniqueByClaimNumber");
		Assert.assertEquals(extraDetails.path("modelName").asText(), "InsuranceClaimSuper");
	}

	@Test(description = "Should roll back the Batch Request and report the Document Id when the second ADD_DOCUMENT uses the same Document Id")
	public void shouldRollBackBatchRequestWhenSecondAddDocumentUsesSameDocumentId() throws IOException {
		// Given
		String request = """
			[
				{"jsonrpc":"2.0","id":"addFirst","method":"ADD_DOCUMENT","params":{"document":{"Product":{"name":"Shiny Shoe"}},"documentModelName":"%1$s"}},
				{"jsonrpc":"2.0","id":"addSecond","method":"ADD_DOCUMENT","params":{"document":{"Product":{"name":"Shiny Shoe"}},"documentModelName":"%1$s"}}
			]
			""".formatted(DocumentModelConstants.PRODUCT_MODEL_NAME);
		fixedDocumentIdGenerator.useDocumentId(FIXED_DOCUMENT_ID);

		// When
		JsonRpc2Response response = sendRpcRequest(request).get(1);

		// Then
		Assert.assertFalse(response.isSuccess());
		Assert.assertEquals(response.getError().getCode(), ExceptionCodes.INTEGRITY_EXCEPTION_CODE);
		OperationError operationError = createOperationError(response);
		Assert.assertEquals(operationError.getLongMessage().getKey(), ExceptionKeys.DOCUMENT_INTEGRITY_ERROR_KEY);
		Assert.assertEquals(operationError.getLongMessage().getDefaultMessage(), ExceptionMessages.DOCUMENT_ID_IN_USE_MESSAGE.formatted(FIXED_DOCUMENT_ID));
		Assert.assertEquals(operationError.getShortMessage().getKey(), ExceptionKeys.ADD_DOCUMENT_ERROR_KEY);
		Assert.assertTrue(documentService.load(new DocumentReference(DocumentModelConstants.PRODUCT_MODEL_NAME, FIXED_DOCUMENT_ID)).isEmpty(),
			"The rollback of the Batch Request must also remove the first create");
	}
}
