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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.testng.MockitoTestNGListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.testng.Assert;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Listeners;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.internal.entity.DocumentUniqueConstraintEntity;
import com.mgmtp.a12.dataservices.document.persistence.internal.DocumentUniqueConstraintJpaRepository;
import com.mgmtp.a12.dataservices.document.uniqueconstraint.internal.UniqueConstraintResolver;
import com.mgmtp.a12.dataservices.document.uniqueconstraint.internal.DefaultDocumentUniquenessCriteriaService;
import com.mgmtp.a12.dataservices.exception.UniqueConstraintViolationException;
import com.mgmtp.a12.dataservices.model.document.persistence.DocumentModelReadRepository;
import com.mgmtp.a12.dataservices.model.internal.UniqueConstraintHelper;
import com.mgmtp.a12.dataservices.uniqueconstraint.CheckUniquenessResult;
import com.mgmtp.a12.kernel.md.document.apiV2.immutable.DocumentV2;
import com.mgmtp.a12.kernel.md.model.api.IDocumentModel;
import com.mgmtp.a12.kernel.md.model.api.IDocumentModelContent;
import com.mgmtp.a12.kernel.md.model.api.IDocumentUniquenessCriterion;
import com.mgmtp.a12.kernel.md.model.api.ILocalizedTextMap;
import com.mgmtp.a12.model.header.Header;

/**
 * Unit tests for `DefaultDocumentUniquenessCriteriaService` acting as the built-in fallback `DocumentUniquenessCriteriaService`.
 *
 * Covers the methods that operate on already-resolved constraints, plus the deprecated three-argument overloads
 * that resolve the constraints themselves before delegating.
 */
@Listeners(MockitoTestNGListener.class)
public class DefaultDocumentUniquenessCriteriaServiceFallbackTest {

	private DefaultDocumentUniquenessCriteriaService validator;

	@Mock
	private DocumentUniqueConstraintJpaRepository repository;
	@Mock
	private DocumentModelReadRepository documentModelReadRepository;
	@Mock
	private UniqueConstraintHelper uniqueConstraintHelper;

	@BeforeMethod
	public void setUp() {
		Mockito.reset(repository, documentModelReadRepository, uniqueConstraintHelper);
		validator = new DefaultDocumentUniquenessCriteriaService(repository,
			new UniqueConstraintResolver(documentModelReadRepository, uniqueConstraintHelper));
	}

	@Test(enabled = true, description = "Should support every Document Model when asked for support")
	public void shouldSupportEveryDocumentModelWhenAskedForSupport() {
		// Given / When
		boolean supports = validator.supports("AnyDocumentModel");

		// Then
		Assert.assertTrue(supports);
	}

	@Test(enabled = true, description = "Should be annotated with the lowest precedence when registered as a Document Uniqueness Criteria Service")
	public void shouldBeAnnotatedWithLowestPrecedenceWhenRegisteredAsValidator() {
		// Given / When
		Order order = DefaultDocumentUniquenessCriteriaService.class.getAnnotation(Order.class);

		// Then
		Assert.assertNotNull(order);
		Assert.assertEquals(order.value(), Ordered.LOWEST_PRECEDENCE);
	}

	@Test(enabled = true, description = "Should store the tracking entry under the topmost model name when a resolved constraint is inserted")
	public void shouldStoreTrackingEntryUnderTopmostModelNameWhenResolvedConstraintIsInserted() {
		// Given
		DocumentV2 document = mockDocument("ChildModel");
		when(document.fieldValue("Root/Name")).thenReturn("Alice");
		ResolvedUniqueConstraint constraint = buildResolvedConstraint("c1", "ParentModel", List.of("Root/Name"));

		// When
		validator.insert(document, new DocumentReference("ChildModel/doc-001"), List.of(constraint), Locale.ENGLISH);

		// Then
		ArgumentCaptor<DocumentUniqueConstraintEntity> captor = ArgumentCaptor.forClass(DocumentUniqueConstraintEntity.class);
		verify(repository).saveAndFlush(captor.capture());
		Assert.assertEquals(captor.getValue().getModelName(), "ParentModel");
	}

	@Test(enabled = true, description = "Should do nothing when the constraint list is empty on insert")
	public void shouldDoNothingWhenConstraintListIsEmptyOnInsert() {
		// Given
		DocumentV2 document = mockDocument("MyModel");

		// When
		validator.insert(document, new DocumentReference("MyModel/doc-001"), List.of(), Locale.ENGLISH);

		// Then
		verify(repository, never()).saveAndFlush(any());
	}

