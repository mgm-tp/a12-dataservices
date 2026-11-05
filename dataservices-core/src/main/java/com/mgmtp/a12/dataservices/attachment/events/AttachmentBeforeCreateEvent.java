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
package com.mgmtp.a12.dataservices.attachment.events;

import com.mgmtp.a12.dataservices.attachment.DataServicesAttachment;
import com.mgmtp.a12.dataservices.common.content.CustomHeaders;
import com.mgmtp.a12.dataservices.common.events.internal.EventDocumentation;

import lombok.Data;

/**
 * Triggered before the attachment is created.
 *
 * @topic Attachment events
 */
@Data
@EventDocumentation public final class AttachmentBeforeCreateEvent {

	/**
	 * CAUTION: If you'll consume stream of attachment content, you must provide new one for other listeners and actions and set it here.
	 */
	private final DataServicesAttachment attachment;

	/**
	 * Custom HTTP response headers to persist alongside the attachment content and to return when the content is
	 * downloaded. Listeners may append headers; the builder is read back after the event has been published. Adding a
	 * name a previous listener already used does not replace that header - both are persisted and both are returned on
	 * download.
	 *
	 * In contrast to the attachment, the builder cannot be replaced - add to the builder returned by the getter, e.g.
	 * `event.getCustomHeaders().header("X-My-Header", "value")`.
	 *
	 * The headers are ignored for thumbnails, which never carry custom headers, because thumbnails are stored as public
	 * content even when the attachment itself is private.
	 *
	 * Header names must be valid HTTP header names and values must not contain control characters; headers
	 * describing the transport of the response itself (for example `Content-Length` or `Set-Cookie`) are rejected.
	 * If the Content Store runs in standalone mode, the rejection surfaces as a generic content store client error.
	 */
	private final CustomHeaders.Builder customHeaders = CustomHeaders.builder();

	/**
	 * Creates the event with the attachment payload to be created.
	 *
	 * @param attachment The attachment to be created; must not be null.
	 */
	public AttachmentBeforeCreateEvent(DataServicesAttachment attachment) {
		this.attachment = attachment;
	}
}
