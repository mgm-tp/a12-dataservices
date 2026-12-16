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

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import org.apache.commons.io.IOUtils;
import org.springframework.http.HttpMessage;
import org.springframework.http.HttpRequest;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpResponse;

import com.mgmtp.a12.connector.rest.ResponseErrorHandler;
import com.mgmtp.a12.dataservices.exception.ExceptionCodes;
import com.mgmtp.a12.dataservices.exception.IntegrityException;
import com.mgmtp.a12.dataservices.exception.RequestIdConflictException;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

/**
 * Convert exceptions from server into client exceptions. And read server side exception message from header `+exception+`
 */
@RequiredArgsConstructor
@Slf4j
public class DataServicesErrorHandler implements ResponseErrorHandler {

	private final ObjectMapper objectMapper;
	private static final String HEADER_EXCEPTION = "exception";

	@Override public void handleError(HttpRequest httpRequest, ClientHttpResponse clientHttpResponse) throws IOException {
		@NonNull HttpStatusCode statusCode = clientHttpResponse.getStatusCode();
		switch (statusCode) {
			case NOT_FOUND:
				throw new MissingDataException(getExceptionHeader(clientHttpResponse, "Data not found"), makeErrorDetail(statusCode, clientHttpResponse));
			case FORBIDDEN:
				throw new MissingAccessRightException(getExceptionHeader(clientHttpResponse, "Forbidden"), makeErrorDetail(statusCode, clientHttpResponse));
			case BAD_REQUEST:
				throw new BadRequest(getExceptionHeader(clientHttpResponse, "BadRequest"), makeErrorDetail(statusCode, clientHttpResponse));
			case UNAUTHORIZED:
				throw new MissingAccessRightException(getExceptionHeader(clientHttpResponse, "Unauthorized"), makeErrorDetail(statusCode, clientHttpResponse));
			case CONFLICT:
				throw toConflictException(clientHttpResponse, makeErrorDetail(statusCode, clientHttpResponse));
			default:
				throw new GenericErrorException(
					getExceptionHeader(clientHttpResponse, "Server error"),
					makeErrorDetail(statusCode, clientHttpResponse));
		}
	}

	/**
	 * Selects the conflict exception that matches the error code of the payload.
	 *
	 * @param response the server response.
	 * @param errorDetail the error detail of the response.
	 * @return the conflict exception that matches the error code.
	 */
	private RuntimeException toConflictException(@NonNull ClientHttpResponse response, RestErrorDetail errorDetail) {
		return switch (extractErrorCode(errorDetail.getResponse())) {
			case ExceptionCodes.INTEGRITY_EXCEPTION_CODE -> new IntegrityException(getExceptionHeader(response, "Conflict"));
			case ExceptionCodes.REQUEST_ID_CONFLICT_EXCEPTION_CODE -> toRequestIdConflictException(response, errorDetail);
			case null, default -> new ConflictException(getExceptionHeader(response, "Conflict"), errorDetail);
		};
	}

	/**
	 * Reads the request id conflict of the payload.
	 *
	 * @param response the server response.
	 * @param errorDetail the error detail of the response.
	 * @return the request id conflict exception, or the generic conflict exception if the payload does not carry one.
	 */
	private RuntimeException toRequestIdConflictException(@NonNull ClientHttpResponse response, RestErrorDetail errorDetail) {
		try {
			return objectMapper.readValue(errorDetail.getResponse(), RequestIdConflictException.class);
		} catch (JacksonException e) {
			log.debug("Conflict payload is not a request id conflict", e);
			return new ConflictException(getExceptionHeader(response, "Conflict"), errorDetail);
		}
	}

	/**
	 * Reads the error code of a server error payload. The code is read from `errorDetail.code`, or from the root
	 * `code` as a fallback.
	 *
	 * @param payload the response body.
	 * @return the error code, or null if the payload carries no code.
	 */
	private Integer extractErrorCode(String payload) {
		try {
			JsonNode root = objectMapper.readTree(payload);
			JsonNode code = root.path("errorDetail").path("code");
			if (code.isMissingNode()) {
				code = root.path("code");
			}
			if (!code.isNumber() && !code.isString()) {
				return null;
			}
			return code.asInt();
		} catch (JacksonException e) {
			log.debug("Conflict payload is not a JSON error object", e);
			return null;
		}
	}

	private static String getExceptionHeader(@NonNull ClientHttpResponse response, String fallback) {
		return Optional.of(response)
			.map(HttpMessage::getHeaders)
			.map(h -> h.getFirst(HEADER_EXCEPTION))
			.orElse(fallback);
	}

	private RestErrorDetail makeErrorDetail(HttpStatusCode statusCode, ClientHttpResponse response) throws IOException {
		InputStream body = response.getBody();
		String message = body == null
			? response.getStatusText()
			: IOUtils.toString(body, StandardCharsets.UTF_8);
		RestErrorDetail restErrorDetail = new RestErrorDetail(statusCode.value(), message);
		log.debug("Request failed: {}", restErrorDetail);
		return restErrorDetail;
	}
}
