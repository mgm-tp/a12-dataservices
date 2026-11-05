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
package com.mgmtp.a12.dataservices.server.internal;

import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNull;

public class AcceptLanguageHeaderLocaleResolverTest {

	private AcceptLanguageHeaderLocaleResolver resolver;

	@BeforeMethod
	public void setUp() {
		resolver = new AcceptLanguageHeaderLocaleResolver();
	}

	@AfterMethod
	public void cleanUp() {
		RequestContextHolder.resetRequestAttributes();
	}

	@Test(description = "Should return the explicit locale when it is present and non-blank")
	public void shouldReturnExplicitLocaleWhenNonBlank() {
		// Given
		setAcceptLanguageHeader("fr");

		// When / Then
		assertEquals(resolver.resolveLocale("de"), "de");
	}

	@Test(description = "Should fall back to the Accept-Language header when the explicit locale is blank")
	public void shouldFallBackToAcceptLanguageHeaderWhenExplicitLocaleIsBlank() {
		// Given
		setAcceptLanguageHeader("fr");

		// When / Then
		assertEquals(resolver.resolveLocale(" "), "fr");
	}

	@Test(description = "Should fall back to the Accept-Language header when the explicit locale is absent")
	public void shouldFallBackToAcceptLanguageHeaderWhenExplicitLocaleIsNull() {
		// Given
		setAcceptLanguageHeader("fr");

		// When / Then
		assertEquals(resolver.resolveLocale(null), "fr");
	}

	@Test(description = "Should return null when neither the explicit locale nor the Accept-Language header is present")
	public void shouldReturnNullWhenNeitherExplicitLocaleNorHeaderIsPresent() {
		// Given
		setAcceptLanguageHeader(null);

		// When / Then
		assertNull(resolver.resolveLocale(null));
	}

	@DataProvider
	public Object[][] blankExplicitLocales() {
		return new Object[][] { { null }, { "" }, { " " } };
	}

	@Test(description = "Should return null instead of failing when called outside of an HTTP request scope",
		dataProvider = "blankExplicitLocales")
	public void shouldReturnNullWhenCalledOutsideOfHttpRequestScope(String explicitLocale) {
		// Given no request attributes are bound to the current thread

		// When / Then
		assertNull(resolver.resolveLocale(explicitLocale));
	}

	private void setAcceptLanguageHeader(String value) {
		MockHttpServletRequest request = new MockHttpServletRequest();
		if (value != null) {
			request.addHeader(HttpHeaders.ACCEPT_LANGUAGE, value);
		}
		RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
	}
}
