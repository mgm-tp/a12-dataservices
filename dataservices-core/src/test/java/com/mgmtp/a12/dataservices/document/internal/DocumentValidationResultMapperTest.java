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
package com.mgmtp.a12.dataservices.document.internal;

import java.util.List;
import java.util.Optional;

import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.document.DocumentValidationResult;
import com.mgmtp.a12.kernel.core.rt.a12internal.validation.IResult;
import com.mgmtp.a12.kernel.md.document.apiV2.PartiallyKnownDocumentMultiPointer;
import com.mgmtp.a12.kernel.md.rt.api.IMessage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Tests for the mapping of kernel messages performed by {@link DocumentValidationResultMapper}.
 */
public class DocumentValidationResultMapperTest {

	private static final String DOCUMENT_MODEL_ID = "BusinessPartner";
	private static final String FORMAL_VALIDATION_RULE_NAME = IResult.FORMAL_VALIDATION_RULE_NAME;

	private IMessage message;

	@BeforeMethod
	public void setUp() {
		message = mock(IMessage.class);
		// every getter of the kernel message but the rule path is contractually non-null, so a mock that is not
		// completely stubbed would represent a message the kernel never emits
		when(message.getErrorText()).thenReturn("Field is mandatory");
		when(message.getErrorCode()).thenReturn("MANDATORY_FIELD_EMPTY");
		when(message.getMessageType()).thenReturn(IMessage.MessageType.VALUE_ERROR);
		when(message.getSeverity()).thenReturn(IMessage.Severity.ERROR);
		when(message.getRulePath()).thenReturn(Optional.empty());
		when(message.getReferencedFieldsPointers()).thenReturn(List.of());
		when(message.getRefOmissionErrorResponsiblePointers()).thenReturn(List.of());
		givenErrorFieldPointer("/A/B", List.of(1, 1));
	}

	@Test(description = "Should render the repetition index of every path element into the error field pointer")
	public void shouldRenderFullPointerWhenErrorFieldPointerIsPresent() {
		givenErrorFieldPointer("/A/B/C", List.of(1, 2, 3));

		DocumentValidationResult result = DocumentValidationResultMapper.toDocumentValidationResult(message, DOCUMENT_MODEL_ID);

		assertThat(result.getErrorFieldPointer()).isEqualTo("/A[1]/B[2]/C[3]");
	}

	@Test(description = "Should render the wildcard repetition as its literal value zero")
	public void shouldRenderZeroWhenRepetitionIsWildcard() {
		givenErrorFieldPointer("/A/B", List.of(1, PartiallyKnownDocumentMultiPointer.WILDCARD));

		DocumentValidationResult result = DocumentValidationResultMapper.toDocumentValidationResult(message, DOCUMENT_MODEL_ID);

		assertThat(result.getErrorFieldPointer()).isEqualTo("/A[1]/B[0]");
	}

	@Test(description = "Should render an undetermined repetition as its literal value minus five")
	public void shouldRenderMinusFiveWhenRepetitionIsUnknown() {
		givenErrorFieldPointer("/A/B", List.of(1, PartiallyKnownDocumentMultiPointer.UNKNOWN));

		DocumentValidationResult result = DocumentValidationResultMapper.toDocumentValidationResult(message, DOCUMENT_MODEL_ID);

		assertThat(result.getErrorFieldPointer()).isEqualTo("/A[1]/B[-5]");
	}

	@Test(description = "Should render repetition indices into the referenced fields pointers")
	public void shouldRenderFullPointersWhenReferencedFieldsPointersArePresent() {
		List<PartiallyKnownDocumentMultiPointer> pointers = List.of(pointer("/A/B", List.of(1, 2)), pointer("/C", List.of(3)));
		when(message.getReferencedFieldsPointers()).thenReturn(pointers);

		DocumentValidationResult result = DocumentValidationResultMapper.toDocumentValidationResult(message, DOCUMENT_MODEL_ID);

		assertThat(result.getReferencedFieldsPointers()).containsExactly("/A[1]/B[2]", "/C[3]");
	}

	@Test(description = "Should render repetition indices into the ref omission responsible pointers")
	public void shouldRenderFullPointersWhenRefOmissionPointersArePresent() {
		List<PartiallyKnownDocumentMultiPointer> pointers = List.of(pointer("/A/B", List.of(1, 2)));
		when(message.getRefOmissionErrorResponsiblePointers()).thenReturn(pointers);

		DocumentValidationResult result = DocumentValidationResultMapper.toDocumentValidationResult(message, DOCUMENT_MODEL_ID);

		assertThat(result.getRefOmissionErrorResponsiblePointers()).containsExactly("/A[1]/B[2]");
	}

	@DataProvider(name = "repetitionIndexRenderings")
	public Object[][] repetitionIndexRenderings() {
		return new Object[][] {
			{ "/A/B/C", List.of(1, 2, 3), "/A[1]/B[2]/C[3]" },
			{ "/A/B/C", List.of(1, 0, 3), "/A[1]/B[0]/C[3]" },
			{ "/A/B/C", List.of(1, 2, -5), "/A[1]/B[2]/C[-5]" },
			{ "/A/B/C", List.of(0, 0, 0), "/A[0]/B[0]/C[0]" }
		};
	}

