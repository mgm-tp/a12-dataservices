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
package com.mgmtp.a12.dataservices.utils.internal;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.DocumentSpec;
import com.mgmtp.a12.dataservices.query.DocumentTreeResult;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Collects the document references loaded while serving a single request, for operations of the same request.
 * References are only kept between {@link #open()} and {@link #clear()}; writes outside an open scope are ignored.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class LoadedDocumentReferencesContextHolder {

	private static final ThreadLocal<Set<DocumentReference>> LOADED_DOCUMENT_REFERENCES = new ThreadLocal<>();

	/**
	 * Opens the collection scope for the current thread, discarding references of a previous scope.
	 */
	public static void open() {
		LOADED_DOCUMENT_REFERENCES.set(new HashSet<>());
	}

	public static void addDocumentReference(DocumentReference documentReference) {
		Set<DocumentReference> documentReferences = LOADED_DOCUMENT_REFERENCES.get();
		if (documentReferences != null && documentReference != null) {
			documentReferences.add(documentReference);
		}
	}

	public static void addDocumentReference(DocumentSpec documentSpec) {addDocumentReference(documentSpec.getDocRef());}

	/**
	 * Adds the document references of all loaded documents to the context.
	 * Please note: For a CDD projection query no references from linked documents are added.
	 *
	 * @param documentTreeResults The document tree results from which to extract document references.
	 */
	public static void addDocumentReferencesFromDocumentTreeResults(Iterable<DocumentTreeResult> documentTreeResults) {
		documentTreeResults.forEach(document -> addDocumentReference(document.getDocRef()));
	}

	/**
	 * @return The references collected in the current scope; empty when no scope is open.
	 */
	public static Set<DocumentReference> getAllDocumentReferences() {
		return Optional.ofNullable(LOADED_DOCUMENT_REFERENCES.get())
			.map(Set::copyOf)
			.orElseGet(Set::of);
	}

	/**
	 * Closes the collection scope for the current thread.
	 */
	public static void clear() {
		LOADED_DOCUMENT_REFERENCES.remove();
	}
}
