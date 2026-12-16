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
package com.mgmtp.a12.examples;

import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.model.document.IValidationCodeProvider;
import com.mgmtp.a12.kernel.md.document.api.services.DocumentDeserializationConfig;
import com.mgmtp.a12.kernel.md.document.api.services.DocumentSerializationConfig;
import com.mgmtp.a12.kernel.md.rt.api.IDocumentServiceConfig;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

/**
 * Control test. It starts the example application without an override profile and makes sure that only the Data Services
 * default beans exist.
 */
public class DefaultBeansWiringIT extends AbstractITBase {

	@Autowired private ApplicationContext context;

	// TODO A12S-7244: this test passes only because of the package scan order.
	// Make sure that it passes for the right reason.
	@Test(description = "Should register exactly one Data Services default for each overridable bean when no override profile is enabled")
	public void shouldRegisterOneDefaultPerTypeWhenNoOverrideProfileEnabled() {
		assertSingleBean(IDocumentServiceConfig.class, "dataServicesDocumentDynamicServiceConfig");
		assertSingleBean(IValidationCodeProvider.class, "validationCodeLoader");
		assertSingleBean(DocumentSerializationConfig.class, "documentJsonSerializationConfig");
		assertSingleBean(DocumentDeserializationConfig.class, "documentJsonDeserializationConfig");
	}

	private <T> void assertSingleBean(Class<T> type, String expectedBeanName) {
		Map<String, T> beans = context.getBeansOfType(type);

		assertEquals(beans.size(), 1, "Expected a single " + type.getSimpleName() + " but found: " + beans.keySet());
		assertTrue(beans.containsKey(expectedBeanName), "Expected bean '" + expectedBeanName + "' but found: " + beans.keySet());
	}
}
