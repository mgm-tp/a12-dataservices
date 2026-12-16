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
package com.mgmtp.a12.dataservices.document.uniqueconstraint.internal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.testng.Assert;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.common.exception.NotFoundException;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.uniqueconstraint.DocumentUniquenessCriteriaService;
import com.mgmtp.a12.dataservices.document.uniqueconstraint.ResolvedUniqueConstraint;
import com.mgmtp.a12.dataservices.exception.ExceptionKeys;
import com.mgmtp.a12.kernel.md.document.apiV2.immutable.DocumentV2;
import com.mgmtp.a12.kernel.md.model.api.ILocalizedTextMap;

/**
 * Unit tests for `UniquenessCriteriaServiceDispatcher`.
 */
public class UniquenessCriteriaServiceDispatcherTest {

	private static final String MODEL_NAME = "PersonModel";

	private UniqueConstraintResolver uniqueConstraintResolver;

	@BeforeMethod
	public void setUp() {
		uniqueConstraintResolver = mock(UniqueConstraintResolver.class);
	}

	@Test(enabled = true, description = "Should return the single implementation that supports the Document Model")
	public void shouldReturnSingleImplementationWhenOnlyOneSupportsModel() {
		// Given
		DocumentUniquenessCriteriaService validator = mockValidator(true);
		UniquenessCriteriaServiceDispatcher dispatcher = newDispatcher(validator);

		// When
		DocumentUniquenessCriteriaService selected = dispatcher.select("PersonModel");

		// Then
		Assert.assertSame(selected, validator);
	}

	@Test(enabled = true, description = "Should select the first supporting implementation when several implementations support the Document Model")
	public void shouldSelectFirstSupportingImplementationWhenSeveralSupportModel() {
		// Given the validators in the order the Spring context injects them: the dispatcher does not compare
		// precedences itself, it takes the first supporting implementation of that list.
		DocumentUniquenessCriteriaService extension = mockValidator(true);
		DocumentUniquenessCriteriaService builtIn = mockValidator(true);
		UniquenessCriteriaServiceDispatcher dispatcher = newDispatcher(extension, builtIn);

		// When
		DocumentUniquenessCriteriaService selected = dispatcher.select("HealthClaim");

		// Then
		Assert.assertSame(selected, extension);
	}

	@Test(enabled = true, description = "Should ignore an implementation that does not support the Document Model even when it comes first")
	public void shouldIgnoreImplementationWhenItDoesNotSupportModel() {
		// Given
		DocumentUniquenessCriteriaService nonSupporting = mockValidator(false);
		DocumentUniquenessCriteriaService supporting = mockValidator(true);
		UniquenessCriteriaServiceDispatcher dispatcher = newDispatcher(nonSupporting, supporting);

		// When
		DocumentUniquenessCriteriaService selected = dispatcher.select("PersonModel");

		// Then
		Assert.assertSame(selected, supporting);
	}

	@Test(enabled = true, description = "Should throw a NotFoundException with the not-found key when no implementation supports the Document Model")
	public void shouldThrowNotFoundWhenNoImplementationSupportsModel() {
		// Given
		DocumentUniquenessCriteriaService nonSupporting = mockValidator(false);
		UniquenessCriteriaServiceDispatcher dispatcher = newDispatcher(nonSupporting);

		// When / Then
		NotFoundException exception = Assert.expectThrows(NotFoundException.class, () -> dispatcher.select("PersonModel"));
		Assert.assertEquals(exception.getShortMessage().getKey(), ExceptionKeys.NO_UNIQUENESS_VALIDATOR_FOUND);
	}

	@Test(enabled = true, description = "Should resolve the Document Unique Constraints and hand them to the selected implementation when a document is created")
	public void shouldResolveConstraintsAndDispatchInsertWhenDocumentIsCreated() {
		// Given
		DocumentUniquenessCriteriaService validator = mockValidator(true);
		List<ResolvedUniqueConstraint> constraints = List.of(resolvedConstraint());
		when(uniqueConstraintResolver.resolve(MODEL_NAME)).thenReturn(constraints);
		DocumentV2 document = documentOfModel();
		DocumentReference docRef = docRef();

		// When
		newDispatcher(validator).insert(document, docRef, Locale.GERMAN);

		// Then
		verify(validator).insert(document, docRef, constraints, Locale.GERMAN);
	}

	@Test(enabled = true, description = "Should resolve the Document Unique Constraints and hand them to the selected implementation when a document is updated")
	public void shouldResolveConstraintsAndDispatchUpdateWhenDocumentIsUpdated() {
		// Given
		DocumentUniquenessCriteriaService validator = mockValidator(true);
		List<ResolvedUniqueConstraint> constraints = List.of(resolvedConstraint());
		when(uniqueConstraintResolver.resolve(MODEL_NAME)).thenReturn(constraints);
		DocumentV2 document = documentOfModel();
		DocumentReference docRef = docRef();

		// When
		newDispatcher(validator).update(document, docRef, Locale.GERMAN);

		// Then
		verify(validator).update(document, docRef, constraints, Locale.GERMAN);
	}

