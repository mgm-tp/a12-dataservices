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
package com.mgmtp.a12.dataservices.document.operation.validate;

import java.io.Serializable;
import java.util.List;

import com.mgmtp.a12.dataservices.document.DocumentValidationResult;
import com.mgmtp.a12.dataservices.document.internal.DocumentValidationResultMapper;
import com.mgmtp.a12.kernel.md.rt.api.IDocumentValidationResult;

import lombok.Getter;

/**
 * Wrapper for kernel validation errors outside the API layer.
 * Keeps the Data Services API clean from kernel interfaces to avoid breaking changes.
 */
@Getter
public class ValidateDocumentResult implements Serializable {

	private final List<DocumentValidationResult> validationErrors;

	/**
	 * Creates a wrapper from a kernel {@link IDocumentValidationResult} by mapping messages to
	 * {@link DocumentValidationResult}.
	 *
	 * The localization key of a message can only be derived from the id of the document model, so the mapped results
	 * carry no `errorTextKey`. Prefer {@link #ValidateDocumentResult(IDocumentValidationResult, String)}.
	 *
	 * @param documentValidationResult the kernel validation result to wrap; must not be null
	 */
	public ValidateDocumentResult(IDocumentValidationResult documentValidationResult) {
		this(documentValidationResult, null);
	}

	/**
	 * Creates a wrapper from a kernel {@link IDocumentValidationResult} by mapping messages to {@link DocumentValidationResult}.
	 *
	 * @param documentValidationResult the kernel validation result to wrap; must not be null
	 * @param documentModelId the id of the document model the validated document belongs to; may be null
	 */
	public ValidateDocumentResult(IDocumentValidationResult documentValidationResult, String documentModelId) {
		validationErrors = documentValidationResult.getMessages()
			.stream()
			.map(message -> DocumentValidationResultMapper.toDocumentValidationResult(message, documentModelId))
			.toList();
	}
}
