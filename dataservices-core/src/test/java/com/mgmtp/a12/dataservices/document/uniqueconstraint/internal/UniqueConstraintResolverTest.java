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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.testng.MockitoTestNGListener;
import org.testng.Assert;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Listeners;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.document.uniqueconstraint.ResolvedUniqueConstraint;
import com.mgmtp.a12.dataservices.model.document.persistence.DocumentModelReadRepository;
import com.mgmtp.a12.dataservices.model.internal.UniqueConstraintHelper;
import com.mgmtp.a12.kernel.md.model.api.IDocumentModel;
import com.mgmtp.a12.kernel.md.model.api.IDocumentModelContent;
import com.mgmtp.a12.kernel.md.model.api.IDocumentUniquenessCriterion;
import com.mgmtp.a12.kernel.md.model.api.ILocalizedTextMap;
import com.mgmtp.a12.model.header.Header;

/**
 * Unit tests for `UniqueConstraintResolver`.
 */
@Listeners(MockitoTestNGListener.class)
public class UniqueConstraintResolverTest {

	@InjectMocks
	private UniqueConstraintResolver resolver;

	@Mock
	private DocumentModelReadRepository documentModelReadRepository;
	@Mock
	private UniqueConstraintHelper uniqueConstraintHelper;

	@BeforeMethod
	public void setUp() {
		Mockito.reset(documentModelReadRepository, uniqueConstraintHelper);
	}

	@Test(enabled = true, description = "Should return an empty list when the Document Model declares no Document Unique Constraints")
	public void shouldReturnEmptyListWhenModelDeclaresNoConstraints() {
		// Given
		stubModel("PersonModel", List.of(), List.of(Locale.ENGLISH));

		// When
		List<ResolvedUniqueConstraint> resolved = resolver.resolve("PersonModel");

		// Then
		Assert.assertTrue(resolved.isEmpty());
	}

	@Test(enabled = true, description = "Should resolve the topmost model name per constraint when the Document Model inherits constraints")
	public void shouldResolveTopmostModelNamePerConstraintWhenModelInheritsConstraints() {
		// Given
		IDocumentUniquenessCriterion criterion = buildCriterion("uniqueByClaimNumber", "/ClaimRoot/ClaimNumber");
		stubModel("ChildModel", List.of(criterion), List.of(Locale.ENGLISH));
		stubTopmost("ChildModel", "ParentModel");

		// When
		List<ResolvedUniqueConstraint> resolved = resolver.resolve("ChildModel");

		// Then
		Assert.assertEquals(resolved.getFirst().topmostModelName(), "ParentModel");
	}

	@Test(enabled = true, description = "Should use the submitted model name when the constraint is not inherited")
	public void shouldUseOwnModelNameWhenConstraintIsNotInherited() {
		// Given
		IDocumentUniquenessCriterion criterion = buildCriterion("uniqueByClaimNumber", "/ClaimRoot/ClaimNumber");
		stubModel("PersonModel", List.of(criterion), List.of(Locale.ENGLISH));
		stubTopmost("PersonModel", "PersonModel");

		// When
		List<ResolvedUniqueConstraint> resolved = resolver.resolve("PersonModel");

		// Then
		Assert.assertEquals(resolved.getFirst().topmostModelName(), "PersonModel");
	}

	@Test(enabled = true, description = "Should resolve all topmost model names in a single call to the helper when several constraints exist")
	public void shouldResolveAllTopmostModelNamesInSingleHelperCallWhenSeveralConstraintsExist() {
		// Given
		IDocumentUniquenessCriterion first = buildCriterion("uniqueFirstName", "/PersonRoot/firstName");
		IDocumentUniquenessCriterion second = buildCriterion("uniqueEmail", "/PersonRoot/email");
		stubModel("PersonModel", List.of(first, second), List.of(Locale.ENGLISH));
		stubTopmost("PersonModel", "PersonModel");

		// When
		resolver.resolve("PersonModel");

		// Then
		verify(uniqueConstraintHelper, times(1)).findTopmostModelNames(eq("PersonModel"), any());
	}