	@Test(enabled = true, description = "Should throw a UniqueConstraintViolationException with the resolved message when insert hits a database constraint")
	public void shouldThrowUniqueConstraintViolationExceptionWithResolvedMessageWhenInsertHitsDatabaseConstraint() {
		// Given
		DocumentV2 document = mockDocument("MyModel");
		when(document.fieldValue("Root/Name")).thenReturn("Alice");
		ResolvedUniqueConstraint constraint = buildResolvedConstraint("c1", "MyModel", List.of("Root/Name"));
		doThrow(new DataIntegrityViolationException("duplicate key")).when(repository).saveAndFlush(any(DocumentUniqueConstraintEntity.class));

		// When / Then
		UniqueConstraintViolationException exception = Assert.expectThrows(UniqueConstraintViolationException.class,
			() -> validator.insert(document, new DocumentReference("MyModel/doc-001"), List.of(constraint), Locale.ENGLISH));
		Assert.assertEquals(exception.getConstraintName(), "c1");
		Assert.assertEquals(exception.getModelName(), "MyModel");
	}

	@Test(enabled = true, description = "Should not read the Document Model when inserting with already-resolved constraints")
	public void shouldNotReadModelWhenInsertingWithResolvedConstraints() {
		// Given
		DocumentV2 document = mockDocument("MyModel");
		when(document.fieldValue("Root/Name")).thenReturn("Alice");
		ResolvedUniqueConstraint constraint = buildResolvedConstraint("c1", "MyModel", List.of("Root/Name"));

		// When
		validator.insert(document, new DocumentReference("MyModel/doc-001"), List.of(constraint), Locale.ENGLISH);

		// Then
		verifyNoInteractions(documentModelReadRepository, uniqueConstraintHelper);
	}

	@Test(enabled = true, description = "Should do nothing when the constrained field values are unchanged on update")
	public void shouldDoNothingWhenHashesAreUnchangedOnUpdate() {
		// Given
		DocumentV2 document = mockDocument("MyModel");
		when(document.fieldValue("Root/Name")).thenReturn("Alice");
		ResolvedUniqueConstraint constraint = buildResolvedConstraint("c1", "MyModel", List.of("Root/Name"));
		String existingHash = validator.computeHash(document, List.of("Root/Name"));
		when(repository.findByDocumentReference(new DocumentReference("MyModel/doc-001")))
			.thenReturn(List.of(entity("doc-001", "MyModel", "c1", existingHash)));

		// When
		validator.update(document, new DocumentReference("MyModel/doc-001"), List.of(constraint), Locale.ENGLISH);

		// Then
		verify(repository, never()).deleteByDocumentReference(any());
		verify(repository, never()).saveAndFlush(any());
	}

	@Test(enabled = true, description = "Should delete and reinsert the tracking entries when a constrained value changed on update")
	public void shouldDeleteAndReinsertWhenConstrainedValueChangedOnUpdate() {
		// Given
		DocumentV2 document = mockDocument("MyModel");
		when(document.fieldValue("Root/Name")).thenReturn("Bob");
		ResolvedUniqueConstraint constraint = buildResolvedConstraint("c1", "MyModel", List.of("Root/Name"));
		when(repository.findByDocumentReference(new DocumentReference("MyModel/doc-001")))
			.thenReturn(List.of(entity("doc-001", "MyModel", "c1", "old-hash-alice")));

		// When
		validator.update(document, new DocumentReference("MyModel/doc-001"), List.of(constraint), Locale.ENGLISH);

		// Then
		InOrder inOrder = Mockito.inOrder(repository);
		inOrder.verify(repository).deleteByDocumentReference(new DocumentReference("MyModel/doc-001"));
		inOrder.verify(repository).flush();
		inOrder.verify(repository).saveAndFlush(any(DocumentUniqueConstraintEntity.class));
	}

	@Test(enabled = true, description = "Should build violations from resolved constraints when conflicts exist")
	public void shouldBuildViolationsFromResolvedConstraintsWhenConflictsExist() {
		// Given
		DocumentV2 document = mock(DocumentV2.class);
		when(document.fieldValue("/PersonRoot/firstName")).thenReturn("Alice");
		ResolvedUniqueConstraint constraint = buildResolvedConstraint("UniquePersonName", "PersonModel", List.of("/PersonRoot/firstName"));
		String hash = validator.computeHash(document, List.of("/PersonRoot/firstName"));
		when(repository.findByModelNameInAndConstraintNameInAndFieldValuesHashIn(any(), any(), any()))
			.thenReturn(List.of(entity("doc-002", "PersonModel", "UniquePersonName", hash)));

		// When
		List<CheckUniquenessResult> violations = validator.checkAllConstraints(document, null, List.of(constraint));

		// Then
		Assert.assertEquals(violations.size(), 1);
		Assert.assertEquals(violations.getFirst().modelName(), "PersonModel");
		Assert.assertEquals(violations.getFirst().constraintName(), "UniquePersonName");
	}

