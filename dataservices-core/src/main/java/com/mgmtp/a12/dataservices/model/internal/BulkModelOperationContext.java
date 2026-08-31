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
package com.mgmtp.a12.dataservices.model.internal;

/**
 * Thread-local flag controlling whether per-model cache invalidation is enabled.
 *
 * Enabled by default. Disabled during bulk model imports so that per-model event listeners
 * in {@link ModelChangeListener} skip redundant individual invalidations; the single
 * `ModelsAfterImportEvent` fired at the end of the import performs a comprehensive,
 * once-only invalidation instead.
 */
public final class BulkModelOperationContext {

	private static final ThreadLocal<Boolean> CACHE_INVALIDATION_ENABLED = ThreadLocal.withInitial(() -> Boolean.TRUE);

	private BulkModelOperationContext() {}

	/**
	 * Returns whether per-model cache invalidation is currently enabled for the current thread.
	 *
	 * @return `true` by default; `false` while a bulk import is in progress
	 */
	public static boolean isCacheInvalidationEnabled() {
		return CACHE_INVALIDATION_ENABLED.get();
	}

	/**
	 * Disables per-model cache invalidation for the current thread.
	 * Must always be paired with {@link #enable()} in a `finally` block.
	 */
	public static void disable() {
		CACHE_INVALIDATION_ENABLED.set(Boolean.FALSE);
	}

	/**
	 * Re-enables per-model cache invalidation for the current thread by restoring the default state.
	 */
	public static void enable() {
		CACHE_INVALIDATION_ENABLED.remove();
	}
}
