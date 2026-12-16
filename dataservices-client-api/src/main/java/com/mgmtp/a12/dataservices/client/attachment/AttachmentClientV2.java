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
package com.mgmtp.a12.dataservices.client.attachment;

import java.io.IOException;
import java.io.InputStream;
import java.util.Collection;

import com.mgmtp.a12.dataservices.attachment.AttachmentAnnotation;
import com.mgmtp.a12.dataservices.attachment.AttachmentHeaderSpec;
import com.mgmtp.a12.model.utils.OnlyForUsage;

import lombok.NonNull;

/**
 * Client interface for attachment upload V2.
 */
@OnlyForUsage public interface AttachmentClientV2 {

	/**
	 * Uploads an attachment.
	 *
	 * @param content The attachment content stream. Must not be `null`. The stream is consumed by the implementation.
	 * @param filename The original file name of the attachment. Must not be `null`.
	 * @param documentModelName The target document model name to which the attachment is assigned. Must not be `null`.
	 * @param pathToField The path to the attachment field within the target model. Must not be `null`.
	 * @param annotations Optional attachment annotations; may be `null` if no annotations are provided.
	 * @return The {@link AttachmentHeaderSpec} describing the stored attachment (e.g., id, name, and metadata).
	 * @throws IOException If reading from `content` fails or an I/O error occurs during upload.
	 */
	AttachmentHeaderSpec uploadAttachment(@NonNull InputStream content, @NonNull String filename, @NonNull String documentModelName, @NonNull String pathToField,
		Collection<AttachmentAnnotation> annotations) throws IOException;

	/**
	 * Uploads an attachment under an attachment id that the caller supplies.
	 * The server refuses an attachment id that it already holds and replaces nothing.
	 *
	 * @param attachmentId The attachment id to store the attachment under; `null` lets the server generate it.
	 * @param content The attachment content stream. Must not be `null`. The stream is consumed by the implementation.
	 * @param filename The original file name of the attachment. Must not be `null`.
	 * @param documentModelName The target document model name to which the attachment is assigned. Must not be `null`.
	 * @param pathToField The path to the attachment field within the target model. Must not be `null`.
	 * @param annotations Optional attachment annotations; may be `null` if no annotations are provided.
	 * @return The {@link AttachmentHeaderSpec} describing the stored attachment (e.g., id, name, and metadata).
	 * @throws IOException If reading from `content` fails or an I/O error occurs during upload.
	 */
	AttachmentHeaderSpec uploadAttachment(String attachmentId, @NonNull InputStream content, @NonNull String filename, @NonNull String documentModelName,
		@NonNull String pathToField, Collection<AttachmentAnnotation> annotations) throws IOException;

}
