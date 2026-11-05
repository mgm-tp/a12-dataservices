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
package com.mgmtp.a12.dataservices.configuration.internal.validation.condition;

import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.core.type.MethodMetadata;
import org.springframework.mock.env.MockEnvironment;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;

public class OnEnabledNonTransactionalRpcConditionTest {

	private static final String NON_TRANSACTIONAL_ENABLED_PROPERTY = DataServicesCoreProperties.PROPERTIES_PREFIX + ".jsonRpc.nonTransactional.enabled";

	private OnEnabledNonTransactionalRpcCondition condition;
	private ConditionContext conditionContext;
	private MockEnvironment environment;
	private AnnotatedTypeMetadata metadata;

	@BeforeMethod
	public void setUp() {
		condition = new OnEnabledNonTransactionalRpcCondition();
		environment = new MockEnvironment();
		conditionContext = mock(ConditionContext.class);
		metadata = mock(MethodMetadata.class);
		when(conditionContext.getEnvironment()).thenReturn(environment);
	}

	@Test(description = "Should match when mgmtp.a12.dataservices.jsonRpc.nonTransactional.enabled is true")
	public void shouldMatchWhenNonTransactionalEnabledIsTrue() {
		environment.setProperty(NON_TRANSACTIONAL_ENABLED_PROPERTY, "true");

		assertTrue(condition.matches(conditionContext, metadata));
	}

	@DataProvider(name = "nonMatchingConfigurations")
	public Object[][] nonMatchingConfigurations() {
		return new Object[][] {
			{ "false" },
			{ null }
		};
	}

	/**
	 * Covers both the explicit `false` configuration and the absent (default) configuration, both of which
	 * must leave the non-transactional endpoint disabled.
	 */
	@Test(dataProvider = "nonMatchingConfigurations",
		description = "Should not match when mgmtp.a12.dataservices.jsonRpc.nonTransactional.enabled is false or absent")
	public void shouldNotMatchWhenNonTransactionalEnabledIsFalseOrAbsent(String enabledPropertyValue) {
		if (enabledPropertyValue != null) {
			environment.setProperty(NON_TRANSACTIONAL_ENABLED_PROPERTY, enabledPropertyValue);
		}

		assertFalse(condition.matches(conditionContext, metadata));
	}
}