	@Test(enabled = true, description = "Should return an empty list when the constraint list is empty on checkAllConstraints")
	public void shouldReturnEmptyListWhenConstraintListIsEmptyOnCheckAllConstraints() {
		// Given
		DocumentV2 document = mock(DocumentV2.class);

		// When
		List<CheckUniquenessResult> violations = validator.checkAllConstraints(document, null, List.of());

		// Then
		Assert.assertTrue(violations.isEmpty());
		verifyNoInteractions(repository);
	}

	@Test(enabled = true, description = "Should resolve the constraints itself when the deprecated insert overload is called")
	public void shouldResolveConstraintsItselfWhenDeprecatedInsertIsCalled() {
		// Given
		DocumentV2 document = mockDocument("MyModel");
		when(document.fieldValue("Root/Name")).thenReturn("Alice");
		stubModel("MyModel", List.of(buildCriterion("c1", "Root/Name")));
		stubTopmost("MyModel", "MyModel");

		// When
		validator.insert(document, new DocumentReference("MyModel/doc-001"), Locale.ENGLISH);

		// Then
		verify(repository).saveAndFlush(any(DocumentUniqueConstraintEntity.class));
	}

	@Test(enabled = true, description = "Should resolve the constraints itself when the deprecated checkAllConstraints overload is called")
	public void shouldResolveConstraintsItselfWhenDeprecatedCheckAllConstraintsIsCalled() {
		// Given
		DocumentV2 document = mock(DocumentV2.class);
		when(document.fieldValue("/PersonRoot/firstName")).thenReturn("Alice");
		stubModelWithLocales("PersonModel", List.of(buildCriterion("UniquePersonName", "/PersonRoot/firstName")), List.of(Locale.ENGLISH));

		// When
		List<CheckUniquenessResult> violations = validator.checkAllConstraints("PersonModel", document, null);

		// Then
		Assert.assertNotNull(violations);
		verify(uniqueConstraintHelper).findTopmostModelNames(eq("PersonModel"), any());
	}

	// -------------------------------------------------------------------------
	// helpers
	// -------------------------------------------------------------------------

	private DocumentV2 mockDocument(String modelId) {
		DocumentV2 document = mock(DocumentV2.class);
		// Lenient: only the deprecated overloads read the model id; the resolved-constraint methods never do.
		Mockito.lenient().when(document.getDocumentModelId()).thenReturn(modelId);
		return document;
	}

	private ResolvedUniqueConstraint buildResolvedConstraint(String constraintName, String topmostModelName, List<String> fieldFullNames) {
		ILocalizedTextMap errorMessage = mock(ILocalizedTextMap.class);
		Mockito.lenient().doAnswer(invocation -> invocation.getArgument(1)).when(errorMessage).getOrDefault(any(), any());
		return new ResolvedUniqueConstraint(constraintName, topmostModelName, new LinkedHashSet<>(fieldFullNames), errorMessage, Map.of());
	}

	private DocumentUniqueConstraintEntity entity(String docRef, String modelName, String constraintName, String hash) {
		return new DocumentUniqueConstraintEntity(1L, modelName, constraintName, hash, new DocumentReference(modelName + "/" + docRef));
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

	private void stubModel(String modelId, List<IDocumentUniquenessCriterion> criteria) {
		IDocumentModelContent content = mock(IDocumentModelContent.class);
		when(content.getDocumentUniquenessCriteria()).thenReturn(criteria);
		Header header = mock(Header.class);
		// Lenient: a model without declared criteria is resolved without reading the header locales.
		Mockito.lenient().when(header.getLocales()).thenReturn(List.of());
		IDocumentModel documentModel = mock(IDocumentModel.class);
		when(documentModel.getContent()).thenReturn(content);
		Mockito.lenient().when(documentModel.getHeader()).thenReturn(header);
		when(documentModelReadRepository.readModel(modelId)).thenReturn(documentModel);
	}

	private void stubModelWithLocales(String modelId, List<IDocumentUniquenessCriterion> criteria, List<Locale> locales) {
		IDocumentModelContent content = mock(IDocumentModelContent.class);
		when(content.getDocumentUniquenessCriteria()).thenReturn(criteria);
		Header header = mock(Header.class);
		when(header.getLocales()).thenReturn(locales);
		IDocumentModel documentModel = mock(IDocumentModel.class);
		when(documentModel.getContent()).thenReturn(content);
		when(documentModel.getHeader()).thenReturn(header);
		when(documentModelReadRepository.readModel(modelId)).thenReturn(documentModel);
		stubTopmost(modelId, modelId);
	}

	@SuppressWarnings("unchecked")
	private void stubTopmost(String modelId, String topmostModelId) {
		Mockito.lenient().when(uniqueConstraintHelper.findTopmostModelNames(eq(modelId), any()))
			.thenAnswer(invocation -> ((Collection<String>) invocation.getArgument(1)).stream()
				.collect(Collectors.toMap(name -> name, name -> topmostModelId, (a, b) -> a, LinkedHashMap::new)));
	}
}
