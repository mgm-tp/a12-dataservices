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
package com.mgmtp.a12.dataservices.document.operation.internal;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.apache.commons.lang3.RandomStringUtils;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.MockitoAnnotations;
import org.mockito.testng.MockitoTestNGListener;
import org.testng.Assert;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Listeners;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.common.anonymizing.Anonymizer;
import com.mgmtp.a12.dataservices.common.exception.BaseException;
import com.mgmtp.a12.dataservices.document.DataServicesDocument;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.DocumentReferenceResult;
import com.mgmtp.a12.dataservices.document.DocumentService;
import com.mgmtp.a12.dataservices.document.DocumentReport;
import com.mgmtp.a12.dataservices.document.DocumentValidationResult;
import com.mgmtp.a12.dataservices.document.exception.DocumentValidationException;
import com.mgmtp.a12.dataservices.document.internal.DefaultDataServicesDocument;
import com.mgmtp.a12.dataservices.document.internal.DefaultDocumentMetadata;
import com.mgmtp.a12.dataservices.document.support.DocumentSupport;
import com.mgmtp.a12.dataservices.exception.ExceptionCodes;
import com.mgmtp.a12.dataservices.exception.ExceptionKeys;
import com.mgmtp.a12.dataservices.exception.ExceptionMessages;
import com.mgmtp.a12.dataservices.exception.IntegrityException;
import com.mgmtp.a12.dataservices.rpc.RemoteOperation;
import com.mgmtp.a12.dataservices.rpc.RpcException;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.fail;

@Listeners(MockitoTestNGListener.class)
public class AddDocumentOperationTest {

	private static final String DOCUMENT_ID_IN_USE_MESSAGE = ExceptionMessages.DOCUMENT_ID_IN_USE_MESSAGE.formatted("42");

	@InjectMocks private AddDocumentOperation addDocumentOperation;

	@Mock private DocumentSupport documentSupport;
	@Mock private DocumentService documentService;
	@Mock private Anonymizer anonymizer;
	@Mock private DefaultDocumentMetadata documentMetadata;
	private final ObjectMapper objectMapper = new ObjectMapper();

	private AutoCloseable openMocks;
	private DataServicesDocument dataServicesDocument;
	private ObjectNode jsonDocument;
	private final String testDocumentModelName = "BusinessPartner";

	@BeforeMethod
	public void setUp() {
		openMocks = MockitoAnnotations.openMocks(documentMetadata);
		dataServicesDocument = new DefaultDataServicesDocument(null, documentMetadata);
		jsonDocument = objectMapper.createObjectNode();
		jsonDocument.put("name", "John Doe");
	}

	@AfterMethod
	public void tearDown() throws Exception {
		if (openMocks != null) {
			openMocks.close();
		}
	}

	@Test public void testAddDocument_success() {
		Mockito.when(documentService.create(Mockito.any(), Mockito.any(), Mockito.any())).thenReturn(dataServicesDocument);
		Mockito.when(documentMetadata.getDocRef()).thenReturn(new DocumentReference("BusinessPartner", "1"));

		addDocumentOperation.rpc(testDocumentModelName, jsonDocument, null);

		Mockito.verify(documentSupport, Mockito.times(1)).convertJSONToDocument(Mockito.anyString(), Mockito.any(JsonNode.class));
		Mockito.verify(documentService, Mockito.times(1)).create(Mockito.any(), Mockito.any(), Mockito.any());
	}

	@Test
	public void testAddDocument_baseException() {
		Mockito.doThrow(IntegrityException.class)
			.when(documentService)
			.create(Mockito.any(), Mockito.any(), Mockito.any());

		try {
			addDocumentOperation.rpc(testDocumentModelName, jsonDocument, null);
			fail("Expected exception");
		} catch (BaseException e) {
			assertEquals(e.getShortMessage().getDefaultMessage(), "Could not create document");
		} catch (Exception e) {
			fail("Expected BaseException");
		}
	}

	@Test(description = "Should propagate DocumentValidationException with extraDetails preserved")
	public void shouldPropagateDocumentValidationExceptionWithExtraDetails() {
		List<DocumentValidationResult> results = List.of(DocumentValidationResult.builder().errorText("Field X is required").build());
		DocumentValidationException exception = new DocumentValidationException(results, "Validation failed");
		Mockito.doThrow(exception)
			.when(documentService)
			.create(Mockito.any(), Mockito.any(), Mockito.any());

		try {
			addDocumentOperation.rpc(testDocumentModelName, jsonDocument, null);
			fail("Expected DocumentValidationException");
		} catch (DocumentValidationException e) {
			assertThat(e.getExtraDetails()).isEqualTo(Map.of("documentValidationResults", results));
		}
	}

