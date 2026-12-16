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
package com.mgmtp.a12.dataservices.document;

import java.time.Instant;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.testng.Assert;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.AbstractSpringContextIT;
import com.mgmtp.a12.dataservices.autoconfigure.DataServicesRepositoryConfiguration;
import com.mgmtp.a12.dataservices.common.exception.NotFoundException;
import com.mgmtp.a12.dataservices.constants.DocumentModelConstants;
import com.mgmtp.a12.dataservices.constants.PathConstants;
import com.mgmtp.a12.dataservices.document.internal.DefaultDataServicesDocumentFactory;
import com.mgmtp.a12.dataservices.document.internal.DefaultDocumentIdGenerator;
import com.mgmtp.a12.dataservices.document.internal.MetadataUtils;
import com.mgmtp.a12.dataservices.exception.IntegrityException;
import com.mgmtp.a12.dataservices.utils.internal.KernelUtils;
import com.mgmtp.a12.kernel.md.document.apiV2.DocumentPointer;
import com.mgmtp.a12.kernel.md.document.apiV2.immutable.DocumentV2;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertNotNull;
import static org.testng.Assert.assertNull;
import static org.testng.Assert.assertThrows;
import static org.testng.Assert.assertTrue;
import static org.testng.Assert.expectThrows;

public class DefaultDocumentRepositoryIT extends AbstractSpringContextIT {
	/** The length of the `id` column of the `document` table. */
	private static final int DOCUMENT_ID_COLUMN_LENGTH = 100;

	private DataServicesDocument docAddress;
	@Autowired private DefaultDocumentIdGenerator documentIdGenerator;
	@Autowired private DefaultDataServicesDocumentFactory dataServicesDocumentFactory;
	@Autowired private MetadataUtils metadataUtils;
	@Autowired private PlatformTransactionManager transactionManager;

	@BeforeMethod public void init() throws Exception {
		super.cleanUpTestEnvironment();

		modelsFunctions.createModel(PathConstants.BUSINESS_PARTNER_DOCUMENT_MODEL_PATH);
		modelsFunctions.createModel(PathConstants.ADDRESS_DOCUMENT_MODEL_PATH);

		docAddress = createMockDataServicesDocument(documentFunctions.getKernelDocumentFromFile(
				DocumentModelConstants.ADDRESS_DOCUMENT_MODEL, PathConstants.DOCUMENTS_PATH + "Address.json"),
			DocumentModelConstants.ADDRESS_DOCUMENT_MODEL);
	}

	@Test
	public void repositoryTest() {
		DataServicesRepositoryConfiguration repository = new DataServicesRepositoryConfiguration();
		assertNotNull(repository);
	}

	@Test
	public void createDocumentTest() {
		documentRepository.create(docAddress);
		assertTrue(documentRepository.findByDocumentReference(docAddress.getMetadata().getDocRef()).isPresent());
	}

	@Test
	public void createWrongDocumentTest() {
		assertThrows(NullPointerException.class, () -> createMockDataServicesDocument(null, DocumentModelConstants.ADDRESS_DOCUMENT_MODEL));
	}

	@Test
	public void updateDocumentTest() {
		documentRepository.create(docAddress);
		assertTrue(documentRepository.findByDocumentReference(docAddress.getMetadata().getDocRef()).isPresent());
		DocumentV2 updateDocument = docAddress.getKernelDocument();
		updateDocument = modifyDocument(updateDocument, constructPart("/AddressRoot/Location", new int[] { 1, 1 }, "newLocation"));
		docAddress = dataServicesDocumentFactory.newDataServicesDocument(updateDocument);
		documentRepository.update(docAddress);
		documentRepository.findByDocumentReference(docAddress.getMetadata().getDocRef()).ifPresent(
			dataServicesDocument -> assertFieldExistsAndHasValue(dataServicesDocument.getKernelDocument(), "/AddressRoot/Location", new int[] { 1, 1 },
				"newLocation"));
	}

