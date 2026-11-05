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
package com.mgmtp.a12.dataservices.document.persistence.internal;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

import org.mockito.AdditionalAnswers;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.constants.DocumentModelConstants;
import com.mgmtp.a12.dataservices.document.DataServicesDocument;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.DocumentReport;
import com.mgmtp.a12.dataservices.document.DocumentValidationResult;
import com.mgmtp.a12.dataservices.document.exception.DocumentValidationException;
import com.mgmtp.a12.dataservices.document.internal.DefaultDataServicesDocument;
import com.mgmtp.a12.dataservices.document.persistence.DocumentComputationStrategy;
import com.mgmtp.a12.dataservices.document.persistence.DocumentValidationStrategy;
import com.mgmtp.a12.kernel.md.document.apiV2.PartiallyKnownDocumentMultiPointer;
import com.mgmtp.a12.kernel.md.document.apiV2.immutable.DocumentV2;
import com.mgmtp.a12.kernel.md.rt.api.IDocumentValidationResult;
import com.mgmtp.a12.kernel.md.rt.api.IMessage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;

/**
 * Tests asserting that the non-error validation results of a successful save are handed, one report per call, to the
 * report consumer passed to {@link com.mgmtp.a12.dataservices.document.DocumentService}, and that the overloads without
 * a consumer simply discard them.
 */
public class DefaultDocumentServiceValidationResultsTest extends AbstractDefaultDocumentServiceTest {

	@Test(description = "Should pass the validation results to the consumer when a save succeeds with warnings only")
	public void shouldPassValidationResultsToConsumerWhenSaveSucceedsWithWarnings() {
		DocumentV2 kernelDocument = prepareCreate();
		IDocumentValidationResult warning = validationResult(message(IMessage.Severity.WARNING, "Check this field"));
		Mockito.when(kernelDocumentService.validateDocument(any(DocumentV2.class), Mockito.eq(null))).thenReturn(Optional.of(warning));
		RecordingConsumer consumer = new RecordingConsumer();

		defaultDocumentService.create(kernelDocument, null, consumer);

		assertThat(consumer.invocationCount).isEqualTo(1);
		assertThat(consumer.validationResults).hasSize(1);
		assertThat(consumer.validationResults.getFirst().getErrorText()).isEqualTo("Check this field");
	}

	@Test(description = "Should pass the validation results to the consumer when a save succeeds with info messages only")
	public void shouldPassValidationResultsToConsumerWhenSaveSucceedsWithInfoMessages() {
		DocumentV2 kernelDocument = prepareCreate();
		IDocumentValidationResult info = validationResult(message(IMessage.Severity.INFO, "Just so you know"));
		Mockito.when(kernelDocumentService.validateDocument(any(DocumentV2.class), Mockito.eq(null))).thenReturn(Optional.of(info));
		RecordingConsumer consumer = new RecordingConsumer();

		defaultDocumentService.create(kernelDocument, null, consumer);

		assertThat(consumer.invocationCount).isEqualTo(1);
		assertThat(consumer.validationResults).hasSize(1);
		assertThat(consumer.validationResults.getFirst().getSeverityType()).isEqualTo(IMessage.Severity.INFO.name());
	}

	@Test(description = "Should call the consumer once per validation result when a save produces several messages")
	public void shouldCallConsumerOncePerValidationResultWhenSaveProducesSeveralMessages() {
		DocumentV2 kernelDocument = prepareCreate();
		IDocumentValidationResult messages = validationResult(
			message(IMessage.Severity.WARNING, "Check this field"),
			message(IMessage.Severity.INFO, "Just so you know")
		);
		Mockito.when(kernelDocumentService.validateDocument(any(DocumentV2.class), Mockito.eq(null))).thenReturn(Optional.of(messages));
		RecordingConsumer consumer = new RecordingConsumer();

		defaultDocumentService.create(kernelDocument, null, consumer);

		assertThat(consumer.invocationCount).isEqualTo(2);
		assertThat(consumer.validationResults).extracting(DocumentValidationResult::getErrorText)
			.containsExactly("Check this field", "Just so you know");
	}