	@Test(dataProvider = "repetitionIndexRenderings",
		description = "Should render every repetition index exactly as the kernel reports it")
	public void shouldRenderRepetitionIndicesAsReportedByTheKernel(String fullName, List<Integer> repetitionIndexes, String expected) {
		givenErrorFieldPointer(fullName, repetitionIndexes);

		DocumentValidationResult result = DocumentValidationResultMapper.toDocumentValidationResult(message, DOCUMENT_MODEL_ID);

		assertThat(result.getErrorFieldPointer()).isEqualTo(expected);
	}

	@Test(description = "Should populate the error text key when a document model id is provided")
	public void shouldPopulateErrorTextKeyWhenDocumentModelIdProvided() {
		DocumentValidationResult result = DocumentValidationResultMapper.toDocumentValidationResult(message, DOCUMENT_MODEL_ID);

		assertThat(result.getErrorTextKey()).isEqualTo("kernel.formalErrors.MANDATORY_FIELD_EMPTY");
	}

	@Test(description = "Should derive the error text key from the rule path when the message has one")
	public void shouldDeriveErrorTextKeyFromRulePathWhenRulePathPresent() {
		when(message.getRulePath()).thenReturn(Optional.of("/A/Rule"));

		DocumentValidationResult result = DocumentValidationResultMapper.toDocumentValidationResult(message, DOCUMENT_MODEL_ID);

		assertThat(result.getErrorTextKey()).isEqualTo("documentModel.ruleErrorMessage.BusinessPartner.A.Rule");
	}

	@Test(description = "Should leave the error text key absent when no document model id is available")
	public void shouldReturnNullErrorTextKeyWhenDocumentModelIdIsNull() {
		DocumentValidationResult result = DocumentValidationResultMapper.toDocumentValidationResult(message, null);

		assertThat(result.getErrorTextKey()).isNull();
		assertThat(result.getErrorFieldPointer()).isEqualTo("/A[1]/B[1]");
	}

	@Test(description = "Should derive the error text key from the error code when the only rule path is the formal validation one")
	public void shouldDeriveErrorTextKeyFromErrorCodeWhenRulePathIsFormalValidation() {
		when(message.getRulePath()).thenReturn(Optional.of(FORMAL_VALIDATION_RULE_NAME));

		DocumentValidationResult result = DocumentValidationResultMapper.toDocumentValidationResult(message, DOCUMENT_MODEL_ID);

		assertThat(result.getErrorTextKey()).isEqualTo("kernel.formalErrors.MANDATORY_FIELD_EMPTY");
	}

	@Test(description = "Should map every existing field when the kernel message is complete")
	public void shouldMapAllExistingFieldsWhenMessageIsComplete() {
		List<PartiallyKnownDocumentMultiPointer> referenced = List.of(pointer("/C", List.of(2)));
		List<PartiallyKnownDocumentMultiPointer> refOmission = List.of(pointer("/D", List.of(3)));
		when(message.getErrorText()).thenReturn("Field is mandatory");
		when(message.getErrorCode()).thenReturn("MANDATORY_FIELD_EMPTY");
		when(message.getMessageType()).thenReturn(IMessage.MessageType.VALUE_ERROR);
		when(message.getSeverity()).thenReturn(IMessage.Severity.WARNING);
		when(message.getRulePath()).thenReturn(Optional.of("/A/Rule"));
		when(message.getReferencedFieldsPointers()).thenReturn(referenced);
		when(message.getRefOmissionErrorResponsiblePointers()).thenReturn(refOmission);
		givenErrorFieldPointer("/A/B", List.of(1, 2));

		DocumentValidationResult result = DocumentValidationResultMapper.toDocumentValidationResult(message, DOCUMENT_MODEL_ID);

		assertThat(result.getErrorText()).isEqualTo("Field is mandatory");
		assertThat(result.getErrorCode()).isEqualTo("MANDATORY_FIELD_EMPTY");
		assertThat(result.getMessageType()).isEqualTo("VALUE_ERROR");
		assertThat(result.getSeverityType()).isEqualTo("WARNING");
		assertThat(result.getRulePath()).isEqualTo("/A/Rule");
		assertThat(result.getErrorFieldPointer()).isEqualTo("/A[1]/B[2]");
		assertThat(result.getReferencedFieldsPointers()).containsExactly("/C[2]");
		assertThat(result.getRefOmissionErrorResponsiblePointers()).containsExactly("/D[3]");
	}

	private void givenErrorFieldPointer(String fullName, List<Integer> repetitionIndexes) {
		PartiallyKnownDocumentMultiPointer errorFieldPointer = pointer(fullName, repetitionIndexes);
		when(message.getErrorFieldPointer()).thenReturn(errorFieldPointer);
	}

	private static PartiallyKnownDocumentMultiPointer pointer(String fullName, List<Integer> repetitionIndexes) {
		return PartiallyKnownDocumentMultiPointer.of(fullName, repetitionIndexes);
	}

}
