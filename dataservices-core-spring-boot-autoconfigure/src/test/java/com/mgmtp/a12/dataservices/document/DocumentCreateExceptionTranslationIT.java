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

import java.util.Locale;
import java.util.UUID;

import org.hibernate.NonUniqueObjectException;
import org.hibernate.exception.ConstraintViolationException;
import org.hibernate.exception.ConstraintViolationException.ConstraintKind;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.support.TransactionTemplate;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.document.internal.entity.DocumentEntity;
import com.mgmtp.a12.dataservices.document.persistence.internal.DocumentJpaRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;
import static org.testng.Assert.expectThrows;

/**
 * Characterizes the exceptions of an insert with a Document Id that is in use.
 *
 * The tests call `DocumentJpaRepository.saveAndFlush` with a new entity in the same way as `DefaultDocumentRepository` does. The repository
 * catches exactly these exceptions, so a Hibernate or Spring upgrade that changes them makes these tests fail.
 */
public class DocumentCreateExceptionTranslationIT extends AbstractTransactionIT {

	private static final String PROBE_MODEL_NAME = "ProbeModel";

	@PersistenceContext(unitName = "dsPersistenceUnit") private EntityManager entityManager;
	@Autowired private DocumentJpaRepository documentJpaRepository;

	private String documentId;

	@BeforeMethod
	public void setUp() {
		cleanUpTestEnvironment();
		documentId = UUID.randomUUID().toString();
	}

	@AfterMethod(alwaysRun = true)
	public void removeProbeDocument() {
		createNewTransactionTemplate().executeWithoutResult(status -> entityManager.createQuery("delete from DocumentEntity d where d.id = :id")
			.setParameter("id", documentId)
			.executeUpdate());
	}

	@Test(description = "Should throw DataIntegrityViolationException caused by a unique violation of the Document insert when the database already stores the Document Id")
	public void shouldThrowDataIntegrityViolationWhenPrimaryKeyIsViolatedInDatabase() {
		// Given
		TransactionTemplate transactionTemplate = createNewTransactionTemplate();
		transactionTemplate.executeWithoutResult(status -> documentJpaRepository.saveAndFlush(newEntity()));

		// When
		DataIntegrityViolationException exception = expectThrows(DataIntegrityViolationException.class,
			() -> transactionTemplate.executeWithoutResult(status -> documentJpaRepository.saveAndFlush(newEntity())));

		// Then
		ConstraintViolationException violation = (ConstraintViolationException) exception.getCause();
		assertEquals(violation.getKind(), ConstraintKind.UNIQUE);
		assertTrue(violation.getSQL().toLowerCase(Locale.ROOT).startsWith("insert into document ("), "Unexpected SQL: " + violation.getSQL());
	}

	@Test(description = "Should throw DuplicateKeyException caused by NonUniqueObjectException when the Document Id is already in the persistence context")
	public void shouldThrowDuplicateKeyExceptionWhenDocumentIdIsAlreadyInPersistenceContext() {
		// Given
		TransactionTemplate transactionTemplate = createNewTransactionTemplate();

		// When
		DuplicateKeyException exception = expectThrows(DuplicateKeyException.class, () -> transactionTemplate.executeWithoutResult(status -> {
			documentJpaRepository.save(newEntity());
			documentJpaRepository.save(newEntity());
		}));

		// Then
		assertTrue(exception.getCause() instanceof NonUniqueObjectException, "Unexpected cause: " + exception.getCause());
	}

	private DocumentEntity newEntity() {
		return DocumentEntity.builder().id(documentId).modelName(PROBE_MODEL_NAME).content("{}").build();
	}
}