	@Test(description = "Should never call the consumer when the document is fully valid")
	public void shouldNeverCallConsumerWhenDocumentIsFullyValid() {
		DocumentV2 kernelDocument = prepareCreate();
		IDocumentValidationResult valid = validationResult();
		Mockito.when(kernelDocumentService.validateDocument(any(DocumentV2.class), Mockito.eq(null))).thenReturn(Optional.of(valid));
		RecordingConsumer consumer = new RecordingConsumer();

		defaultDocumentService.create(kernelDocument, null, consumer);

		assertThat(consumer.invocationCount).isZero();
		assertThat(consumer.validationResults).isNotNull().isEmpty();
	}

	@Test(description = "Should never call the consumer when validation is skipped")
	public void shouldNeverCallConsumerWhenValidationIsSkipped() {
		DocumentV2 kernelDocument = prepareCreate();
		Mockito.when(kernelDocumentService.validateDocument(any(DocumentV2.class), Mockito.eq(null))).thenReturn(Optional.empty());
		RecordingConsumer consumer = new RecordingConsumer();

		defaultDocumentService.create(kernelDocument, null, consumer);

		assertThat(consumer.invocationCount).isZero();
		assertThat(consumer.validationResults).isNotNull().isEmpty();
	}

	@Test(description = "Should still throw a DocumentValidationException and never call the consumer when errors occur")
	public void shouldStillThrowDocumentValidationExceptionWhenErrorsOccur() {
		DocumentV2 kernelDocument = prepareCreate();
		IDocumentValidationResult failing = validationResult(message(IMessage.Severity.ERROR, "Field is mandatory"));
		Mockito.when(failing.noErrorOccurred()).thenReturn(false);
		Mockito.when(kernelDocumentService.validateDocument(any(DocumentV2.class), Mockito.eq(null))).thenReturn(Optional.of(failing));
		RecordingConsumer consumer = new RecordingConsumer();

		DocumentValidationException exception =
			Assert.expectThrows(DocumentValidationException.class, () -> defaultDocumentService.create(kernelDocument, null, consumer));

		assertThat(exception.getDocumentValidationResults()).hasSize(1);
		assertThat(exception.getDocumentValidationResults().getFirst().getErrorText()).isEqualTo("Field is mandatory");
		assertThat(consumer.invocationCount).isZero();
	}

	@Test(description = "Should pass the validation results to the consumer on the update path when the save succeeds with warnings")
	public void shouldPassValidationResultsToConsumerOnUpdateWhenSaveSucceedsWithWarnings() {
		Locale locale = Locale.GERMANY;
		DocumentReference docRef = prepareUpdate(locale);
		DocumentV2 updatedKernelDocument = updatedKernelDocument(docRef);
		IDocumentValidationResult warning = validationResult(message(IMessage.Severity.WARNING, "Check this field"));
		Mockito.when(kernelDocumentService.validateDocument(any(DocumentV2.class), Mockito.eq(locale))).thenReturn(Optional.of(warning));
		RecordingConsumer consumer = new RecordingConsumer();

		defaultDocumentService.update(docRef, updatedKernelDocument, locale, consumer);

		assertThat(consumer.invocationCount).isEqualTo(1);
		assertThat(consumer.validationResults).hasSize(1);
		assertThat(consumer.validationResults.getFirst().getErrorText()).isEqualTo("Check this field");
	}

	@Test(description = "Should discard the validation results when the create overloads without a consumer are used")
	public void shouldDiscardValidationResultsWhenCreateOverloadsWithoutConsumerAreUsed() {
		DocumentV2 kernelDocument = prepareCreate();
		IDocumentValidationResult warning = validationResult(message(IMessage.Severity.WARNING, "Check this field"));
		Mockito.when(kernelDocumentService.validateDocument(any(DocumentV2.class), Mockito.eq(null))).thenReturn(Optional.of(warning));

		DataServicesDocument twoArgumentResult = defaultDocumentService.create(kernelDocument, null);
		DataServicesDocument fourArgumentResult = defaultDocumentService.create(kernelDocument, null,
			DocumentValidationStrategy.NO_VALIDATION, DocumentComputationStrategy.DEFAULT_CONFIGURATION);

		assertThat(twoArgumentResult).isNotNull();
		assertThat(twoArgumentResult.getKernelDocument()).isNotNull();
		assertThat(fourArgumentResult).isNotNull();
		assertThat(fourArgumentResult.getKernelDocument()).isNotNull();
	}

