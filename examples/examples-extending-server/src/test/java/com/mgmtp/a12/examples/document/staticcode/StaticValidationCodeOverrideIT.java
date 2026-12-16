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
package com.mgmtp.a12.examples.document.staticcode;

import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.model.document.IValidationCodeProvider;
import com.mgmtp.a12.examples.AbstractITBase;
import com.mgmtp.a12.kernel.md.rt.api.IDocumentServiceConfig;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;

/**
 * Starts the real example application with the static code profile and makes sure that the example beans replace the
 * Data Services defaults. Unlike {@link StaticValidationCodeConfigurationIT}, it also covers the component scan.
 */
@ActiveProfiles({ "dataservices-example-common", "dataservices-example-documents_static_code" })
public class StaticValidationCodeOverrideIT extends AbstractITBase {

	private static final String DS_DEFAULT_SERVICE_CONFIG_BEAN = "dataServicesDocumentDynamicServiceConfig";
	private static final String DS_DEFAULT_VALIDATION_CODE_PROVIDER_BEAN = "validationCodeLoader";

	@Autowired private ApplicationContext context;

	@Test(description = "Should register only the static document service config when static code profile is enabled")
	public void shouldRegisterOnlyStaticServiceConfigWhenStaticCodeProfileEnabled() {
		Map<String, IDocumentServiceConfig> beans = context.getBeansOfType(IDocumentServiceConfig.class);

		assertEquals(beans.size(), 1, "Expected a single IDocumentServiceConfig but found: " + beans.keySet());
		assertTrue(beans.values().iterator().next() instanceof ExampleDocumentStaticServiceConfig,
			"Expected the example static service config but found: " + beans.values().iterator().next().getClass().getName());
	}

	@Test(description = "Should register only the static validation code provider when static code profile is enabled")
	public void shouldRegisterOnlyStaticValidationCodeProviderWhenStaticCodeProfileEnabled() {
		Map<String, IValidationCodeProvider> beans = context.getBeansOfType(IValidationCodeProvider.class);

		assertEquals(beans.size(), 1, "Expected a single IValidationCodeProvider but found: " + beans.keySet());
		assertTrue(beans.values().iterator().next() instanceof StaticValidationCodeProvider,
			"Expected the static validation code provider but found: " + beans.values().iterator().next().getClass().getName());
	}

	@Test(description = "Should not create the Data Services default beans when static code profile is enabled")
	public void shouldNotCreateDefaultBeansWhenStaticCodeProfileEnabled() {
		assertFalse(context.containsBean(DS_DEFAULT_SERVICE_CONFIG_BEAN));
		assertFalse(context.containsBean(DS_DEFAULT_VALIDATION_CODE_PROVIDER_BEAN));
	}
}
