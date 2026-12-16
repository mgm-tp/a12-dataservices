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

import { Query } from "../query/index.js";

suite("Query Root Typings", () => {
	suite("SinglePageSizeQueryRoot", () => {
		test("accepts a document query with a page size of 1", () => {
			const query: Query.SinglePageSizeQueryRoot = {
				targetDocumentModel: "Configuration",
				projectionName: "document",
				paging: { pageNumber: 0, pageSize: 1 }
			};

			strictEqual(Query.QueryRoot.isInstance(query), true);
		});

		test("rejects a page size other than 1", () => {
			const query: Query.SinglePageSizeQueryRoot = {
				targetDocumentModel: "Configuration",
				projectionName: "document",
				// @ts-expect-error a single document query loads exactly one document
				paging: { pageNumber: 0, pageSize: 2 }
			};

			strictEqual(query.paging.pageSize, 2);
		});

		test("rejects a projection other than document", () => {
			const query: Query.SinglePageSizeQueryRoot = {
				targetDocumentModel: "Configuration",
				// @ts-expect-error a single document query loads the document projection
				projectionName: "cdd",
				paging: { pageNumber: 0, pageSize: 1 }
			};

			strictEqual(query.projectionName, "cdd");
		});
	});

	suite("SingleDocumentQueryRoot", () => {
		test("accepts a docRef exact match query and a page size 1 query", () => {
			const queries: ReadonlyArray<Query.SingleDocumentQueryRoot> = [
				{
					targetDocumentModel: "Contract",
					projectionName: "document",
					paging: { pageNumber: 0, pageSize: 1 },
					constraint: { operator: "exact_match", field: "/__meta/docRef", value: "Contract/1" }
				},
				{
					targetDocumentModel: "Configuration",
					projectionName: "document",
					paging: { pageNumber: 0, pageSize: 1 }
				}
			];

			strictEqual(queries.every(Query.QueryRoot.isInstance), true);
		});

		test("rejects a query that neither matches a docRef nor has a page size of 1", () => {
			// @ts-expect-error without a docRef constraint the page size must be 1
			const query: Query.SingleDocumentQueryRoot = {
				targetDocumentModel: "Configuration",
				projectionName: "document",
				paging: { pageNumber: 0, pageSize: 10 }
			};

			strictEqual(query.paging.pageSize, 10);
		});
	});
});
