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
package com.mgmtp.a12.dataservices.server.rpc;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;
import com.mgmtp.a12.dataservices.server.AbstractSpringContextServerTests;
import com.mgmtp.a12.dataservices.server.ServerConfiguration;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies that `POST {contextPath}/v2/non-transactional-rpc` is unreachable when
 * `mgmtp.a12.dataservices.jsonRpc.nonTransactional.enabled` is left at its default (`false`).
 *
 * A dedicated application context is required here because the endpoint's registration is
 * driven by a `@Conditional` bean condition evaluated once at context start-up; the enabled-endpoint
 * scenarios are covered separately by {@link NonTransactionalJsonRpcControllerImplIT}.
 */
@AutoConfigureMockMvc
@SpringBootTest(classes = ServerConfiguration.class, properties = {
	"mgmtp.a12.dataservices.jsonRpc.nonTransactional.enabled=false"
})
public class NonTransactionalRpcEndpointDisabledIT extends AbstractSpringContextServerTests {

	private static final String NON_TRANSACTIONAL_RPC_ENDPOINT_PATH = "/v2/non-transactional-rpc";

	@Autowired private WebApplicationContext webApplicationContext;
	@Autowired private DataServicesCoreProperties dataServicesCoreProperties;
	private MockMvc mvc;

	@BeforeMethod
	public void setUp() {
		mvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
	}

	@Test(description = "Should return 404 for the non-transactional endpoint when nonTransactional.enabled is false")
	public void shouldReturn404WhenNonTransactionalEnabledIsFalse() throws Exception {
		mvc.perform(MockMvcRequestBuilders.post(dataServicesCoreProperties.getServer().getContextPath() + NON_TRANSACTIONAL_RPC_ENDPOINT_PATH)
				.contentType(MediaType.APPLICATION_JSON)
				.content("[]"))
			.andExpect(status().isNotFound());
	}
}
