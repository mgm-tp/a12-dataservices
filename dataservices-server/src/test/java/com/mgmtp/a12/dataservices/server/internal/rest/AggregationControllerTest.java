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
package com.mgmtp.a12.dataservices.server.internal.rest;

import java.util.List;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.testng.MockitoTestNGListener;
import org.springframework.security.access.AccessDeniedException;
import org.testng.annotations.Listeners;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.authorization.DocumentPermissionEvaluator;
import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;
import com.mgmtp.a12.dataservices.exception.query.QueryInvalidInputException;
import com.mgmtp.a12.dataservices.query.QueryPage;
import com.mgmtp.a12.dataservices.query.QueryService;
import com.mgmtp.a12.dataservices.query.fields.aggregation.AggregationProjector;
import com.mgmtp.a12.dataservices.query.fields.aggregation.function.Count;
import com.mgmtp.a12.dataservices.query.topology.QueryRoot;

import static com.mgmtp.a12.dataservices.exception.ExceptionKeys.ExecutionPhase.QUERY_ENRICHMENT;
import static com.mgmtp.a12.dataservices.exception.ExceptionKeys.QUERY_UNSUPPORTED_LOCALE_ERROR_KEY;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.testng.Assert.assertThrows;

/**
 * Unit tests for {@link AggregationController}.
 */
@Listeners(MockitoTestNGListener.class)
@Test
public class AggregationControllerTest {

	@Mock
	private QueryService queryService;

	@Mock
	private DataServicesCoreProperties dataServicesCoreProperties;

	@Mock
	private DataServicesCoreProperties.Query queryPropertiesMock;

	@Mock
	private DataServicesCoreProperties.Query.Aggregation aggregationPropertiesMock;

	@Mock
	private DocumentPermissionEvaluator documentPermissionEvaluator;

	@InjectMocks
	private AggregationController aggregationController;

	@Test(description = "Should throw AccessDeniedException when user lacks query permission")
	public void shouldThrowAccessDeniedWhenUserLacksQueryPermission() {
		// Given
		QueryRoot queryRoot = QueryRoot.builder()
			.targetDocumentModel("Contract")
			.build();

		doThrow(new AccessDeniedException("Access Denied"))
			.when(documentPermissionEvaluator).checkDocumentQueryPermission("Contract");

		// When / Then
		assertThrows(AccessDeniedException.class, () -> aggregationController.loadAggregations(queryRoot, null));

		verify(documentPermissionEvaluator).checkDocumentQueryPermission("Contract");
		verifyNoInteractions(queryService);
	}

	/**
	 * Tests locale pass-through in {@link AggregationController#loadAggregations(QueryRoot, String)}.
	 */
	@Test(description = "Should pass the locale request parameter to the query service unchanged")
	public void shouldPassLocaleRequestParameterToQueryServiceUnchanged() {
		// Given
		QueryRoot queryRoot = QueryRoot.builder()
			.targetDocumentModel("Contract")
			.aggregation(AggregationProjector.builder()
				.aggregations(List.of(Count.builder().field("/countField").alias("count").build()))
				.build())
			.build();
		when(dataServicesCoreProperties.getQuery()).thenReturn(queryPropertiesMock);
		when(queryPropertiesMock.getAggregation()).thenReturn(aggregationPropertiesMock);
		when(aggregationPropertiesMock.getListSize()).thenReturn(10);
		when(queryService.query(any(), eq("de"))).thenReturn(QueryPage.empty());

		// When
		aggregationController.loadAggregations(queryRoot, "de");

		// Then
		verify(queryService).query(any(), eq("de"));
	}

	/**
	 * Tests locale pass-through in {@link AggregationController#loadAggregations(QueryRoot, String)}.
	 */
	@Test(description = "Should pass a null locale to the query service when the request parameter is absent")
	public void shouldPassNullLocaleToQueryServiceWhenRequestParameterIsAbsent() {
		// Given
		QueryRoot queryRoot = QueryRoot.builder()
			.targetDocumentModel("Contract")
			.aggregation(AggregationProjector.builder()
				.aggregations(List.of(Count.builder().field("/countField").alias("count").build()))
				.build())
			.build();
		when(dataServicesCoreProperties.getQuery()).thenReturn(queryPropertiesMock);
		when(queryPropertiesMock.getAggregation()).thenReturn(aggregationPropertiesMock);
		when(aggregationPropertiesMock.getListSize()).thenReturn(10);
		when(queryService.query(any(), isNull())).thenReturn(QueryPage.empty());

		// When
		aggregationController.loadAggregations(queryRoot, null);

		// Then
		verify(queryService).query(any(), isNull());
	}

	/**
	 * Tests locale pass-through in {@link AggregationController#loadAggregations(QueryRoot, String)}.
	 */
	@Test(description = "Should throw when the locale is not supported by the Document Model")
	public void shouldThrowWhenLocaleIsNotSupportedByDocumentModel() {
		// Given
		QueryRoot queryRoot = QueryRoot.builder()
			.targetDocumentModel("Contract")
			.aggregation(AggregationProjector.builder()
				.aggregations(List.of(Count.builder().field("/countField").alias("count").build()))
				.build())
			.build();
		when(dataServicesCoreProperties.getQuery()).thenReturn(queryPropertiesMock);
		when(queryPropertiesMock.getAggregation()).thenReturn(aggregationPropertiesMock);
		when(aggregationPropertiesMock.getListSize()).thenReturn(10);
		when(queryService.query(any(), eq("fr")))
			.thenThrow(new QueryInvalidInputException(QUERY_ENRICHMENT, QUERY_UNSUPPORTED_LOCALE_ERROR_KEY, "unsupported"));

		// When / Then
		assertThrows(QueryInvalidInputException.class, () -> aggregationController.loadAggregations(queryRoot, "fr"));
	}
}