	@Test
	public void updateWrongDocumentTest() {
		documentRepository.create(docAddress);
		assertTrue(documentRepository.findByDocumentReference(docAddress.getMetadata().getDocRef()).isPresent());
		DocumentV2 updateDocument = docAddress.getKernelDocument();
		updateDocument = modifyDocument(updateDocument, constructPart("/AddressRoot/Location", new int[] { 1, 1 }, "newLocation"));
		docAddress = dataServicesDocumentFactory.newDataServicesDocument(updateDocument);
		DocumentReference docRef = docAddress.getMetadata().getDocRef();

		docRef.setDocumentId("null");
		final DocumentV2 updateDocument2 = metadataUtils.createDocumentMetadata(docAddress.getKernelDocument(), docRef, "tester", Instant.now(), null);
		assertThrows(NotFoundException.class, () -> documentRepository.update(dataServicesDocumentFactory.newDataServicesDocument(updateDocument2)));
	}

	@Test
	public void findDocumentsByDocRefsTest() {
		documentRepository.create(docAddress);
		assertTrue(documentRepository.findByDocumentReference(docAddress.getMetadata().getDocRef()).isPresent());
		List<DataServicesDocument> dataServicesDocumentList = documentRepository.findDocumentsByDocRefs(List.of(docAddress.getMetadata().getDocRef()));
		assertEquals(dataServicesDocumentList.getFirst().getMetadata().getDocRef(), docAddress.getMetadata().getDocRef());
	}

	@Test
	public void supportTest() {
		documentRepository.create(docAddress);
		assertTrue(documentRepository.findByDocumentReference(docAddress.getMetadata().getDocRef()).isPresent());
		assertTrue(documentRepository.supports(docAddress.getKernelDocument()));
	}

	@Transactional
	@Test public void deleteDocumentTest() {
		documentRepository.create(docAddress);
		assertTrue(documentRepository.findByDocumentReference(docAddress.getMetadata().getDocRef()).isPresent());
		documentRepository.delete(docAddress.getMetadata().getDocRef());
		Assert.assertFalse(documentRepository.findByDocumentReference(docAddress.getMetadata().getDocRef()).isPresent());
	}

	@Test(description = "Should report existence when the document is stored")
	public void shouldReportExistenceWhenDocumentStored() {
		documentRepository.create(docAddress);
		assertTrue(documentRepository.existsByDocumentReference(docAddress.getMetadata().getDocRef()));
	}

	@Test(description = "Should report absence when no document with the given id exists")
	public void shouldReportAbsenceWhenDocumentIdUnknown() {
		documentRepository.create(docAddress);
		DocumentReference unknownDocRef = new DocumentReference(docAddress.getMetadata().getDocRef().getDocumentModelName(), "unknownDocumentId");
		Assert.assertFalse(documentRepository.existsByDocumentReference(unknownDocRef));
	}

	@Test(description = "Should report absence when the document id exists under a different model")
	public void shouldReportAbsenceWhenModelNameDoesNotMatch() {
		documentRepository.create(docAddress);
		DocumentReference foreignModelDocRef = new DocumentReference(DocumentModelConstants.BUSINESS_PARTNER_DOCUMENT_MODEL,
			docAddress.getMetadata().getDocRef().getDocumentId());
		Assert.assertFalse(documentRepository.existsByDocumentReference(foreignModelDocRef));
	}

	@Test(description = "Should throw IntegrityException and keep the stored Document when the Document Id is committed by another transaction")
	public void shouldThrowIntegrityExceptionWhenDocumentIdIsCommitted() {
		// Given
		TransactionTemplate transactionTemplate = newTransactionTemplate();
		DocumentReference docRef = docAddress.getMetadata().getDocRef();
		transactionTemplate.executeWithoutResult(status -> documentRepository.create(docAddress));
		String storedBefore = loadStoredJson(docRef);
		DataServicesDocument duplicate = createDocumentWithSameDocRefAndOtherContent();

		// When
		IntegrityException exception = expectThrows(IntegrityException.class,
			() -> transactionTemplate.executeWithoutResult(status -> documentRepository.create(duplicate)));

		// Then
		assertDocumentIdInUse(exception, docRef.getDocumentId());
		assertEquals(loadStoredJson(docRef), storedBefore);
	}

