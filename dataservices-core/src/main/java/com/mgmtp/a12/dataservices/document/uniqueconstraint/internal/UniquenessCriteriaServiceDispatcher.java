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

import java.util.Collection;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Component;

import com.mgmtp.a12.dataservices.common.exception.NotFoundException;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.uniqueconstraint.DocumentUniquenessCriteriaService;
import com.mgmtp.a12.dataservices.document.uniqueconstraint.ResolvedUniqueConstraint;
import com.mgmtp.a12.dataservices.exception.ExceptionKeys;
import com.mgmtp.a12.kernel.md.document.apiV2.immutable.DocumentV2;

import jakarta.annotation.Nullable;
import lombok.NonNull;

/**
 * Enforces the Document Unique Constraints of a Document Model through the {@link DocumentUniquenessCriteriaService}
 * that handles that model.
 *
 * Callers hand over a document or a Document Reference and never resolve the constraints or select the
 * implementation themselves: every entry point resolves the constraints declared by the Document Model
 * through the {@link UniqueConstraintResolver} and dispatches to the selected implementation, so the
 * Uniqueness Scope and the selection rules are applied identically on every save path.
 *
 * Among the implementations whose {@link DocumentUniquenessCriteriaService#supports(String)} returns `true`, the
 * first one in the injected list wins. Spring orders that list with its own
 * `AnnotationAwareOrderComparator`, so the first supporting implementation is the one with the highest
 * precedence. If no implementation supports the model, dispatch throws {@link NotFoundException}.
 */
@Component
public class UniquenessCriteriaServiceDispatcher {

	private final List<DocumentUniquenessCriteriaService> documentUniquenessCriteriaServices;
	private final UniqueConstraintResolver uniqueConstraintResolver;

	public UniquenessCriteriaServiceDispatcher(List<DocumentUniquenessCriteriaService> documentUniquenessCriteriaServices,
		UniqueConstraintResolver uniqueConstraintResolver) {
		this.documentUniquenessCriteriaServices = documentUniquenessCriteriaServices;
		this.uniqueConstraintResolver = uniqueConstraintResolver;
	}

	/**
	 * Enforces the Document Unique Constraints of a document that is being created.
	 *
	 * Resolves the constraints declared by the document's Document Model and hands them to the implementation
	 * that handles that model. A Document Model that declares no constraints is left alone: no implementation
	 * is selected, so such a model never fails on a missing implementation.
	 *
	 * @param document the document that is being created.
	 * @param docRef the Document Reference of that document.
	 * @param locale the locale used to resolve the localized error message of a violated constraint; may be `null`.
	 * @throws com.mgmtp.a12.dataservices.exception.UniqueConstraintViolationException if a constraint is violated.
	 */
	public void insert(@NonNull DocumentV2 document, @NonNull DocumentReference docRef, @Nullable Locale locale) {
		String documentModelName = document.getDocumentModelId();
		List<ResolvedUniqueConstraint> constraints = uniqueConstraintResolver.resolve(documentModelName);
		if (constraints.isEmpty()) {
			return;
		}
		select(documentModelName).insert(document, docRef, constraints, locale);
	}

	/**
	 * Enforces the Document Unique Constraints of a document that is being updated.
	 *
	 * Resolves the constraints and selects the implementation exactly as {@link #insert(DocumentV2,
	 * DocumentReference, Locale)} does.
	 *
	 * @param document the updated document.
	 * @param docRef the Document Reference of that document.
	 * @param locale the locale used to resolve the localized error message of a violated constraint; may be `null`.
	 * @throws com.mgmtp.a12.dataservices.exception.UniqueConstraintViolationException if a constraint is violated.
	 */
	public void update(@NonNull DocumentV2 document, @NonNull DocumentReference docRef, @Nullable Locale locale) {
		String documentModelName = document.getDocumentModelId();
		List<ResolvedUniqueConstraint> constraints = uniqueConstraintResolver.resolve(documentModelName);
		if (constraints.isEmpty()) {
			return;
		}
		select(documentModelName).update(document, docRef, constraints, locale);
	}

	/**
	 * Releases everything the implementation handling the document's Document Model holds for the given
	 * Document Reference.
	 *
	 * @param docRef the Document Reference of the deleted document.
	 */
	public void deleteByDocRef(@NonNull DocumentReference docRef) {
		select(docRef.getDocumentModelName()).deleteByDocRef(docRef);
	}

	/**
	 * Releases everything the implementation handling the given Document Model holds for the given Document
	 * References.
	 *
	 * The implementation is selected once for the whole batch, so every Document Reference must belong to the
	 * given Document Model.
	 *
	 * @param documentModelName the name of the Document Model all Document References belong to.
	 * @param docRefs the Document References of the deleted documents.
	 */
	public void deleteByDocRefs(@NonNull String documentModelName, @NonNull Collection<DocumentReference> docRefs) {
		if (docRefs.isEmpty()) {
			return;
		}
		DocumentUniquenessCriteriaService validator = select(documentModelName);
		docRefs.forEach(validator::deleteByDocRef);
	}

	/**
	 * Selects the implementation that enforces the Document Unique Constraints of the given Document Model.
	 *
	 * @param documentModelName the name of the Document Model.
	 * @return the selected implementation.
	 */
	public @NonNull DocumentUniquenessCriteriaService select(@NonNull String documentModelName) {
		List<DocumentUniquenessCriteriaService> supporting = documentUniquenessCriteriaServices.stream()
			.filter(validator -> validator.supports(documentModelName))
			.toList();
		if (supporting.isEmpty()) {
			throw new NotFoundException(ExceptionKeys.NO_UNIQUENESS_VALIDATOR_FOUND,
				"No DocumentUniquenessCriteriaService supports Document Model '" + documentModelName + "'.");
		}
		return supporting.getFirst();
	}
}
