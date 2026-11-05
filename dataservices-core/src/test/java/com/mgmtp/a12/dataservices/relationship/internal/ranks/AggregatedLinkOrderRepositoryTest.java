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
package com.mgmtp.a12.dataservices.relationship.internal.ranks;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.relationship.rank.LinkOrderRepository;
import com.mgmtp.a12.dataservices.relationship.rank.LinkDirection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tests the per-model routing over the registered `LinkOrderRepository` implementations: the first one supporting
 * the relationship model answers, the Data Services default takes the rest.
 */
public class AggregatedLinkOrderRepositoryTest {

	private static final String CUSTOM_MODEL = "CustomStoredRelationship";
	private static final String DEFAULT_MODEL = "PolicyToInsured";

	private LinkOrderRepository customRepository;
	private LinkOrderRepository defaultRepository;
	private AggregatedLinkOrderRepository aggregatedRepository;

	@BeforeMethod
	public void setUp() {
		customRepository = mock(LinkOrderRepository.class);
		defaultRepository = mock(LinkOrderRepository.class);
		when(customRepository.supports(CUSTOM_MODEL)).thenReturn(true);
		when(customRepository.supports(DEFAULT_MODEL)).thenReturn(false);
		when(defaultRepository.supports(CUSTOM_MODEL)).thenReturn(true);
		when(defaultRepository.supports(DEFAULT_MODEL)).thenReturn(true);
		aggregatedRepository = new AggregatedLinkOrderRepository(List.of(customRepository, defaultRepository));
	}

	@Test(description = "Should route to the first supporting implementation when the model is stored by a project")
	public void shouldRouteToFirstSupportingImplementationWhenModelStoredByProject() {
		LinkDirection direction = new LinkDirection(CUSTOM_MODEL, "role", new DocumentReference("Model", "doc-001"));
		when(customRepository.findRank(direction, "link-1")).thenReturn(Optional.of("rank"));

		assertThat(aggregatedRepository.findRank(direction, "link-1")).contains("rank");
		verify(defaultRepository, never()).findRank(direction, "link-1");
	}

	@Test(description = "Should fall through to the default implementation when the project implementation declines the model")
	public void shouldFallThroughToDefaultWhenProjectImplementationDeclinesModel() {
		LinkDirection direction = new LinkDirection(DEFAULT_MODEL, "role", new DocumentReference("Policy", "doc-001"));
		when(defaultRepository.countLinks(direction)).thenReturn(7L);

		assertThat(aggregatedRepository.countLinks(direction)).isEqualTo(7L);
		verify(customRepository, never()).countLinks(direction);
	}

	@Test(description = "Should fail when no registered implementation supports the model")
	public void shouldFailWhenNoRegisteredImplementationSupportsModel() {
		AggregatedLinkOrderRepository withoutDefault = new AggregatedLinkOrderRepository(List.of(customRepository));
		LinkDirection direction = new LinkDirection(DEFAULT_MODEL, "role", new DocumentReference("Policy", "doc-001"));

		assertThatThrownBy(() -> withoutDefault.countLinks(direction))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining(DEFAULT_MODEL);
	}

	@Test(description = "Should route direction lookups by relationship model when finding directions")
	public void shouldRouteScopeLookupsByRelationshipModelWhenFindingScopes() {
		when(customRepository.findDirections(CUSTOM_MODEL)).thenReturn(Set.of());

		assertThat(aggregatedRepository.findDirections(CUSTOM_MODEL)).isEmpty();
		verify(defaultRepository, never()).findDirections(CUSTOM_MODEL);
	}
}
