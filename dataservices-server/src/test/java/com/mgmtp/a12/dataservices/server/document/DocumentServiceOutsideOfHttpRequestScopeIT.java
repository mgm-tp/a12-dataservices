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
package com.mgmtp.a12.dataservices.server.document;

import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.context.request.RequestContextHolder;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.constants.DocumentModelConstants;
import com.mgmtp.a12.dataservices.constants.PathConstants;
import com.mgmtp.a12.dataservices.constants.UserConstants;
import com.mgmtp.a12.dataservices.document.DataServicesDocument;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.DocumentService;
import com.mgmtp.a12.dataservices.query.Paging;
import com.mgmtp.a12.dataservices.query.QueryPage;
import com.mgmtp.a12.dataservices.query.QueryService;
import com.mgmtp.a12.dataservices.query.topology.QueryRoot;
import com.mgmtp.a12.dataservices.server.AbstractSpringContextServerTests;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNull;
import static org.testng.Assert.assertTrue;

/**
 * Verifies that service methods are callable outside of an HTTP request scope, e.g. from an `ApplicationRunner`,
 * a scheduled job or an asynchronous event listener, although the server-provided
 * {@link com.mgmtp.a12.dataservices.server.internal.AcceptLanguageHeaderLocaleResolver} is present in the
 * application context. Lives in `dataservices-server` because the resolver bean only exists once a server-module
 * bean is on the classpath.
 */
@Test public class DocumentServiceOutsideOfHttpRequestScopeIT extends AbstractSpringContextServerTests {

	@Autowired private DocumentService documentService;
	@Autowired private QueryService queryService;

	private DocumentReference docRef;

	@BeforeMethod
	public void init() throws Exception {
		super.cleanUpTestEnvironment();
		changeUserInContext(UserConstants.ADMIN_USER);
		modelsFunctions.createModel(PathConstants.CONTRACT_DOCUMENT_MODEL_PATH);
		docRef = documentFunctions.createDocumentFromFileAndGetDocRef(DocumentModelConstants.CONTRACT_DOCUMENT_MODEL, CONTRACT_DOCUMENT_FILE);
		RequestContextHolder.resetRequestAttributes();
	}

	@Test(description = "Should load a document when called outside of an HTTP request scope")
	public void shouldLoadDocumentWhenCalledOutsideOfHttpRequestScope() {
		// Given
		assertNull(RequestContextHolder.getRequestAttributes(), "Precondition: no request must be bound to the current thread");

		// When
		Optional<DataServicesDocument> document = documentService.load(docRef);

		// Then
		assertTrue(document.isPresent(), "Document should be loaded outside of an HTTP request scope");
		assertEquals(document.get().getMetadata().getDocRef(), docRef);
	}

	@Test(description = "Should execute a query without locale when called outside of an HTTP request scope")
	public void shouldQueryWithoutLocaleWhenCalledOutsideOfHttpRequestScope() {
		// Given
		assertNull(RequestContextHolder.getRequestAttributes(), "Precondition: no request must be bound to the current thread");
		QueryRoot query = QueryRoot.builder()
			.targetDocumentModel(DocumentModelConstants.CONTRACT_DOCUMENT_MODEL)
			.paging(Paging.builder().pageNumber(0).pageSize(10).build())
			.projectionName("document")
			.build();

		// When
		QueryPage<Object> result = queryService.query(query, null);

		// Then
		assertEquals(result.getContent().size(), 1, "Query should return the created document outside of an HTTP request scope");
	}
}
