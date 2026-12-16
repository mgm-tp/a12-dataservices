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
package com.mgmtp.a12.dataservices.client.cli.internal.commands;

import java.io.File;
import java.util.List;

import org.testng.Assert;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.rpc.JsonRpc2Response;
import com.mgmtp.a12.dataservices.rpc.JsonRpc2ResponseError;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Unit tests for the error detection of {@link JsonRpcCommand}.
 */
public class JsonRpcCommandTest {

	private static final String ROLLBACK_MESSAGE = "JSON-RPC Request failed and rollback was performed";
	private static final File FILE = new File("request.json");

	private final ObjectMapper objectMapper = JsonMapper.builder().build();
	private final JsonRpcCommand command = new JsonRpcCommand(null, null, null, objectMapper);

	@Test(description = "Should accept the response when every operation of the request succeeded")
	public void shouldAcceptResponseWhenRequestSucceeded() {
		command.assertResponseHasNoErrors(FILE, List.of(success("1"), success("2")));
	}

	@Test(description = "Should fail when an error without an operation id is appended to successful responses")
	public void shouldFailWhenErrorIsAppendedToSuccessfulResponses() {
		List<JsonRpc2Response> responses = List.of(success("1"), success("2"), error(null, -1, ROLLBACK_MESSAGE));

		JsonRpcCommandException exception = Assert.expectThrows(JsonRpcCommandException.class,
			() -> command.assertResponseHasNoErrors(FILE, responses));

		Assert.assertTrue(exception.getMessage().contains(ROLLBACK_MESSAGE), exception.getMessage());
	}

	@Test(description = "Should fail when a single operation of the request failed")
	public void shouldFailWhenSingleOperationFailed() {
		List<JsonRpc2Response> responses = List.of(success("1"),
			error("2", JsonRpc2ResponseError.INVALID_PARAMS, "invalid params"));

		JsonRpcCommandException exception = Assert.expectThrows(JsonRpcCommandException.class,
			() -> command.assertResponseHasNoErrors(FILE, responses));

		Assert.assertTrue(exception.getMessage().contains("invalid params"), exception.getMessage());
	}

	@Test(description = "Should report every failed response of the request")
	public void shouldReportEveryFailedResponse() {
		List<JsonRpc2Response> responses = List.of(error("1", JsonRpc2ResponseError.INTERNAL_ERROR, "boom"),
			success("2"), error(null, -1, ROLLBACK_MESSAGE));

		JsonRpcCommandException exception = Assert.expectThrows(JsonRpcCommandException.class,
			() -> command.assertResponseHasNoErrors(FILE, responses));

		Assert.assertTrue(exception.getMessage().contains("boom"), exception.getMessage());
		Assert.assertTrue(exception.getMessage().contains(ROLLBACK_MESSAGE), exception.getMessage());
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
