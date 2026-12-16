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
package com.mgmtp.a12.dataservices.client.exception;

import java.io.Serial;
import java.util.List;
import java.util.stream.Collectors;

import com.mgmtp.a12.dataservices.rpc.JsonRpc2Response;
import com.mgmtp.a12.dataservices.rpc.JsonRpc2ResponseError;

import lombok.EqualsAndHashCode;
import lombok.Getter;

/**
 * Signals that a JSON-RPC request returned at least one response carrying an error.
 *
 * Besides the response of a failed Operation this also covers the error appended to the otherwise successful
 * responses of a Batch Request, which the server emits when the request as a whole was rolled back - see
 * {@link JsonRpc2Response#hasErrors(java.util.Collection)}.
 */
@EqualsAndHashCode(callSuper = true) @Getter
public class JsonRpcResponseErrorException extends A12ClientException {

	@Serial private static final long serialVersionUID = 1L;

	private final List<JsonRpc2Response> errorResponses;

	/**
	 * Creates the exception for the given failed responses.
	 *
	 * @param message Human-readable description of the failure; may be `null`.
	 * @param errorResponses The responses carrying an error; must not be `null` and must not be empty.
	 */
	public JsonRpcResponseErrorException(String message, List<JsonRpc2Response> errorResponses) {
		super(message, null);
		this.errorResponses = List.copyOf(errorResponses);
	}

	/**
	 * Creates the exception with a message describing every failed response.
	 *
	 * @param errorResponses The responses carrying an error; must not be `null` and must not be empty.
	 * @return the exception to be thrown. Never `null`.
	 */
	public static JsonRpcResponseErrorException of(List<JsonRpc2Response> errorResponses) {
		String details = errorResponses.stream()
			.map(JsonRpc2Response::getError)
			.map(JsonRpcResponseErrorException::describe)
			.collect(Collectors.joining(", "));
		return new JsonRpcResponseErrorException(
			"JSON-RPC request failed with %d error response(s): %s".formatted(errorResponses.size(), details),
			errorResponses);
	}

	private static String describe(JsonRpc2ResponseError error) {
		return "[%d] %s".formatted(error.getCode(), error.getMessage());
	}
}
