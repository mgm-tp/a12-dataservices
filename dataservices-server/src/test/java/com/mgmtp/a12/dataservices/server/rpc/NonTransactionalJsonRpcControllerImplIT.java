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
package com.mgmtp.a12.dataservices.server.rpc;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.WebApplicationContext;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.googlecode.jsonrpc4j.JsonRpcParam;
import com.mgmtp.a12.dataservices.client.rpc.internal.JsonRpc2RequestBuilder;
import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;
import com.mgmtp.a12.dataservices.document.operation.CoreOperationConstants;
import com.mgmtp.a12.dataservices.internal.TransactionHandler;
import com.mgmtp.a12.dataservices.rpc.RemoteOperation;
import com.mgmtp.a12.dataservices.rpc.RpcException;
import com.mgmtp.a12.dataservices.rpc.internal.JsonRpcOperationDispatcher;
import com.mgmtp.a12.dataservices.server.AbstractSpringContextServerTests;
import com.mgmtp.a12.dataservices.server.ServerConfiguration;
import com.mgmtp.a12.dataservices.server.internal.rest.NonTransactionalJsonRpcControllerImpl;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNotNull;
import static org.testng.Assert.assertTrue;

/**
 * Verifies the behavior of the non-transactional JSON-RPC endpoint (`POST {contextPath}/v2/non-transactional-rpc`)
 * when it is enabled: allow-listed custom operations are processed, built-in operations are rejected, each
 * self-managed transaction opened by a custom operation commits independently of the others, and every failure
 * case returns the documented error response.
 *
 * The error cases pin the exact code and message a caller receives, so that a change in wording or in response
 * shape is visible as a test failure. Most failures are resolved per method call by `JsonRpcBasicServer` and
 * produce a JSON-RPC error envelope with HTTP 200, as on the default endpoint. The `maxMethodCallsPerRequest`
 * guard is the exception: it is enforced before per-call handling begins, so its exception escapes
 * {@link NonTransactionalJsonRpcControllerImpl} — which, unlike {@link JsonRpcControllerImpl}, does not translate
 * an escaping exception into a JSON-RPC error entry — and reaches the caller as a generic REST error instead. See
 * {@link #shouldReturnNonJsonRpcErrorWhenMaxMethodCallsPerRequestIsExceeded()} and its `/v2/rpc` counterpart
 * {@link #shouldReturnJsonRpcErrorWhenMaxMethodCallsPerRequestIsExceededOnTransactionalEndpoint()}.
 *
 * Two of the pinned messages state that a rollback was performed. That wording is
 * `JsonRpcOperationDispatcher.RPC_ERROR_MESSAGE`, shared with the transactional endpoint, and does not describe
 * this endpoint: no outer transaction exists here, so nothing is rolled back.
 *
 * `maxMethodCallsPerRequest` is lowered to `2` so that the limit can be exercised with a small request; every
 * other test in this class sends a single method call.
 */
@AutoConfigureMockMvc
@SpringBootTest(classes = { ServerConfiguration.class, NonTransactionalJsonRpcControllerImplIT.ProbeOperationConfiguration.class },
	properties = {
		"mgmtp.a12.dataservices.jsonRpc.nonTransactional.enabled=true",
		"mgmtp.a12.dataservices.jsonRpc.nonTransactional.allowedOperations=" + NonTransactionalJsonRpcControllerImplIT.PROBE_OPERATION_NAME
			+ "," + NonTransactionalJsonRpcControllerImplIT.FAILING_PROBE_OPERATION_NAME + "," + CoreOperationConstants.ADD_DOCUMENT_OPERATION,
		"mgmtp.a12.dataservices.jsonRpc.maxMethodCallsPerRequest=2"
	})
public class NonTransactionalJsonRpcControllerImplIT extends AbstractSpringContextServerTests {

	static final String PROBE_OPERATION_NAME = "NON_TRANSACTIONAL_PROBE_OPERATION";
	static final String FAILING_PROBE_OPERATION_NAME = "NON_TRANSACTIONAL_FAILING_PROBE_OPERATION";

