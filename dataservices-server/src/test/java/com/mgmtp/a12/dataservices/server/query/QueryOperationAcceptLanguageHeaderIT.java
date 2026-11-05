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
package com.mgmtp.a12.dataservices.server.query;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.constants.DocumentModelConstants;
import com.mgmtp.a12.dataservices.constants.PathConstants;
import com.mgmtp.a12.dataservices.constants.UserConstants;
import com.mgmtp.a12.dataservices.exception.query.QueryInvalidInputException;
import com.mgmtp.a12.dataservices.query.Paging;
import com.mgmtp.a12.dataservices.query.operation.internal.QueryOperation;
import com.mgmtp.a12.dataservices.query.topology.QueryRoot;
import com.mgmtp.a12.dataservices.server.AbstractSpringContextServerTests;

import static org.testng.Assert.assertNotNull;
import static org.testng.Assert.assertTrue;
import static org.testng.Assert.expectThrows;

/**
 * Verifies that {@link QueryOperation} falls back to the `Accept-Language` request header - resolved by the
 * server-provided {@link com.mgmtp.a12.dataservices.server.internal.AcceptLanguageHeaderLocaleResolver} -
 * when no explicit locale is passed. Lives in `dataservices-server` (rather than alongside `QueryOperation` in
 * `dataservices-core`) because the header fallback only exists once a server-module bean is on the classpath;
 * `dataservices-core-spring-boot-autoconfigure` cannot depend on `dataservices-server` without a circular
 * project dependency.
 */
@Test public class QueryOperationAcceptLanguageHeaderIT extends AbstractSpringContextServerTests {

	@Autowired private QueryOperation queryOperation;

	@BeforeMethod
	public void init() throws Exception {
		super.cleanUpTestEnvironment();
		changeUserInContext(UserConstants.ADMIN_USER);
		modelsFunctions.createModel(PathConstants.CONTRACT_DOCUMENT_MODEL_PATH);
		documentFunctions.createDocumentFromFileAndGetDocRef(DocumentModelConstants.CONTRACT_DOCUMENT_MODEL, CONTRACT_DOCUMENT_FILE);
	}

	@AfterMethod
	public void cleanUpRequestContext() {
		RequestContextHolder.resetRequestAttributes();
	}

	@Test(description = "Should succeed when the explicit locale parameter is provided and Accept-Language is malformed")
	public void shouldSucceedWithExplicitLocaleParameterWhenAcceptLanguageIsMalformed() {
		// Given
		setAcceptLanguageHeader("de, en-IS;q=0.01");
		QueryRoot query = QueryRoot.builder()
			.targetDocumentModel(DocumentModelConstants.CONTRACT_DOCUMENT_MODEL)
			.paging(Paging.builder().pageNumber(0).pageSize(10).build())
			.projectionName("document")
			.build();

		// When
		var result = queryOperation.rpc(query, "de");

		// Then
		assertNotNull(result, "Query with explicit locale should succeed even when Accept-Language is malformed");
	}

	@Test(description = "Should fail when no explicit locale is provided and Accept-Language is malformed")
	public void shouldFailWithMalformedAcceptLanguageWhenLocaleParameterIsAbsent() {
		// Given
		setAcceptLanguageHeader("de, en-IS;q=0.01");
		QueryRoot query = QueryRoot.builder()
			.targetDocumentModel(DocumentModelConstants.CONTRACT_DOCUMENT_MODEL)
			.paging(Paging.builder().pageNumber(0).pageSize(10).build())
			.projectionName("document")
			.build();

		// When / Then
		QueryInvalidInputException exception = expectThrows(QueryInvalidInputException.class,
			() -> queryOperation.rpc(query, null));
		assertTrue(exception.getMessage().contains("de, en-IS;q=0.01"));
	}

	@Test(description = "Should give the explicit locale parameter precedence over the Accept-Language header when both are set")
	public void shouldPreferExplicitLocaleOverAcceptLanguageWhenBothAreProvided() {
		// Given
		setAcceptLanguageHeader("fr");
		QueryRoot query = QueryRoot.builder()
			.targetDocumentModel(DocumentModelConstants.CONTRACT_DOCUMENT_MODEL)
			.paging(Paging.builder().pageNumber(0).pageSize(10).build())
			.projectionName("document")
			.build();

		// When
		var result = queryOperation.rpc(query, "de");

		// Then
		assertNotNull(result,
			"Query should succeed using the explicit 'de' locale, even though the Accept-Language header 'fr' is not supported by the Document Model");
	}

	private void setAcceptLanguageHeader(String value) {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.addHeader(HttpHeaders.ACCEPT_LANGUAGE, value);
		RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
	}
}
