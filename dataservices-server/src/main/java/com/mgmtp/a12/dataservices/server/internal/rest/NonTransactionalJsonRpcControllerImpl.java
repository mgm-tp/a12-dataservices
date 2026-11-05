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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Conditional;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.googlecode.jsonrpc4j.JsonRpcBasicServer;
import com.mgmtp.a12.dataservices.rpc.internal.JsonRpcOperationDispatcher;
import com.mgmtp.a12.dataservices.server.internal.condition.NonTransactionalRpcEndpointEnabledCondition;
import com.mgmtp.a12.dataservices.server.uaa.SecuredController;

import tools.jackson.databind.ObjectMapper;

/**
 * Handles JSON-RPC requests on the non-transactional endpoint. Requests dispatched here bypass the outer
 * database transaction and the relationship-link validation applied on the transactional endpoint; only
 * custom operations explicitly allow-listed for this endpoint are reachable, and those operations are
 * expected to manage their own transactions internally.
 * This endpoint has no request-id lifecycle management: a `Request-Id` header, if present, is ignored.
 */
@RequestMapping("#{@dataServicesCoreProperties.server.contextPath}/v2/non-transactional-rpc")
@Conditional(NonTransactionalRpcEndpointEnabledCondition.class)
@RestController @SecuredController public class NonTransactionalJsonRpcControllerImpl {

	/**
	 * The `nonTransactionalJsonRpcOperationServer` bean is declared with a `JsonRpcBasicServer` return type on its
	 * `@Bean` factory method, so it is injected here by that declared type plus qualifier (an exact, order-independent
	 * type match) rather than by its actual runtime type ({@link JsonRpcOperationDispatcher}), then narrowed internally.
	 */
	@Autowired public NonTransactionalJsonRpcControllerImpl(
		@Qualifier("nonTransactionalJsonRpcOperationServer") JsonRpcBasicServer nonTransactionalJsonRpcServer,
		ObjectMapper objectMapper) {
		this.nonTransactionalJsonRpcOperationDispatcher = (JsonRpcOperationDispatcher) nonTransactionalJsonRpcServer;
		this.objectMapper = objectMapper;
	}

	private final JsonRpcOperationDispatcher nonTransactionalJsonRpcOperationDispatcher;
	private final ObjectMapper objectMapper;

	/**
	 * Handles a JSON-RPC request on the non-transactional endpoint by delegating directly to
	 * {@link JsonRpcOperationDispatcher#handleRequestWithoutTransaction(InputStream, java.io.OutputStream)}.
	 *
	 * @param request the input stream containing the JSON-RPC request payload; never null.
	 * @return a response containing the JSON-RPC result array.
	 * @throws IOException if reading or writing the request/response stream fails.
	 */
	@PostMapping(consumes = { MediaType.APPLICATION_JSON_VALUE }, produces = { MediaType.APPLICATION_JSON_VALUE })
	public ResponseEntity<ByteArrayResource> jsonRpc(InputStream request) throws IOException {
		try (ByteArrayOutputStream operationOutput = new ByteArrayOutputStream()) {
			nonTransactionalJsonRpcOperationDispatcher.handleRequestWithoutTransaction(request, operationOutput);
			return ResponseEntity.ok(new ByteArrayResource(operationOutput.toByteArray()));
		}
	}
}
