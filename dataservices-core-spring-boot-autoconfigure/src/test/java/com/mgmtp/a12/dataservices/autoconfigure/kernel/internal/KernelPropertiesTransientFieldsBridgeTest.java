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
package com.mgmtp.a12.dataservices.autoconfigure.kernel.internal;

import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.kernel.configuration.KernelProperties;
import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies the mapping logic of {@link KernelPropertiesTransientFieldsBridge}.
 *
 * The bridge derives `skipTransientFields.enabled` from the deprecated
 * `persistTransientFields.enabled` only when the new key is unset (`null`).
 * An explicitly configured new key always takes precedence.
 */
public class KernelPropertiesTransientFieldsBridgeTest {

	@Test(enabled = true,
		description = "When persistTransientFields.enabled=false (default) and skipTransientFields.enabled is null, bridge sets skipTransientFields.enabled=true")
	public void shouldDeriveSkipFromDeprecatedKeyWhenNewKeyIsNullAndPersistIsFalse() {
		// Given
		DataServicesCoreProperties coreProperties = new DataServicesCoreProperties();
		coreProperties.getDocuments().getPersistTransientFields().setEnabled(false);

		KernelProperties kernelProperties = new KernelProperties();
		// skipTransientFields.enabled is null by default

		KernelPropertiesTransientFieldsBridge bridge =
			new KernelPropertiesTransientFieldsBridge(() -> coreProperties);

		// When
		bridge.postProcessAfterInitialization(kernelProperties, "kernelProperties");

		// Then
		assertThat(kernelProperties.getDocument().getSerialization().getSkipTransientFields().getEnabled())
			.isEqualTo(Boolean.TRUE);
	}

	@Test(enabled = true,
		description = "When persistTransientFields.enabled=true and skipTransientFields.enabled is null, bridge sets skipTransientFields.enabled=false")
	public void shouldDeriveSkipFromDeprecatedKeyWhenNewKeyIsNullAndPersistIsTrue() {
		// Given
		DataServicesCoreProperties coreProperties = new DataServicesCoreProperties();
		coreProperties.getDocuments().getPersistTransientFields().setEnabled(true);

		KernelProperties kernelProperties = new KernelProperties();
		// skipTransientFields.enabled is null by default

		KernelPropertiesTransientFieldsBridge bridge =
			new KernelPropertiesTransientFieldsBridge(() -> coreProperties);

		// When
		bridge.postProcessAfterInitialization(kernelProperties, "kernelProperties");

		// Then
		assertThat(kernelProperties.getDocument().getSerialization().getSkipTransientFields().getEnabled())
			.isEqualTo(Boolean.FALSE);
	}

	@Test(enabled = true,
		description = "When skipTransientFields.enabled is explicitly set, the bridge does not overwrite it regardless of persistTransientFields.enabled")
	public void shouldNotOverrideWhenNewKeyIsExplicitlySet() {
		// Given
		DataServicesCoreProperties coreProperties = new DataServicesCoreProperties();
		coreProperties.getDocuments().getPersistTransientFields().setEnabled(true);

		KernelProperties kernelProperties = new KernelProperties();
		kernelProperties.getDocument().getSerialization().getSkipTransientFields().setEnabled(Boolean.FALSE);

		KernelPropertiesTransientFieldsBridge bridge =
			new KernelPropertiesTransientFieldsBridge(() -> coreProperties);

		// When
		bridge.postProcessAfterInitialization(kernelProperties, "kernelProperties");

		// Then — the explicit false must be preserved; bridge must not overwrite it
		assertThat(kernelProperties.getDocument().getSerialization().getSkipTransientFields().getEnabled())
			.isEqualTo(Boolean.FALSE);
	}

	@Test(enabled = true,
		description = "When neither key is set, bridge maps !persistTransientFields.enabled (false by default) to skipTransientFields.enabled=true")
	public void shouldLeaveSkipTrueWhenBothKeysUnset() {
		// Given — both keys at defaults: persistTransientFields.enabled=false, skipTransientFields.enabled=null
		DataServicesCoreProperties coreProperties = new DataServicesCoreProperties();
		// persistTransientFields.enabled defaults to false

		KernelProperties kernelProperties = new KernelProperties();
		// skipTransientFields.enabled defaults to null

		KernelPropertiesTransientFieldsBridge bridge =
			new KernelPropertiesTransientFieldsBridge(() -> coreProperties);

		// When
		bridge.postProcessAfterInitialization(kernelProperties, "kernelProperties");

		// Then — bridge maps !false => true
		assertThat(kernelProperties.getDocument().getSerialization().getSkipTransientFields().getEnabled())
			.isEqualTo(Boolean.TRUE);
	}
}
