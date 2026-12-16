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

import java.io.IOException;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.constants.DocumentModelConstants;
import com.mgmtp.a12.dataservices.constants.PathConstants;
import com.mgmtp.a12.kernel.md.document.apiV2.immutable.DocumentV2;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNull;

/**
 * Integration tests for two concurrent creates of Documents with the same Document Id.
 *
 * The first transaction inserts its Document and stays open. The second transaction then creates a Document with the
 * same Document Id and waits for the row lock on the primary key. The outcome of the first transaction decides the
 * outcome of the second one. Every wait has a timeout, so a lock wait cannot block the build.
 */
public class DocumentCreateConcurrencyIT extends AbstractTransactionIT {

	private static final String FIXED_DOCUMENT_ID = "concurrent-document-id";
	private static final String NAME_OF_FIRST_DOCUMENT = "First";
	private static final String NAME_OF_SECOND_DOCUMENT = "Second";
	private static final long TIMEOUT_SECONDS = 30;
	/** The time that the second create gets to reach the row lock before the first transaction ends. */
	private static final long LOCK_WAIT_MILLIS = 1000;

	private ExecutorService executor;

	@BeforeMethod
	public void setUp() throws Exception {
		cleanUpTestEnvironment();
		modelsFunctions.createModel(PathConstants.BUSINESS_PARTNER_DOCUMENT_MODEL_PATH);
		fixedDocumentIdGenerator.useDocumentId(FIXED_DOCUMENT_ID);
		executor = Executors.newFixedThreadPool(2);
	}

	@AfterMethod(alwaysRun = true)
	public void stopExecutor() {
		if (executor != null) {
			executor.shutdownNow();
		}
	}

	@Test(description = "Should create the first Document and fail the second create when two transactions create the same Document Id")
	public void shouldAllowExactlyOneCreateWhenTwoTransactionsUseSameDocumentId() throws Exception {
		// When
		CreateFailures failures = runConcurrentCreates(false);

		// Then
		assertNull(failures.first(), "The first create must succeed");
		assertDocumentIdInUse(failures.second(), FIXED_DOCUMENT_ID);
		assertEquals(loadStoredName(), NAME_OF_FIRST_DOCUMENT);
	}

	@Test(description = "Should create the second Document when the first transaction with the same Document Id rolls back")
	public void shouldCreateDocumentWhenConcurrentTransactionWithSameDocumentIdRollsBack() throws Exception {
		// When
		CreateFailures failures = runConcurrentCreates(true);

		// Then
		assertNull(failures.first(), "The first transaction must roll back without an error");
		assertNull(failures.second(), "The second create must succeed after the first transaction rolled back");
		assertEquals(loadStoredName(), NAME_OF_SECOND_DOCUMENT);
	}

	/**
	 * Runs two creates with the same Document Id in two threads and returns the failure of each create.
	 *
	 * The first transaction stays open until the second create started and had time to wait for the row lock.
	 */
	private CreateFailures runConcurrentCreates(boolean rollBackFirst) throws Exception {
		CountDownLatch firstCreated = new CountDownLatch(1);
		CountDownLatch secondStarted = new CountDownLatch(1);
		CountDownLatch releaseFirst = new CountDownLatch(1);

		Future<Throwable> first = executor.submit(createTask(newDocument(NAME_OF_FIRST_DOCUMENT), rollBackFirst, () -> { }, () -> {
			firstCreated.countDown();
			awaitLatch(releaseFirst);
		}));
		awaitLatch(firstCreated);
		Future<Throwable> second = executor.submit(createTask(newDocument(NAME_OF_SECOND_DOCUMENT), false, secondStarted::countDown, () -> { }));
		awaitLatch(secondStarted);
		Thread.sleep(LOCK_WAIT_MILLIS);
		releaseFirst.countDown();

		return new CreateFailures(first.get(TIMEOUT_SECONDS, TimeUnit.SECONDS), second.get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
	}

	private DocumentV2 newDocument(String name) throws IOException {
		DocumentV2 document = documentFunctions.getKernelDocumentFromFile(DocumentModelConstants.BUSINESS_PARTNER_DOCUMENT_MODEL,
			PathConstants.DOCUMENTS_PATH + "BusinessPartner-1.json");
		return updateDocumentField(document, NAME_FIELD_PATH, name);
	}

	/**
	 * Returns a task that creates the Document in its own transaction. The task returns the failure, or `null` when the create succeeds.
	 */
	private Callable<Throwable> createTask(DocumentV2 document, boolean rollBack, Runnable beforeCreate, Runnable afterCreate) {
		return () -> {
			try {
				createNewTransactionTemplate().executeWithoutResult(status -> {
					beforeCreate.run();
					documentService.create(document, null);
					afterCreate.run();
					if (rollBack) {
						status.setRollbackOnly();
					}
				});
				return null;
			} catch (Throwable failure) {
				return failure;
			}
		};
	}

	private String loadStoredName() {
		DataServicesDocument stored = documentService.load(new DocumentReference(DocumentModelConstants.BUSINESS_PARTNER_DOCUMENT_MODEL, FIXED_DOCUMENT_ID))
			.orElseThrow(() -> new AssertionError("The Document must be stored"));
		return getFieldValue(stored, NAME_FIELD_PATH);
	}

	private static void awaitLatch(CountDownLatch latch) {
		try {
			if (!latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
				throw new IllegalStateException("Timeout while waiting for the other transaction");
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		}
	}

	/** The failure of the first and of the second create. A `null` value means that the create succeeded. */
	private record CreateFailures(Throwable first, Throwable second) {
	}
}
