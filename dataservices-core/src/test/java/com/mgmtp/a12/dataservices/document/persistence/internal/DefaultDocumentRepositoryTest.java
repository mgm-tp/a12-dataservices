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

import org.hibernate.NonUniqueObjectException;
import org.hibernate.exception.ConstraintViolationException;
import org.hibernate.exception.ConstraintViolationException.ConstraintKind;
import org.hibernate.exception.DataException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.document.DataServicesDocument;
import com.mgmtp.a12.dataservices.document.DataServicesDocumentMetadata;
import com.mgmtp.a12.dataservices.document.DocumentMapper;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.internal.DefaultDataServicesDocumentFactory;
import com.mgmtp.a12.dataservices.document.internal.entity.DocumentEntity;
import com.mgmtp.a12.dataservices.document.support.DocumentSupport;
import com.mgmtp.a12.dataservices.exception.ExceptionCodes;
import com.mgmtp.a12.dataservices.exception.ExceptionKeys;
import com.mgmtp.a12.dataservices.exception.ExceptionMessages;
import com.mgmtp.a12.dataservices.exception.IntegrityException;
import com.mgmtp.a12.kernel.md.document.apiV2.immutable.DocumentV2;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertSame;
import static org.testng.Assert.expectThrows;

public class DefaultDocumentRepositoryTest {

	private static final String MODEL_NAME = "BusinessPartner";
	private static final String DOCUMENT_ID = "1";

	private static final String DOCUMENT_ID_IN_USE_MESSAGE = ExceptionMessages.DOCUMENT_ID_IN_USE_MESSAGE.formatted(DOCUMENT_ID);
	private static final String DOCUMENT_INSERT_SQL = "insert into document (content,model_name,id) values (?,?,?)";
	private static final String DOCUMENT_INSERT_IN_SCHEMA_SQL = "insert into \"ds\".\"document\" (content,model_name,id) values (?,?,?)";
	private static final String OTHER_INSERT_SQL = "insert into document_unique_constraint (constraint_name,doc_ref,field_values_hash,model_name,id) values (?,?,?,?,?)";

	private DocumentJpaRepository documentJpaRepository;
	private DocumentMapper documentMapper;
	private DefaultDocumentRepository repository;

	@BeforeMethod public void setUp() {
		documentJpaRepository = mock(DocumentJpaRepository.class);
		documentMapper = mock(DocumentMapper.class);
		repository = new DefaultDocumentRepository(documentJpaRepository,
			mock(DocumentSupport.class),
			mock(ApplicationEventPublisher.class),
			documentMapper,
			mock(DefaultDataServicesDocumentFactory.class));
	}

	@DataProvider(name = "existence") public Object[][] existence() {
		return new Object[][] { { true }, { false } };
	}

	@Test(dataProvider = "existence", description = "Should report existence without loading the document content")
	public void shouldReportExistenceWhenExistsByDocumentReference(boolean exists) {
		when(documentJpaRepository.existsByIdAndModelName(DOCUMENT_ID, MODEL_NAME)).thenReturn(exists);

		assertEquals(repository.existsByDocumentReference(new DocumentReference(MODEL_NAME, DOCUMENT_ID)), exists);

		verify(documentJpaRepository).existsByIdAndModelName(DOCUMENT_ID, MODEL_NAME);
		verifyNoMoreInteractions(documentJpaRepository);
	}

	@Test(description = "Should save and flush the new entity when creating")
	public void shouldSaveAndFlushNewEntityWhenCreating() {
		// Given
		DataServicesDocument document = prepareDocumentToCreate();

		// When
		repository.create(document);

		// Then
		verify(documentJpaRepository).saveAndFlush(any(DocumentEntity.class));
		verify(documentJpaRepository, never()).save(any());
	}