	@Test(description = "Should throw IntegrityException and roll back both creates when one transaction creates the same Document Id twice")
	public void shouldThrowIntegrityExceptionWhenDocumentIdIsCreatedTwiceInOneTransaction() {
		// Given
		TransactionTemplate transactionTemplate = newTransactionTemplate();
		DocumentReference docRef = docAddress.getMetadata().getDocRef();
		DataServicesDocument duplicate = createDocumentWithSameDocRefAndOtherContent();

		// When
		IntegrityException exception = expectThrows(IntegrityException.class, () -> transactionTemplate.executeWithoutResult(status -> {
			documentRepository.create(docAddress);
			documentRepository.create(duplicate);
		}));

		// Then
		assertDocumentIdInUse(exception, docRef.getDocumentId());
		assertFalse(documentRepository.existsByDocumentReference(docRef), "The failed transaction must roll back the first create");
	}

	@Test(description = "Should insert the Document so that the same transaction can read it when the Document Id is free")
	public void shouldInsertDocumentWhenDocumentIdIsFree() {
		// Given
		DocumentReference docRef = docAddress.getMetadata().getDocRef();

		// When / Then
		newTransactionTemplate().executeWithoutResult(status -> {
			documentRepository.create(docAddress);

			assertTrue(documentRepository.findByDocumentReference(docRef).isPresent(), "The same transaction must read the new Document");
		});
		assertTrue(documentRepository.findByDocumentReference(docRef).isPresent(), "The committed Document must be stored");
	}

	@Test(description = "Should throw the original exception and not the Document Id message when the Document Id is longer than the id column")
	public void shouldNotReportDocumentIdInUseWhenDocumentIdIsTooLong() throws Exception {
		// Given
		String tooLongDocumentId = "x".repeat(DOCUMENT_ID_COLUMN_LENGTH + 1);
		DocumentV2 kernelDocument = documentFunctions.getKernelDocumentFromFile(
			DocumentModelConstants.ADDRESS_DOCUMENT_MODEL, PathConstants.DOCUMENTS_PATH + "Address.json");
		kernelDocument = metadataUtils.createDocumentMetadata(kernelDocument,
			new DocumentReference(DocumentModelConstants.ADDRESS_DOCUMENT_MODEL, tooLongDocumentId), "tester", Instant.now(), null);
		DataServicesDocument documentWithTooLongId = dataServicesDocumentFactory.newDataServicesDocument(kernelDocument);

		// When
		Exception exception = expectThrows(Exception.class,
			() -> newTransactionTemplate().executeWithoutResult(status -> documentRepository.create(documentWithTooLongId)));

		// Then
		assertFalse(exception instanceof IntegrityException, "Unexpected Document Id message for a too long Document Id: " + exception);
	}

	private String loadStoredJson(DocumentReference docRef) {
		return documentFunctions.convertDocumentToJson(documentRepository.findByDocumentReference(docRef).orElseThrow());
	}

	private TransactionTemplate newTransactionTemplate() {
		TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
		transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
		return transactionTemplate;
	}

	private DataServicesDocument createDocumentWithSameDocRefAndOtherContent() {
		DocumentV2 changedDocument = modifyDocument(docAddress.getKernelDocument(), constructPart("/AddressRoot/Location", new int[] { 1, 1 }, "otherLocation"));
		return dataServicesDocumentFactory.newDataServicesDocument(changedDocument);
	}

	private DataServicesDocument createMockDataServicesDocument(DocumentV2 document, String modelName) {
		document = metadataUtils.createDocumentMetadata(document, new DocumentReference(modelName, documentIdGenerator.generateId(null).get()), "tester", Instant.now(), null);
		return dataServicesDocumentFactory.newDataServicesDocument(document);
	}

	private DocumentV2 modifyDocument(DocumentV2 document, DocumentPart part) {
		return document.withFieldValue(KernelUtils.fromDocumentPart(part), part.getValue());
	}

	private DocumentPart constructPart(String path, int[] repetitions, Object value) {
		return DocumentPart.builder().path(path).repetitions(repetitions).value(value).build();
	}

	private void assertFieldExistsAndHasValue(DocumentV2 document, String path, int[] repetitions, Object value) {
		DocumentPointer documentPointer = KernelUtils.fromPathAndRepetitions(
			path, repetitions
		);
		Assert.assertNotNull(document.field(documentPointer));

		if (value == null) {
			assertNull(document.fieldValue(documentPointer));
		} else {
			assertEquals(document.fieldValue(documentPointer).toString(), value.toString());
		}
	}
}
