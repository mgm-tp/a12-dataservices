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

import java.util.List;
import java.util.Locale;

import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.uniqueconstraint.CheckUniquenessResult;
import com.mgmtp.a12.kernel.md.document.apiV2.immutable.DocumentV2;

import jakarta.annotation.Nullable;
import lombok.NonNull;

/**
 * Extension interface that enforces the Document Unique Constraints declared by a Document Model.
 *
 * Data Services contributes a built-in implementation that tracks the value hashes of every constraint in the
 * `DOCUMENT_UNIQUE_CONSTRAINT` table. That implementation is ordered with
 * `Ordered.LOWEST_PRECEDENCE` and claims every Document Model, so it remains the fallback for every model
 * that no other implementation claims.
 *
 * An extension that stores documents in its own persistence layer may enforce the constraints in that layer
 * instead by contributing an implementation of this interface as a Spring bean. Among the implementations
 * whose {@link #supports(String)} returns `true`, the first one of the injected list handles the Document
 * Model, so a model is always handled by exactly one implementation. Spring orders that list by precedence,
 * so the first supporting implementation is the one with the highest precedence.
 *
 * Contribute an explicit `@Order` ahead of `Ordered.LOWEST_PRECEDENCE`. Two implementations that claim the
 * same Document Model at the same precedence are resolved by the bean order of the Spring context, which
 * makes the selection depend on the order in which the beans happen to be registered. Keeping the
 * precedences distinct is the responsibility of the application that contributes them.
 *
 * Implementations never resolve the Uniqueness Scope themselves. The constraints are handed over as
 * {@link ResolvedUniqueConstraint} instances that already carry the topmost Document Model, the Error Key and
 * the localized error messages, so neither the reported model name nor the Error Key of a Uniqueness
 * Violation can differ between implementations.
 */
public interface DocumentUniquenessCriteriaService {

	/**
	 * Whether this implementation enforces the Document Unique Constraints of the given Document Model.
	 *
	 * @param documentModelName the name of the Document Model.
	 * @return `true` if this implementation handles the model; `false` otherwise.
	 */
	boolean supports(@NonNull String documentModelName);

	/**
	 * Enforces the constraints for a document that is being created.
	 *
	 * Called inside the active transaction before the document is handed to the Document Repository. Called
	 * only when `constraints` is not empty.
	 *
	 * @param document the document that is being created.
	 * @param docRef the Document Reference of that document.
	 * @param constraints the resolved Document Unique Constraints of the document's model, in declaration order.
	 * @param locale the locale used to resolve the localized error message of a violated constraint; may be `null`.
	 * @throws com.mgmtp.a12.dataservices.exception.UniqueConstraintViolationException if a constraint is violated.
	 */
	void insert(@NonNull DocumentV2 document, @NonNull DocumentReference docRef,
		@NonNull List<ResolvedUniqueConstraint> constraints, @Nullable Locale locale);

	/**
	 * Enforces the constraints for a document that is being updated.
	 *
	 * Called inside the active transaction before the document is handed to the Document Repository. Called
	 * only when `constraints` is not empty.
	 *
	 * @param document the updated document.
	 * @param docRef the Document Reference of that document.
	 * @param constraints the resolved Document Unique Constraints of the document's model, in declaration order.
	 * @param locale the locale used to resolve the localized error message of a violated constraint; may be `null`.
	 * @throws com.mgmtp.a12.dataservices.exception.UniqueConstraintViolationException if a constraint is violated.
	 */
	void update(@NonNull DocumentV2 document, @NonNull DocumentReference docRef,
		@NonNull List<ResolvedUniqueConstraint> constraints, @Nullable Locale locale);

	/**
	 * Releases everything this implementation holds for the given Document Reference.
	 *
	 * Called after the document has been deleted. Implementations that enforce the constraints through their
	 * own storage may implement this as a no-operation.
	 *
	 * @param docRef the Document Reference of the deleted document.
	 */
	void deleteByDocRef(@NonNull DocumentReference docRef);

	/**
	 * Deletes all data that this implementation stores for the Document Unique Constraints of the given topmost
	 * Document Model.
	 *
	 * A client calls this method after a change of the constraints. Until the client updates each document again,
	 * Data Services does not enforce these constraints for the documents. The implementation must run the deletion
	 * in its own transaction or in the active transaction of the caller.
	 *
	 * @param topmostModelName the name of the topmost Document Model of the constraints.
	 */
	void deleteByModel(@NonNull String topmostModelName);

	/**
	 * Deletes all data that this implementation stores for the given Document Unique Constraints of the given
	 * topmost Document Model.
	 *
	 * A client calls this method after a change of the constraints. Until the client updates each document again,
	 * Data Services does not enforce these constraints for the documents. The implementation must run the deletion
	 * in its own transaction or in the active transaction of the caller. If `constraintNames` is empty, the
	 * implementation deletes nothing.
	 *
	 * @param topmostModelName the name of the topmost Document Model of the constraints.
	 * @param constraintNames the names of the constraints.
	 */
	void deleteByModelAndConstraintNames(@NonNull String topmostModelName, @NonNull List<String> constraintNames);

	/**
	 * Reports every constraint the given document would violate, without changing any state.
	 *
	 * Backs the Pre-Flight Uniqueness Check. When `docRef` is given, the document it refers to is excluded
	 * from conflict detection. Called only when `constraints` is not empty.
	 *
	 * @param document the document whose field values are checked.
	 * @param docRef the Document Reference of the document being updated; `null` for a new document.
	 * @param constraints the resolved Document Unique Constraints of the document's model, in declaration order.
	 * @return the Uniqueness Violations; empty when every constraint is satisfied.
	 */
	@NonNull List<CheckUniquenessResult> checkAllConstraints(@NonNull DocumentV2 document,
		@Nullable DocumentReference docRef, @NonNull List<ResolvedUniqueConstraint> constraints);


}
