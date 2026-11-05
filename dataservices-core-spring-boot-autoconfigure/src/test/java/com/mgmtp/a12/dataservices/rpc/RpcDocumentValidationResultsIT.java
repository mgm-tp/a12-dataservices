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
package com.mgmtp.a12.dataservices.rpc;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.testng.Assert;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import tools.jackson.databind.JsonNode;
import com.mgmtp.a12.dataservices.AbstractSpringContextIT;
import com.mgmtp.a12.dataservices.constants.UserConstants;
import com.mgmtp.a12.dataservices.document.DocumentValidationResult;
import com.mgmtp.a12.dataservices.document.internal.kernel.KernelDocumentService;

/**
 * Verifies that a document violating only `WARNING` severity rules is stored successfully by every write operation
 * and that the reported warnings are handed back to the caller in the `validationResults` part of the operation
 * result.
 */
public class RpcDocumentValidationResultsIT extends AbstractSpringContextIT {

	private static final String VALIDATION_ENABLED_BY_DEFAULT_FIELD = "validationEnabledByDefault";

	private static final String DOMAIN_CAMPAIGN_MODEL_PATH = "/model/document/testbusinessmodels/DomainCampaign.json";
	private static final String DOMAIN_CAMPAIGN_MODEL_NAME = "DomainCampaign";

	private static final String WARNING_SEVERITY = "WARNING";
	private static final String CAMPAIGN_NOT_ACTIVE_MESSAGE = "Campaign not active";

	/** The plain pointer stays free of repetition indices; the indexed variant carries them. */
	private static final String STATUS_FIELD_POINTER = "/CampaignDetails[1]/Status[1]";
	private static final String STATUS_ERROR_TEXT_KEY = "documentModel.ruleErrorMessage.DomainCampaign.CampaignDetails.StatusActive";

	private static final String REPEATABLE_CONTACTS_MODEL_PATH =
		"/model/document/testbusinessmodels/DomainRepeatableContacts.json";
	private static final String REPEATABLE_CONTACTS_MODEL_NAME = "DomainRepeatableContacts";

	/**
	 * `DomainRepeatableContacts` carries the repeatable group `Contacts` (repeatability 10) holding the rule
	 * `ContactTypeSupported` with severity `WARNING`, which accepts `EMAIL` and `FAX` and rejects anything else. The rule is
	 * evaluated per repetition, so a document whose second contact is invalid pins the repetition index down.
	 */
	private static final String TWO_CONTACTS_SECOND_INVALID = """
		{"Contacts":[{"ContactType":"EMAIL"},{"ContactType":"PHONE"}]}""";

	private static final String CONTACT_TYPE_NOT_SUPPORTED_MESSAGE = "Contact type not supported";
	private static final String CONTACT_TYPE_FIELD_POINTER = "/Contacts[2]/ContactType[1]";
	private static final String INFO_SEVERITY = "INFO";
	private static final String FAX_DEPRECATED_MESSAGE = "Fax is deprecated, prefer email";
	private static final String FAX_DEPRECATED_ERROR_TEXT_KEY =
		"documentModel.ruleErrorMessage.DomainRepeatableContacts.Contacts.ContactTypeDeprecated";
	private static final String TWO_CONTACTS_SECOND_DEPRECATED = """
		{"Contacts":[{"ContactType":"EMAIL"},{"ContactType":"FAX"}]}""";

	private static final String CONTACT_TYPE_ERROR_TEXT_KEY =
		"documentModel.ruleErrorMessage.DomainRepeatableContacts.Contacts.ContactTypeSupported";

	private static final String ACTIVE_STATUS = "ACTIVE";
	private static final String DISABLED_STATUS = "DISABLED";

	/**
	 * `DomainCampaign` carries the rule `StatusActive` with severity `WARNING`, whose error condition is
	 * `[Status] != "ACTIVE"`. A campaign with status `DISABLED` therefore triggers exactly that warning and
	 * nothing else, which is the situation these tests need.
	 */
	private static final String CAMPAIGN_CONTENT = """
		{"CampaignDetails":{"CampaignName":"Autumn Sale","CampaignType":"ONLINE_REGULAR",\
		"ValidFrom":"2024-01-01","ValidTill":"2024-01-31","CampaignUsage":"NONE","Status":"%s"}}""";

