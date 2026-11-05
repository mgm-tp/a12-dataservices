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
import assert from "node:assert/strict";
import { test } from "node:test";

import { testRecipe } from "@com.mgmtp.a12.devtools/codemod";

import { preferTopLevelImportsRecipe } from "../recipes/prefer-top-level-imports.js";

test("should prefer top-level imports", async () => {
	const result = await testRecipe(
		preferTopLevelImportsRecipe,
		`
import type { SupportedRequest } from "@com.mgmtp.a12.dataservices/dataservices-access/lib/dispatch/ResponseTypings.js";
import type { Attachment } from "@com.mgmtp.a12.dataservices/dataservices-access/lib/Attachment/attachment.js";
import type { Relationship } from "@com.mgmtp.a12.dataservices/dataservices-access";
import { type JsonRpc2Response } from "@com.mgmtp.a12.dataservices/dataservices-access";
import { type SupportedRequest
} from "@com.mgmtp.a12.dataservices/dataservices-access/lib/dispatch/ResponseTypings.js";
`
	);

	// The codemod consolidates deep imports to top-level imports
	// Note: The 'type' keyword behavior may vary depending on ts-morph version
	// Both with and without 'type' are acceptable since ESLint will normalize it
	assert.match(
		result,
		/import \{.*Relationship.*SupportedRequest.*Attachment.*\} from "@com\.mgmtp\.a12\.dataservices\/dataservices-access"/
	);
	assert.match(
		result,
		/import \{.*type JsonRpc2Response.*\} from "@com\.mgmtp\.a12\.dataservices\/dataservices-access"/
	);

	// Should not contain deep path imports anymore
	assert.doesNotMatch(result, /\/lib\/dispatch\/ResponseTypings\.js/);
	assert.doesNotMatch(result, /\/lib\/Attachment\/attachment\.js/);
});
