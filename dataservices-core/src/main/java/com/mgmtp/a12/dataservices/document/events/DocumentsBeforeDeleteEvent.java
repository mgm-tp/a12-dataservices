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
package com.mgmtp.a12.dataservices.document.events;

import java.util.Collection;

import com.mgmtp.a12.dataservices.common.events.internal.EventDocumentation;
import com.mgmtp.a12.dataservices.document.DocumentReference;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NonNull;

/**
 * The event is published before the documents are deleted by a multi delete.
 *
 * @note The payload is mutable. A Server Event Listener may add or remove document references, and the resulting
 * collection is the one that gets deleted. Subsequent Server Event Listeners see the modifications.
 * @note The multi delete limit and the delete permissions are evaluated before the event is published. A Server Event
 * Listener that adds document references has them deleted without a permission check and beyond the limit, and is
 * responsible for both.
 *
 * @topic Document events
 */
@Data
@AllArgsConstructor
@EventDocumentation public final class DocumentsBeforeDeleteEvent {

	/**
	 * The document references about to be deleted.
	 */
	@NonNull private Collection<DocumentReference> documentReferences;
}
