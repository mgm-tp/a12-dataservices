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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.mockito.AdditionalAnswers;
import org.mockito.InOrder;
import org.testng.Assert;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.common.exception.NotFoundException;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.exception.ExceptionKeys;
import com.mgmtp.a12.kernel.md.document.apiV2.immutable.DocumentV2;

/**
 * Unit tests for the hand-over of Document Unique Constraint enforcement from `DefaultDocumentService` to
 * `UniquenessCriteriaServiceDispatcher`.
 *
 * The service hands over the document and its Document Reference and nothing else: resolving the constraints
 * and selecting the `DocumentUniquenessCriteriaService` happens inside the dispatcher and is covered by
 * `UniquenessCriteriaServiceDispatcherTest`. What matters here is that the hand-over happens at all, and at the
 * right point of each save path.
 */
public class DefaultDocumentServiceUniquenessDispatchTest extends AbstractDefaultDocumentServiceTest {

	@Test(enabled = true, description = "Should enforce the Document Unique Constraints before the document reaches the Document Repository on create")
	public void shouldEnforceConstraintsBeforeRepositoryOnCreate() {
		// Given
		DocumentV2 kernelDocument = loadDocumentV2(testModelName, DOCUMENT_FILENAME);
		DocumentReference documentReference = new DocumentReference(testModelName, UUID.randomUUID().toString());
		when(documentRepository.supports(any())).thenReturn(true);
		when(documentUtils.generateDocRef(kernelDocument)).thenReturn(documentReference);
		when(documentModelUtils.isAbstract(any())).thenReturn(false);
		when(kernelDocumentService.computeDocument(any(DocumentV2.class), eq(null))).then(AdditionalAnswers.returnsFirstArg());

		// When
		defaultDocumentService.create(kernelDocument, null);

		// Then a violated constraint rejects the save instead of being detected after the row is written.
		InOrder inOrder = inOrder(uniquenessCriteriaServiceDispatcher, documentRepository);
		inOrder.verify(uniquenessCriteriaServiceDispatcher).insert(any(DocumentV2.class), eq(documentReference), nullable(Locale.class));
		inOrder.verify(documentRepository).create(any());
	}

	@Test(enabled = true, description = "Should enforce the Document Unique Constraints before the document reaches the Document Repository on update")
	public void shouldEnforceConstraintsBeforeRepositoryOnUpdate() {
		// Given
		DocumentReference documentReference = new DocumentReference(testModelName, UUID.randomUUID().toString());
		DocumentV2 kernelDocument = loadDocumentV2(testModelName, DOCUMENT_FILENAME);
		kernelDocument = metadataUtils.createDocumentMetadata(kernelDocument, documentReference, userName, Instant.now(), null);
		when(documentRepository.supports(any())).thenReturn(true);
		when(documentRepository.findByDocumentReference(documentReference))
			.thenReturn(Optional.of(createDataServicesDocument(documentReference, kernelDocument)));
		when(kernelDocumentService.computeDocument(any(DocumentV2.class), eq(null))).then(AdditionalAnswers.returnsFirstArg());

		// When
		defaultDocumentService.update(documentReference, kernelDocument, null);

		// Then the constraints are enforced before the repository, as on create.
		InOrder inOrder = inOrder(uniquenessCriteriaServiceDispatcher, documentRepository);
		inOrder.verify(uniquenessCriteriaServiceDispatcher).update(any(DocumentV2.class), eq(documentReference), nullable(Locale.class));
		inOrder.verify(documentRepository).update(any());
	}

	@Test(enabled = true, description = "Should release the uniqueness state only after the document is deleted")
	public void shouldReleaseUniquenessStateAfterDocumentIsDeleted() {
		// Given
		DocumentReference documentReference = new DocumentReference(testModelName, UUID.randomUUID().toString());
		DocumentV2 kernelDocument = loadDocumentV2(testModelName, DOCUMENT_FILENAME);
		kernelDocument = metadataUtils.createDocumentMetadata(kernelDocument, documentReference, userName, Instant.now(), null);
		when(documentRepository.findByDocumentReference(documentReference))
			.thenReturn(Optional.of(createDataServicesDocument(documentReference, kernelDocument)));
		when(documentRepository.supports(any())).thenReturn(true);

		// When
		defaultDocumentService.delete(documentReference);

		// Then the state is released only after the document is gone, which is the documented contract of
		// `deleteByDocRef` and the reverse of the create and update order.
		InOrder inOrder = inOrder(documentRepository, uniquenessCriteriaServiceDispatcher);
		inOrder.verify(documentRepository).delete(documentReference);
		inOrder.verify(uniquenessCriteriaServiceDispatcher).deleteByDocRef(documentReference);
	}

	@Test(enabled = true, description = "Should hand over one batch per Document Model when several documents of different models are deleted")
	public void shouldHandOverOneBatchPerModelWhenSeveralDocumentsAreDeleted() {
		// Given
		DocumentReference first = documentReferences.get(0);
		DocumentReference second = documentReferences.get(1);
		dataServicesCoreProperties.getDocuments().getMultiDelete().setLimit(100);
		when(documentRepository.supports(any(), any())).thenReturn(true);

		// When
		defaultDocumentService.deleteAll(documentReferences);

		// Then
		verify(uniquenessCriteriaServiceDispatcher).deleteByDocRefs(first.getDocumentModelName(), List.of(first));
		verify(uniquenessCriteriaServiceDispatcher).deleteByDocRefs(second.getDocumentModelName(), List.of(second));
	}

	@Test(enabled = true, description = "Should not write the document when no validator supports the Document Model")
	public void shouldNotWriteDocumentWhenNoValidatorSupportsTheDocumentModel() {
		// Given
		DocumentV2 kernelDocument = loadDocumentV2(testModelName, DOCUMENT_FILENAME);
		DocumentReference documentReference = new DocumentReference(testModelName, UUID.randomUUID().toString());
		when(documentRepository.supports(any())).thenReturn(true);
		when(documentUtils.generateDocRef(kernelDocument)).thenReturn(documentReference);
		when(documentModelUtils.isAbstract(any())).thenReturn(false);
		when(kernelDocumentService.computeDocument(any(DocumentV2.class), eq(null))).then(AdditionalAnswers.returnsFirstArg());
		doThrow(new NotFoundException(ExceptionKeys.NO_UNIQUENESS_VALIDATOR_FOUND, "No Document Uniqueness Criteria Service found"))
			.when(uniquenessCriteriaServiceDispatcher).insert(any(DocumentV2.class), any(DocumentReference.class), nullable(Locale.class));

		// When / Then
		Assert.assertThrows(NotFoundException.class, () -> defaultDocumentService.create(kernelDocument, null));
		verify(documentRepository, never()).create(any());
	}
}
