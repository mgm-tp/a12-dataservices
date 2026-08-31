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

import java.util.List;

import org.mockito.Mock;
import org.mockito.testng.MockitoTestNGListener;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Listeners;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.persistence.IDocumentRepository;

import static org.mockito.Mockito.when;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;

@Listeners(MockitoTestNGListener.class)
public class AggregatedDocumentRepositoryTest {

	@Mock private IDocumentRepository repository;
	private AggregatedDocumentRepository aggregatedDocumentRepository;

	@BeforeMethod
	public void setUp() {
		aggregatedDocumentRepository = new AggregatedDocumentRepository(List.of(repository));
	}

	/**
	 * Tests that existsByDocumentReference returns true when any delegate repository finds the document.
	 */
	@Test(description = "Should return true when any delegate repository reports the document as existing")
	public void shouldReturnTrueWhenDelegateRepositoryFindsDocument() {
		// Given
		DocumentReference docRef = new DocumentReference("Policy", "doc-001");
		when(repository.existsByDocumentReference(docRef)).thenReturn(true);

		// When
		boolean result = aggregatedDocumentRepository.existsByDocumentReference(docRef);

		// Then
		assertTrue(result);
	}

	/**
	 * Tests that existsByDocumentReference returns false when no delegate repository finds the document.
	 */
	@Test(description = "Should return false when no delegate repository reports the document as existing")
	public void shouldReturnFalseWhenNoDelegateRepositoryFindsDocument() {
		// Given
		DocumentReference docRef = new DocumentReference("Policy", "doc-001");
		when(repository.existsByDocumentReference(docRef)).thenReturn(false);

		// When
		boolean result = aggregatedDocumentRepository.existsByDocumentReference(docRef);

		// Then
		assertFalse(result);
	}
}
