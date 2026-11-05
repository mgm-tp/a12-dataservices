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

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.mgmtp.a12.contentstore.configuration.ContentStoreProperties;
import com.mgmtp.a12.contentstore.exception.ExceptionKeys;
import com.mgmtp.a12.contentstore.utils.Constants;
import com.mgmtp.a12.dataservices.common.content.CustomHeaders;
import com.mgmtp.a12.dataservices.common.exception.InvalidInputException;
import com.mgmtp.a12.dataservices.common.exception.InvalidSizeException;
import com.mgmtp.a12.dataservices.common.quantity.internal.QuantityParsers;

/**
 * Validates the custom HTTP response headers that are stored alongside a content.
 *
 * Custom headers are stored verbatim and written verbatim into the download response, so every writer - the
 * `saveContent` API, a `ContentBeforeCreateEvent` listener, the upload endpoint and the
 * Data Services attachment extension point - has to pass this validation.
 */
@Component public class CustomHeadersValidator {

	/**
	 * Valid characters of an HTTP field name as defined by RFC 7230 section 3.2.6.
	 */
	private static final Pattern HEADER_NAME_PATTERN = Pattern.compile("^[!#$%&'*+\\-.^_`|~0-9A-Za-z]+$");

	/**
	 * Header names that must never be overridden, because they either describe the transport of the response
	 * itself or carry security relevant semantics. Matched case-insensitively.
	 */
	private static final Set<String> DENIED_HEADER_NAMES = Set.of(
		"content-length",
		"transfer-encoding",
		"content-encoding",
		"connection",
		"set-cookie",
		"set-cookie2");

	/**
	 * Prefix of the CORS header family, which must never be overridden either. Matched case-insensitively.
	 */
	private static final String DENIED_HEADER_NAME_PREFIX = "access-control-";

	private static final char DELETE_CHARACTER = 0x7F;

	private final long limitSize;
	private final String limitSizeString;
	private final int maxCount;

	public CustomHeadersValidator(ContentStoreProperties contentStoreProperties) {
		limitSizeString = contentStoreProperties.getCustomHeaders().getLimitSize();
		limitSize = QuantityParsers.parseDataQuantity(limitSizeString);
		maxCount = contentStoreProperties.getCustomHeaders().getMaxCount();
	}

	/**
	 * Validates the multi-line string of custom headers before it is persisted.
	 *
	 * @param customHeaders The multi-line string to validate; `null` or blank means no custom headers and is
	 *                      always valid.
	 */
	public void validate(String customHeaders) {
		if (customHeaders == null || customHeaders.isBlank()) {
			return;
		}
		validateSize(customHeaders);
		validateCount(customHeaders);
		forEach(customHeaders, this::validateHeader);
	}

	/**
	 * Turns a multi-line string of custom headers into a builder, so that further headers can be added to it.
	 *
	 * @param customHeaders The multi-line string to start from; `null` or blank starts from no headers.
	 * @return The builder pre-filled with the headers of the string; never `null`.
	 */
	public CustomHeaders.Builder toBuilder(String customHeaders) {
		try {
			return CustomHeaders.builder(customHeaders);
		} catch (IllegalArgumentException e) {
			throw new InvalidInputException(ExceptionKeys.INVALID_INPUT_ERROR_KEY, e.getMessage(), e);
		}
	}

	private void validateCount(String customHeaders) {
		AtomicInteger count = new AtomicInteger();
		forEach(customHeaders, (name, value) -> count.incrementAndGet());
		if (count.get() > maxCount) {
			throw new InvalidInputException(ExceptionKeys.INVALID_INPUT_ERROR_KEY,
				Constants.CUSTOM_HEADERS_COUNT_CANNOT_EXCEED_LIMIT_PATTERN.formatted(maxCount));
		}
	}

	private void forEach(String customHeaders, BiConsumer<String, String> action) {
		try {
			CustomHeaders.forEach(customHeaders, action);
		} catch (IllegalArgumentException e) {
			throw new InvalidInputException(ExceptionKeys.INVALID_INPUT_ERROR_KEY, e.getMessage(), e);
		}
	}

	private void validateHeader(String name, String value) {
		if (name == null || !HEADER_NAME_PATTERN.matcher(name).matches()) {
			throw new InvalidInputException(ExceptionKeys.INVALID_INPUT_ERROR_KEY,
				Constants.INVALID_CUSTOM_HEADER_NAME_PATTERN.formatted(name));
		}
		String lowerCaseName = name.toLowerCase(Locale.ROOT);
		if (DENIED_HEADER_NAMES.contains(lowerCaseName) || lowerCaseName.startsWith(DENIED_HEADER_NAME_PREFIX)) {
			throw new InvalidInputException(ExceptionKeys.INVALID_INPUT_ERROR_KEY,
				Constants.FORBIDDEN_CUSTOM_HEADER_NAME_PATTERN.formatted(name));
		}
		if (value == null || containsControlCharacter(value)) {
			throw new InvalidInputException(ExceptionKeys.INVALID_INPUT_ERROR_KEY,
				Constants.INVALID_CUSTOM_HEADER_VALUE_PATTERN.formatted(name));
		}
	}

	/**
	 * Rejects CR, LF, NUL, every other control character below `0x20` except HTAB, and DEL. This is the
	 * guard against response splitting.
	 */
	private boolean containsControlCharacter(String value) {
		return value.chars().anyMatch(c -> (c < ' ' && c != '\t') || c == DELETE_CHARACTER);
	}

	private void validateSize(String customHeaders) {
		if (customHeaders.getBytes(StandardCharsets.UTF_8).length > limitSize) {
			throw new InvalidSizeException(ExceptionKeys.INVALID_CONTENT_SIZE_ERROR_KEY,
				Constants.CUSTOM_HEADERS_SIZE_CANNOT_EXCEED_LIMIT_PATTERN.formatted(limitSizeString));
		}
	}
}
