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

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.mgmtp.a12.kernel.md.document.api.services.DocumentSerializationConfig;

import lombok.Data;

/**
 * Configuration properties for the kernel module.
 *
 * Bound to the prefix `mgmtp.a12.kernel`.
 */
@ConfigurationProperties(prefix = "mgmtp.a12.kernel")
@Data
public class KernelProperties {

	/**
	 * Document-level configuration properties.
	 *
	 * @default a new `Document` instance with default nested values.
	 */
	private Document document = new Document();

	/**
	 * Document-level configuration properties.
	 */
	@Data
	public static class Document {

		/**
		 * Serialization configuration for kernel documents.
		 *
		 * @default a new `Serialization` instance with default nested values.
		 */
		private Serialization serialization = new Serialization();
	}

	/**
	 * Serialization configuration for kernel documents.
	 */
	@Data
	public static class Serialization {

		/**
		 * The serialization format used when reading and writing kernel documents.
		 *
		 * @default `JSON`
		 */
		private DocumentSerializationConfig.Format format = DocumentSerializationConfig.Format.JSON;

		/**
		 * Configuration for the skip-transient-fields behavior during document serialization.
		 *
		 * @default a new `SkipTransientFields` instance with `enabled` set to `null`.
		 */
		private SkipTransientFields skipTransientFields = new SkipTransientFields();
	}

	/**
	 * Configuration for the skip-transient-fields behavior during document serialization.
	 */
	@Data
	public static class SkipTransientFields {

		/**
		 * Whether to skip transient fields during document write operations.
		 *
		 * When `null` (the default), transient fields are skipped, preserving the
		 * skip-by-default behavior. Set to `false` to persist transient fields.
		 *
		 * @default `null` (effective value: `true`)
		 */
		private Boolean enabled = null;
	}
}
