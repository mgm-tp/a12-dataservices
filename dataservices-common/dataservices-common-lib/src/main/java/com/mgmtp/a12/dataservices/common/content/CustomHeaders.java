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

import java.util.function.BiConsumer;

/**
 * Textual representation of the custom HTTP response headers of a content.
 *
 * The headers are represented as a single multi-line string, one header per line, name and value separated by
 * `": "` - the same shape as a block of HTTP headers:
 *
 * ----
 * X-Origin: scanner-42
 * X-A12-Document-Model: InsuranceContract
 * ----
 *
 * This string is what travels over the wire and what is persisted verbatim; it is neither encoded nor escaped
 * anywhere on the way, and it is never turned into a map or any other structure. A header value can therefore
 * never contain a line break - which is the same restriction HTTP itself imposes, and which is enforced when
 * the headers are stored. A name may occur on more than one line, which is how several headers of the same
 * name are expressed.
 *
 * Use the {@link Builder} to assemble the string and {@link #forEach(String, BiConsumer)} to walk it again:
 *
 * ----
 * String customHeaders = CustomHeaders.builder()
 *     .header("X-Origin", "scanner-42")
 *     .build();
 * ----
 */
public final class CustomHeaders {

	/**
	 * Separator between the name and the value of a single header.
	 */
	public static final String NAME_VALUE_SEPARATOR = ": ";

	/**
	 * Separator between two headers.
	 */
	public static final String LINE_SEPARATOR = "\n";

	private static final String MALFORMED_LINE_ERROR = "Custom header [%s] is not of the form `Name: value`.";

	private CustomHeaders() {
	}

	/**
	 * Creates an empty builder.
	 *
	 * @return The new builder.
	 */
	public static Builder builder() {
		return new Builder();
	}

	/**
	 * Creates a builder pre-filled with the headers of an existing multi-line string, so that further headers
	 * can be added behind them.
	 *
	 * @param customHeaders The multi-line string to start from; `null` or blank starts from no headers.
	 * @return The new builder.
	 * @throws IllegalArgumentException If a line of the string is not of the form `Name: value`.
	 */
	public static Builder builder(String customHeaders) {
		Builder builder = new Builder();
		forEach(customHeaders, builder::header);
		return builder;
	}

	/**
	 * Passes every header of a multi-line string to an action, in the order the headers occur.
	 *
	 * Blank lines are ignored. Whitespace around a name and around a value is stripped, as HTTP does for the
	 * optional whitespace around a field value. A name occurring on several lines yields several headers - no
	 * occurrence replaces another.
	 *
	 * @param customHeaders The multi-line string to walk; `null` or blank yields no header.
	 * @param action        The action to run for the name and the value of every header; must not be null.
	 * @throws IllegalArgumentException If a line is not of the form `Name: value`.
	 */
	public static void forEach(String customHeaders, BiConsumer<String, String> action) {
		if (customHeaders == null || customHeaders.isBlank()) {
			return;
		}
		for (String line : customHeaders.split("\\R")) {
			if (line.isBlank()) {
				continue;
			}
			int separatorIndex = line.indexOf(':');
			if (separatorIndex < 0) {
				throw new IllegalArgumentException(MALFORMED_LINE_ERROR.formatted(line));
			}
			String name = line.substring(0, separatorIndex).strip();
			if (name.isEmpty()) {
				throw new IllegalArgumentException(MALFORMED_LINE_ERROR.formatted(line));
			}
			action.accept(name, line.substring(separatorIndex + 1).strip());
		}
	}

	/**
	 * Assembles the multi-line string of a set of custom headers.
	 *
	 * The builder appends straight to that string and keeps no map of the headers, so adding the same name
	 * twice yields two headers of that name rather than replacing the first value.
	 *
	 * The builder is not thread-safe.
	 */
	public static final class Builder {

		private final StringBuilder headers = new StringBuilder();

		private Builder() {
		}

		/**
		 * Appends a single header behind the already added ones.
		 *
		 * @param name  The header name; must not be null.
		 * @param value The header value; must not be null.
		 * @return This builder.
		 */
		public Builder header(String name, String value) {
			if (!headers.isEmpty()) {
				headers.append(LINE_SEPARATOR);
			}
			headers.append(name).append(NAME_VALUE_SEPARATOR).append(value);
			return this;
		}

		/**
		 * @return Whether no header has been added.
		 */
		public boolean isEmpty() {
			return headers.isEmpty();
		}

		/**
		 * Renders the added headers as the multi-line string.
		 *
		 * @return The multi-line string, empty if no header was added; never `null`.
		 */
		public String build() {
			return headers.toString();
		}

		@Override public String toString() {
			return build();
		}
	}
}
