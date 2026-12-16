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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.mgmtp.a12.dataservices.document.uniqueconstraint.DocumentUniquenessCriteriaService;
import com.mgmtp.a12.dataservices.document.uniqueconstraint.ResolvedUniqueConstraint;
import com.mgmtp.a12.dataservices.model.document.persistence.DocumentModelReadRepository;
import com.mgmtp.a12.dataservices.model.internal.UniqueConstraintHelper;
import com.mgmtp.a12.kernel.md.model.api.IDocumentModel;
import com.mgmtp.a12.kernel.md.model.api.IDocumentUniquenessCriterion;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;

/**
 * Resolves the Document Unique Constraints declared by a Document Model into
 * {@link ResolvedUniqueConstraint} instances.
 *
 * Reads the Document Model once and resolves the topmost defining model of every declared
 * constraint in a single batched call, so that the Uniqueness Scope is computed consistently for
 * every caller rather than re-derived by each {@link DocumentUniquenessCriteriaService}.
 */
@Component
@RequiredArgsConstructor
public class UniqueConstraintResolver {

	private final DocumentModelReadRepository documentModelReadRepository;
	private final UniqueConstraintHelper uniqueConstraintHelper;

	/**
	 * Resolves every Document Unique Constraint declared by the given Document Model.
	 *
	 * @param documentModelName the name of the Document Model.
	 * @return the resolved constraints, in declaration order; empty when the model declares none.
	 */
	public @NonNull List<ResolvedUniqueConstraint> resolve(@NonNull String documentModelName) {
		IDocumentModel documentModel = documentModelReadRepository.readModel(documentModelName);
		List<IDocumentUniquenessCriterion> criteria = documentModel.getContent().getDocumentUniquenessCriteria();
		if (criteria.isEmpty()) {
			return List.of();
		}

		List<Locale> modelLocales = documentModel.getHeader().getLocales();
		Map<String, String> topmostModelNames = uniqueConstraintHelper.findTopmostModelNames(documentModelName,
			criteria.stream().map(IDocumentUniquenessCriterion::getName).toList());

		List<ResolvedUniqueConstraint> resolved = new ArrayList<>(criteria.size());
		for (IDocumentUniquenessCriterion criterion : criteria) {
			String topmostModelName = topmostModelNames.get(criterion.getName());
			resolved.add(ResolvedUniqueConstraint.of(criterion, topmostModelName, modelLocales));
		}
		return Collections.unmodifiableList(resolved);
	}
}
