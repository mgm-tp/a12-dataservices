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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.springframework.web.bind.annotation.RequestHeader;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.rpc.internal.JsonRpcOperationDispatcher;
import com.mgmtp.a12.dataservices.rpc.internal.RequestIdService;
import com.mgmtp.a12.dataservices.server.internal.rest.NonTransactionalJsonRpcControllerImpl;

import tools.jackson.databind.ObjectMapper;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.testng.Assert.assertFalse;

public class NonTransactionalJsonRpcControllerImplTest {

	private JsonRpcOperationDispatcher nonTransactionalJsonRpcOperationDispatcher;
	private ObjectMapper objectMapper;
	private NonTransactionalJsonRpcControllerImpl controller;

	@BeforeMethod
	public void setUp() {
		nonTransactionalJsonRpcOperationDispatcher = mock(JsonRpcOperationDispatcher.class);
		objectMapper = new ObjectMapper();
		controller = new NonTransactionalJsonRpcControllerImpl(nonTransactionalJsonRpcOperationDispatcher, objectMapper);
	}

	@Test(description = "Should delegate to JsonRpcOperationDispatcher#handleRequestWithoutTransaction, not #handleRequest, when jsonRpc is called")
	public void shouldDelegateToHandleRequestWithoutTransactionWhenJsonRpcIsCalled() throws IOException {
		InputStream request = requestFor("op-1");

		controller.jsonRpc(request);

		verify(nonTransactionalJsonRpcOperationDispatcher, times(1)).handleRequestWithoutTransaction(any(InputStream.class), any(OutputStream.class));
		verify(nonTransactionalJsonRpcOperationDispatcher, never()).handleRequest(any(InputStream.class), any(OutputStream.class));
	}

	/**
	 * Confirms, via reflection over the declared constructors, that `NonTransactionalJsonRpcControllerImpl` has
	 * no dependency on `RequestIdService`, since request-id lifecycle management does not apply to this endpoint.
	 */
	@Test(description = "Should not declare a RequestIdService constructor parameter")
	public void shouldNotDependOnRequestIdServiceWhenConstructed() {
		Constructor<?>[] constructors = NonTransactionalJsonRpcControllerImpl.class.getDeclaredConstructors();

		boolean anyConstructorDependsOnRequestIdService = Arrays.stream(constructors)
			.flatMap(constructor -> Arrays.stream(constructor.getParameterTypes()))
			.anyMatch(RequestIdService.class::isAssignableFrom);

		assertFalse(anyConstructorDependsOnRequestIdService,
			"NonTransactionalJsonRpcControllerImpl must not declare any constructor parameter of type RequestIdService");
	}

	/**
	 * Confirms that the public entry point declares no `Request-Id` (or any other) header parameter, so a
	 * `Request-Id` header sent by a caller cannot influence dispatch on this endpoint.
	 */
	@Test(description = "Should ignore a Request-Id header when present on the request")
	public void shouldIgnoreRequestIdHeaderWhenPresentOnRequest() throws IOException, NoSuchMethodException {
		Method jsonRpcMethod = NonTransactionalJsonRpcControllerImpl.class.getMethod("jsonRpc", InputStream.class);
		boolean hasRequestHeaderParameter = Arrays.stream(jsonRpcMethod.getParameterAnnotations())
			.flatMap(Arrays::stream)
			.anyMatch(RequestHeader.class::isInstance);
		assertFalse(hasRequestHeaderParameter, "jsonRpc(InputStream) must not declare a Request-Id (or any other) header parameter");

		InputStream request = requestFor("op-3");

		controller.jsonRpc(request);

		verify(nonTransactionalJsonRpcOperationDispatcher, times(1)).handleRequestWithoutTransaction(any(InputStream.class), any(OutputStream.class));
	}

	private InputStream requestFor(String operationId) {
		return new ByteArrayInputStream(
			"{\"jsonrpc\":\"2.0\",\"method\":\"CUSTOM_OP\",\"id\":\"%s\"}".formatted(operationId).getBytes(StandardCharsets.UTF_8)
		);
	}
}
