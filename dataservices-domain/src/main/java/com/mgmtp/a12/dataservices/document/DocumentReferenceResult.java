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
package com.mgmtp.a12.dataservices.document;

import java.util.List;

/**
 * JSON-RPC operation result that wraps a {@link DocumentReference}.
 *
 * Serializes to `{"docRef":"model/documentId","validationResults":[...]}`, preserving the wire format
 * for operations such as `ADD_DOCUMENT` and `COPY_DOCUMENT`.
 *
 * @param docRef the document reference returned by the operation; never null.
 * @param validationResults the non-error validation results produced while saving the document; never null, empty when
 * validation produced no messages or was skipped.
 */
public record DocumentReferenceResult(DocumentReference docRef, List<DocumentValidationResult> validationResults) {

	public DocumentReferenceResult {
		validationResults = validationResults == null ? List.of() : List.copyOf(validationResults);
	}

	/**
	 * Creates a result without validation results.
	 *
	 * @param docRef the document reference returned by the operation; never null.
	 */
	public DocumentReferenceResult(DocumentReference docRef) {
		this(docRef, List.of());
	}
}
