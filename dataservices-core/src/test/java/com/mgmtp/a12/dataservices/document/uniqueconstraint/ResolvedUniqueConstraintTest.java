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
package com.mgmtp.a12.dataservices.document.uniqueconstraint;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.testng.Assert;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.uniqueconstraint.CheckUniquenessResult;
import com.mgmtp.a12.kernel.md.model.api.IDocumentUniquenessCriterion;
import com.mgmtp.a12.kernel.md.model.api.ILocalizedTextMap;

/**
 * Unit tests for `ResolvedUniqueConstraint`.
 */
public class ResolvedUniqueConstraintTest {

	@Test(enabled = true, description = "Should compose the error key from the topmost model name and the constraint name")
	public void shouldComposeErrorKeyFromTopmostModelNameAndConstraintNameWhenErrorKeyRequested() {
		// Given
		ResolvedUniqueConstraint constraint = buildConstraint("UniquePersonName", "PersonModel",
			List.of("/PersonRoot/firstName"), Map.of());

		// When
		String errorKey = constraint.errorKey();

		// Then
		Assert.assertEquals(errorKey, "error.document.unique.constraint.violation.PersonModel.UniquePersonName");
	}

	@Test(enabled = true, description = "Should build the localized error messages for every locale declared by the Document Model header")
	public void shouldBuildLocalizedErrorMessagesForEveryModelLocaleWhenCreatedFromCriterion() {
		// Given
		IDocumentUniquenessCriterion criterion = buildCriterion("UniquePersonName", "/PersonRoot/firstName");
		ILocalizedTextMap errorMessage = mock(ILocalizedTextMap.class);
		when(errorMessage.getOrDefault(Locale.ENGLISH, null)).thenReturn("Name must be unique");
		when(errorMessage.getOrDefault(Locale.GERMAN, null)).thenReturn("Name muss eindeutig sein");
		when(criterion.getErrorMessage()).thenReturn(errorMessage);

		// When
		ResolvedUniqueConstraint resolved = ResolvedUniqueConstraint.of(criterion, "PersonModel", List.of(Locale.ENGLISH, Locale.GERMAN));

		// Then
		Assert.assertEquals(resolved.localizedErrorMessages().get(Locale.ENGLISH.toLanguageTag()), "Name must be unique");
		Assert.assertEquals(resolved.localizedErrorMessages().get(Locale.GERMAN.toLanguageTag()), "Name muss eindeutig sein");
	}

	@Test(enabled = true, description = "Should skip locales without a declared text when building the localized error messages")
	public void shouldSkipLocalesWithoutTextWhenBuildingLocalizedErrorMessages() {
		// Given
		IDocumentUniquenessCriterion criterion = buildCriterion("UniquePersonName", "/PersonRoot/firstName");
		ILocalizedTextMap errorMessage = mock(ILocalizedTextMap.class);
		when(errorMessage.getOrDefault(Locale.ENGLISH, null)).thenReturn("Name must be unique");
		when(errorMessage.getOrDefault(Locale.GERMAN, null)).thenReturn(null);
		when(criterion.getErrorMessage()).thenReturn(errorMessage);

		// When
		ResolvedUniqueConstraint resolved = ResolvedUniqueConstraint.of(criterion, "PersonModel", List.of(Locale.ENGLISH, Locale.GERMAN));

		// Then
		Assert.assertFalse(resolved.localizedErrorMessages().containsKey(Locale.GERMAN.toLanguageTag()));
	}

	@Test(enabled = true, description = "Should return the declared message when a message exists for the requested locale")
	public void shouldReturnDeclaredMessageWhenMessageExistsForRequestedLocale() {
		// Given
		ILocalizedTextMap errorMessage = mock(ILocalizedTextMap.class);
		when(errorMessage.getOrDefault(Locale.ENGLISH, "fallback")).thenReturn("Name must be unique");
		ResolvedUniqueConstraint constraint = new ResolvedUniqueConstraint(
			"UniquePersonName", "PersonModel", new LinkedHashSet<>(List.of("/PersonRoot/firstName")), errorMessage, Map.of());

		// When
		String message = constraint.localizedErrorMessage(Locale.ENGLISH, "fallback");

		// Then
		Assert.assertEquals(message, "Name must be unique");
	}

