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
package com.mgmtp.a12.dataservices.client.rpc;

import java.util.ArrayList;
import java.util.List;

import org.testng.Assert;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.client.exception.JsonRpcResponseErrorException;
import com.mgmtp.a12.dataservices.rpc.JsonRpc2Request;
import com.mgmtp.a12.dataservices.rpc.JsonRpc2Response;
import com.mgmtp.a12.dataservices.rpc.JsonRpc2ResponseError;

import tools.jackson.databind.JsonNode;

/**
 * Unit tests for the error checking performed by {@link RpcOperationsClient#invokeChecked(List)}.
 */
public class RpcOperationsClientTest {

	private static final String ROLLBACK_MESSAGE = "JSON-RPC Request failed and rollback was performed";

	@Test(description = "Should return all responses when every operation of the request succeeded")
	public void shouldReturnAllResponsesWhenRequestSucceeded() {
		List<JsonRpc2Response> responses = List.of(success("1"), success("2"));
		RpcOperationsClient client = new StubRpcOperationsClient(responses);

		Assert.assertEquals(client.invokeChecked(List.of(request("1"), request("2"))), responses);
	}

	@Test(description = "Should throw when an error without an operation id is appended to successful responses")
	public void shouldThrowWhenErrorIsAppendedToSuccessfulResponses() {
		JsonRpc2Response rollback = error(null, -1, ROLLBACK_MESSAGE);
		RpcOperationsClient client = new StubRpcOperationsClient(List.of(success("1"), success("2"), rollback));

		JsonRpcResponseErrorException exception = Assert.expectThrows(JsonRpcResponseErrorException.class,
			() -> client.invokeChecked(List.of(request("1"), request("2"))));

		Assert.assertEquals(exception.getErrorResponses(), List.of(rollback));
		Assert.assertTrue(exception.getMessage().contains(ROLLBACK_MESSAGE), exception.getMessage());
	}

	@Test(description = "Should throw when a single operation of the request failed")
	public void shouldThrowWhenSingleOperationFailed() {
		JsonRpc2Response failed = error("2", JsonRpc2ResponseError.INVALID_PARAMS, "invalid params");
		RpcOperationsClient client = new StubRpcOperationsClient(List.of(success("1"), failed));

		JsonRpcResponseErrorException exception = Assert.expectThrows(JsonRpcResponseErrorException.class,
			() -> client.invokeChecked(List.of(request("1"), request("2"))));

		Assert.assertEquals(exception.getErrorResponses(), List.of(failed));
	}

	@Test(description = "Should report every failed response of the request")
	public void shouldReportEveryFailedResponse() {
		JsonRpc2Response failed = error("1", JsonRpc2ResponseError.INTERNAL_ERROR, "boom");
		JsonRpc2Response rollback = error(null, -1, ROLLBACK_MESSAGE);
		RpcOperationsClient client = new StubRpcOperationsClient(List.of(failed, success("2"), rollback));

		JsonRpcResponseErrorException exception = Assert.expectThrows(JsonRpcResponseErrorException.class,
			() -> client.invokeChecked(List.of(request("1"), request("2"))));

		Assert.assertEquals(exception.getErrorResponses(), List.of(failed, rollback));
	}

	@Test(description = "Should pass the request ID on to the unchecked invocation")
	public void shouldPassRequestIdToUncheckedInvocation() {
		StubRpcOperationsClient client = new StubRpcOperationsClient(List.of(success("1")));

		client.invokeChecked("my-request-id", List.of(request("1")));

		Assert.assertEquals(client.recordedRequestIds, List.of("my-request-id"));
	}

	private JsonRpc2Request request(String id) {
		JsonRpc2Request request = new JsonRpc2Request();
		request.setId(id);
		return request;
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

	/**
	 * Returns a canned response list and records the request IDs it was invoked with.
	 */
	private static final class StubRpcOperationsClient implements RpcOperationsClient {

		private final List<JsonRpc2Response> responses;
		private final List<String> recordedRequestIds = new ArrayList<>();

		private StubRpcOperationsClient(List<JsonRpc2Response> responses) {
			this.responses = responses;
		}

		@Override public List<JsonRpc2Response> invoke(List<JsonRpc2Request> request) {
			return invoke(null, request);
		}

		@Override public List<JsonRpc2Response> invoke(String requestId, List<JsonRpc2Request> request) {
			recordedRequestIds.add(requestId);
			return responses;
		}
	}
}
