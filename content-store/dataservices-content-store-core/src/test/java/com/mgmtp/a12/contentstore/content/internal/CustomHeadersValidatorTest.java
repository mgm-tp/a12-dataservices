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
package com.mgmtp.a12.contentstore.content.internal;

import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import com.mgmtp.a12.contentstore.configuration.ContentStoreProperties;
import com.mgmtp.a12.contentstore.utils.Constants;
import com.mgmtp.a12.dataservices.common.content.CustomHeaders;
import com.mgmtp.a12.dataservices.common.exception.InvalidInputException;
import com.mgmtp.a12.dataservices.common.exception.InvalidSizeException;

public class CustomHeadersValidatorTest {

	private static final String LIMIT_SIZE = "1 kB";
	private static final int MAX_COUNT = 3;

	private static CustomHeadersValidator initValidator() {
		ContentStoreProperties contentStoreProperties = new ContentStoreProperties();
		contentStoreProperties.getCustomHeaders().setLimitSize(LIMIT_SIZE);
		contentStoreProperties.getCustomHeaders().setMaxCount(MAX_COUNT);
		return new CustomHeadersValidator(contentStoreProperties);
	}

	private static String header(String name, String value) {
		return CustomHeaders.builder().header(name, value).build();
	}

	@DataProvider
	public static Object[][] validHeaders() {
		return new Object[][] {
			new Object[] { "X-Document-Origin", "scanner-42" },
			new Object[] { "Content-Type", "text/plain" },
			new Object[] { "Content-Disposition", "inline; filename=\"report.pdf\"" },
			new Object[] { "Cache-Control", "no-store" },
			new Object[] { "x-lower-case", "value with spaces" },
			new Object[] { "X-Tokens_!#$%&'*+.^`|~0", "value\twith\ttabs" },
			new Object[] { "X-Empty-Value", "" }
		};
	}

	@Test(dataProvider = "validHeaders", description = "Should accept a header with a valid name and value")
	public void shouldAcceptWhenHeaderIsValid(String name, String value) {
		initValidator().validate(header(name, value));
	}

	@DataProvider
	public static Object[][] emptyCustomHeaders() {
		return new Object[][] {
			new Object[] { null },
			new Object[] { "" },
			new Object[] { "   " }
		};
	}

	@Test(dataProvider = "emptyCustomHeaders", description = "Should accept a string that carries no header")
	public void shouldAcceptWhenNoHeaderIsGiven(String customHeaders) {
		initValidator().validate(customHeaders);
	}

	@Test(description = "Should accept several headers in one multi-line string")
	public void shouldAcceptWhenSeveralHeadersAreGiven() {
		initValidator().validate(CustomHeaders.builder()
			.header("X-Document-Origin", "scanner-42")
			.header("X-A12-Document-Model", "InsuranceContract")
			.build());
	}

	@DataProvider
	public static Object[][] invalidHeaderNames() {
		return new Object[][] {
			new Object[] { "X-Invalid Name" },
			new Object[] { "X-Invalid(Name)" },
			new Object[] { "X-Ümlaut" }
		};
	}

	@Test(dataProvider = "invalidHeaderNames", description = "Should reject a header whose name is not an HTTP token")
	public void shouldRejectWhenHeaderNameIsNotAToken(String name) {
		InvalidInputException exception =
			Assert.expectThrows(InvalidInputException.class, () -> initValidator().validate(header(name, "value")));
		Assert.assertEquals(exception.getMessage(), Constants.INVALID_CUSTOM_HEADER_NAME_PATTERN.formatted(name));
	}

	@DataProvider
	public static Object[][] malformedCustomHeaders() {
		return new Object[][] {
			new Object[] { "X-Origin" },
			new Object[] { ": value" },
			new Object[] { "X-Origin: value\nnot a header" }
		};
	}

