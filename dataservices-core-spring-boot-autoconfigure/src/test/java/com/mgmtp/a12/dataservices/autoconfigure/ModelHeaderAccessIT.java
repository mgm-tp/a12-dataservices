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
package com.mgmtp.a12.dataservices.autoconfigure;

import java.util.Collection;
import java.util.List;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.AbstractSpringContextIT;
import com.mgmtp.a12.dataservices.EmbeddedPostgresInitializer;
import com.mgmtp.a12.dataservices.InitialITConfiguration;
import com.mgmtp.a12.dataservices.ModelsFunctions;
import com.mgmtp.a12.dataservices.initialization.events.DataServicesInitializationFinishedEvent;
import com.mgmtp.a12.dataservices.model.ModelService;
import com.mgmtp.a12.dataservices.model.persistence.GenericModelReadRepository;
import com.mgmtp.a12.dataservices.model.persistence.internal.ModelExistenceVerifier;
import com.mgmtp.a12.dataservices.model.internal.ModelIdsCache;
import com.mgmtp.a12.dataservices.model.persistence.internal.jpa.repository.ModelHeaderJpaRepository;
import com.mgmtp.a12.dataservices.model.persistence.internal.jpa.repository.ModelHeaderJpaRepository.ModelIdAndType;
import com.mgmtp.a12.dataservices.uaa.UaaTestHelper;
import com.mgmtp.a12.model.header.Header;

import jakarta.persistence.EntityManagerFactory;

