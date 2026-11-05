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
package com.mgmtp.a12.dataservices.kernel.configuration;

import java.util.Map;

import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.testng.annotations.Test;

import com.mgmtp.a12.kernel.md.document.api.services.DocumentSerializationConfig;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies property binding and default values for {@link KernelProperties}.
 */
public class KernelPropertiesTest {

	@Test(enabled = true, description = "document.serialization.format defaults to JSON when no property is configured")
	public void shouldDefaultFormatToJsonWhenNotConfigured() {
		// Given
		Binder binder = new Binder(new MapConfigurationPropertySource(Map.of()));

		// When
		KernelProperties props = binder.bindOrCreate("mgmtp.a12.kernel", KernelProperties.class);

		// Then
		assertThat(props.getDocument().getSerialization().getFormat())
			.isEqualTo(DocumentSerializationConfig.Format.JSON);
	}

	@Test(enabled = true, description = "skipTransientFields.enabled is null when no property is configured")
	public void shouldDefaultSkipTransientFieldsToNullWhenNotConfigured() {
		// Given
		Binder binder = new Binder(new MapConfigurationPropertySource(Map.of()));

		// When
		KernelProperties props = binder.bindOrCreate("mgmtp.a12.kernel", KernelProperties.class);

		// Then
		assertThat(props.getDocument().getSerialization().getSkipTransientFields().getEnabled())
			.isNull();
	}

	@Test(enabled = true, description = "mgmtp.a12.kernel.document.serialization.format=JSON binds correctly to the Format enum")
	public void shouldBindFormatWhenConfigured() {
		// Given
		Map<String, String> properties = Map.of(
			"mgmtp.a12.kernel.document.serialization.format", "JSON"
		);
		Binder binder = new Binder(new MapConfigurationPropertySource(properties));

		// When
		KernelProperties props = binder.bindOrCreate("mgmtp.a12.kernel", KernelProperties.class);

		// Then
		assertThat(props.getDocument().getSerialization().getFormat())
			.isEqualTo(DocumentSerializationConfig.Format.JSON);
	}

	@Test(enabled = true, description = "mgmtp.a12.kernel.document.serialization.skipTransientFields.enabled=false binds to Boolean false")
	public void shouldBindSkipTransientFieldsWhenConfigured() {
		// Given
		Map<String, String> properties = Map.of(
			"mgmtp.a12.kernel.document.serialization.skip-transient-fields.enabled", "false"
		);
		Binder binder = new Binder(new MapConfigurationPropertySource(properties));

		// When
		KernelProperties props = binder.bindOrCreate("mgmtp.a12.kernel", KernelProperties.class);

		// Then
		assertThat(props.getDocument().getSerialization().getSkipTransientFields().getEnabled())
			.isEqualTo(Boolean.FALSE);
	}
}