	@DataProvider public Object[][] documentIdInUseFailures() {
		return new Object[][] {
			{ "persist finds the Document Id in the persistence context",
				new DuplicateKeyException("entity already exists", new NonUniqueObjectException(DOCUMENT_ID, DocumentEntity.class.getName())) },
			{ "the flush violates the primary key", integrityViolation(uniqueViolation(DOCUMENT_INSERT_SQL, "document_pkey")) },
			{ "the flush violates the primary key in a schema", integrityViolation(uniqueViolation(DOCUMENT_INSERT_IN_SCHEMA_SQL, "document_pkey")) },
			{ "the flush violates another unique key", integrityViolation(uniqueViolation(OTHER_INSERT_SQL, "other_key")) },
			{ "the unique violation has no SQL", integrityViolation(uniqueViolation(null, "document_pkey")) },
			{ "the flush violates a not-null constraint",
				integrityViolation(new ConstraintViolationException("null value", null, DOCUMENT_INSERT_SQL, ConstraintKind.NOT_NULL, "content")) }
		};
	}

	@Test(dataProvider = "documentIdInUseFailures", description = "Should throw IntegrityException with the Document Id message when the Document Id is in use")
	public void shouldThrowIntegrityExceptionWhenDocumentIdIsInUse(String failureCase, RuntimeException failure) {
		// Given
		DataServicesDocument document = prepareDocumentToCreate();
		doThrow(failure).when(documentJpaRepository).saveAndFlush(any(DocumentEntity.class));

		// When
		IntegrityException exception = expectThrows(IntegrityException.class, () -> repository.create(document));

		// Then
		assertEquals(exception.getCode(), ExceptionCodes.INTEGRITY_EXCEPTION_CODE, failureCase);
		assertEquals(exception.getLongMessage().getKey(), ExceptionKeys.DOCUMENT_INTEGRITY_ERROR_KEY, failureCase);
		assertEquals(exception.getLongMessage().getDefaultMessage(), DOCUMENT_ID_IN_USE_MESSAGE, failureCase);
		assertSame(exception.getCause(), failure, failureCase);
	}

	@DataProvider public Object[][] otherSaveFailures() {
		return new Object[][] {
			{ "the value is too long", integrityViolation(new DataException("value too long", null)) }
		};
	}

	@Test(dataProvider = "otherSaveFailures", description = "Should throw the failure unchanged when the save fails for a reason other than the Document Id")
	public void shouldPropagateFailureWhenSaveFailsForOtherReason(String failureCase, RuntimeException otherFailure) {
		// Given
		DataServicesDocument document = prepareDocumentToCreate();
		doThrow(otherFailure).when(documentJpaRepository).saveAndFlush(any(DocumentEntity.class));

		// When
		RuntimeException thrown = expectThrows(RuntimeException.class, () -> repository.create(document));

		// Then
		assertSame(thrown, otherFailure, failureCase);
	}

	// The Spring Data proxy wraps the Hibernate exception in the same way.
	private static DataIntegrityViolationException integrityViolation(RuntimeException hibernateException) {
		return new DataIntegrityViolationException("could not execute statement", hibernateException);
	}

	private static ConstraintViolationException uniqueViolation(String sql, String constraintName) {
		return new ConstraintViolationException("duplicate key", null, sql, ConstraintKind.UNIQUE, constraintName);
	}

	private DataServicesDocument prepareDocumentToCreate() {
		DataServicesDocument document = mock(DataServicesDocument.class);
		DataServicesDocumentMetadata metadata = mock(DataServicesDocumentMetadata.class);
		DocumentV2 kernelDocument = mock(DocumentV2.class);
		when(document.getKernelDocument()).thenReturn(kernelDocument);
		when(kernelDocument.getDocumentModelId()).thenReturn(MODEL_NAME);
		when(document.getMetadata()).thenReturn(metadata);
		when(metadata.getDocRef()).thenReturn(new DocumentReference(MODEL_NAME, DOCUMENT_ID));
		DocumentEntity entity = new DocumentEntity();
		entity.setId(DOCUMENT_ID);
		entity.setModelName(MODEL_NAME);
		when(documentMapper.toDocumentEntity(any(), any())).thenReturn(entity);
		return document;
	}
}
