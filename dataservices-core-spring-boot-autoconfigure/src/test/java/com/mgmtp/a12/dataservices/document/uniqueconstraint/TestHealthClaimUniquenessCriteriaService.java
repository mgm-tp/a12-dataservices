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
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.uniqueconstraint.CheckUniquenessResult;
import com.mgmtp.a12.kernel.md.document.apiV2.immutable.DocumentV2;

import jakarta.annotation.Nullable;
import lombok.NonNull;

/**
 * Test-only `DocumentUniquenessCriteriaService` that claims the `HealthClaim` Document Model ahead of the built-in
 * fallback, recording every Document Reference it receives through {@link #insert} so a test can assert that
 * the extension, and not the built-in tracking table, handled the document.
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@Component
public class TestHealthClaimUniquenessCriteriaService implements DocumentUniquenessCriteriaService {

	public static final String CLAIMED_MODEL = "HealthClaim";

	private final List<DocumentReference> insertedDocRefs = new CopyOnWriteArrayList<>();

	@Override
	public boolean supports(@NonNull String documentModelName) {
		return CLAIMED_MODEL.equals(documentModelName);
	}

	@Override
	public void insert(@NonNull DocumentV2 document, @NonNull DocumentReference docRef,
		@NonNull List<ResolvedUniqueConstraint> constraints, @Nullable Locale locale) {
		insertedDocRefs.add(docRef);
	}

	@Override
	public void update(@NonNull DocumentV2 document, @NonNull DocumentReference docRef,
		@NonNull List<ResolvedUniqueConstraint> constraints, @Nullable Locale locale) {
		// This test double enforces nothing of its own; it only records insert() calls for assertions.
	}

	@Override
	public void deleteByDocRef(@NonNull DocumentReference docRef) {
		insertedDocRefs.remove(docRef);
	}

	@Override
	public void deleteByModel(@NonNull String topmostModelName) {
		// No tracking storage to clean up in this test double.
	}

	@Override
	public void deleteByModelAndConstraintNames(@NonNull String topmostModelName, @NonNull List<String> constraintNames) {
		// No tracking storage to clean up in this test double.
	}

	@Override
	public @NonNull List<CheckUniquenessResult> checkAllConstraints(@NonNull DocumentV2 document,
		@Nullable DocumentReference docRef, @NonNull List<ResolvedUniqueConstraint> constraints) {
		return List.of();
	}

	/**
	 * The Document References recorded through {@link #insert}, minus those removed through
	 * {@link #deleteByDocRef}.
	 *
	 * @return the recorded Document References.
	 */
	public List<DocumentReference> insertedDocRefs() {
		return List.copyOf(insertedDocRefs);
	}
}