	@Test
	public void testAddDocument_unknownException() {
		Mockito.doThrow(RuntimeException.class)
			.when(documentService)
			.create(Mockito.any(), Mockito.any(), Mockito.any());

		try {
			addDocumentOperation.rpc(testDocumentModelName, jsonDocument, null);
			fail("Expected RpcException");
		} catch (RpcException e) {
			assertEquals(e.getOperationError().getOperationId(), RemoteOperation.RemoteOperationHelper.getOperationId(AddDocumentOperation.class));
		} catch (Exception e) {
			fail("Expected RpcException");
		}
	}

	@Test
	public void testAddDocument_withExceptionWithoutKey() {
		String errorMessage = RandomStringUtils.randomAlphabetic(20);
		Mockito.doThrow(new IntegrityException(errorMessage))
			.when(documentService)
			.create(Mockito.any(), Mockito.any(), Mockito.any());

		try {
			addDocumentOperation.rpc(testDocumentModelName, jsonDocument, null);
			Assert.fail("Expected IntegrityException");
		} catch (IntegrityException e) {
			Assert.assertNotNull(e.getShortMessage());
			Assert.assertEquals(e.getShortMessage().getKey(), ExceptionKeys.ADD_DOCUMENT_ERROR_KEY);
			Assert.assertEquals(e.getShortMessage().getDefaultMessage(), "Could not create document");

			Assert.assertNotNull(e.getLongMessage());
			Assert.assertEquals(e.getLongMessage().getKey(), ExceptionKeys.ADD_DOCUMENT_ERROR_KEY);
			Assert.assertEquals(e.getLongMessage().getDefaultMessage(), "Could not create document");
		}
	}

	@Test(description = "Should return both the document reference and the validation results when the creation succeeds")
	public void shouldReturnDocRefAndValidationResultsWhenAddSucceeds() {
		DocumentReference documentReference = new DocumentReference("BusinessPartner", "1");
		List<DocumentValidationResult> validationResults = List.of(DocumentValidationResult.builder().errorText("Check this field").build());
		DataServicesDocument savedDocument = Mockito.mock(DataServicesDocument.class);
		Mockito.when(savedDocument.getMetadata()).thenReturn(documentMetadata);
		Mockito.when(documentMetadata.getDocRef()).thenReturn(documentReference);
		Mockito.when(documentService.create(Mockito.any(), Mockito.any(), Mockito.any())).thenAnswer(invocation -> {
			Consumer<DocumentReport> reportConsumer = invocation.getArgument(2);
			validationResults.forEach(reportConsumer);
			return savedDocument;
		});

		DocumentReferenceResult result = addDocumentOperation.rpc(testDocumentModelName, jsonDocument, null);

		assertThat((Object) result.docRef()).isEqualTo(documentReference);
		assertThat(result.validationResults()).isEqualTo(validationResults);
	}

	@Test(description = "Should keep the docRef accessor working once validation results are added to the result record")
	public void shouldKeepDocRefAccessorWhenValidationResultsAdded() {
		DocumentReference documentReference = new DocumentReference("BusinessPartner", "1");
		Mockito.when(documentService.create(Mockito.any(), Mockito.any(), Mockito.any())).thenReturn(dataServicesDocument);
		Mockito.when(documentMetadata.getDocRef()).thenReturn(documentReference);

		DocumentReferenceResult result = addDocumentOperation.rpc(testDocumentModelName, jsonDocument, null);

		assertThat((Object) result.docRef()).isEqualTo(documentReference);
		assertThat(result.validationResults()).isEmpty();
	}

	@Test(description = "Should keep the Document Id message as long message and not name the Document Model when the Document Id is in use")
	public void shouldKeepDocumentIdInLongMessageWhenDocumentIdIsInUse() {
		// Given
		IntegrityException exception = new IntegrityException(ExceptionKeys.DOCUMENT_INTEGRITY_ERROR_KEY, DOCUMENT_ID_IN_USE_MESSAGE,
			new RuntimeException("duplicate key"));
		Mockito.doThrow(exception)
			.when(documentService)
			.create(Mockito.any(), Mockito.any(), Mockito.any());

		// When
		IntegrityException thrown =
			Assert.expectThrows(IntegrityException.class, () -> addDocumentOperation.rpc(testDocumentModelName, jsonDocument, null));

		// Then
		Assert.assertSame(thrown, exception);
		assertEquals(thrown.getCode(), ExceptionCodes.INTEGRITY_EXCEPTION_CODE);
		assertEquals(thrown.getLongMessage().getKey(), ExceptionKeys.DOCUMENT_INTEGRITY_ERROR_KEY);
		assertEquals(thrown.getLongMessage().getDefaultMessage(), DOCUMENT_ID_IN_USE_MESSAGE);
		assertEquals(thrown.getShortMessage().getKey(), ExceptionKeys.ADD_DOCUMENT_ERROR_KEY);
		assertThat(thrown.getShortMessage().getDefaultMessage()).doesNotContain(testDocumentModelName);
	}
}
