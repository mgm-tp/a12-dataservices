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

import java.nio.charset.StandardCharsets;

import org.springframework.http.HttpStatus;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.testng.Assert;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.exception.IntegrityException;
import com.mgmtp.a12.dataservices.exception.RequestIdConflictException;

import tools.jackson.databind.json.JsonMapper;

/**
 * Tests the mapping of a conflict response to the exception that matches its error code.
 */
@Test public class DataServicesErrorHandlerTest {

	private final DataServicesErrorHandler handler = new DataServicesErrorHandler(JsonMapper.builder().build());

	@Test(description = "Should map a textual error code of the error detail to the integrity exception")
	public void shouldMapTextualErrorDetailCodeWhenResponseIsConflict() {
		String payload = """
			{"errorDetail":{"code":"-32001","subsystem":"GENERIC"},
			"longMessage":{"default":"Attachment with id 'a' already exists.","key":"error.attachment.integrity"}}""";

		Assert.expectThrows(IntegrityException.class, () -> handleConflict(payload));
	}

	@Test(description = "Should map a numeric error code of the payload root to the integrity exception")
	public void shouldMapNumericRootCodeWhenErrorDetailIsAbsent() {
		Assert.expectThrows(IntegrityException.class, () -> handleConflict("{\"code\":-32001}"));
	}

	@Test(description = "Should map the request id conflict code to the request id conflict exception")
	public void shouldMapRequestIdConflictCodeWhenResponseIsConflict() {
		String payload = """
			{"errorDetail":{"code":"-32005","subsystem":"GENERIC"},"requestId":"ID1","state":"SUCCESS"}""";

		RequestIdConflictException exception = Assert.expectThrows(RequestIdConflictException.class, () -> handleConflict(payload));

		Assert.assertEquals(exception.getMessage(), "Request of ID ID1 is in state SUCCESS");
	}

	@Test(description = "Should map a payload without an error code to the generic conflict exception")
	public void shouldMapToGenericConflictWhenPayloadHasNoCode() {
		Assert.expectThrows(ConflictException.class, () -> handleConflict("{\"longMessage\":{\"default\":\"boom\"}}"));
	}

	@Test(description = "Should map a payload with a non numeric error code to the generic conflict exception")
	public void shouldMapToGenericConflictWhenCodeIsNotNumeric() {
		Assert.expectThrows(ConflictException.class, () -> handleConflict("{\"errorDetail\":{\"code\":\"boom\"}}"));
	}

	private void handleConflict(String payload) throws Exception {
		MockClientHttpResponse response = new MockClientHttpResponse(payload.getBytes(StandardCharsets.UTF_8), HttpStatus.CONFLICT);
		handler.handleError(new MockClientHttpRequest(), response);
	}
}
