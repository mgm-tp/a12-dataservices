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
package com.mgmtp.a12.dataservices.query.operation.internal;

import org.springframework.context.ApplicationEventPublisher;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.common.anonymizing.Anonymizer;
import com.mgmtp.a12.dataservices.exception.query.QueryInvalidInputException;
import com.mgmtp.a12.dataservices.query.QueryPage;
import com.mgmtp.a12.dataservices.query.QueryService;
import com.mgmtp.a12.dataservices.query.topology.QueryRoot;

import static com.mgmtp.a12.dataservices.exception.ExceptionKeys.ExecutionPhase.QUERY_ENRICHMENT;
import static com.mgmtp.a12.dataservices.exception.ExceptionKeys.QUERY_UNSUPPORTED_LOCALE_ERROR_KEY;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.testng.Assert.assertThrows;

public class QueryOperationTest {

	private Anonymizer anonymizer;
	private QueryService queryService;
	private ApplicationEventPublisher applicationEventPublisher;
	private QueryOperation queryOperation;

	@BeforeMethod public void setUp() {
		anonymizer = mock(Anonymizer.class);
		queryService = mock(QueryService.class);
		applicationEventPublisher = mock(ApplicationEventPublisher.class);
		queryOperation = new QueryOperation(anonymizer, queryService, applicationEventPublisher);
		when(anonymizer.apply(any())).thenReturn("anonymized");
		when(queryService.query(any(), any())).thenReturn(QueryPage.empty());
	}

	/**
	 * Tests the deprecated single-argument overload in {@link QueryOperation#rpc(QueryRoot)}.
	 */
	@Test(description = "Should delegate to rpc(QueryRoot, String) with a null locale")
	public void shouldDelegateToTwoArgumentOverloadWithNullLocaleWhenLocaleParameterIsAbsent() {
		// Given
		QueryRoot query = QueryRoot.builder().targetDocumentModel("Contract").build();

		// When
		queryOperation.rpc(query);

		// Then
		verify(queryService).query(any(), isNull());
	}

	/**
	 * Tests locale pass-through in {@link QueryOperation#rpc(QueryRoot, String)}.
	 */
	@Test(description = "Should pass the locale parameter to the query service unchanged")
	public void shouldPassLocaleParameterToQueryServiceUnchanged() {
		// Given
		QueryRoot query = QueryRoot.builder().targetDocumentModel("Contract").build();

		// When
		queryOperation.rpc(query, "de");

		// Then
		verify(queryService).query(any(), eq("de"));
	}

	/**
	 * Tests locale pass-through in {@link QueryOperation#rpc(QueryRoot, String)}.
	 */
	@Test(description = "Should throw when the locale is not supported by the Document Model")
	public void shouldThrowWhenLocaleIsNotSupportedByDocumentModel() {
		// Given
		QueryRoot query = QueryRoot.builder().targetDocumentModel("Contract").build();
		when(queryService.query(any(), eq("fr")))
			.thenThrow(new QueryInvalidInputException(QUERY_ENRICHMENT, QUERY_UNSUPPORTED_LOCALE_ERROR_KEY, "unsupported"));

		// When / Then
		assertThrows(QueryInvalidInputException.class, () -> queryOperation.rpc(query, "fr"));
	}
}