	private static final String NON_TRANSACTIONAL_RPC_ENDPOINT_PATH = "/v2/non-transactional-rpc";
	private static final String TRANSACTIONAL_RPC_ENDPOINT_PATH = "/v2/rpc";

	private static final String METHOD_NOT_FOUND_MESSAGE = "method not found";
	private static final String PARSE_ERROR_MESSAGE = "JSON parse error";
	private static final String RPC_ERROR_MESSAGE = "JSON-RPC Request failed and rollback was performed";
	private static final String MAX_METHOD_CALLS_EXCEEDED_MESSAGE = "Maximum number of operations per single RPC request exceeded";

	private static final int METHOD_NOT_FOUND_CODE = -32601;
	private static final int PARSE_ERROR_CODE = -32700;
	private static final int RPC_ERROR_CODE = -32035;
	private static final int MAX_METHOD_CALLS_EXCEEDED_CODE = -32048;

	@Autowired private WebApplicationContext webApplicationContext;
	@Autowired private NonTransactionalProbeOperation nonTransactionalProbeOperation;
	@Autowired private DataServicesCoreProperties dataServicesCoreProperties;

	private MockMvc mvc;

	@BeforeMethod
	public void setUp() {
		mvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
		changeUserInContext("admin");
	}

	@Test(description = "Should process a request for an allow-listed custom operation when the non-transactional endpoint is enabled")
	public void shouldProcessRequestWhenNonTransactionalEnabledIsTrue() throws Exception {
		JsonRpc2RequestBuilder request = new JsonRpc2RequestBuilder(objectMapper);
		request.addMethodCall(PROBE_OPERATION_NAME).id("op-13");

		postToNonTransactionalEndpoint(objectMapper.writeValueAsString(request.build()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].error").doesNotExist())
			.andExpect(jsonPath("$[0].result").value("ok"));
	}

	/**
	 * `ADD_DOCUMENT` is explicitly listed in `nonTransactional.allowedOperations` above, so this proves built-in
	 * operations are excluded by {@link JsonRpcOperationDispatcher}'s own logic, not merely because nobody configured them.
	 * The caller cannot distinguish the rejection from an operation that does not exist at all.
	 */
	@Test(description = "Should reject a built-in operation with code -32601 and message 'method not found' even when explicitly allow-listed")
	public void shouldRejectBuiltInOperationWhenRequestedOnNonTransactionalEndpoint() throws Exception {
		JsonRpc2RequestBuilder request = new JsonRpc2RequestBuilder(objectMapper);
		request.addMethodCall(CoreOperationConstants.ADD_DOCUMENT_OPERATION).id("op-14")
			.putParameter("documentModelName", "irrelevant")
			.putParameter("document", objectMapper.createObjectNode());

		postToNonTransactionalEndpoint(objectMapper.writeValueAsString(request.build()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].id").value("op-14"))
			.andExpect(jsonPath("$[0].error.code").value(METHOD_NOT_FOUND_CODE))
			.andExpect(jsonPath("$[0].error.message").value(METHOD_NOT_FOUND_MESSAGE))
			.andExpect(jsonPath("$[0].error.data").doesNotExist());
	}

	/**
	 * The probe operation performs a read-only step, then a write step, each in its own self-managed transaction.
	 * A correctly implemented non-transactional dispatch leaves no outer transaction active while the operation runs,
	 * and both self-managed transactions commit independently of one another.
	 */
	@Test(description = "Should commit each self-managed transaction independently when a custom operation runs on the non-transactional path")
	public void shouldCommitEachSelfManagedTransactionIndependentlyWhenCustomOperationRunsOnNonTransactionalPath() throws Exception {
		JsonRpc2RequestBuilder request = new JsonRpc2RequestBuilder(objectMapper);
		request.addMethodCall(PROBE_OPERATION_NAME).id("op-15");

		postToNonTransactionalEndpoint(objectMapper.writeValueAsString(request.build()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].error").doesNotExist());

		assertTrue(nonTransactionalProbeOperation.isNoAmbientTransactionAtDispatch(),
			"No outer transaction should be active when the operation begins dispatching on the non-transactional path");
		assertTrue(nonTransactionalProbeOperation.isReadTransactionCommittedIndependently(),
			"The read-only self-managed transaction should have committed");
		assertTrue(nonTransactionalProbeOperation.isWriteTransactionCommittedIndependently(),
			"The write self-managed transaction should have committed");
	}

	@Test(description = "Should return code -32601 and message 'method not found' when the requested operation is unknown")
	public void shouldReturnMethodNotFoundWhenOperationIsUnknown() throws Exception {
		postToNonTransactionalEndpoint(singleCall("op-16", "NO_SUCH_OPERATION", "{}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].id").value("op-16"))
			.andExpect(jsonPath("$[0].error.code").value(METHOD_NOT_FOUND_CODE))
			.andExpect(jsonPath("$[0].error.message").value(METHOD_NOT_FOUND_MESSAGE));
	}

	/**
	 * The message pinned here claims a rollback was performed. No rollback takes place on this endpoint; the
	 * originating failure is carried in `error.data.description.default`.
	 */
	@Test(description = "Should return code -32035 with the shared 'rollback was performed' message when the operation throws")
	public void shouldReturnRpcErrorWhenOperationThrows() throws Exception {
		postToNonTransactionalEndpoint(singleCall("op-17", FAILING_PROBE_OPERATION_NAME, "{\"fail\":true}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].id").value("op-17"))
			.andExpect(jsonPath("$[0].error.code").value(RPC_ERROR_CODE))
			.andExpect(jsonPath("$[0].error.message").value(RPC_ERROR_MESSAGE))
			.andExpect(jsonPath("$[0].error.data.title.key").value("rpc.operation.error"))
			.andExpect(jsonPath("$[0].error.data.title.default").value(RPC_ERROR_MESSAGE))
			.andExpect(jsonPath("$[0].error.data.description.key").value("error.input.invalid"))
			.andExpect(jsonPath("$[0].error.data.description.default").value("simulated operation failure"))
			.andExpect(jsonPath("$[0].error.data.level").value("ERROR"))
			.andExpect(jsonPath("$[0].error.data.details.code").value(String.valueOf(RPC_ERROR_CODE)))
			.andExpect(jsonPath("$[0].error.data.details.subsystem").value("GENERAL"));
	}

	@Test(description = "Should return code -32035 with description \"'id' property must not be null\" when the request has no id")
	public void shouldReturnRpcErrorWhenRequestHasNoId() throws Exception {
		postToNonTransactionalEndpoint(
			"[{\"jsonrpc\":\"2.0\",\"method\":\"" + FAILING_PROBE_OPERATION_NAME + "\",\"params\":{\"fail\":false}}]")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].id").value((Object) null))
			.andExpect(jsonPath("$[0].error.code").value(RPC_ERROR_CODE))
			.andExpect(jsonPath("$[0].error.message").value(RPC_ERROR_MESSAGE))
			.andExpect(jsonPath("$[0].error.data.description.key").value("error.rpc.id.null"))
			.andExpect(jsonPath("$[0].error.data.description.default").value("'id' property must not be null"))
			.andExpect(jsonPath("$[0].error.data.details.subsystem").value("GENERIC"));
	}

	/**
	 * A parse error is reported as a single JSON-RPC object rather than an array, and the id is the string `"null"`
	 * rather than a JSON `null`.
	 */
	@Test(description = "Should return code -32700 and message 'JSON parse error' when the payload is malformed")
	public void shouldReturnParseErrorWhenPayloadIsMalformed() throws Exception {
		postToNonTransactionalEndpoint("[{\"jsonrpc\":\"2.0\",\"id\":\"op-18\",")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value("null"))
			.andExpect(jsonPath("$.error.code").value(PARSE_ERROR_CODE))
			.andExpect(jsonPath("$.error.message").value(PARSE_ERROR_MESSAGE));
	}

	@Test(description = "Should return code -32035 rejecting the NUL character when the request contains one")
	public void shouldReturnRpcErrorWhenRequestContainsNulCharacter() throws Exception {
		postToNonTransactionalEndpoint(singleCall("op-19", FAILING_PROBE_OPERATION_NAME, "{\"text\":\"a\\u0000b\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].error.code").value(RPC_ERROR_CODE))
			.andExpect(jsonPath("$[0].error.message").value(RPC_ERROR_MESSAGE))
			.andExpect(jsonPath("$[0].error.data.description.key").value("rpc.operation.error"))
			.andExpect(jsonPath("$[0].error.data.description.default")
				.value("Invalid request [id = \"op-19\"] passed to RPC endpoint, NUL character is not allowed in requests."));
	}

	/**
	 * Documents the current divergence from the transactional endpoint. The `maxMethodCallsPerRequest` guard is
	 * enforced by `JsonRpcOperationDispatcher.preHandleJson`, which `JsonRpcBasicServer` calls before per-call
	 * handling, so its `RpcException` escapes {@link NonTransactionalJsonRpcControllerImpl} and is mapped by
	 * `DataServicesExceptionsHandler` instead: the caller receives HTTP 500 and a `shortMessage`/`longMessage`
	 * body keyed `UNKNOWN`, with no JSON-RPC envelope at all.
	 */
	@Test(description = "Should return HTTP 500 and a non-JSON-RPC body when maxMethodCallsPerRequest is exceeded")
	public void shouldReturnNonJsonRpcErrorWhenMaxMethodCallsPerRequestIsExceeded() throws Exception {
		Exception resolvedException = postToNonTransactionalEndpoint(overLimitRequest())
			.andExpect(status().isInternalServerError())
			.andExpect(jsonPath("$.jsonrpc").doesNotExist())
			.andExpect(jsonPath("$.error").doesNotExist())
			.andExpect(jsonPath("$.level").value("ERROR"))
			.andExpect(jsonPath("$.shortMessage.key").value("UNKNOWN"))
			.andExpect(jsonPath("$.shortMessage.default").value(MAX_METHOD_CALLS_EXCEEDED_MESSAGE))
			.andExpect(jsonPath("$.longMessage.key").value("UNKNOWN"))
			.andExpect(jsonPath("$.longMessage.default").value(MAX_METHOD_CALLS_EXCEEDED_MESSAGE))
			.andReturn().getResolvedException();

		assertNotNull(resolvedException, "The RpcException must have escaped the controller and been mapped by the ControllerAdvice");
		assertTrue(resolvedException instanceof RpcException, "Expected an RpcException but got " + resolvedException.getClass().getName());
		assertEquals(resolvedException.getMessage(), MAX_METHOD_CALLS_EXCEEDED_MESSAGE);
	}

	/**
	 * Reference case for {@link #shouldReturnNonJsonRpcErrorWhenMaxMethodCallsPerRequestIsExceeded()}: the same
	 * request on `/v2/rpc` returns HTTP 200 and a proper JSON-RPC error envelope, because `JsonRpcControllerImpl`
	 * appends an error entry for any exception that escapes the dispatcher.
	 */
	@Test(description = "Should return HTTP 200 and a JSON-RPC error envelope when maxMethodCallsPerRequest is exceeded on the transactional endpoint")
	public void shouldReturnJsonRpcErrorWhenMaxMethodCallsPerRequestIsExceededOnTransactionalEndpoint() throws Exception {
		post(TRANSACTIONAL_RPC_ENDPOINT_PATH, overLimitRequest())
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.jsonrpc").value("2.0"))
			.andExpect(jsonPath("$.error.code").value(MAX_METHOD_CALLS_EXCEEDED_CODE))
			.andExpect(jsonPath("$.error.message").value(MAX_METHOD_CALLS_EXCEEDED_MESSAGE))
			.andExpect(jsonPath("$.error.data.title.key").value("error.rpc.numberOfOperations.exceeded.title"))
			.andExpect(jsonPath("$.error.data.title.default").value(MAX_METHOD_CALLS_EXCEEDED_MESSAGE))
			.andExpect(jsonPath("$.error.data.description.key").value("error.rpc.numberOfOperations.exceeded.description"))
			.andExpect(jsonPath("$.error.data.description.default").value(MAX_METHOD_CALLS_EXCEEDED_MESSAGE));
	}

	private ResultActions postToNonTransactionalEndpoint(String body) throws Exception {
		return post(NON_TRANSACTIONAL_RPC_ENDPOINT_PATH, body);
	}

	private ResultActions post(String path, String body) throws Exception {
		return mvc.perform(MockMvcRequestBuilders.post(dataServicesCoreProperties.getServer().getContextPath() + path)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}

	private static String singleCall(String id, String method, String params) {
		return "[%s]".formatted(methodCall(id, method, params));
	}

	/**
	 * Builds a request of three method calls, one more than the `maxMethodCallsPerRequest` limit configured for
	 * this class.
	 */
	private static String overLimitRequest() {
		return "[%s,%s,%s]".formatted(
			methodCall("op-20", FAILING_PROBE_OPERATION_NAME, "{\"fail\":false}"),
			methodCall("op-21", FAILING_PROBE_OPERATION_NAME, "{\"fail\":false}"),
			methodCall("op-22", FAILING_PROBE_OPERATION_NAME, "{\"fail\":false}"));
	}

	private static String methodCall(String id, String method, String params) {
		return "{\"jsonrpc\":\"2.0\",\"id\":\"%s\",\"method\":\"%s\",\"params\":%s}".formatted(id, method, params);
	}

	@TestConfiguration
	static class ProbeOperationConfiguration {

		@Bean
		NonTransactionalProbeOperation nonTransactionalProbeOperation(TransactionHandler transactionHandler) {
			return new NonTransactionalProbeOperation(transactionHandler);
		}

		@Bean
		NonTransactionalFailingProbeOperation nonTransactionalFailingProbeOperation() {
			return new NonTransactionalFailingProbeOperation();
		}
	}

	/**
	 * Test-only custom operation used to observe the transaction boundaries seen by an operation dispatched
	 * on the non-transactional endpoint: a read-only step, followed by a write step, each in an independent
	 * self-managed transaction.
	 */
	@RemoteOperation(name = PROBE_OPERATION_NAME)
	public static class NonTransactionalProbeOperation {

		private final TransactionHandler transactionHandler;
		private volatile boolean noAmbientTransactionAtDispatch;
		private volatile boolean readTransactionCommittedIndependently;
		private volatile boolean writeTransactionCommittedIndependently;

		NonTransactionalProbeOperation(TransactionHandler transactionHandler) {
			this.transactionHandler = transactionHandler;
		}

		public String rpc() {
			noAmbientTransactionAtDispatch = !TransactionSynchronizationManager.isActualTransactionActive();
			transactionHandler.runMethodInReadOnlyTransaction(() -> readTransactionCommittedIndependently = true);
			transactionHandler.runMethodInDefaultTransaction(() -> writeTransactionCommittedIndependently = true);
			return "ok";
		}

		boolean isNoAmbientTransactionAtDispatch() {
			return noAmbientTransactionAtDispatch;
		}

		boolean isReadTransactionCommittedIndependently() {
			return readTransactionCommittedIndependently;
		}

		boolean isWriteTransactionCommittedIndependently() {
			return writeTransactionCommittedIndependently;
		}
	}

	/**
	 * Test-only custom operation that either succeeds or throws on demand, so that the error responses of this
	 * endpoint can be observed without depending on any built-in operation.
	 */
	@RemoteOperation(name = FAILING_PROBE_OPERATION_NAME)
	public static class NonTransactionalFailingProbeOperation {

		public String rpc(@JsonRpcParam("fail") Boolean fail, @JsonRpcParam("text") String text) {
			if (Boolean.TRUE.equals(fail)) {
				throw new IllegalStateException("simulated operation failure");
			}
			return "ok:" + text;
		}
	}
}