	@Test(description = "Should discard the validation results when the update overload without a consumer is used")
	public void shouldDiscardValidationResultsWhenUpdateOverloadWithoutConsumerIsUsed() {
		Locale locale = Locale.GERMANY;
		DocumentReference docRef = prepareUpdate(locale);
		DocumentV2 updatedKernelDocument = updatedKernelDocument(docRef);
		IDocumentValidationResult warning = validationResult(message(IMessage.Severity.WARNING, "Check this field"));
		Mockito.when(kernelDocumentService.validateDocument(any(DocumentV2.class), Mockito.eq(locale))).thenReturn(Optional.of(warning));

		DataServicesDocument result = defaultDocumentService.update(docRef, updatedKernelDocument, locale);

		assertThat(result).isNotNull();
		assertThat(result.getKernelDocument()).isNotNull();
	}

	private DocumentV2 prepareCreate() {
		testModelName = DocumentModelConstants.BUSINESS_PARTNER_DOCUMENT_MODEL;
		DocumentV2 kernelDocument = loadDocumentV2(testModelName, DOCUMENT_FILENAME);
		DocumentReference documentReference = DocumentReference.builder()
			.documentModelName(testModelName)
			.documentId(UUID.randomUUID().toString())
			.build();

		Mockito.when(documentRepository.supports(any())).thenReturn(true);
		Mockito.when(documentUtils.generateDocRef(kernelDocument)).thenReturn(documentReference);
		Mockito.when(documentModelUtils.isAbstract(any())).thenReturn(false);
		Mockito.when(kernelDocumentService.computeDocument(any(DocumentV2.class), Mockito.eq(null))).then(AdditionalAnswers.returnsFirstArg());
		return kernelDocument;
	}

	private DocumentReference prepareUpdate(Locale locale) {
		DocumentReference docRef = new DocumentReference(testModelName, "testDocumentId");
		DocumentV2 oldKernelDocument =
			metadataUtils.createDocumentMetadata(loadDocumentV2(testModelName, DOCUMENT_FILENAME), docRef, "admin", Instant.now(), null);
		DefaultDataServicesDocument oldDocument = createDataServicesDocument(docRef, oldKernelDocument);

		Mockito.when(documentRepository.supports(any())).thenReturn(true);
		Mockito.when(documentRepository.findByDocumentReference(any())).thenReturn(Optional.of(oldDocument));
		Mockito.when(kernelDocumentService.computeDocument(any(DocumentV2.class), Mockito.eq(locale))).then(AdditionalAnswers.returnsFirstArg());
		return docRef;
	}

	private DocumentV2 updatedKernelDocument(DocumentReference docRef) {
		DocumentV2 oldKernelDocument =
			metadataUtils.createDocumentMetadata(loadDocumentV2(testModelName, DOCUMENT_FILENAME), docRef, "admin", Instant.now(), null);
		return oldKernelDocument.withFieldValue(DOCUMENT_FIELD_NAME, "testUserName");
	}

	private static IDocumentValidationResult validationResult(IMessage... messages) {
		IDocumentValidationResult validationResult = Mockito.mock(IDocumentValidationResult.class);
		Mockito.when(validationResult.getMessages()).thenReturn(List.of(messages));
		Mockito.when(validationResult.noErrorOccurred()).thenReturn(true);
		return validationResult;
	}

	private static IMessage message(IMessage.Severity severity, String errorText) {
		IMessage message = Mockito.mock(IMessage.class);
		Mockito.when(message.getSeverity()).thenReturn(severity);
		Mockito.when(message.getErrorText()).thenReturn(errorText);
		Mockito.when(message.getMessageType()).thenReturn(IMessage.MessageType.VALUE_ERROR);
		Mockito.when(message.getErrorCode()).thenReturn("SOME_CODE");
		Mockito.when(message.getRulePath()).thenReturn(Optional.empty());
		Mockito.when(message.getErrorFieldPointer()).thenReturn(PartiallyKnownDocumentMultiPointer.of("/A", List.of(0)));
		Mockito.when(message.getReferencedFieldsPointers()).thenReturn(List.of());
		Mockito.when(message.getRefOmissionErrorResponsiblePointers()).thenReturn(List.of());
		return message;
	}

	/**
	 * Records every invocation of the report consumer so that both the number of invocations and the reported
	 * validation results can be asserted.
	 */
	private static final class RecordingConsumer implements Consumer<DocumentReport> {

		private final List<DocumentValidationResult> validationResults = new ArrayList<>();
		private int invocationCount;

		@Override
		public void accept(DocumentReport report) {
			invocationCount++;
			if (report instanceof DocumentValidationResult validationResult) {
				validationResults.add(validationResult);
			}
		}
	}

}
