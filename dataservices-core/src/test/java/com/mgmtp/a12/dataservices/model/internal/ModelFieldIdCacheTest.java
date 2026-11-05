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

import java.util.List;
import java.util.Map;

import org.mockito.Mockito;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.query.indexing.internal.persistence.repository.ModelFieldsJpaRepository;
import com.mgmtp.a12.dataservices.query.indexing.internal.persistence.repository.ModelFieldsJpaRepository.FieldIdProjection;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

/**
 * Unit tests for {@link ModelFieldIdCache#getFieldIds(String)}.
 */
public class ModelFieldIdCacheTest {

	private static final String TEST_MODEL_NAME = "TestDocumentModel";

	private ModelFieldsJpaRepository modelFieldsJpaRepository;
	private ModelFieldIdCache modelFieldIdCache;

	@BeforeMethod
	public void setUp() {
		modelFieldsJpaRepository = Mockito.mock(ModelFieldsJpaRepository.class);
		modelFieldIdCache = new ModelFieldIdCache(modelFieldsJpaRepository);
	}

	@Test(description = "Should return a field-path to field-id map when model has fields")
	public void shouldReturnFieldIdMapWhenModelHasFields() {
		// Given
		Mockito.when(modelFieldsJpaRepository.findFieldIdsByModelName(TEST_MODEL_NAME))
			.thenReturn(List.of(fieldIdProjection("price", 1L), fieldIdProjection("validFrom", 2L)));

		// When
		Map<String, Long> fieldIds = modelFieldIdCache.getFieldIds(TEST_MODEL_NAME);

		// Then
		assertEquals(fieldIds, Map.of("price", 1L, "validFrom", 2L));
	}

	@Test(description = "Should return an empty map when model has no fields")
	public void shouldReturnEmptyMapWhenModelHasNoFields() {
		// Given
		Mockito.when(modelFieldsJpaRepository.findFieldIdsByModelName(TEST_MODEL_NAME)).thenReturn(List.of());

		// When
		Map<String, Long> fieldIds = modelFieldIdCache.getFieldIds(TEST_MODEL_NAME);

		// Then
		assertTrue(fieldIds.isEmpty());
	}

	@Test(description = "Should query the repository only once per invocation, not once per field")
	public void shouldQueryRepositoryOnlyOncePerInvocation() {
		// Given
		Mockito.when(modelFieldsJpaRepository.findFieldIdsByModelName(TEST_MODEL_NAME))
			.thenReturn(List.of(fieldIdProjection("price", 1L), fieldIdProjection("validFrom", 2L), fieldIdProjection("weight", 3L)));

		// When
		modelFieldIdCache.getFieldIds(TEST_MODEL_NAME);

		// Then
		Mockito.verify(modelFieldsJpaRepository, Mockito.times(1)).findFieldIdsByModelName(TEST_MODEL_NAME);
	}

	private static FieldIdProjection fieldIdProjection(String fieldName, long id) {
		return new FieldIdProjection() {
			@Override public String getFieldName() {
				return fieldName;
			}

			@Override public long getId() {
				return id;
			}
		};
	}
}
