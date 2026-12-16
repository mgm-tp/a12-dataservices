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

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SequencedCollection;

import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.exception.ExceptionKeys;
import com.mgmtp.a12.dataservices.uniqueconstraint.CheckUniquenessResult;
import com.mgmtp.a12.kernel.md.model.api.IDocumentUniquenessCriterion;
import com.mgmtp.a12.kernel.md.model.api.ILocalizedTextMap;

import jakarta.annotation.Nullable;
import lombok.NonNull;

/**
 * One Document Unique Constraint, resolved against the Document Model hierarchy.
 *
 * Data Services resolves the Uniqueness Scope — the topmost Document Model that still declares the
 * constraint — and hands the result to the selected {@link DocumentUniquenessCriteriaService}. Implementations
 * build a Uniqueness Violation with {@link #toViolation(DocumentReference)} and take the message of a
 * rejected save from {@link #localizedErrorMessage(Locale, String)}, so the reported model name, the Error
 * Key and the localized texts are identical for every implementation.
 *
 * @param constraintName the name of the constraint as declared in the Document Model.
 * @param topmostModelName the topmost Document Model of the inheritance hierarchy that still declares this
 *                         constraint; equal to the document's own model when no ancestor declares it.
 * @param fieldFullNames the Field Full-Names that form the constraint, in declaration order. The order is
 *                       significant for every implementation that derives a key from the values.
 * @param errorMessage the localized error message of the constraint as declared in the Document Model.
 * @param localizedErrorMessages the same message resolved for every locale of the Document Model header,
 *                               keyed by language tag; empty when the model declares no message.
 */
public record ResolvedUniqueConstraint(
	@NonNull String constraintName,
	@NonNull String topmostModelName,
	@NonNull SequencedCollection<String> fieldFullNames,
	@NonNull ILocalizedTextMap errorMessage,
	@NonNull Map<String, String> localizedErrorMessages) {

	/**
	 * Resolves one declared criterion of a Document Model into a constraint of this type.
	 *
	 * @param criterion the criterion as declared in the Document Model.
	 * @param topmostModelName the topmost Document Model that still declares the criterion.
	 * @param modelLocales the locales of the Document Model header, used to enumerate the message map.
	 * @return the resolved constraint.
	 */
	public static ResolvedUniqueConstraint of(@NonNull IDocumentUniquenessCriterion criterion,
		@NonNull String topmostModelName, @NonNull List<Locale> modelLocales) {
		ILocalizedTextMap errorMessage = criterion.getErrorMessage();
		Map<String, String> localizedErrorMessages = new LinkedHashMap<>();
		for (Locale locale : modelLocales) {
			String text = errorMessage.getOrDefault(locale, null);
			if (text != null) {
				localizedErrorMessages.put(locale.toLanguageTag(), text);
			}
		}
		return new ResolvedUniqueConstraint(criterion.getName(), topmostModelName, criterion.getFieldFullNames(),
			errorMessage, Collections.unmodifiableMap(localizedErrorMessages));
	}

	/**
	 * The Error Key of a Uniqueness Violation of this constraint, composed as
	 * `error.document.unique.constraint.violation.{topmostModelName}.{constraintName}`.
	 *
	 * @return the Error Key.
	 */
	public String errorKey() {
		return ExceptionKeys.UNIQUE_CONSTRAINT_VIOLATION_ERROR_KEY + "." + topmostModelName + "." + constraintName;
	}

	/**
	 * The localized message of this constraint for the given locale.
	 *
	 * @param locale the locale to resolve; may be `null`.
	 * @param fallback the text returned when the Document Model declares no message for that locale.
	 * @return the localized message, or `fallback`.
	 */
	public String localizedErrorMessage(@Nullable Locale locale, String fallback) {
		return errorMessage.getOrDefault(locale, fallback);
	}

	/**
	 * Builds the Uniqueness Violation for this constraint.
	 *
	 * @param conflictingDocRef the Document Reference of the document that holds the conflicting values.
	 * @return the violation, carrying `topmostModelName` as its model name and {@link #errorKey()} as its key.
	 */
	public CheckUniquenessResult toViolation(@NonNull DocumentReference conflictingDocRef) {
		return new CheckUniquenessResult(topmostModelName, constraintName, conflictingDocRef, localizedErrorMessages,
			fieldFullNames, errorKey());
	}
}