	@Test(dataProvider = "malformedCustomHeaders",
		description = "Should reject a string whose line is not of the form `Name: value` with an invalid input error")
	public void shouldRejectWhenLineIsMalformed(String customHeaders) {
		Assert.expectThrows(InvalidInputException.class, () -> initValidator().validate(customHeaders));
	}

	@DataProvider
	public static Object[][] invalidHeaderValues() {
		return new Object[][] {
			new Object[] { "value\0with NUL" },
			new Object[] { "value\u0007with bell" },
			new Object[] { "value\u001Fwith unit separator" },
			new Object[] { "value\u007Fwith delete" }
		};
	}

	@Test(dataProvider = "invalidHeaderValues", description = "Should reject a header whose value contains a control character")
	public void shouldRejectWhenHeaderValueContainsControlCharacter(String value) {
		InvalidInputException exception =
			Assert.expectThrows(InvalidInputException.class, () -> initValidator().validate(header("X-Origin", value)));
		Assert.assertEquals(exception.getMessage(), Constants.INVALID_CUSTOM_HEADER_VALUE_PATTERN.formatted("X-Origin"));
	}

	@DataProvider
	public static Object[][] deniedHeaderNames() {
		return new Object[][] {
			new Object[] { "Content-Length" },
			new Object[] { "content-length" },
			new Object[] { "Transfer-Encoding" },
			new Object[] { "Content-Encoding" },
			new Object[] { "Connection" },
			new Object[] { "Set-Cookie" },
			new Object[] { "SET-COOKIE" },
			new Object[] { "Set-Cookie2" },
			new Object[] { "Access-Control-Allow-Origin" },
			new Object[] { "access-control-allow-credentials" }
		};
	}

	@Test(dataProvider = "deniedHeaderNames", description = "Should reject a header that must not be set by a client")
	public void shouldRejectWhenHeaderNameIsDenied(String name) {
		InvalidInputException exception =
			Assert.expectThrows(InvalidInputException.class, () -> initValidator().validate(header(name, "value")));
		Assert.assertEquals(exception.getMessage(), Constants.FORBIDDEN_CUSTOM_HEADER_NAME_PATTERN.formatted(name));
	}

	@Test(description = "Should reject a string with more headers than the configured maximum")
	public void shouldRejectWhenHeaderCountExceedsLimit() {
		String customHeaders = IntStream.rangeClosed(0, MAX_COUNT)
			.mapToObj(i -> "X-Header-" + i + ": value")
			.collect(Collectors.joining("\n"));

		InvalidInputException exception =
			Assert.expectThrows(InvalidInputException.class, () -> initValidator().validate(customHeaders));
		Assert.assertEquals(exception.getMessage(), Constants.CUSTOM_HEADERS_COUNT_CANNOT_EXCEED_LIMIT_PATTERN.formatted(MAX_COUNT));
	}

	@Test(description = "Should reject a string whose size exceeds the configured limit")
	public void shouldRejectWhenHeaderSizeExceedsLimit() {
		InvalidSizeException exception = Assert.expectThrows(InvalidSizeException.class,
			() -> initValidator().validate(header("X-Origin", "v".repeat(1000))));
		Assert.assertEquals(exception.getMessage(), Constants.CUSTOM_HEADERS_SIZE_CANNOT_EXCEED_LIMIT_PATTERN.formatted(LIMIT_SIZE));
	}

	@Test(description = "Should pre-fill a builder with the headers of a string")
	public void shouldPreFillBuilderWithHeadersOfString() {
		CustomHeaders.Builder builder = initValidator().toBuilder("X-Origin: scanner-42");
		builder.header("X-Added", "added");

		Assert.assertEquals(builder.build(), "X-Origin: scanner-42\nX-Added: added");
	}

	@Test(description = "Should reject a malformed string with an invalid input error when a builder is pre-filled")
	public void shouldRejectWhenBuilderIsPreFilledWithMalformedString() {
		Assert.expectThrows(InvalidInputException.class, () -> initValidator().toBuilder("not a header"));
	}
}
