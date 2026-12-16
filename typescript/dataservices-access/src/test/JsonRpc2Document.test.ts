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
import { strictEqual } from "node:assert/strict";

import { LoadAttachmentUrlJsonRpc2 } from "../Attachment/index.js";
import {
	AddDocumentJsonRpc2Response,
	CopyDocumentJsonRpc2Response,
	DeleteByModelsJsonRpc2Response,
	DocumentJsonRpc2Request,
	DocumentValidationError,
	GetDocumentJsonRpc2Response,
	ModifyJsonRpc2Response,
	ValidateDocumentJsonRpc2Response
} from "../Document/index.js";
import { JsonRpc2Request } from "../json-rpc/index.js";

import { loadResource } from "./utils/ObjectUtils.js";
import {
	addDocumentRequest,
	copyDocumentRequest,
	deleteByModelsRequest,
	deleteDocumentRequest,
	getDocumentRequest,
	modifyDocumentRequest,
	multiDeleteDocumentRequest,
	partialModifyDocumentRequest,
	validateDocumentRequest
} from "./resources/jsonrpc/request/document_operation_requests.js";
import { omitAtPath, replaceAtPath } from "./utils/ObjectUtils.js";

suite("JSON-RPC Document Tests", () => {
	suite("Add Document Operation", () => {
		test("Request", () => {
			strictEqual(DocumentJsonRpc2Request.AddJsonRpc2Request.isInstance(addDocumentRequest), true);

			strictEqual(
				DocumentJsonRpc2Request.DeleteJsonRpc2Request.isInstance({
					...addDocumentRequest,
					params: {}
				}),
				false,
				"Check with 'docRef' omitted"
			);
		});

		test("Response", () => {
			const rpcResponse = {
				jsonrpc: "2.0",
				id: "AddDocument",
				result: {
					docRef: "Contract/1"
				}
			};

			strictEqual(
				AddDocumentJsonRpc2Response.isInstance(rpcResponse),
				true,
				"Check operation response recognized"
			);

			const invalidResponse = omitAtPath(rpcResponse, ["result", "docRef"]);
			strictEqual(
				AddDocumentJsonRpc2Response.isInstance(invalidResponse),
				false,
				"Check invalid response (no docRef)"
			);

			const responseWithoutResult = { jsonrpc: "2.0", id: "AddDocument" };
			strictEqual(
				AddDocumentJsonRpc2Response.isInstance(responseWithoutResult),
				false,
				"Add Document response without result field should not be valid"
			);

			const responseWithWrongDocRefType = replaceAtPath(rpcResponse, ["result", "docRef"], 123);
			strictEqual(
				AddDocumentJsonRpc2Response.isInstance(responseWithWrongDocRefType),
				false,
				"Add Document response with wrong docRef type should not be valid"
			);

			const responseWithError = {
				...rpcResponse,
				error: { code: -1, message: "Error", data: {} }
			};
			strictEqual(
				AddDocumentJsonRpc2Response.isInstance(responseWithError),
				false,
				"Add Document response should not be valid with both result and error fields"
			);
		});
	});

	suite("Copy Document Operation", () => {
		test("Request", () => {
			strictEqual(
				DocumentJsonRpc2Request.CopyJsonRpc2Request.isInstance(copyDocumentRequest),
				true
			);

			strictEqual(
				DocumentJsonRpc2Request.DeleteJsonRpc2Request.isInstance({
					...copyDocumentRequest,
					params: {}
				}),
				false,
				"Check with 'docRef' omitted"
			);
		});
	});

	suite("Copy Document response", () => {
		const copyResponse = {
			jsonrpc: "2.0",
			id: "CopyDocument",
			result: {
				docRef: "Contract/2",
				validationResults: []
			}
		};

		test("accepts a well formed copy response", () => {
			strictEqual(
				CopyDocumentJsonRpc2Response.isInstance(copyResponse),
				true,
				"Copy Document response should be recognized!"
			);
		});

		test("accepts a copy response from a server without validationResults", () => {
			strictEqual(
				CopyDocumentJsonRpc2Response.isInstance({
					jsonrpc: "2.0",
					id: "CopyDocument",
					result: { docRef: "Contract/2" }
				}),
				true,
				"Copy Document response without validation results should still be recognized!"
			);
		});

		test("rejects a null or empty result", () => {
			strictEqual(
				CopyDocumentJsonRpc2Response.isInstance({ ...copyResponse, result: null }),
				false,
				"Copy Document response with a null result should not be recognized!"
			);
			strictEqual(
				CopyDocumentJsonRpc2Response.isInstance({ ...copyResponse, result: {} }),
				false,
				"Copy Document response without docRef should not be recognized!"
			);
		});

		test("rejects a malformed validationResults", () => {
			strictEqual(
				CopyDocumentJsonRpc2Response.isInstance({
					...copyResponse,
					result: { docRef: "Contract/2", validationResults: [{ errorText: "incomplete" }] }
				}),
				false,
				"Copy Document response with a malformed validation entry should not be recognized!"
			);
		});
	});

	suite("Add Document validation results", () => {
		const addResponse = {
			jsonrpc: "2.0",
			id: "AddDocument",
			result: {
				docRef: "Contract/1",
				validationResults: [
					{
						errorText: "Campaign not active",
						errorCode: "Error rule_c418d",
						messageType: "VALUE_ERROR",
						severityType: "WARNING",
						referencedFieldsPointers: [],
						errorFieldPointer: "/CampaignDetails[1]/Status[1]"
					}
				]
			}
		};

		test("accepts a populated validationResults", () => {
			strictEqual(
				AddDocumentJsonRpc2Response.isInstance(addResponse),
				true,
				"Add Document response carrying validation results should be recognized!"
			);
		});

		test("accepts an omitted validationResults from an older server", () => {
			strictEqual(
				AddDocumentJsonRpc2Response.isInstance({
					jsonrpc: "2.0",
					id: "AddDocument",
					result: { docRef: "Contract/1" }
				}),
				true,
				"Add Document response without validation results should still be recognized!"
			);
		});

		test("rejects a null result", () => {
			strictEqual(
				AddDocumentJsonRpc2Response.isInstance({ ...addResponse, result: null }),
				false,
				"Add Document response with a null result should not be recognized!"
			);
		});

		test("rejects a malformed validationResults", () => {
			strictEqual(
				AddDocumentJsonRpc2Response.isInstance({
					...addResponse,
					result: { docRef: "Contract/1", validationResults: "garbage" }
				}),
				false,
				"Add Document response with a non array validationResults should not be recognized!"
			);
		});
	});

	suite("ModifyDocumentRequest::OK", () => {
		test("Request", () => {
			strictEqual(
				DocumentJsonRpc2Request.ModifyJsonRpc2Request.isInstance(modifyDocumentRequest),
				true
			);

			strictEqual(
				DocumentJsonRpc2Request.DeleteJsonRpc2Request.isInstance({
					...modifyDocumentRequest,
					params: {}
				}),
				false,
				"Check with 'docRef' omitted"
			);
		});

		test("Response", () => {
			const rpcResponse = {
				jsonrpc: "2.0",
				id: "ModifyDocument",
				result: { validationResults: [] }
			};

			strictEqual(
				ModifyJsonRpc2Response.isInstance(rpcResponse),
				true,
				"Modify Document response was not recognized!"
			);

			strictEqual(
				ModifyJsonRpc2Response.isInstance({ jsonrpc: "2.0", id: "ModifyDocument", result: {} }),
				false,
				"Modify Document response with a result lacking validationResults should not be valid!"
			);

			const responseWithoutResult = { jsonrpc: "2.0", id: "ModifyDocument" };
			strictEqual(
				ModifyJsonRpc2Response.isInstance(responseWithoutResult),
				false,
				"Modify Document response without result was incorrectly recognized!"
			);

			const responseWithError = {
				...rpcResponse,
				error: { code: -1, message: "Error", data: {} }
			};
			strictEqual(
				ModifyJsonRpc2Response.isInstance(responseWithError),
				false,
				"Modify Document response should not be valid with both result and error fields!"
			);
		});

		test("ModifyJsonRpc2Response.isInstance accepts a populated result", () => {
			const responseWithValidationResults = {
				jsonrpc: "2.0",
				id: "ModifyDocument",
				result: {
					validationResults: [
						{
							errorText: "Field name should not be empty",
							errorCode: "Error rule_c418d",
							messageType: "VALUE_ERROR",
							rulePath: "/ContractRoot[1]/ContractName[1]",
							referencedFieldsPointers: ["/ContractRoot[1]/ContractName[1]"],
							severityType: "WARNING",
							errorFieldPointer: "/ContractRoot[1]/ContractName[1]"
						}
					]
				}
			};

			strictEqual(
				ModifyJsonRpc2Response.isInstance(responseWithValidationResults),
				true,
				"Modify Document response with validation results should be recognized!"
			);
		});

		test("ModifyJsonRpc2Response.isInstance accepts a null result", () => {
			const responseWithNullResult = { jsonrpc: "2.0", id: "ModifyDocument", result: null };

			strictEqual(
				ModifyJsonRpc2Response.isInstance(responseWithNullResult),
				true,
				"Modify Document response of an older server returning null should still be recognized!"
			);
		});

		test("DocumentValidationError.isInstance accepts a real server payload", () => {
			const serverPayload = {
				errorText: "Field name should not be empty",
				errorCode: "Error rule_f06c8",
				messageType: "VALUE_ERROR",
				severityType: "WARNING",
				rulePath: "/ContractRoot/ContractNameFilled",
				referencedFieldsPointers: ["/ContractRoot[1]/ContractName[1]"],
				errorFieldPointer: "/ContractRoot[1]/ContractName[1]",
				refOmissionErrorResponsiblePointers: ["/ContractRoot[1]"],
				errorTextKey: "documentModel.ruleErrorMessage.Contract.ContractRoot.ContractNameFilled"
			};

			strictEqual(
				DocumentValidationError.isInstance(serverPayload),
				true,
				"A real server validation payload should be recognized!"
			);
		});

		test("DocumentValidationError.isInstance accepts a payload without optional pointers", () => {
			const payloadWithoutOptionalPointers = {
				errorText: "Field name should not be empty",
				errorCode: "Error rule_c418d",
				messageType: "VALUE_ERROR",
				rulePath: "/ContractRoot[1]/ContractName[1]",
				referencedFieldsPointers: [],
				severityType: "WARNING"
			};

			strictEqual(
				DocumentValidationError.isInstance(payloadWithoutOptionalPointers),
				true,
				"A validation payload without the optional pointer fields should be recognized!"
			);
		});

		test("DocumentValidationError.isInstance accepts explicit nulls for the nullable fields", () => {
			// the server DTO carries no @JsonInclude, so an unset value arrives as null rather than absent
			const payloadWithExplicitNulls = {
				errorText: "Field name should not be empty",
				errorCode: "Error rule_c418d",
				messageType: "VALUE_ERROR",
				severityType: "WARNING",
				referencedFieldsPointers: [],
				rulePath: null,
				errorFieldPointer: null,
				refOmissionErrorResponsiblePointers: null,
				errorTextKey: null
			};

			strictEqual(
				DocumentValidationError.isInstance(payloadWithExplicitNulls),
				true,
				"A validation payload with explicit nulls should be recognized!"
			);
		});

		test("DocumentValidationError.isInstance rejects a severity outside the enum", () => {
			strictEqual(
				DocumentValidationError.isInstance({
					errorText: "Field name should not be empty",
					errorCode: "Error rule_c418d",
					messageType: "VALUE_ERROR",
					severityType: "FATAL",
					referencedFieldsPointers: []
				}),
				false,
				"A severity that is not an IMessage.Severity constant should not be recognized!"
			);
		});

		test("DocumentValidationError.isInstance rejects a message type outside the enum", () => {
			strictEqual(
				DocumentValidationError.isInstance({
					errorText: "Field name should not be empty",
					errorCode: "Error rule_c418d",
					messageType: "ERROR",
					severityType: "WARNING",
					referencedFieldsPointers: []
				}),
				false,
				"A message type that is not an IMessage.MessageType constant should not be recognized!"
			);
		});

		test("DocumentValidationError.isInstance rejects a wrongly typed nullable field", () => {
			const payloadWithWrongRulePathType = {
				errorText: "Field name should not be empty",
				errorCode: "Error rule_c418d",
				messageType: "VALUE_ERROR",
				severityType: "WARNING",
				referencedFieldsPointers: [],
				rulePath: 42
			};

			strictEqual(
				DocumentValidationError.isInstance(payloadWithWrongRulePathType),
				false,
				"A validation payload with a non string rulePath should not be recognized!"
			);
		});

		test("ModifyJsonRpc2Response.isInstance rejects a null validationResults", () => {
			strictEqual(
				ModifyJsonRpc2Response.isInstance({
					jsonrpc: "2.0",
					id: "ModifyDocument",
					result: { validationResults: null }
				}),
				false,
				"Modify Document response with a null validationResults should not be recognized!"
			);
		});

		test("ModifyJsonRpc2Response.isInstance rejects malformed validation entries", () => {
			strictEqual(
				ModifyJsonRpc2Response.isInstance({
					jsonrpc: "2.0",
					id: "ModifyDocument",
					result: { validationResults: [{ errorText: "incomplete" }] }
				}),
				false,
				"Modify Document response with a malformed validation entry should not be recognized!"
			);
		});
	});

	suite("Partial Modify Document Operation", () => {
		test("Request", () => {
			strictEqual(
				DocumentJsonRpc2Request.PartialModifyJsonRpc2Request.isInstance(
					partialModifyDocumentRequest
				),
				true
			);

			strictEqual(
				DocumentJsonRpc2Request.DeleteJsonRpc2Request.isInstance({
					...partialModifyDocumentRequest,
					params: {}
				}),
				false,
				"Check with 'docRef' omitted"
			);
		});

		test("shouldAcceptGroupObjectValueAndWildcardRepetitionsInPartialModifyRequest", () => {
			const groupObjectValue = {
				original_filename: "appended.pdf",
				internal_filename: "abc123"
			};

			const documentPart = {
				path: "/BusinessPartnerRoot/Attachment",
				value: groupObjectValue,
				repetitions: [1, 0]
			};

			strictEqual(
				DocumentJsonRpc2Request.DocumentPart.isInstance(documentPart),
				true,
				"DocumentPart with object value and wildcard repetitions should be recognized"
			);

			const request = {
				jsonrpc: "2.0",
				id: "PartialModifyGroup",
				method: "PARTIAL_MODIFY_DOCUMENT",
				params: {
					docRef: "BusinessPartner/1",
					documentPart: [documentPart],
					locale: "en"
				}
			};

			strictEqual(
				DocumentJsonRpc2Request.PartialModifyJsonRpc2Request.isInstance(request),
				true,
				"PartialModifyJsonRpc2Request with group object value and wildcard repetitions should be recognized"
			);
		});
	});

	suite("Delete Document Operation", () => {
		test("Request", () => {
			strictEqual(
				DocumentJsonRpc2Request.DeleteJsonRpc2Request.isInstance(deleteDocumentRequest),
				true
			);

			strictEqual(
				DocumentJsonRpc2Request.DeleteJsonRpc2Request.isInstance({
					...deleteDocumentRequest,
					params: {}
				}),
				false,
				"Check with 'docRef' omitted"
			);
		});
	});

	suite("Multi Delete Documents Operation", () => {
		test("Request", () => {
			strictEqual(
				DocumentJsonRpc2Request.MultiDeleteJsonRpc2Request.isInstance(multiDeleteDocumentRequest),
				true,
				"Check request"
			);

			strictEqual(
				DocumentJsonRpc2Request.MultiDeleteJsonRpc2Request.isInstance({
					...multiDeleteDocumentRequest,
					params: {}
				}),
				false,
				"Check with 'docRefs' omitted"
			);
		});
	});

	suite("Delete By Models Operation", () => {
		test("Request", () => {
			strictEqual(
				DocumentJsonRpc2Request.DeleteByModelsJsonRpc2Request.isInstance(deleteByModelsRequest),
				true,
				"Check request"
			);

			strictEqual(
				DocumentJsonRpc2Request.DeleteByModelsJsonRpc2Request.isInstance({
					...deleteByModelsRequest,
					params: {}
				}),
				false,
				"Check with 'models' omitted"
			);
		});

		test("Response", () => {
			const deleteByModelsResponse = {
				jsonrpc: "2.0",
				id: "DeleteByModels",
				result: {
					docRefsByModel: {
						Contract: ["Contract/1", "Contract/2"],
						BusinessPartner: ["BusinessPartner/1"]
					},
					deletedCount: 3
				}
			};

			strictEqual(
				DeleteByModelsJsonRpc2Response.isInstance(deleteByModelsResponse),
				true,
				"Check operation response recognized"
			);

			strictEqual(
				DeleteByModelsJsonRpc2Response.isInstance({
					jsonrpc: "2.0",
					id: "DeleteByModels",
					result: { docRefsByModel: {}, deletedCount: 0 }
				}),
				true,
				"Delete By Models response that deleted no document should be recognized"
			);

			strictEqual(
				DeleteByModelsJsonRpc2Response.isInstance({
					jsonrpc: "2.0",
					id: "DeleteByModels",
					result: { docRefsByModel: { Contract: [] }, deletedCount: 0 }
				}),
				true,
				"Delete By Models response with an empty docRef array should be recognized"
			);

			const responseWithoutResult = { jsonrpc: "2.0", id: "DeleteByModels" };
			strictEqual(
				DeleteByModelsJsonRpc2Response.isInstance(responseWithoutResult),
				false,
				"Delete By Models response without result field should not be valid"
			);

			strictEqual(
				DeleteByModelsJsonRpc2Response.isInstance({ ...deleteByModelsResponse, result: null }),
				false,
				"Delete By Models response with a null result should not be valid"
			);

			const responseWithoutDocRefsByModel = omitAtPath(deleteByModelsResponse, [
				"result",
				"docRefsByModel"
			]);
			strictEqual(
				DeleteByModelsJsonRpc2Response.isInstance(responseWithoutDocRefsByModel),
				false,
				"Check invalid response (no docRefsByModel)"
			);

			const responseWithoutDeletedCount = omitAtPath(deleteByModelsResponse, [
				"result",
				"deletedCount"
			]);
			strictEqual(
				DeleteByModelsJsonRpc2Response.isInstance(responseWithoutDeletedCount),
				false,
				"Check invalid response (no deletedCount)"
			);

			const responseWithWrongDeletedCountType = replaceAtPath(
				deleteByModelsResponse,
				["result", "deletedCount"],
				"3"
			);
			strictEqual(
				DeleteByModelsJsonRpc2Response.isInstance(responseWithWrongDeletedCountType),
				false,
				"Delete By Models response with a non number deletedCount should not be valid"
			);

			const responseWithArrayDocRefsByModel = replaceAtPath(
				deleteByModelsResponse,
				["result", "docRefsByModel"],
				[["Contract/1"]]
			);
			strictEqual(
				DeleteByModelsJsonRpc2Response.isInstance(responseWithArrayDocRefsByModel),
				false,
				"Delete By Models response with an array docRefsByModel should not be valid"
			);

			const responseWithNonArrayModelEntry = replaceAtPath(
				deleteByModelsResponse,
				["result", "docRefsByModel"],
				{ Contract: "Contract/1" }
			);
			strictEqual(
				DeleteByModelsJsonRpc2Response.isInstance(responseWithNonArrayModelEntry),
				false,
				"Delete By Models response with a non array model entry should not be valid"
			);

			const responseWithNonStringDocRef = replaceAtPath(
				deleteByModelsResponse,
				["result", "docRefsByModel"],
				{ Contract: ["Contract/1", 2] }
			);
			strictEqual(
				DeleteByModelsJsonRpc2Response.isInstance(responseWithNonStringDocRef),
				false,
				"Delete By Models response with a non string docRef should not be valid"
			);

			const responseWithError = {
				...deleteByModelsResponse,
				error: { code: -1, message: "Error", data: {} }
			};
			strictEqual(
				DeleteByModelsJsonRpc2Response.isInstance(responseWithError),
				false,
				"Delete By Models response should not be valid with both result and error fields"
			);
		});
	});

	suite("Validate Document Operation", () => {
		test("Request", () => {
			strictEqual(
				DocumentJsonRpc2Request.ValidateJsonRpc2Request.isInstance(validateDocumentRequest),
				true
			);

			strictEqual(
				DocumentJsonRpc2Request.DeleteJsonRpc2Request.isInstance({
					...validateDocumentRequest,
					params: {}
				}),
				false,
				"Check with 'docRef' omitted"
			);
		});

		test("Response", () => {
			const validateDocumentResponse = {
				jsonrpc: "2.0",
				id: "ValidateDocument",
				// VALIDATE_DOCUMENT returns the messages as the result itself, not wrapped in an object
				result: [
					{
						errorText: "Field name cannot be empty",
						errorCode: "Error rule_f06c8",
						messageType: "OMISSION_ERROR",
						rulePath: "/ContractRoot[1]/ContractName[1]",
						referencedFieldsPointers: ["/ContractRoot[1]/ContractName[1]"],
						severityType: "ERROR"
					}
				]
			};

			strictEqual(
				ValidateDocumentJsonRpc2Response.isInstance(validateDocumentResponse),
				true,
				"Check operation response recognized"
			);

			strictEqual(
				ValidateDocumentJsonRpc2Response.isInstance({ ...validateDocumentResponse, result: {} }),
				false,
				"Check invalid response (result is not an array)"
			);

			const responseWithoutResult = { jsonrpc: "2.0", id: "ValidateDocument" };
			strictEqual(
				ValidateDocumentJsonRpc2Response.isInstance(responseWithoutResult),
				false,
				"Validate Document response without result field should not be valid"
			);

			strictEqual(
				ValidateDocumentJsonRpc2Response.isInstance({
					...validateDocumentResponse,
					result: [{ errorText: "incomplete" }]
				}),
				false,
				"Check invalid response (array with a malformed validation entry)"
			);

			// the recorded server payload, so the guard is checked against real data and not only inline fixtures
			const recordedResponse = loadResource(
				"./src/test/resources/jsonrpc/validation/jsonrpc_validate_document_response.json"
			);
			strictEqual(
				ValidateDocumentJsonRpc2Response.isInstance(recordedResponse),
				true,
				"The recorded VALIDATE_DOCUMENT payload should be recognized!"
			);
			strictEqual(recordedResponse.result.length, 2, "The recorded payload carries two messages");

			const responseWithError = {
				...validateDocumentResponse,
				error: { code: -1, message: "Error", data: {} }
			};
			strictEqual(
				ValidateDocumentJsonRpc2Response.isInstance(responseWithError),
				false,
				"Validate Document response should not be valid with both result and error fields"
			);
		});
	});

	suite("Get Document Operation", () => {
		test("Request", () => {
			strictEqual(
				DocumentJsonRpc2Request.GetDocumentJsonRpc2Request.isInstance(getDocumentRequest),
				true
			);

			strictEqual(
				DocumentJsonRpc2Request.GetDocumentJsonRpc2Request.isInstance({
					...multiDeleteDocumentRequest,
					params: {}
				}),
				false,
				"Check with 'docRef' omitted"
			);

			strictEqual(
				DocumentJsonRpc2Request.GetDocumentJsonRpc2Request.isInstance({
					...multiDeleteDocumentRequest,
					params: { docRef: null }
				}),
				false,
				"Check with 'docRef' null"
			);
		});

		test("Response", () => {
			const getDocumentResponse = {
				jsonrpc: "2.0",
				id: "GetDocument",
				result: {
					docRef: "Contract/999",
					documentModelName: "Contract",
					document: {
						name0: "xyz"
					}
				}
			};

			strictEqual(
				GetDocumentJsonRpc2Response.isInstance(getDocumentResponse),
				true,
				"Check operation response recognized"
			);

			const responseWithoutDocument = omitAtPath(getDocumentResponse, ["result", "document"]);
			strictEqual(
				GetDocumentJsonRpc2Response.isInstance(responseWithoutDocument),
				false,
				"Check invalid response (no document)"
			);

			const responseWithoutDocRef = omitAtPath(getDocumentResponse, ["result", "docRef"]);
			strictEqual(
				GetDocumentJsonRpc2Response.isInstance(responseWithoutDocRef),
				false,
				"Check invalid response (no docRef)"
			);

			const responseWithoutDocumentModelName = omitAtPath(getDocumentResponse, [
				"result",
				"documentModelName"
			]);
			strictEqual(
				GetDocumentJsonRpc2Response.isInstance(responseWithoutDocumentModelName),
				false,
				"Check invalid response (no documentModelName)"
			);

			const responseWithoutResult = { jsonrpc: "2.0", id: "GetDocument" };
			strictEqual(
				GetDocumentJsonRpc2Response.isInstance(responseWithoutResult),
				false,
				"Get Document response without result field should not be valid"
			);

			const responseWithWrongDocRefType = replaceAtPath(
				getDocumentResponse,
				["result", "docRef"],
				123
			);
			strictEqual(
				GetDocumentJsonRpc2Response.isInstance(responseWithWrongDocRefType),
				false,
				"Get Document response with wrong docRef type should not be valid"
			);

			const responseWithWrongDocumentModelNameType = replaceAtPath(
				getDocumentResponse,
				["result", "documentModelName"],
				123
			);
			strictEqual(
				GetDocumentJsonRpc2Response.isInstance(responseWithWrongDocumentModelNameType),
				false,
				"Get Document response with wrong documentModelName type should not be valid"
			);

			const responseWithWrongDocumentType = replaceAtPath(
				getDocumentResponse,
				["result", "document"],
				"not an object"
			);
			strictEqual(
				GetDocumentJsonRpc2Response.isInstance(responseWithWrongDocumentType),
				false,
				"Get Document response with wrong document type should not be valid"
			);

			const responseWithError = {
				...getDocumentResponse,
				error: { code: -1, message: "Error", data: {} }
			};
			strictEqual(
				GetDocumentJsonRpc2Response.isInstance(responseWithError),
				false,
				"Get Document response should not be valid with both result and error fields"
			);
		});
	});

	suite("Load Attachment URL Operation", () => {
		test("Request", () => {
			const requestObject = {
				jsonrpc: "2.0",
				id: "LoadAttachmentUrl",
				method: "LOAD_ATTACHMENT_URL",
				params: {
					attachmentId: "Attachment1",
					docRef: "Contract/1"
				}
			};

			strictEqual(
				JsonRpc2Request.isInstance(requestObject),
				true,
				"Document operation not recognized"
			);
		});

		test("Response", () => {
			const responseObject = {
				jsonrpc: "2.0",
				id: "LoadAttachmentUrl",
				result: {
					location: "/attachment/download/attachmentId1?Contract/999"
				}
			};

			strictEqual(
				LoadAttachmentUrlJsonRpc2.Response.isInstance(responseObject),
				true,
				"Check operation response recognized"
			);

			const responseWithEmptyResult = replaceAtPath(responseObject, ["result"], {});
			strictEqual(
				LoadAttachmentUrlJsonRpc2.Response.isInstance(responseWithEmptyResult),
				false,
				"Check invalid response (no location)"
			);
		});
	});
});
