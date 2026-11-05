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
package com.mgmtp.a12.examples.attachment.listener;

import java.util.Collection;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.mgmtp.a12.dataservices.attachment.AttachmentHeader;
import com.mgmtp.a12.dataservices.attachment.AttachmentReference;
import com.mgmtp.a12.dataservices.attachment.events.AttachmentBeforeCreateEvent;
import com.mgmtp.a12.dataservices.common.events.CommonDataServicesEventListener;
import com.mgmtp.a12.dataservices.document.DocumentReference;

import lombok.extern.slf4j.Slf4j;

/**
 * Listener component demonstrating how custom HTTP response headers are attached to an attachment.
 *
 * The headers are persisted alongside the attachment content and are returned on every download of that content,
 * in both embedded and standalone Content Store deployment. This is the place to compute headers that depend on
 * the business metadata of the attachment, which the Content Store side `ContentBeforeCreateEvent` has no access
 * to.
 *
 * Note that header names must be valid HTTP header names, that values must not contain control characters, and
 * that headers describing the transport of the response itself - `Content-Length` or `Set-Cookie`, for example -
 * are rejected by the Content Store. Thumbnails never carry custom headers.
 */
@ConditionalOnProperty(prefix = "com.mgmtp.a12.examples.attachments.custom-headers", name = "enabled", havingValue = "true")
@Slf4j
@Component public class AttachmentCustomHeadersService {

	private static final String DOCUMENT_MODEL_HEADER = "X-A12-Document-Model";
	private static final String UPLOADED_BY_HEADER = "X-A12-Uploaded-By";

	@CommonDataServicesEventListener public void beforeCreate(AttachmentBeforeCreateEvent attachmentBeforeCreateEvent) {
		AttachmentHeader header = attachmentBeforeCreateEvent.getAttachment().getHeader();

		// For a public attachment this header is returned to every anonymous downloader - do not copy this into a
		// production listener without deciding that the uploader's name may be disclosed.
		Optional.ofNullable(header.getCreatedBy())
			.ifPresent(createdBy -> attachmentBeforeCreateEvent.getCustomHeaders().header(UPLOADED_BY_HEADER, createdBy));

		Optional.ofNullable(header.getReferences()).stream()
			.flatMap(Collection::stream)
			.map(AttachmentReference::getReference)
			.filter(DocumentReference.class::isInstance)
			.map(reference -> ((DocumentReference) reference).getDocumentModelName())
			.findFirst()
			.ifPresent(documentModelName -> attachmentBeforeCreateEvent.getCustomHeaders().header(DOCUMENT_MODEL_HEADER, documentModelName));

		log.debug("Custom headers of attachment [{}]: {}", header.getAttachmentId(), attachmentBeforeCreateEvent.getCustomHeaders());
	}
}
