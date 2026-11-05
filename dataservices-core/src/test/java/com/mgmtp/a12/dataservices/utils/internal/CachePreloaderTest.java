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
package com.mgmtp.a12.dataservices.utils.internal;

import java.util.List;
import java.util.Set;

import org.mockito.Mockito;
import org.springframework.cache.CacheManager;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.initialization.events.DataServicesInitializationFinishedEvent;
import com.mgmtp.a12.dataservices.model.persistence.GenericModelReadRepository;
import com.mgmtp.a12.dataservices.model.internal.ModelIdsCache;
import com.mgmtp.a12.dataservices.model.persistence.internal.jpa.repository.ModelHeaderJpaRepository;

/**
 * Tests the model preloading behavior triggered once server initialization finishes.
 */
public class CachePreloaderTest {

	private ModelIdsCache modelIdsCache;
	private GenericModelReadRepository genericModelReadRepository;
	private CachePreloader cachePreloader;

	@BeforeMethod
	public void setUp() {
		modelIdsCache = Mockito.mock(ModelIdsCache.class);
		genericModelReadRepository = Mockito.mock(GenericModelReadRepository.class);
		cachePreloader = new CachePreloader(modelIdsCache, genericModelReadRepository);
	}

	@Test(description = "Preloader consumes `allIds()`")
	public void shouldReadModelIdsFromModelIdsCacheWhenPreloading() {
		// Given
		Mockito.when(modelIdsCache.allIds()).thenReturn(Set.of("modelA", "modelB"));

		// When
		cachePreloader.onApplicationEvent(new DataServicesInitializationFinishedEvent());

		// Then
		Mockito.verify(modelIdsCache).allIds();
		Mockito.verify(genericModelReadRepository).readModel("modelA");
		Mockito.verify(genericModelReadRepository).readModel("modelB");
	}

	@Test(description = "Zero `findAll()` calls")
	public void shouldNotQueryModelHeaderRepositoryWhenPreloading() {
		// Given: a real `ModelIdsCache` backed by a mocked repository, so any interaction with the
		// repository reflects what the whole preloading path actually triggers
		ModelHeaderJpaRepository modelHeaderJpaRepository = Mockito.mock(ModelHeaderJpaRepository.class);
		Mockito.when(modelHeaderJpaRepository.findAllIdsAndTypes()).thenReturn(List.of());
		CachePreloader preloader = new CachePreloader(new ModelIdsCache(modelHeaderJpaRepository, Mockito.mock(CacheManager.class)),
			genericModelReadRepository);

		// When
		preloader.onApplicationEvent(new DataServicesInitializationFinishedEvent());

		// Then: the old eager entity scan is never triggered
		Mockito.verify(modelHeaderJpaRepository, Mockito.never()).findAll();
	}
}
