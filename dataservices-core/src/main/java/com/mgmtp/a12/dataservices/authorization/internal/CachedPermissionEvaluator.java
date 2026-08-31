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
package com.mgmtp.a12.dataservices.authorization.internal;


import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

import com.mgmtp.a12.dataservices.authorization.AuthConstants;
import com.mgmtp.a12.dataservices.model.internal.ModelCacheManager;
import com.mgmtp.a12.model.header.Header;
import com.mgmtp.a12.uaa.authorization.AuthorizationService;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@Component public class CachedPermissionEvaluator {

	private final AuthorizationService authorizationService;

	/**
	 * Cache key uses `#root.target.currentUserName()` and `#root.target.currentUserAuthoritiesAsString()` instead of
	 * `T(UaaConnector)` — `#root.target` is the bean instance on which this method is invoked, so SpEL resolves the
	 * method call through the bean's classloader rather than `StandardTypeLocator`. See {@link #currentUserName()}
	 * for the full classloader rationale.
	 */
	@Cacheable(value = ModelCacheManager.SECURED_MODEL_READ_CACHE,
		key = "{#header.id, #root.target.currentUserName(), #root.target.currentUserAuthoritiesAsString()}")
	public boolean hasModelReadPermission(Header header) {
		return authorizationService.checkPermissions(header, AuthConstants.MODEL_READ_PERMISSION).isPassed();
	}

	/**
	 * Delegates to {@link UaaConnector#getCurrentUserName()} via `#root.target` SpEL reference.
	 *
	 * `T(UaaConnector)` in a `@Cacheable` key fails on Tomcat HTTP request threads because Spring Boot's fat-JAR
	 * classloader (`LaunchedURLClassLoader`) is not the thread's context classloader there — `StandardTypeLocator`
	 * cannot find classes inside `BOOT-INF/classes/`. Calling a method on `#root.target` (this bean) avoids
	 * `StandardTypeLocator` entirely and resolves through the bean's own classloader instead.
	 */
	public String currentUserName() {
		return UaaConnector.getCurrentUserName();
	}

	/**
	 * Delegates to {@link UaaConnector#getCurrentUserAuthoritiesAsString()} via `#root.target` SpEL reference.
	 *
	 * See {@link #currentUserName()} for the classloader rationale.
	 */
	public String currentUserAuthoritiesAsString() {
		return UaaConnector.getCurrentUserAuthoritiesAsString();
	}
}
