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

import java.util.List;
import java.util.Set;

import org.mockito.Mockito;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.initialization.events.DataServicesInitializationFinishedEvent;
import com.mgmtp.a12.dataservices.model.internal.ModelIdsCache;
import com.mgmtp.a12.dataservices.model.persistence.internal.jpa.repository.ModelHeaderJpaRepository;
import com.mgmtp.a12.dataservices.model.persistence.internal.jpa.repository.ModelHeaderJpaRepository.ModelIdAndType;

import static com.mgmtp.a12.dataservices.model.internal.ModelCacheManager.MODEL_IDS_CACHE;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests the seeding and read behavior of the model ids cache used to serve model listing and
 * existence checks without repeated database access.
 */
public class ModelIdsCacheTest {

	private static final String MODEL_TYPE_A = "documentModelTypeA";
	private static final String MODEL_TYPE_B = "documentModelTypeB";

	private ModelHeaderJpaRepository modelHeaderJpaRepository;
	private CacheManager cacheManager;
	private Cache cache;
	private ModelIdsCache modelIdsCache;

	@BeforeMethod
	public void setUp() {
		modelHeaderJpaRepository = Mockito.mock(ModelHeaderJpaRepository.class);
		cacheManager = Mockito.mock(CacheManager.class);
		cache = Mockito.mock(Cache.class);
		Mockito.when(cacheManager.getCache(MODEL_IDS_CACHE)).thenReturn(cache);
		modelIdsCache = new ModelIdsCache(modelHeaderJpaRepository, cacheManager);
	}

	@Test(description = "Seed groups `findAllIdsAndTypes()` correctly per type")
	public void shouldGroupIdsByModelTypeWhenSeedingFromProjection() {
		// Given
		List<ModelIdAndType> idsAndTypes = List.of(
			new ModelIdAndType("modelA", MODEL_TYPE_A),
			new ModelIdAndType("modelB", MODEL_TYPE_A),
			new ModelIdAndType("modelC", MODEL_TYPE_B));
		Mockito.when(modelHeaderJpaRepository.findAllIdsAndTypes()).thenReturn(idsAndTypes);

		// When
		modelIdsCache.seedOnInitializationFinished(new DataServicesInitializationFinishedEvent());

		// Then
		Mockito.verify(cache).put(MODEL_TYPE_A, Set.of("modelA", "modelB"));
		Mockito.verify(cache).put(MODEL_TYPE_B, Set.of("modelC"));
	}

	@Test(description = "The `*` entry contains every id")
	public void shouldPopulateAllIdsEntryWhenSeedingFromProjection() {
		// Given
		List<ModelIdAndType> idsAndTypes = List.of(
			new ModelIdAndType("modelA", MODEL_TYPE_A),
			new ModelIdAndType("modelB", MODEL_TYPE_B));
		Mockito.when(modelHeaderJpaRepository.findAllIdsAndTypes()).thenReturn(idsAndTypes);

		// When
		modelIdsCache.seedOnInitializationFinished(new DataServicesInitializationFinishedEvent());

		// Then
		Mockito.verify(cache).put("*", Set.of("modelA", "modelB"));
	}

	@Test(description = "One query for the whole seed, no per-type query")
	public void shouldIssueExactlyOneProjectionQueryWhenSeeding() {
		// Given
		List<ModelIdAndType> idsAndTypes = List.of(new ModelIdAndType("modelA", MODEL_TYPE_A));
		Mockito.when(modelHeaderJpaRepository.findAllIdsAndTypes()).thenReturn(idsAndTypes);

		// When
		modelIdsCache.seedOnInitializationFinished(new DataServicesInitializationFinishedEvent());

		// Then
		Mockito.verify(modelHeaderJpaRepository, Mockito.times(1)).findAllIdsAndTypes();
		Mockito.verifyNoMoreInteractions(modelHeaderJpaRepository);
	}

	@Test(description = "Unknown type yields an empty set, never `null`")
	public void shouldReturnEmptySetWhenModelTypeHasNoModels() {
		// Given
		List<ModelIdAndType> idsAndTypes = List.of(new ModelIdAndType("modelA", MODEL_TYPE_A));
		Mockito.when(modelHeaderJpaRepository.findAllIdsAndTypes()).thenReturn(idsAndTypes);

		// When
		Set<String> ids = modelIdsCache.idsByType("unknownModelType");

		// Then
		assertThat(ids).isNotNull().isEmpty();
	}

	@Test(description = "Neither `idsByType` nor `allIds` triggers `readModel()`")
	public void shouldNotReadModelsWhenResolvingIds() {
		// Given
		List<ModelIdAndType> idsAndTypes = List.of(new ModelIdAndType("modelA", MODEL_TYPE_A));
		Mockito.when(modelHeaderJpaRepository.findAllIdsAndTypes()).thenReturn(idsAndTypes);

		// When
		modelIdsCache.idsByType(MODEL_TYPE_A);
		modelIdsCache.allIds();

		// Then: the only collaborator method ever invoked is the flat projection query -- there is
		// no path from either accessor to a model read
		Mockito.verify(modelHeaderJpaRepository, Mockito.times(2)).findAllIdsAndTypes();
		Mockito.verifyNoMoreInteractions(modelHeaderJpaRepository);
	}

	@Test(description = "Loader fallback re-runs the same one projection")
	public void shouldReSeedFromSingleProjectionWhenCacheEntryIsAbsent() {
		// Given: a cache miss falls through to the `@Cacheable` loader body
		List<ModelIdAndType> idsAndTypes = List.of(new ModelIdAndType("modelA", MODEL_TYPE_A));
		Mockito.when(modelHeaderJpaRepository.findAllIdsAndTypes()).thenReturn(idsAndTypes);

		// When
		Set<String> ids = modelIdsCache.idsByType(MODEL_TYPE_A);

		// Then: the loader falls back to the same flat projection, never to a per-type query
		assertThat(ids).containsExactly("modelA");
		Mockito.verify(modelHeaderJpaRepository).findAllIdsAndTypes();
		Mockito.verifyNoMoreInteractions(modelHeaderJpaRepository);
	}

	@Test(description = "A cache miss for one type opportunistically warms the sibling type entries found in the same projection")
	public void shouldPopulateSiblingTypeEntriesWhenResolvingIdsByType() {
		// Given
		List<ModelIdAndType> idsAndTypes = List.of(
			new ModelIdAndType("modelA", MODEL_TYPE_A),
			new ModelIdAndType("modelB", MODEL_TYPE_B));
		Mockito.when(modelHeaderJpaRepository.findAllIdsAndTypes()).thenReturn(idsAndTypes);

		// When
		modelIdsCache.idsByType(MODEL_TYPE_A);

		// Then: the sibling type found in the same projection is written into the cache directly;
		// the looked-up type itself is left to the `@Cacheable` interceptor's own after-return put
		Mockito.verify(cache).putIfAbsent(MODEL_TYPE_B, Set.of("modelB"));
		Mockito.verify(cache, Mockito.never()).putIfAbsent(Mockito.eq(MODEL_TYPE_A), Mockito.any());
	}

	@Test(description = "Missing named cache logs and skips instead of failing startup")
	public void shouldSkipSeedingWhenNamedCacheIsNotAvailable() {
		// Given
		Mockito.when(cacheManager.getCache(MODEL_IDS_CACHE)).thenReturn(null);

		// When / Then: must not throw despite the named cache being absent
		modelIdsCache.seedOnInitializationFinished(new DataServicesInitializationFinishedEvent());

		Mockito.verifyNoInteractions(modelHeaderJpaRepository);
	}
}