	@Test(enabled = true, description = "Should dispatch to the first supporting implementation when a document of a claimed Document Model is created")
	public void shouldDispatchInsertToFirstSupportingImplementationWhenSeveralSupportModel() {
		// Given the validators in the order the Spring context injects them, the extension ahead of the
		// built-in fallback.
		DocumentUniquenessCriteriaService extension = mockValidator(true);
		DocumentUniquenessCriteriaService builtIn = mockValidator(true);
		List<ResolvedUniqueConstraint> constraints = List.of(resolvedConstraint());
		when(uniqueConstraintResolver.resolve(MODEL_NAME)).thenReturn(constraints);
		DocumentV2 document = documentOfModel();
		DocumentReference docRef = docRef();

		// When
		newDispatcher(extension, builtIn).insert(document, docRef, null);

		// Then
		verify(extension).insert(document, docRef, constraints, null);
		verify(builtIn, never()).insert(any(), any(), any(), any());
	}

	@Test(enabled = true, description = "Should skip the dispatch entirely when the Document Model declares no Document Unique Constraints")
	public void shouldSkipDispatchWhenModelDeclaresNoConstraints() {
		// Given a Document Model that no implementation claims: the dispatch has to be skipped before the
		// selection, so that a model without constraints never fails on a missing implementation.
		DocumentUniquenessCriteriaService nonSupporting = mockValidator(false);
		when(uniqueConstraintResolver.resolve(MODEL_NAME)).thenReturn(List.of());
		UniquenessCriteriaServiceDispatcher dispatcher = newDispatcher(nonSupporting);
		DocumentV2 document = documentOfModel();
		DocumentReference docRef = docRef();

		// When
		dispatcher.insert(document, docRef, null);
		dispatcher.update(document, docRef, null);

		// Then
		verify(nonSupporting, never()).insert(any(), any(), any(), any());
		verify(nonSupporting, never()).update(any(), any(), any(), any());
	}

	@Test(enabled = true, description = "Should dispatch deleteByDocRef to the implementation handling the Document Model of the Document Reference")
	public void shouldDispatchDeleteByDocRefToSelectedImplementation() {
		// Given
		DocumentUniquenessCriteriaService validator = mockValidator(true);
		DocumentReference docRef = docRef();

		// When
		newDispatcher(validator).deleteByDocRef(docRef);

		// Then
		verify(validator).deleteByDocRef(docRef);
	}

	@Test(enabled = true, description = "Should select the implementation once and delegate every Document Reference of a batch delete")
	public void shouldSelectImplementationOnceWhenSeveralDocumentReferencesAreDeleted() {
		// Given
		DocumentUniquenessCriteriaService validator = mockValidator(true);
		DocumentReference first = docRef();
		DocumentReference second = docRef();

		// When
		newDispatcher(validator).deleteByDocRefs(MODEL_NAME, List.of(first, second));

		// Then the batch costs one selection, not one per Document Reference.
		verify(validator).supports(MODEL_NAME);
		verify(validator).deleteByDocRef(first);
		verify(validator).deleteByDocRef(second);
	}

	@Test(enabled = true, description = "Should not select any implementation when a batch delete carries no Document Reference")
	public void shouldNotSelectImplementationWhenBatchDeleteIsEmpty() {
		// Given an unclaimed Document Model, so a selection would fail
		DocumentUniquenessCriteriaService nonSupporting = mockValidator(false);

		// When
		newDispatcher(nonSupporting).deleteByDocRefs(MODEL_NAME, List.of());

		// Then
		verify(nonSupporting, never()).deleteByDocRef(any());
	}

	private UniquenessCriteriaServiceDispatcher newDispatcher(DocumentUniquenessCriteriaService... validators) {
		return new UniquenessCriteriaServiceDispatcher(List.of(validators), uniqueConstraintResolver);
	}

	private DocumentV2 documentOfModel() {
		DocumentV2 document = mock(DocumentV2.class);
		when(document.getDocumentModelId()).thenReturn(MODEL_NAME);
		return document;
	}

	private DocumentReference docRef() {
		return new DocumentReference(MODEL_NAME, UUID.randomUUID().toString());
	}

	private ResolvedUniqueConstraint resolvedConstraint() {
		return new ResolvedUniqueConstraint("c1", MODEL_NAME, new LinkedHashSet<>(List.of("person.email")),
			mock(ILocalizedTextMap.class), Map.of());
	}

	/**
	 * Creates a `DocumentUniquenessCriteriaService` mock that claims every Document Model, or none. The precedence
	 * is none of the dispatcher's business — the Spring context has already applied it to the order of the
	 * injected list, which the tests express through the argument order of {@link #newDispatcher}.
	 */
	private DocumentUniquenessCriteriaService mockValidator(boolean supports) {
		DocumentUniquenessCriteriaService validator = mock(DocumentUniquenessCriteriaService.class);
		when(validator.supports(any())).thenReturn(supports);
		return validator;
	}
}
