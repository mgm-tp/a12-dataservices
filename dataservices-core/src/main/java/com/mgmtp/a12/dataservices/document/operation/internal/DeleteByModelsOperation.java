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
package com.mgmtp.a12.dataservices.document.operation.internal;

import java.util.Collection;

import org.springframework.transaction.annotation.Transactional;

import com.googlecode.jsonrpc4j.JsonRpcParam;
import com.mgmtp.a12.dataservices.common.exception.ErrorDetail;
import com.mgmtp.a12.dataservices.common.exception.InvalidInputException;
import com.mgmtp.a12.dataservices.document.DeleteByModelsResult;
import com.mgmtp.a12.dataservices.document.DocumentService;
import com.mgmtp.a12.dataservices.document.events.DocumentsAfterDeleteEvent;
import com.mgmtp.a12.dataservices.document.events.DocumentsBeforeDeleteEvent;
import com.mgmtp.a12.dataservices.document.operation.CoreOperationConstants;
import com.mgmtp.a12.dataservices.exception.ExceptionKeys;
import com.mgmtp.a12.dataservices.rpc.RemoteOperation;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Deletes every document of the given document models in one call.
 *
 * The operation is the bounded delete of a content replacement run. It takes the names of the document models.
 * It deletes each document of these models, together with the relationship links, the attachment assignments,
 * the document unique constraint entries and the search index rows of that document.
 *
 * The operation resolves no model hierarchy. The caller must name each document model. A document model that the
 * call does not name keeps its documents.
 *
 * *Events.* The operation fires the plural `DocumentsBeforeDeleteEvent` and the plural `DocumentsAfterDeleteEvent`.
 * It fires no per-document event. A listener on `DocumentBeforeDeleteEvent` or on `DocumentAfterDeleteEvent` does
 * not run on this path.
 *
 * *Authorization.* The operation requires the permission `Model Read` on each named document model and the
 * permission `Document Multi Delete`. It applies no per-document authorization: it loads no document, so an
 * Attribute-Based Access Control rule on a document has no effect here. `MULTI_DELETE_DOCUMENTS` uses the same
 * pair of permissions. The operation checks the permissions before the first query, so a named document model
 * without a document is also checked. A refused call deletes no row.
 *
 * *Transaction.* The operation joins the transaction of the enclosing JSON-RPC batch request.
 *
 * The operation refuses the whole call in these conditions:
 *
 * * the list of names is empty, or a name is blank;
 * * a named document model does not exist;
 * * a named document model is in `mgmtp.a12.dataservices.documents.delete.cascade-links.disabled-for-models`,
 * because the bounded delete always deletes the relationship links of the document model;
 * * a permission is absent;
 * * a document of a named document model is a link document of a relationship.
 *
 * @see com.mgmtp.a12.dataservices.document.operation.internal.MultiDeleteDocumentsOperation
 */
@Slf4j
@RequiredArgsConstructor
@RemoteOperation(name = CoreOperationConstants.DELETE_BY_MODELS_OPERATION, group = CoreOperationConstants.DOCUMENT_OPERATIONS_GROUP)
public class DeleteByModelsOperation {

	private final DocumentService documentService;

	/**
	 * @param documentModelNames The names of the document models whose documents are deleted.
	 * @return The deleted document references for each named document model, and their total quantity.
	 * @event {@link DocumentsBeforeDeleteEvent}
	 * @event {@link DocumentsAfterDeleteEvent}
	 */
	@Transactional public DeleteByModelsResult rpc(@JsonRpcParam("models") Collection<String> documentModelNames) {
		if (documentModelNames == null) {
			throw new InvalidInputException(ErrorDetail.RPC_ERROR_EXCEPTION_CODE, ExceptionKeys.INVALID_INPUT_ERROR_KEY,
				"models is marked non-null but is null");
		}
		log.debug("{} called with parameters [models={}]", CoreOperationConstants.DELETE_BY_MODELS_OPERATION,
			String.join(",", documentModelNames));

		DeleteByModelsResult result = documentService.deleteAllByModels(documentModelNames);
		log.debug("{} deleted [{}] documents [{}]", CoreOperationConstants.DELETE_BY_MODELS_OPERATION,
			result.deletedCount(), result.docRefsByModel());
		return result;
	}
}