	private static final String ADD_DOCUMENT_REQUEST = """
		[{"jsonrpc":"2.0","id":"addDocument","method":"ADD_DOCUMENT","params":{\
		"document":%s,"documentModelName":"%s"}}]""";

	private static final String MODIFY_DOCUMENT_REQUEST = """
		[{"jsonrpc":"2.0","id":"modifyDocument","method":"MODIFY_DOCUMENT","params":{\
		"docRef":"%s","document":%s}}]""";

	private static final String PARTIAL_MODIFY_DOCUMENT_REQUEST = """
		[{"jsonrpc":"2.0","id":"partialModifyDocument","method":"PARTIAL_MODIFY_DOCUMENT","params":{\
		"docRef":"%s","documentPart":[{"path":"/CampaignDetails/Status","value":"%s","repetitions":[1,1]}]}}]""";

	private static final String COPY_DOCUMENT_REQUEST = """
		[{"jsonrpc":"2.0","id":"copyDocument","method":"COPY_DOCUMENT","params":{"docRef":"%s"}}]""";

	@Autowired private KernelDocumentService kernelDocumentService;

	@BeforeClass
	public void setUp() {
		setUserTo(UserConstants.ADMIN_USER);
		modelsFunctions.createModel(DOMAIN_CAMPAIGN_MODEL_PATH);
		modelsFunctions.createModel(REPEATABLE_CONTACTS_MODEL_PATH);
	}

	@Test(description = "Should store the document and return the warning when validation reports warnings only")
	public void shouldStoreDocumentAndReturnWarningWhenValidationReportsWarningsOnly() throws Exception {
		// Document validation is switched off by default in this test module, so it has to be enabled explicitly.
		runWithFieldOverwritten(VALIDATION_ENABLED_BY_DEFAULT_FIELD, true, kernelDocumentService, () -> {
			JsonRpc2Response response = sendSingleRpcRequest(addDocumentRequest(DISABLED_STATUS));

			String docRef = response.getResult().get("docRef").asString();
			Assert.assertTrue(docRef.startsWith(DOMAIN_CAMPAIGN_MODEL_NAME + "/"), "Unexpected docRef: " + docRef);

			assertSingleCampaignNotActiveWarning(response);
		});
	}

	@Test(description = "Should return the warning when MODIFY_DOCUMENT stores a document that violates a warning rule")
	public void shouldReturnWarningWhenModifyDocumentStoresDocumentWithWarnings() throws Exception {
		runWithFieldOverwritten(VALIDATION_ENABLED_BY_DEFAULT_FIELD, true, kernelDocumentService, () -> {
			String docRef = createCampaign(ACTIVE_STATUS);

			JsonRpc2Response response = sendSingleRpcRequest(
				MODIFY_DOCUMENT_REQUEST.formatted(docRef, CAMPAIGN_CONTENT.formatted(DISABLED_STATUS)));

			Assert.assertFalse(response.getResult().has("docRef"), "MODIFY_DOCUMENT must not return a docRef");
			assertSingleCampaignNotActiveWarning(response);
		});
	}

	@Test(description = "Should return the warning when PARTIAL_MODIFY_DOCUMENT stores a document that violates a warning rule")
	public void shouldReturnWarningWhenPartialModifyDocumentStoresDocumentWithWarnings() throws Exception {
		runWithFieldOverwritten(VALIDATION_ENABLED_BY_DEFAULT_FIELD, true, kernelDocumentService, () -> {
			String docRef = createCampaign(ACTIVE_STATUS);

			JsonRpc2Response response = sendSingleRpcRequest(
				PARTIAL_MODIFY_DOCUMENT_REQUEST.formatted(docRef, DISABLED_STATUS));

			Assert.assertFalse(response.getResult().has("docRef"), "PARTIAL_MODIFY_DOCUMENT must not return a docRef");
			assertSingleCampaignNotActiveWarning(response);
		});
	}

