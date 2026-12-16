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
package com.mgmtp.a12.dataservices.utils.internal;

import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import org.testng.annotations.AfterMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.DocumentSpec;
import com.mgmtp.a12.dataservices.query.DocumentTreeNodeType;
import com.mgmtp.a12.dataservices.query.DocumentTreeResult;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

public class LoadedDocumentReferencesContextHolderTest {

	private static final DocumentReference BUSINESS_PARTNER = new DocumentReference("BusinessPartner", "1");
	private static final DocumentReference CONTRACT = new DocumentReference("Contract", "2");

	@AfterMethod public void tearDown() {
		LoadedDocumentReferencesContextHolder.clear();
	}

	@Test(description = "Should return an empty set when nothing was added")
	public void shouldReturnEmptySetWhenNothingWasAdded() {
		// Given
		LoadedDocumentReferencesContextHolder.open();

		// When / Then
		assertTrue(LoadedDocumentReferencesContextHolder.getAllDocumentReferences().isEmpty());
	}

	@Test(description = "Should hold the reference when a document reference was added")
	public void shouldContainReferenceWhenDocumentReferenceWasAdded() {
		// Given
		LoadedDocumentReferencesContextHolder.open();

		// When
		LoadedDocumentReferencesContextHolder.addDocumentReference(BUSINESS_PARTNER);

		// Then
		assertEquals(LoadedDocumentReferencesContextHolder.getAllDocumentReferences(), Set.of(BUSINESS_PARTNER));
	}

	@Test(description = "Should hold the reference of a document spec when the document spec was added")
	public void shouldContainReferenceOfDocumentSpecWhenDocumentSpecWasAdded() {
		// Given
		LoadedDocumentReferencesContextHolder.open();

		// When
		LoadedDocumentReferencesContextHolder.addDocumentReference(new DocumentSpec(BUSINESS_PARTNER, "{}"));

		// Then
		assertEquals(LoadedDocumentReferencesContextHolder.getAllDocumentReferences(), Set.of(BUSINESS_PARTNER));
	}

	@Test(description = "Should collect the references of all document tree results, regardless of their node type")
	public void shouldCollectAllReferencesWhenResultsContainDocumentTreeResults() {
		// Given
		LoadedDocumentReferencesContextHolder.open();
		List<DocumentTreeResult> results = List.of(
			DocumentTreeResult.builder().docRef(BUSINESS_PARTNER).type(DocumentTreeNodeType.ROOT).build(),
			DocumentTreeResult.builder().docRef(CONTRACT).type(DocumentTreeNodeType.CHILD).build());

		// When
		LoadedDocumentReferencesContextHolder.addDocumentReferencesFromDocumentTreeResults(results);

		// Then
		assertEquals(LoadedDocumentReferencesContextHolder.getAllDocumentReferences(), Set.of(BUSINESS_PARTNER, CONTRACT));
	}

	@Test(description = "Should skip document tree results without a document reference")
	public void shouldIgnoreResultWhenDocumentReferenceIsNull() {
		// Given
		LoadedDocumentReferencesContextHolder.open();
		List<DocumentTreeResult> results = List.of(DocumentTreeResult.builder().build());

		// When
		LoadedDocumentReferencesContextHolder.addDocumentReferencesFromDocumentTreeResults(results);

		// Then
		assertTrue(LoadedDocumentReferencesContextHolder.getAllDocumentReferences().isEmpty());
	}

	/**
	 * Guards the scoping: queries running outside a request - internal queries, scheduled jobs, startup
	 * initialization - must not accumulate references on threads where nothing ever clears them.
	 */
	@Test(description = "Should ignore references added while no scope is open")
	public void shouldIgnoreReferencesWhenNoScopeIsOpen() {
		// When
		LoadedDocumentReferencesContextHolder.addDocumentReference(BUSINESS_PARTNER);

		// Then
		assertTrue(LoadedDocumentReferencesContextHolder.getAllDocumentReferences().isEmpty());
	}

	@Test(description = "Should ignore references added after the scope was closed")
	public void shouldIgnoreReferencesWhenScopeWasClosed() {
		// Given
		LoadedDocumentReferencesContextHolder.open();
		LoadedDocumentReferencesContextHolder.addDocumentReference(BUSINESS_PARTNER);

		// When
		LoadedDocumentReferencesContextHolder.clear();
		LoadedDocumentReferencesContextHolder.addDocumentReference(CONTRACT);

		// Then
		assertTrue(LoadedDocumentReferencesContextHolder.getAllDocumentReferences().isEmpty());
	}

	@Test(description = "Should discard the references of the previous scope when a new scope is opened")
	public void shouldDiscardPreviousReferencesWhenScopeIsReopened() {
		// Given
		LoadedDocumentReferencesContextHolder.open();
		LoadedDocumentReferencesContextHolder.addDocumentReference(BUSINESS_PARTNER);

		// When
		LoadedDocumentReferencesContextHolder.open();
		LoadedDocumentReferencesContextHolder.addDocumentReference(CONTRACT);

		// Then
		assertEquals(LoadedDocumentReferencesContextHolder.getAllDocumentReferences(), Set.of(CONTRACT));
	}

	@Test(description = "Should not expose references added by another thread")
	public void shouldNotSeeReferencesOfOtherThreadWhenAddedConcurrently() throws InterruptedException {
		// Given
		LoadedDocumentReferencesContextHolder.open();
		AtomicReference<Set<DocumentReference>> otherThreadReferences = new AtomicReference<>();
		Thread other = new Thread(() -> {
			LoadedDocumentReferencesContextHolder.open();
			LoadedDocumentReferencesContextHolder.addDocumentReference(CONTRACT);
			otherThreadReferences.set(LoadedDocumentReferencesContextHolder.getAllDocumentReferences());
			LoadedDocumentReferencesContextHolder.clear();
		});

		// When
		other.start();
		other.join();

		// Then
		assertEquals(otherThreadReferences.get(), Set.of(CONTRACT));
		assertTrue(LoadedDocumentReferencesContextHolder.getAllDocumentReferences().isEmpty());
	}
}