	@Test(enabled = true, description = "Should return the fallback text when no message exists for the requested locale")
	public void shouldReturnFallbackWhenNoMessageExistsForRequestedLocale() {
		// Given
		ILocalizedTextMap errorMessage = mock(ILocalizedTextMap.class);
		doAnswer(invocation -> invocation.getArgument(1)).when(errorMessage).getOrDefault(any(), any());
		ResolvedUniqueConstraint constraint = new ResolvedUniqueConstraint(
			"UniquePersonName", "PersonModel", new LinkedHashSet<>(List.of("/PersonRoot/firstName")), errorMessage, Map.of());

		// When
		String message = constraint.localizedErrorMessage(Locale.FRENCH, "default text");

		// Then
		Assert.assertEquals(message, "default text");
	}

	@Test(enabled = true, description = "Should map every field of the constraint to the resulting violation")
	public void shouldMapAllFieldsToViolationWhenViolationIsBuilt() {
		// Given
		ResolvedUniqueConstraint constraint = buildConstraint("UniquePersonName", "PersonModel",
			List.of("/PersonRoot/firstName"), Map.of("en", "Name must be unique"));
		DocumentReference conflictingDocRef = new DocumentReference("PersonModel/doc-002");

		// When
		CheckUniquenessResult violation = constraint.toViolation(conflictingDocRef);

		// Then
		Assert.assertEquals(violation.modelName(), "PersonModel");
		Assert.assertEquals(violation.constraintName(), "UniquePersonName");
		Assert.assertEquals(violation.conflictingDocRef(), conflictingDocRef);
		Assert.assertEquals(violation.errorMessage(), Map.of("en", "Name must be unique"));
		Assert.assertEquals(violation.fieldFullNames(), List.of("/PersonRoot/firstName"));
		Assert.assertEquals(violation.errorKey(), constraint.errorKey());
	}

	@Test(enabled = true, description = "Should report the topmost model name as the violation model name when the constraint is inherited")
	public void shouldUseTopmostModelNameAsViolationModelNameWhenConstraintIsInherited() {
		// Given
		ResolvedUniqueConstraint constraint = buildConstraint("UniquePersonName", "ParentModel",
			List.of("/PersonRoot/firstName"), Map.of());

		// When
		CheckUniquenessResult violation = constraint.toViolation(new DocumentReference("ParentModel/doc-002"));

		// Then
		Assert.assertEquals(violation.modelName(), "ParentModel");
	}

	@Test(enabled = true, description = "Should preserve the field order when the violation is built")
	public void shouldPreserveFieldOrderWhenViolationIsBuilt() {
		// Given
		ResolvedUniqueConstraint constraint = buildConstraint("UniqueFullName", "PersonModel",
			List.of("/PersonRoot/lastName", "/PersonRoot/firstName"), Map.of());

		// When
		CheckUniquenessResult violation = constraint.toViolation(new DocumentReference("PersonModel/doc-002"));

		// Then
		Assert.assertEquals(List.copyOf(violation.fieldFullNames()), List.of("/PersonRoot/lastName", "/PersonRoot/firstName"));
	}

	@Test(enabled = true, description = "Should reject a null component when the canonical constructor is invoked")
	public void shouldRejectNullComponentWhenConstructed() {
		// Given
		ILocalizedTextMap errorMessage = mock(ILocalizedTextMap.class);

		// When / Then
		Assert.assertThrows(NullPointerException.class, () -> new ResolvedUniqueConstraint(
			null, "PersonModel", new LinkedHashSet<>(List.of("/PersonRoot/firstName")), errorMessage, Map.of()));
	}

	private ResolvedUniqueConstraint buildConstraint(String constraintName, String topmostModelName,
		List<String> fieldFullNames, Map<String, String> localizedErrorMessages) {
		ILocalizedTextMap errorMessage = mock(ILocalizedTextMap.class);
		return new ResolvedUniqueConstraint(constraintName, topmostModelName, new LinkedHashSet<>(fieldFullNames), errorMessage, localizedErrorMessages);
	}

	private IDocumentUniquenessCriterion buildCriterion(String constraintName, String... fieldPaths) {
		IDocumentUniquenessCriterion criterion = mock(IDocumentUniquenessCriterion.class);
		when(criterion.getName()).thenReturn(constraintName);
		doReturn(new LinkedHashSet<>(List.of(fieldPaths))).when(criterion).getFieldFullNames();
		return criterion;
	}
}
