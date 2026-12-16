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
package com.mgmtp.a12.dataservices.rpc;

import java.util.List;

import org.testng.Assert;
import org.testng.annotations.Test;

import tools.jackson.databind.JsonNode;

/**
 * Unit tests for the batch error detection of {@link JsonRpc2Response}.
 */
public class JsonRpc2ResponseTest {

	private static final String ROLLBACK_MESSAGE = "JSON-RPC Request failed and rollback was performed";

	@Test(description = "Should report no errors when every response of the batch succeeded")
	public void shouldReportNoErrorsWhenAllResponsesSucceeded() {
		List<JsonRpc2Response> responses = List.of(success("1"), success("2"));

		Assert.assertFalse(JsonRpc2Response.hasErrors(responses));
		Assert.assertTrue(JsonRpc2Response.getErrorResponses(responses).isEmpty());
	}

	@Test(description = "Should report no errors when the batch is empty")
	public void shouldReportNoErrorsWhenBatchIsEmpty() {
		Assert.assertFalse(JsonRpc2Response.hasErrors(List.of()));
		Assert.assertTrue(JsonRpc2Response.getErrorResponses(List.of()).isEmpty());
	}

	@Test(description = "Should report an error when a single operation of the batch failed")
	public void shouldReportErrorWhenSingleOperationFailed() {
		JsonRpc2Response failed = error("2", JsonRpc2ResponseError.INVALID_PARAMS, "invalid params");
		List<JsonRpc2Response> responses = List.of(success("1"), failed, success("3"));

		Assert.assertTrue(JsonRpc2Response.hasErrors(responses));
		Assert.assertEquals(JsonRpc2Response.getErrorResponses(responses), List.of(failed));
	}

	@Test(description = "Should report an error when an error without an operation id is appended to successful responses")
	public void shouldReportErrorWhenErrorIsAppendedToSuccessfulResponses() {
		JsonRpc2Response rollback = error(null, -1, ROLLBACK_MESSAGE);
		List<JsonRpc2Response> responses = List.of(success("1"), success("2"), success("3"), rollback);

		Assert.assertTrue(JsonRpc2Response.hasErrors(responses));
		Assert.assertEquals(JsonRpc2Response.getErrorResponses(responses), List.of(rollback));
	}

	@Test(description = "Should return all failed responses in encounter order")
	public void shouldReturnAllFailedResponsesInEncounterOrder() {
		JsonRpc2Response failed = error("1", JsonRpc2ResponseError.INTERNAL_ERROR, "boom");
		JsonRpc2Response rollback = error(null, -1, ROLLBACK_MESSAGE);
		List<JsonRpc2Response> responses = List.of(failed, success("2"), rollback);

		Assert.assertEquals(JsonRpc2Response.getErrorResponses(responses), List.of(failed, rollback));
	}

	@Test(description = "Should reject a null response list", expectedExceptions = NullPointerException.class)
	public void shouldRejectNullResponseListForHasErrors() {
		JsonRpc2Response.hasErrors(null);
	}

	@Test(description = "Should reject a null response list when collecting errors", expectedExceptions = NullPointerException.class)
	public void shouldRejectNullResponseListForGetErrorResponses() {
		JsonRpc2Response.getErrorResponses(null);
	}

	private JsonRpc2Response success(String id) {
		JsonRpc2Response response = new JsonRpc2Response((JsonNode) null);
		response.setId(id);
		return response;
	}

	private JsonRpc2Response error(String id, int code, String message) {
		JsonRpc2Response response = new JsonRpc2Response(new JsonRpc2ResponseError(code, message, null));
		response.setId(id);
		return response;
	}
}