	@Test(description = "Should return the warning when COPY_DOCUMENT copies a document that violates a warning rule")
	public void shouldReturnWarningWhenCopyDocumentCopiesDocumentWithWarnings() throws Exception {
		runWithFieldOverwritten(VALIDATION_ENABLED_BY_DEFAULT_FIELD, true, kernelDocumentService, () -> {
			String sourceDocRef = createCampaign(DISABLED_STATUS);

			JsonRpc2Response response = sendSingleRpcRequest(COPY_DOCUMENT_REQUEST.formatted(sourceDocRef));

			String copyDocRef = response.getResult().get("docRef").asString();
			Assert.assertTrue(copyDocRef.startsWith(DOMAIN_CAMPAIGN_MODEL_NAME + "/"), "Unexpected docRef: " + copyDocRef);
			Assert.assertNotEquals(copyDocRef, sourceDocRef, "COPY_DOCUMENT must create a new document");

			assertSingleCampaignNotActiveWarning(response);
		});
	}

	@Test(description = "Should report the violating repetition index in the indexed field pointer when only the second repetition is invalid")
	public void shouldReportSecondRepetitionIndexWhenOnlySecondRepetitionViolatesRule() throws Exception {
		runWithFieldOverwritten(VALIDATION_ENABLED_BY_DEFAULT_FIELD, true, kernelDocumentService, () -> {
			JsonRpc2Response response = sendSingleRpcRequest(
				ADD_DOCUMENT_REQUEST.formatted(TWO_CONTACTS_SECOND_INVALID, REPEATABLE_CONTACTS_MODEL_NAME));

			String docRef = response.getResult().get("docRef").asString();
			Assert.assertTrue(docRef.startsWith(REPEATABLE_CONTACTS_MODEL_NAME + "/"), "Unexpected docRef: " + docRef);

			JsonNode validationResults = response.getResult().get("validationResults");
			assertWireContract(validationResults);
			List<DocumentValidationResult> results =
				Arrays.asList(objectMapper.treeToValue(validationResults, DocumentValidationResult[].class));
			Assert.assertEquals(results.size(), 1, "Expected exactly one validation result but got " + results.size());

			DocumentValidationResult warning = results.getFirst();
			Assert.assertEquals(warning.getSeverityType(), WARNING_SEVERITY);
			Assert.assertEquals(warning.getErrorText(), CONTACT_TYPE_NOT_SUPPORTED_MESSAGE);
			Assert.assertEquals(warning.getErrorFieldPointer(), CONTACT_TYPE_FIELD_POINTER,
				"The plain pointer must stay free of repetition indices");
			Assert.assertEquals(warning.getErrorTextKey(), CONTACT_TYPE_ERROR_TEXT_KEY);
		});
	}

	private String addDocumentRequest(String status) {
		return ADD_DOCUMENT_REQUEST.formatted(CAMPAIGN_CONTENT.formatted(status), DOMAIN_CAMPAIGN_MODEL_NAME);
	}

	/** Stores a campaign with the given status and returns its document reference. */
	private String createCampaign(String status) throws IOException {
		return sendSingleRpcRequest(addDocumentRequest(status)).getResult().get("docRef").asString();
	}

