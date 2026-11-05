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
import { strictEqual } from "node:assert/strict";

import { expectTypeOf } from "expect-type";

import type { Query, QueryJsonRpc2Request } from "../../query/index.js";

suite("Request", () => {
	const targetDocumentModel = "SearchingTestModel";
	const paging: Query.Paging = {
		pageNumber: 0,
		pageSize: 10
	};
	const query: Query.QueryRoot = {
		projectionName: "document",
		targetDocumentModel,
		paging
	};

	suite("locale", () => {
		test("should include the locale value when built with an explicit locale", () => {
			const request: QueryJsonRpc2Request = {
				method: "QUERY",
				id: "req",
				jsonrpc: "2.0",
				params: { query, locale: "de" }
			};

			strictEqual(request.params.locale, "de");
		});

		test("should omit the locale value when built without an explicit locale", () => {
			const request: QueryJsonRpc2Request = {
				method: "QUERY",
				id: "req",
				jsonrpc: "2.0",
				params: { query }
			};

			strictEqual(request.params.locale, undefined);
		});

		test("should type the locale field as an optional string", () => {
			expectTypeOf<QueryJsonRpc2Request["params"]["locale"]>().toEqualTypeOf<string | undefined>();
		});
	});
});
