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

import java.util.function.Supplier;

import org.springframework.beans.factory.config.BeanPostProcessor;

import com.mgmtp.a12.dataservices.kernel.configuration.KernelProperties;
import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;

/**
 * Migration bridge that derives `mgmtp.a12.kernel.document.serialization.skipTransientFields.enabled`
 * from the deprecated `mgmtp.a12.dataservices.documents.persistTransientFields.enabled` property.
 *
 * When `skipTransientFields.enabled` is `null` (not explicitly configured), the bridge sets it to
 * `!persistTransientFields.enabled`, preserving the skip-by-default semantics of earlier releases.
 * An explicitly configured `skipTransientFields.enabled` value always takes precedence and is never
 * overwritten by the bridge.
 *
 * TODO [A12S-7100]: This is only needed to keep backwards compatibility in a non-breaking way for
 * dataservices-internal-kernel-spring-boot-autoconfigure.
 */
public class KernelPropertiesTransientFieldsBridge implements BeanPostProcessor {

	private final Supplier<DataServicesCoreProperties> corePropertiesProvider;

	/**
	 * Creates a new bridge backed by the supplied {@link DataServicesCoreProperties} provider.
	 *
	 * @param corePropertiesProvider supplier of the current {@link DataServicesCoreProperties}; must not be `null`.
	 */
	public KernelPropertiesTransientFieldsBridge(Supplier<DataServicesCoreProperties> corePropertiesProvider) {
		this.corePropertiesProvider = corePropertiesProvider;
	}

	@Override
	public Object postProcessAfterInitialization(Object bean, String beanName) {
		if (bean instanceof KernelProperties kernelProperties &&
			kernelProperties.getDocument().getSerialization().getSkipTransientFields().getEnabled() == null)
		{
			boolean persistEnabled = corePropertiesProvider.get().getDocuments().getPersistTransientFields().isEnabled();
			kernelProperties.getDocument().getSerialization().getSkipTransientFields().setEnabled(!persistEnabled);

		}
		return bean;
	}
}