	/**
	 * Asserts the raw JSON of a validation message, so that the field names and the presence of values the clients
	 * rely on are pinned here rather than only in the deserialized representation.
	 *
	 * @param validationResults the `validationResults` node of a successful response; must not be null.
	 */
	private void assertWireContract(JsonNode validationResults) {
		Assert.assertTrue(validationResults.isArray(), "validationResults must be serialized as an array");
		JsonNode warning = validationResults.get(0);
		for (String field : List.of("errorText", "errorCode", "messageType", "severityType", "referencedFieldsPointers",
			"refOmissionErrorResponsiblePointers", "errorFieldPointer", "errorTextKey")) {
			Assert.assertTrue(warning.has(field), "The wire payload must carry the field " + field);
			Assert.assertFalse(warning.get(field).isNull(), "The wire payload must not send " + field + " as null");
		}
		Assert.assertTrue(warning.get("referencedFieldsPointers").isArray(), "referencedFieldsPointers must be an array");
		Assert.assertTrue(warning.get("refOmissionErrorResponsiblePointers").isArray(),
			"refOmissionErrorResponsiblePointers must be an array");
		// every pointer field carries the repetition index of each path element
		for (JsonNode pointer : warning.get("referencedFieldsPointers")) {
			Assert.assertTrue(pointer.asString().contains("["), "referencedFieldsPointers must carry repetition indices");
		}
		Assert.assertTrue(warning.get("errorFieldPointer").asString().contains("["),
			"errorFieldPointer must carry repetition indices");
	}

	@Test(description = "Should store the document and return the info message when validation reports info only")
	public void shouldStoreDocumentAndReturnInfoWhenValidationReportsInfoOnly() throws Exception {
		runWithFieldOverwritten(VALIDATION_ENABLED_BY_DEFAULT_FIELD, true, kernelDocumentService, () -> {
			JsonRpc2Response response = sendSingleRpcRequest(
				ADD_DOCUMENT_REQUEST.formatted(TWO_CONTACTS_SECOND_DEPRECATED, REPEATABLE_CONTACTS_MODEL_NAME));

			Assert.assertTrue(response.isSuccess(), "An info message must not keep the document from being stored");
			String docRef = response.getResult().get("docRef").asString();
			Assert.assertTrue(docRef.startsWith(REPEATABLE_CONTACTS_MODEL_NAME + "/"), "Unexpected docRef: " + docRef);

			JsonNode validationResults = response.getResult().get("validationResults");
			assertWireContract(validationResults);
			List<DocumentValidationResult> results =
				Arrays.asList(objectMapper.treeToValue(validationResults, DocumentValidationResult[].class));
			Assert.assertEquals(results.size(), 1, "Expected exactly one validation result but got " + results.size());

			DocumentValidationResult info = results.getFirst();
			Assert.assertEquals(info.getSeverityType(), INFO_SEVERITY);
			Assert.assertEquals(info.getErrorText(), FAX_DEPRECATED_MESSAGE);
			Assert.assertEquals(info.getErrorFieldPointer(), CONTACT_TYPE_FIELD_POINTER);
			Assert.assertEquals(info.getErrorTextKey(), FAX_DEPRECATED_ERROR_TEXT_KEY);
		});
	}

	private JsonRpc2Response sendSingleRpcRequest(String request) throws IOException {
		List<JsonRpc2Response> responses = sendRpcRequest(request);
		Assert.assertEquals(responses.size(), 1);
		JsonRpc2Response response = responses.getFirst();
		Assert.assertTrue(response.isSuccess(), "Operation must succeed for a document with warnings only: " + response.getError());
		return response;
	}

	/**
	 * Asserts that the response carries exactly the `StatusActive` warning, including both the plain and the
	 * indexed field pointer as well as the localization key produced by the real kernel.
	 */
	private void assertSingleCampaignNotActiveWarning(JsonRpc2Response response) {
		assertWireContract(response.getResult().get("validationResults"));
		List<DocumentValidationResult> validationResults =
			Arrays.asList(objectMapper.treeToValue(response.getResult().get("validationResults"), DocumentValidationResult[].class));
		Assert.assertEquals(validationResults.size(), 1, "Expected exactly one validation result but got " + validationResults.size());

		DocumentValidationResult warning = validationResults.getFirst();
		Assert.assertEquals(warning.getSeverityType(), WARNING_SEVERITY);
		Assert.assertEquals(warning.getErrorText(), CAMPAIGN_NOT_ACTIVE_MESSAGE);
		Assert.assertEquals(warning.getErrorFieldPointer(), STATUS_FIELD_POINTER, "The plain pointer must stay free of repetition indices");
		Assert.assertEquals(warning.getErrorTextKey(), STATUS_ERROR_TEXT_KEY);
	}
}