import static com.mgmtp.a12.dataservices.constants.PathConstants.ADDRESS_DOCUMENT_MODEL_PATH;
import static com.mgmtp.a12.dataservices.constants.PathConstants.BUSINESS_PARTNER_DOCUMENT_MODEL_PATH;
import static com.mgmtp.a12.dataservices.constants.PathConstants.BUSINESS_PARTNER_LTD_MODEL_PATH;
import static com.mgmtp.a12.dataservices.constants.PathConstants.BUSINESS_PARTNER_SUPER_DOCUMENT_MODEL_PATH;
import static com.mgmtp.a12.dataservices.constants.PathConstants.COINSURED_ADDITIONAL_PARTNER_DOCUMENT_MODEL_PATH;
import static com.mgmtp.a12.dataservices.constants.PathConstants.CONTRACT_DOCUMENT_MODEL_PATH;
import static com.mgmtp.a12.dataservices.model.ModelConstants.DOCUMENT_MODEL_TYPE;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for the SQL access pattern behind model header loading: the shape of the
 * startup id/type seed query, and the query cost of listing headers with a warm model cache
 * versus the `no_cache` profile.
 *
 * Uses a `ModelHeaderJpaRepository` spy for repository-level call counts, plus Hibernate
 * `Statistics.getPrepareStatementCount()` (enabled via
 * `spring.datasources.dataservices.jpa.properties.hibernate.generate_statistics=true`, the
 * DataServices persistence unit's own property prefix) to detect any SQL statement, including
 * ones issued through collaborators other than that repository.
 */
@SpringBootTest(classes = { InitialITConfiguration.class },
	properties = { "spring.datasources.dataservices.jpa.properties.hibernate.generate_statistics=true" })
public class ModelHeaderAccessIT extends AbstractSpringContextIT {

	@MockitoSpyBean private ModelHeaderJpaRepository modelHeaderJpaRepositorySpy;
	@Autowired @Qualifier("dsEntityManagerFactory") private EntityManagerFactory dsEntityManagerFactory;
	@Autowired private ModelIdsCache modelIdsCache;
	@Autowired private ModelExistenceVerifier modelExistenceVerifier;
	@Autowired private GenericModelReadRepository genericModelReadRepository;

	@BeforeMethod
	public void resetQueryCounters() {
		Mockito.reset(modelHeaderJpaRepositorySpy);
		hibernateStatistics().clear();
	}

	@Test(description = "Startup issues exactly one query against `model_headers` for id and type data")
	public void shouldIssueExactlyOneHeaderQueryWhenStartupSeedsModelIds() {
		// Given: the listener that runs once, synchronously, before any other startup preloader

		// When: the startup sequence that seeds the model ids cache runs, exactly as it does once at
		// application start-up -- regardless of how many model rows already exist
		modelIdsCache.seedOnInitializationFinished(new DataServicesInitializationFinishedEvent());

		// Then: the single flat id/type projection is the only query the seed issues against
		// `model_headers`, replacing the two separate eager entity scans the preloaders used to run
		Mockito.verify(modelHeaderJpaRepositorySpy, Mockito.times(1)).findAllIdsAndTypes();
		Mockito.verifyNoMoreInteractions(modelHeaderJpaRepositorySpy);
	}

	@Test(description = "The seed uses the flat two-column projection, not the entity graph")
	public void shouldNotLoadEagerCollectionsWhenSeedingModelIds() {
		// Given: models exist so the projection has rows to load
		modelsFunctions.createModels(BUSINESS_PARTNER_DOCUMENT_MODEL_PATH, ADDRESS_DOCUMENT_MODEL_PATH);
		Mockito.reset(modelHeaderJpaRepositorySpy);
		long statementCountBeforeCall = hibernateStatistics().getPrepareStatementCount();

		// When
		List<ModelIdAndType> idsAndTypes = modelHeaderJpaRepositorySpy.findAllIdsAndTypes();

		// Then: exactly one statement is prepared for the flat projection -- no additional
		// statements are prepared to load eager collections
		assertThat(idsAndTypes).isNotEmpty();
		assertThat(hibernateStatistics().getPrepareStatementCount())
			.as("The flat id/type projection must issue exactly one SQL statement, with no eager collection loads")
			.isEqualTo(statementCountBeforeCall + 1);
	}

	@Test(description = "With a warm model cache and arbitrary `N`, `findAllHeaders()` issues zero SQL")
	public void shouldIssueNoSqlWhenFindingAllHeadersWithWarmModelCache() {
		// Given: models exist, and both the model ids cache and every model's own read cache are
		// warm -- the steady state `findAllHeaders()` depends on to avoid issuing SQL
		modelsFunctions.createModels(CONTRACT_DOCUMENT_MODEL_PATH, COINSURED_ADDITIONAL_PARTNER_DOCUMENT_MODEL_PATH);
		modelIdsCache.allIds().forEach(genericModelReadRepository::readModel);
		Mockito.reset(modelHeaderJpaRepositorySpy);
		long statementCountBeforeCall = hibernateStatistics().getPrepareStatementCount();

		// When
		Collection<Header> headers = modelService.findAllHeaders();

		// Then
		assertThat(headers).isNotEmpty();
		Mockito.verifyNoInteractions(modelHeaderJpaRepositorySpy);
		assertThat(hibernateStatistics().getPrepareStatementCount())
			.as("No SQL statement must be prepared when the model cache is warm")
			.isEqualTo(statementCountBeforeCall);
	}

	@Test(description = "Same for `findAllHeadersByType()`")
	public void shouldIssueNoSqlWhenFindingAllHeadersByTypeWithWarmModelCache() {
		// Given: a document model exists, and both the model ids cache and every document model's
		// own read cache are warm
		modelsFunctions.createModels(BUSINESS_PARTNER_LTD_MODEL_PATH);
		modelIdsCache.idsByType(DOCUMENT_MODEL_TYPE).forEach(genericModelReadRepository::readModel);
		Mockito.reset(modelHeaderJpaRepositorySpy);
		long statementCountBeforeCall = hibernateStatistics().getPrepareStatementCount();

		// When
		Collection<Header> headers = modelService.findAllHeadersByType(DOCUMENT_MODEL_TYPE);

		// Then
		assertThat(headers).isNotEmpty();
		Mockito.verifyNoInteractions(modelHeaderJpaRepositorySpy);
		assertThat(hibernateStatistics().getPrepareStatementCount())
			.as("No SQL statement must be prepared when the model cache is warm")
			.isEqualTo(statementCountBeforeCall);
	}

	@Test(description = "With a warm model ids cache, `existsVerified()` issues zero SQL")
	public void shouldIssueNoSqlWhenCheckingExistenceWithWarmModelIdsCache() {
		// Given: a model exists, and the model ids cache is warm -- through the injected proxy, not
		// a same-class call, so the warm-up actually goes through the `@Cacheable` interceptor
		modelsFunctions.createModels(BUSINESS_PARTNER_SUPER_DOCUMENT_MODEL_PATH);
		String modelId = modelIdsCache.allIds().stream().findFirst().orElseThrow();
		Mockito.reset(modelHeaderJpaRepositorySpy);
		long statementCountBeforeCall = hibernateStatistics().getPrepareStatementCount();

		// When
		boolean exists = modelExistenceVerifier.existsVerified(modelId);

		// Then
		assertThat(exists).isTrue();
		Mockito.verifyNoInteractions(modelHeaderJpaRepositorySpy);
		assertThat(hibernateStatistics().getPrepareStatementCount())
			.as("No SQL statement must be prepared when the model ids cache is warm")
			.isEqualTo(statementCountBeforeCall);
	}

	@Test(description = "With a warm model ids cache, an id absent from it costs exactly one indexed database check")
	public void shouldCheckExistenceOnceWhenIdIsNotInWarmModelIdsCache() {
		// Given: the model ids cache is warm (possibly empty), but the id under test is not in it
		modelIdsCache.allIds();
		Mockito.reset(modelHeaderJpaRepositorySpy);
		String unknownModelId = "does-not-exist-" + System.nanoTime();

		// When
		boolean exists = modelExistenceVerifier.existsVerified(unknownModelId);

		// Then: a single `existsById` check, never the full `id, model_type` projection
		assertThat(exists).isFalse();
		Mockito.verify(modelHeaderJpaRepositorySpy, Mockito.times(1)).existsById(unknownModelId);
		Mockito.verify(modelHeaderJpaRepositorySpy, Mockito.never()).findAllIdsAndTypes();
	}

	@Test(description = "Under `no_cache` the count is bounded by `2N + 1` — accepted degradation, "
		+ "asserted as bounded and correct, not as zero")
	public void shouldBoundQueryCountByTwiceModelCountWhenNoCacheProfileIsActive() {
		// Given: a dedicated application context with the `no_cache` profile active. Caching -- and
		// therefore the model ids cache -- is disabled for the whole context, so this scenario cannot
		// be reproduced inside this class's own, cache-enabled Spring context; it needs its own.
		EmbeddedPostgresInitializer postgresInitializer = new EmbeddedPostgresInitializer();
		SecurityContext originalSecurityContext = SecurityContextHolder.getContext();
		try (ConfigurableApplicationContext noCacheContext = new SpringApplicationBuilder(InitialITConfiguration.class)
			.web(WebApplicationType.NONE)
			.profiles("dataservices-no_cache")
			.initializers(postgresInitializer)
			.properties("spring.datasources.dataservices.jpa.properties.hibernate.generate_statistics=true", "spring.cache.type=none")
			.run()) {

			UserDetailsService noCacheUserDetailsService = noCacheContext.getBean(UserDetailsService.class);
			UaaTestHelper.setCurrentUserName(noCacheUserDetailsService.loadUserByUsername("test"));

			ModelsFunctions noCacheModelsFunctions = noCacheContext.getBean(ModelsFunctions.class);
			ModelService noCacheModelService = noCacheContext.getBean(ModelService.class);
			EntityManagerFactory noCacheEntityManagerFactory = noCacheContext.getBean("dsEntityManagerFactory", EntityManagerFactory.class);
			Statistics statistics = noCacheEntityManagerFactory.unwrap(SessionFactory.class).getStatistics();

			// When: N document models are created, then listed
			noCacheModelsFunctions.createModels(CONTRACT_DOCUMENT_MODEL_PATH, COINSURED_ADDITIONAL_PARTNER_DOCUMENT_MODEL_PATH);
			long modelCount = noCacheModelService.findAllHeaders().size();
			statistics.clear();

			Collection<Header> headers = noCacheModelService.findAllHeaders();

			// Then: the result is still correct, and the query count stays bounded by 2N (one header
			// query plus one content query per model) plus one, for the flat id/type projection that
			// `allIds()` always re-issues with no cache to serve from -- the accepted `no_cache`
			// degradation is a pass condition, not a failure. The lower bound guards against the
			// profile silently re-enabling caching, which would make this test pass vacuously.
			assertThat(headers).hasSize((int) modelCount);
			assertThat(statistics.getPrepareStatementCount())
				.as("Under no_cache, findAllHeaders() must issue SQL, bounded by 2N + 1 statements")
				.isGreaterThan(0)
				.isLessThanOrEqualTo(2 * modelCount + 1);
		} finally {
			SecurityContextHolder.setContext(originalSecurityContext);
			postgresInitializer.cleanup();
		}
	}

	private Statistics hibernateStatistics() {
		return dsEntityManagerFactory.unwrap(SessionFactory.class).getStatistics();
	}
}
