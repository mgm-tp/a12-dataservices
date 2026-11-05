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

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for the `extraDetails`-aware `RpcExceptionSupport.createException` overload.
 */
public class RpcExceptionSupportTest {

	@Test(description = "Should populate OperationError.extraDetails from the createException overload")
	public void shouldPopulateExtraDetailsWhenProvided() {
		Map<String, Object> extraDetails = Map.of("documentValidationResults", "sample");

		RpcException exception = RpcExceptionSupport.createException(-32002, "error.key", "Title", "Description", "OPERATION",
			new RuntimeException("cause"), extraDetails);

		assertThat(exception.getOperationError().getExtraDetails()).isEqualTo(extraDetails);
	}

	@Test(description = "Should yield an empty extraDetails map when none is provided")
	public void shouldYieldEmptyExtraDetailsWhenOmitted() {
		RpcException exception = RpcExceptionSupport.createException(-32002, "error.key", "Title", "Description", "OPERATION",
			new RuntimeException("cause"), Map.of());

		assertThat(exception.getOperationError().getExtraDetails()).isEmpty();
	}
}
