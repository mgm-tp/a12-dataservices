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
package com.mgmtp.a12.dataservices.common.content;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

public class CustomHeadersTest {

	/**
	 * Collects the headers a multi-line string carries, so that an assertion can look at all of them at once.
	 */
	private static List<Map.Entry<String, String>> visit(String customHeaders) {
		List<Map.Entry<String, String>> headers = new ArrayList<>();
		CustomHeaders.forEach(customHeaders, (name, value) -> headers.add(Map.entry(name, value)));
		return headers;
	}

	@Test(description = "Should render one line per header, name and value separated by a colon and a space")
	public void shouldRenderOneLinePerHeaderWhenHeadersAreBuilt() {
		String customHeaders = CustomHeaders.builder()
			.header("X-Origin", "scanner-42")
			.header("X-A12-Document-Model", "InsuranceContract")
			.build();

		assertThat(customHeaders).isEqualTo("X-Origin: scanner-42\nX-A12-Document-Model: InsuranceContract");
	}

	@Test(description = "Should render an empty string when no header was added")
	public void shouldRenderEmptyStringWhenNoHeaderWasAdded() {
		assertThat(CustomHeaders.builder().isEmpty()).isTrue();
		assertThat(CustomHeaders.builder().build()).isEmpty();
	}

	@Test(description = "Should round trip the headers when a built string is walked again")
	public void shouldRoundTripWhenBuiltStringIsWalked() {
		List<Map.Entry<String, String>> headers = List.of(
			Map.entry("X-Origin", "scanner-42"),
			Map.entry("Content-Disposition", "inline; filename=\"report.pdf\""),
			Map.entry("X-Non-Ascii", "Ümläut – ok"));
		CustomHeaders.Builder builder = CustomHeaders.builder();
		headers.forEach(header -> builder.header(header.getKey(), header.getValue()));

		assertThat(visit(builder.build())).containsExactlyElementsOf(headers);
	}

	@Test(description = "Should append both headers when the same name is added twice")
	public void shouldAppendBothHeadersWhenNameIsAddedTwice() {
		String customHeaders = CustomHeaders.builder()
			.header("X-First", "1")
			.header("X-Second", "2")
			.header("X-First", "3")
			.build();

		assertThat(customHeaders).isEqualTo("X-First: 1\nX-Second: 2\nX-First: 3");
	}

	@Test(description = "Should start from the given headers when a builder is seeded with a string")
	public void shouldStartFromGivenHeadersWhenBuilderIsSeededWithString() {
		String customHeaders = CustomHeaders.builder("X-Origin: scanner-42\nX-Keep: kept")
			.header("X-Origin", "listener")
			.header("X-Added", "added")
			.build();

		assertThat(customHeaders).isEqualTo("X-Origin: scanner-42\nX-Keep: kept\nX-Origin: listener\nX-Added: added");
	}

	@DataProvider
	public static Object[][] emptyCustomHeaders() {
		return new Object[][] {
			new Object[] { null },
			new Object[] { "" },
			new Object[] { "   " },
			new Object[] { "\n\n" }
		};
	}

	@Test(dataProvider = "emptyCustomHeaders", description = "Should visit no header when the string carries none")
	public void shouldVisitNoHeaderWhenStringCarriesNone(String customHeaders) {
		assertThat(visit(customHeaders)).isEmpty();
		assertThat(CustomHeaders.builder(customHeaders).isEmpty()).isTrue();
	}

	@Test(description = "Should ignore blank lines and accept both line separators when a string is walked")
	public void shouldIgnoreBlankLinesWhenStringIsWalked() {
		assertThat(visit("X-First: 1\r\n\nX-Second: 2\n"))
			.containsExactly(Map.entry("X-First", "1"), Map.entry("X-Second", "2"));
	}

	@Test(description = "Should strip the whitespace around a name and a value when a string is walked")
	public void shouldStripSurroundingWhitespaceWhenStringIsWalked() {
		assertThat(visit("  X-Origin  :   scanner-42  "))
			.containsExactly(Map.entry("X-Origin", "scanner-42"));
	}

	@Test(description = "Should keep everything after the first colon as the value when a string is walked")
	public void shouldKeepEverythingAfterFirstColonWhenStringIsWalked() {
		assertThat(visit("Content-Disposition: inline; filename=\"a:b.pdf\""))
			.containsExactly(Map.entry("Content-Disposition", "inline; filename=\"a:b.pdf\""));
	}

	@Test(description = "Should visit both headers when a name occurs twice in a string")
	public void shouldVisitBothHeadersWhenNameOccursTwiceInString() {
		assertThat(visit("X-Origin: first\nX-Origin: second"))
			.containsExactly(Map.entry("X-Origin", "first"), Map.entry("X-Origin", "second"));
	}

	@Test(description = "Should visit an empty value when a line ends after the colon")
	public void shouldVisitEmptyValueWhenLineEndsAfterColon() {
		assertThat(visit("X-Empty:")).containsExactly(Map.entry("X-Empty", ""));
	}

	@DataProvider
	public static Object[][] malformedCustomHeaders() {
		return new Object[][] {
			new Object[] { "X-Origin" },
			new Object[] { ": value" },
			new Object[] { "   : value" },
			new Object[] { "X-First: 1\nnot a header" }
		};
	}

	@Test(dataProvider = "malformedCustomHeaders", description = "Should reject a line that is not of the form `Name: value`")
	public void shouldRejectWhenLineIsMalformed(String customHeaders) {
		assertThatIllegalArgumentException().isThrownBy(() -> visit(customHeaders));
	}

	@Test(description = "Should return the rendered headers when the builder is turned into a string")
	public void shouldReturnRenderedHeadersWhenBuilderIsTurnedIntoString() {
		assertThat(CustomHeaders.builder().header("X-Origin", "scanner-42")).hasToString("X-Origin: scanner-42");
	}
}
