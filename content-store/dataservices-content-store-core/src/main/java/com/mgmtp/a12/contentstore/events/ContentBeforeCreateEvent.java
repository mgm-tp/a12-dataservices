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
package com.mgmtp.a12.contentstore.events;

import java.io.InputStream;
import java.util.Optional;

import com.mgmtp.a12.dataservices.common.content.CustomHeaders;
import com.mgmtp.a12.dataservices.common.events.internal.EventDocumentation;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * Triggered before persisting the content to the storage system.
 *
 * Listeners may add headers to `customHeaders` to set custom response headers to the content, for example
 * `event.getCustomHeaders().header("X-My-Header", "value")`. The builder is read back after the event is
 * published, so headers a listener adds are persisted alongside the content. It is pre-populated with the
 * headers passed to
 * {@link com.mgmtp.a12.contentstore.service.ContentStoreService#saveContent(String, String, java.io.InputStream, String, String, String)},
 * and a listener appends behind them - a header a listener adds under a name the caller already used does not
 * replace that header, both are persisted and both are returned on download. In contrast to the other
 * properties of the event, the builder cannot be replaced.
 *
 * @note Header names and values added to `customHeaders` are validated after this event has been published
 * and before they are persisted: the name must be a valid HTTP header name, the value must not contain control
 * characters, and headers describing the transport of the response itself (for example `Content-Length` or
 * `Set-Cookie`) are rejected. A violation fails the content creation with an invalid input error.
 * @note Headers in `customHeaders` overwrite the built-in `Content-Type`, `Content-Disposition` and
 * `Cache-Control` response headers without exception.
 * @topic Content events
 */
@Data
@AllArgsConstructor
@EventDocumentation
public class ContentBeforeCreateEvent {

	private String contentId;
	private String persistentType;
	private String contentType;
	private Optional<InputStream> inputStream;
	private final CustomHeaders.Builder customHeaders;

	public ContentBeforeCreateEvent(String contentId, String persistentType, String contentType, Optional<InputStream> inputStream) {
		this(contentId, persistentType, contentType, inputStream, CustomHeaders.builder());
	}

}