	@Test(enabled = true, description = "Should carry the field full names in declaration order when a constraint is resolved")
	public void shouldCarryFieldFullNamesInDeclarationOrderWhenConstraintIsResolved() {
		// Given
		IDocumentUniquenessCriterion criterion = buildCriterion("uniqueFullName", "/PersonRoot/lastName", "/PersonRoot/firstName");
		stubModel("PersonModel", List.of(criterion), List.of(Locale.ENGLISH));
		stubTopmost("PersonModel", "PersonModel");

		// When
		List<ResolvedUniqueConstraint> resolved = resolver.resolve("PersonModel");

		// Then
		Assert.assertEquals(List.copyOf(resolved.getFirst().fieldFullNames()), List.of("/PersonRoot/lastName", "/PersonRoot/firstName"));
	}

	@Test(enabled = true, description = "Should carry the Document Model header locales into the localized messages when a constraint is resolved")
	public void shouldCarryHeaderLocalesIntoLocalizedMessagesWhenConstraintIsResolved() {
		// Given
		IDocumentUniquenessCriterion criterion = buildCriterion("uniqueFirstName", "/PersonRoot/firstName");
		ILocalizedTextMap errorMessage = mock(ILocalizedTextMap.class);
		when(errorMessage.getOrDefault(Locale.ENGLISH, null)).thenReturn("Name must be unique");
		when(criterion.getErrorMessage()).thenReturn(errorMessage);
		stubModel("PersonModel", List.of(criterion), List.of(Locale.ENGLISH));
		stubTopmost("PersonModel", "PersonModel");

		// When
		List<ResolvedUniqueConstraint> resolved = resolver.resolve("PersonModel");

		// Then
		Assert.assertEquals(resolved.getFirst().localizedErrorMessages().get(Locale.ENGLISH.toLanguageTag()), "Name must be unique");
	}

	@Test(enabled = true, description = "Should preserve the constraint declaration order when the Document Model declares several constraints")
	public void shouldPreserveConstraintDeclarationOrderWhenModelDeclaresSeveralConstraints() {
		// Given
		IDocumentUniquenessCriterion first = buildCriterion("uniqueFirstName", "/PersonRoot/firstName");
		IDocumentUniquenessCriterion second = buildCriterion("uniqueEmail", "/PersonRoot/email");
		stubModel("PersonModel", List.of(first, second), List.of(Locale.ENGLISH));
		stubTopmost("PersonModel", "PersonModel");

		// When
		List<ResolvedUniqueConstraint> resolved = resolver.resolve("PersonModel");

		// Then
		Assert.assertEquals(resolved.get(0).constraintName(), "uniqueFirstName");
		Assert.assertEquals(resolved.get(1).constraintName(), "uniqueEmail");
	}

	private IDocumentUniquenessCriterion buildCriterion(String constraintName, String... fieldPaths) {
		IDocumentUniquenessCriterion criterion = mock(IDocumentUniquenessCriterion.class);
		when(criterion.getName()).thenReturn(constraintName);
		Mockito.doReturn(new LinkedHashSet<>(List.of(fieldPaths))).when(criterion).getFieldFullNames();
		ILocalizedTextMap errorMessage = mock(ILocalizedTextMap.class);
		Mockito.lenient().doAnswer(invocation -> invocation.getArgument(1)).when(errorMessage).getOrDefault(any(), any());
		Mockito.lenient().when(criterion.getErrorMessage()).thenReturn(errorMessage);
		return criterion;
	}

	private void stubModel(String modelId, List<IDocumentUniquenessCriterion> criteria, List<Locale> locales) {
		IDocumentModelContent content = mock(IDocumentModelContent.class);
		when(content.getDocumentUniquenessCriteria()).thenReturn(criteria);
		Header header = mock(Header.class);
		// Lenient: a model without declared criteria is resolved without reading the header locales.
		Mockito.lenient().when(header.getLocales()).thenReturn(locales);
		IDocumentModel documentModel = mock(IDocumentModel.class);
		when(documentModel.getContent()).thenReturn(content);
		Mockito.lenient().when(documentModel.getHeader()).thenReturn(header);
		when(documentModelReadRepository.readModel(modelId)).thenReturn(documentModel);
	}

	@SuppressWarnings("unchecked")
	private void stubTopmost(String modelId, String topmostModelId) {
		Mockito.lenient().when(uniqueConstraintHelper.findTopmostModelNames(eq(modelId), any()))
			.thenAnswer(invocation -> ((Collection<String>) invocation.getArgument(1)).stream()
				.collect(Collectors.toMap(name -> name, name -> topmostModelId, (a, b) -> a, LinkedHashMap::new)));
	}
}
