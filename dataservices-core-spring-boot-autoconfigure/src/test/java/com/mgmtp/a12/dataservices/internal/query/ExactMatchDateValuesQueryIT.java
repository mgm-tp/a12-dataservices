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
package com.mgmtp.a12.dataservices.internal.query;

import java.util.List;

import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.AbstractSpringContextIT;
import com.mgmtp.a12.dataservices.constants.DocumentModelConstants;
import com.mgmtp.a12.dataservices.constants.PathConstants;
import com.mgmtp.a12.dataservices.query.DocumentTreeResult;
import com.mgmtp.a12.dataservices.query.Paging;
import com.mgmtp.a12.dataservices.query.QueryPage;
import com.mgmtp.a12.dataservices.query.constraint.matching.ExactMatchOperator;
import com.mgmtp.a12.dataservices.query.topology.QueryRoot;

import static org.testng.Assert.assertEquals;

/**
 * Integration tests for the `exact_match` operator with `value` and `values` on date fields.
 */
public class ExactMatchDateValuesQueryIT extends AbstractSpringContextIT {

	private static final String DATE_FIELD = "/ContractRoot/ContractDates/ContractEndDate";

	private static final String CONTRACT_TEMPLATE = """
		{
			"ContractRoot": {
				"ContractName": "%s",
				"ContractDates": {
					"ContractEndDate": "%s"
				}
			}
		}
		""";

	@BeforeMethod
	public void init() throws Exception {
		super.cleanUpTestEnvironment();
		modelsFunctions.createModel(PathConstants.CONTRACT_DOCUMENT_MODEL_PATH);
		documentFunctions.createDocumentFromJson("Contract", CONTRACT_TEMPLATE.formatted("July", "2024-07-01"));
		documentFunctions.createDocumentFromJson("Contract", CONTRACT_TEMPLATE.formatted("January", "2024-01-01"));
		documentFunctions.createDocumentFromJson("Contract", CONTRACT_TEMPLATE.formatted("March", "2024-03-01"));
	}

	/**
	 * Verifies that the query returns the documents whose date matches one of the listed dates.
	 *
	 * Before the fix, this query failed with a `NullPointerException` instead of returning results.
	 */
	@Test(enabled = true, description = "Should return matching documents when exact_match uses values on a date field")
	public void shouldReturnMatchingDocumentsWhenExactMatchUsesValuesOnDateField() {
		QueryPage<DocumentTreeResult> result = runQuery(List.of("2024-07-01", "2024-01-01"));

		assertEquals(result.getContent().size(), 2);
	}

	/**
	 * Verifies that a single entry in `values` returns the same result as a single `value`.
	 */
	@Test(enabled = true, description = "Should return one document when exact_match uses one entry in values on a date field")
	public void shouldReturnOneDocumentWhenExactMatchUsesOneEntryInValuesOnDateField() {
		QueryPage<DocumentTreeResult> result = runQuery(List.of("2024-03-01"));

		assertEquals(result.getContent().size(), 1);
	}

	/**
	 * Verifies that an entry of `values` in another date format matches no document and does not stop the query.
	 *
	 * The entries are compared as they are with the stored value. `01.01.2024` is not the stored text of any
	 * document, so only the document for `2024-07-01` matches.
	 */
	@Test(enabled = true, description = "Should ignore an entry in another date format when exact_match uses values on a date field")
	public void shouldIgnoreEntryInOtherDateFormatWhenExactMatchUsesValuesOnDateField() {
		QueryPage<DocumentTreeResult> result = runQuery(List.of("2024-07-01", "01.01.2024"));

		assertEquals(result.getContent().size(), 1);
	}

	/**
	 * Verifies that a single `value` on a date field returns the document with this date.
	 */
	@Test(enabled = true, description = "Should return one document when exact_match uses a single value on a date field")
	public void shouldReturnOneDocumentWhenExactMatchUsesSingleValueOnDateField() {
		QueryPage<DocumentTreeResult> result = runQuery(ExactMatchOperator.builder().field(DATE_FIELD).value("2024-01-01").build());

		assertEquals(result.getContent().size(), 1);
	}

	/**
	 * Verifies that a single `value` in another date format matches no document and does not stop the query.
	 *
	 * Before the change, the enrichment parsed the value and the query failed with the error key `error.input.invalid`.
	 */
	@Test(enabled = true, description = "Should return no document when exact_match uses a single value in another date format")
	public void shouldReturnNoDocumentWhenExactMatchUsesSingleValueInOtherDateFormat() {
		QueryPage<DocumentTreeResult> result = runQuery(ExactMatchOperator.builder().field(DATE_FIELD).value("01.01.2024").build());

		assertEquals(result.getContent().size(), 0);
	}

	private QueryPage<DocumentTreeResult> runQuery(List<Object> values) {
		return runQuery(ExactMatchOperator.builder()
			.field(DATE_FIELD)
			.values(values)
			.build());
	}

	private QueryPage<DocumentTreeResult> runQuery(ExactMatchOperator<Object> operator) {
		QueryRoot query = QueryRoot.builder()
			.targetDocumentModel(DocumentModelConstants.CONTRACT_DOCUMENT_MODEL)
			.constraint(operator)
			.paging(Paging.builder().pageNumber(0).pageSize(10).build())
			.projectionName("document")
			.build();
		return queryService.query(query, null);
	}
}
