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
package com.mgmtp.a12.dataservices.rpc;

import java.util.Map;

import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.common.exception.ErrorDetail;
import com.mgmtp.a12.dataservices.common.exception.ErrorLevel;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

public class OperationErrorTest {

	private final ObjectMapper objectMapper = new ObjectMapper();

	@Test(description = "Should omit extraDetails when the map is empty")
	public void shouldOmitExtraDetailsWhenEmpty() {
		OperationError error = OperationError.builder()
			.code(-32002)
			.level(ErrorLevel.ERROR)
			.genericMessage()
			.errorDetail(new ErrorDetail(-32002))
			.build();

		assertThat(objectMapper.writeValueAsString(error)).doesNotContain("extraDetails");
	}

	@Test(description = "Should return empty map (not null) from no-args constructor")
	public void shouldReturnEmptyMapFromNoArgsConstructor() {
		assertThat(new OperationError().getExtraDetails()).isNotNull().isEmpty();
	}

	@Test(description = "Should return empty map (not null) from builder with no extraDetails set")
	public void shouldReturnEmptyMapFromBuilder() {
		OperationError error = OperationError.builder().build();

		assertThat(error.getExtraDetails()).isNotNull().isEmpty();
	}

	@Test(description = "Should serialize extraDetails when set via builder")
	public void shouldSerializeExtraDetailsWhenSet() {
		OperationError error = OperationError.builder()
			.code(-32002)
			.level(ErrorLevel.ERROR)
			.genericMessage()
			.errorDetail(new ErrorDetail(-32002))
			.extraDetails(Map.of("constraintName", "uniqueByEmail"))
			.build();

		JsonNode json = objectMapper.valueToTree(error);

		assertThat(json.has("extraDetails")).isTrue();
		assertThat(json.at("/extraDetails/constraintName").asText()).isEqualTo("uniqueByEmail");
	}
}
