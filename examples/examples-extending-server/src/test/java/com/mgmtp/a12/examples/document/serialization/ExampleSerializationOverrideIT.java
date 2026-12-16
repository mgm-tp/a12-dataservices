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
package com.mgmtp.a12.examples.document.serialization;

import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.testng.annotations.Test;

import com.mgmtp.a12.examples.AbstractITBase;
import com.mgmtp.a12.kernel.md.document.api.services.DocumentDeserializationConfig;
import com.mgmtp.a12.kernel.md.document.api.services.DocumentSerializationConfig;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;

/**
 * Starts the real example application with the serialization profile and makes sure that the example configuration
 * replaces the Data Services defaults. Unlike {@link ExampleSerializationConfigurationIT}, it also covers the component
 * scan.
 */
@ActiveProfiles({ "dataservices-example-common", "dataservices-example-documents_serialization" })
public class ExampleSerializationOverrideIT extends AbstractITBase {

	private static final String EXAMPLE_SERIALIZATION_CONFIG_BEAN = "customizedDocumentSerializationConfig";
	private static final String EXAMPLE_DESERIALIZATION_CONFIG_BEAN = "customizedDocumentDeserializationConfig";
	private static final String DS_DEFAULT_SERIALIZATION_CONFIG_BEAN = "documentJsonSerializationConfig";
	private static final String DS_DEFAULT_DESERIALIZATION_CONFIG_BEAN = "documentJsonDeserializationConfig";

	@Autowired private ApplicationContext context;

	@Test(description = "Should register only the example serialization config when serialization profile is enabled")
	public void shouldRegisterOnlyExampleSerializationConfigWhenSerializationProfileEnabled() {
		Map<String, DocumentSerializationConfig> beans = context.getBeansOfType(DocumentSerializationConfig.class);

		assertEquals(beans.size(), 1, "Expected a single DocumentSerializationConfig but found: " + beans.keySet());
		assertTrue(beans.containsKey(EXAMPLE_SERIALIZATION_CONFIG_BEAN), "Expected the example bean but found: " + beans.keySet());
		assertTrue(beans.get(EXAMPLE_SERIALIZATION_CONFIG_BEAN).isSkipTransientFields());
	}

	@Test(description = "Should register only the example deserialization config when serialization profile is enabled")
	public void shouldRegisterOnlyExampleDeserializationConfigWhenSerializationProfileEnabled() {
		Map<String, DocumentDeserializationConfig> beans = context.getBeansOfType(DocumentDeserializationConfig.class);

		assertEquals(beans.size(), 1, "Expected a single DocumentDeserializationConfig but found: " + beans.keySet());
		assertTrue(beans.containsKey(EXAMPLE_DESERIALIZATION_CONFIG_BEAN), "Expected the example bean but found: " + beans.keySet());
		assertFalse(beans.get(EXAMPLE_DESERIALIZATION_CONFIG_BEAN).isRemoveEmptyFieldsAndGroups());
	}

	@Test(description = "Should not create the Data Services default beans when serialization profile is enabled")
	public void shouldNotCreateDefaultBeansWhenSerializationProfileEnabled() {
		assertFalse(context.containsBean(DS_DEFAULT_SERIALIZATION_CONFIG_BEAN));
		assertFalse(context.containsBean(DS_DEFAULT_DESERIALIZATION_CONFIG_BEAN));
	}
}
