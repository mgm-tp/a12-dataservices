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
package com.mgmtp.a12.dataservices.document;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * JSON-RPC operation result of the `DELETE_BY_MODELS` operation.
 *
 * Serializes to `{"docRefsByModel":{"Contract":["Contract/1"]},"deletedCount":1}`.
 *
 * @param docRefsByModel the deleted document references for each named document model. A named document model that
 * holds no document has an empty list. Supply an ordered map, for example a `LinkedHashMap`, to get a stable key
 * order. A `HashMap` or a map from `Map.of` gives an order that the caller must not rely on.
 */
public record DeleteByModelsResult(Map<String, List<DocumentReference>> docRefsByModel) {

	/**
	 * Counts the deleted document references over every named document model.
	 *
	 * @return the total quantity of deleted documents, or null when `docRefsByModel` is null.
	 */
	@JsonProperty public Integer deletedCount() {
		return docRefsByModel == null ? null : docRefsByModel.values().stream().mapToInt(List::size).sum();
	}
}
