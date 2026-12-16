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
package com.mgmtp.a12.dataservices.exception;

import com.mgmtp.a12.model.utils.OnlyForUsage;

/**
 * Default messages of exceptions that custom implementations must also use, so that clients get the same text.
 * The key of each message is in {@link ExceptionKeys}.
 */
@OnlyForUsage public interface ExceptionMessages {

	/**
	 * Message of the exception with the key {@link ExceptionKeys#DOCUMENT_INTEGRITY_ERROR_KEY} if the Document Id is already in use.
	 * The only format argument is the Document Id.
	 */
	String DOCUMENT_ID_IN_USE_MESSAGE = "Document with id '%s' already exists.";

	/**
	 * Message of the exception with the key {@link ExceptionKeys#ATTACHMENT_INTEGRITY_ERROR_KEY} if the Attachment Identifier is already in use.
	 * The only format argument is the Attachment Identifier.
	 */
	String ATTACHMENT_ID_IN_USE_MESSAGE = "Attachment with id '%s' already exists.";

}
