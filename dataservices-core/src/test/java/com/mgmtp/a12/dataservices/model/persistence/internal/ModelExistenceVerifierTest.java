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
package com.mgmtp.a12.dataservices.model.persistence.internal;

import java.util.Set;

import org.mockito.Mockito;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.model.internal.ModelIdsCache;
import com.mgmtp.a12.dataservices.model.persistence.internal.jpa.repository.ModelHeaderJpaRepository;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests the existence check that trusts a warm {@link ModelIdsCache} hit and falls back to the
 * database for a negative, going through the injected {@link ModelIdsCache} proxy rather than a
 * same-class call.
 */
public class ModelExistenceVerifierTest {

	private ModelIdsCache modelIdsCache;
	private ModelHeaderJpaRepository modelHeaderJpaRepository;
	private ModelExistenceVerifier modelExistenceVerifier;

	@BeforeMethod
	public void setUp() {
		modelIdsCache = Mockito.mock(ModelIdsCache.class);
		modelHeaderJpaRepository = Mockito.mock(ModelHeaderJpaRepository.class);
		modelExistenceVerifier = new ModelExistenceVerifier(modelIdsCache, modelHeaderJpaRepository);
	}

	@Test(description = "A cached positive hit is trusted without any database access")
	public void shouldTrustCachedPositiveWithoutDatabaseCheckWhenCheckingExistence() {
		// Given
		Mockito.when(modelIdsCache.allIds()).thenReturn(Set.of("modelA"));

		// When
		boolean exists = modelExistenceVerifier.existsVerified("modelA");

		// Then
		assertThat(exists).isTrue();
		Mockito.verifyNoInteractions(modelHeaderJpaRepository);
	}

	@Test(description = "A model id absent from the cache falls back to exactly one database check")
	public void shouldCheckExistenceOnceInDatabaseWhenIdIsNotInCache() {
		// Given
		Mockito.when(modelIdsCache.allIds()).thenReturn(Set.of());
		Mockito.when(modelHeaderJpaRepository.existsById("modelB")).thenReturn(true);

		// When
		boolean exists = modelExistenceVerifier.existsVerified("modelB");

		// Then
		assertThat(exists).isTrue();
		Mockito.verify(modelHeaderJpaRepository, Mockito.times(1)).existsById("modelB");
	}

	@Test(description = "A model id confirmed absent by the database is reported as not existing")
	public void shouldReturnFalseWhenAbsenceIsConfirmedByDatabase() {
		// Given
		Mockito.when(modelIdsCache.allIds()).thenReturn(Set.of());
		Mockito.when(modelHeaderJpaRepository.existsById("unknown")).thenReturn(false);

		// When
		boolean exists = modelExistenceVerifier.existsVerified("unknown");

		// Then
		assertThat(exists).isFalse();
	}

	@Test(description = "A cached negative is never trusted outright -- the database is checked before reporting absence")
	public void shouldTreatCachedNegativeAsUnverifiedWhenCheckingExistence() {
		// Given: the cache has no entry for "modelC", but the database disagrees
		Mockito.when(modelIdsCache.allIds()).thenReturn(Set.of());
		Mockito.when(modelHeaderJpaRepository.existsById("modelC")).thenReturn(true);

		// When
		boolean exists = modelExistenceVerifier.existsVerified("modelC");

		// Then: the database check wins over the cached negative
		assertThat(exists).isTrue();
		Mockito.verify(modelHeaderJpaRepository, Mockito.times(1)).existsById("modelC");
	}
}
