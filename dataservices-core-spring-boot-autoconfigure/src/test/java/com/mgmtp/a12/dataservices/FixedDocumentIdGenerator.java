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
package com.mgmtp.a12.dataservices;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

import com.mgmtp.a12.dataservices.document.IDocumentIdGenerator;
import com.mgmtp.a12.kernel.md.document.apiV2.immutable.DocumentV2;

/**
 * Document Id Generator for tests that must set the Document Id of a new Document.
 *
 * The generator comes before all other Document Id Generators. If no Document Id is set, it returns `Optional.empty()`,
 * and the next Document Id Generator supplies the Document Id. After {@link #useDocumentId(String)}, every create gets
 * that Document Id until {@link #reset()}. `AbstractSpringContextIT` calls {@link #reset()} after each test method.
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
public class FixedDocumentIdGenerator implements IDocumentIdGenerator {

	private final AtomicReference<String> documentId = new AtomicReference<>();

	/**
	 * Sets the Document Id for every following create until {@link #reset()}.
	 *
	 * @param documentId the Document Id to return.
	 */
	public void useDocumentId(String documentId) {
		this.documentId.set(documentId);
	}

	/**
	 * Removes the Document Id, so that the generator returns `Optional.empty()` again.
	 */
	public void reset() {
		documentId.set(null);
	}

	@Override public Optional<String> generateId(DocumentV2 document) {
		return Optional.ofNullable(documentId.get());
	}
}
