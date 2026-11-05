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
package com.mgmtp.a12.dataservices.relationship;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import org.mockito.Mockito;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.autoconfigure.DataServicesCoreAutoconfiguration;
import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;
import com.mgmtp.a12.dataservices.model.persistence.IModelLoader;
import com.mgmtp.a12.dataservices.relationship.internal.ranks.AggregatedLinkOrderRepository;
import com.mgmtp.a12.dataservices.relationship.internal.ranks.DefaultLinkOrderRepository;
import com.mgmtp.a12.dataservices.relationship.internal.ranks.DefaultRelationshipRankService;
import com.mgmtp.a12.dataservices.relationship.model.RelationshipModel;
import com.mgmtp.a12.dataservices.relationship.persistence.RelationshipLinkRepository;
import com.mgmtp.a12.dataservices.relationship.rank.LinkOrderRepository;
import com.mgmtp.a12.dataservices.relationship.rank.RelationshipRankService;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for the extension point that makes relational persistence of relationship links possible:
 * the `@Order` precedence of the `LinkOrderRepository` list a project contributes to. The rank and link services
 * themselves are published under their interface types for usage only — they are not replaceable.
 *
 * The context tests use `ApplicationContextRunner` over a configuration that mirrors the relevant part of
 * `DataServicesCoreAutoconfiguration`, so they stay fast and need neither a server nor a database. Because a mirror
 * can drift from the original, `shouldDeclareExtensionPointAnnotationsOnAutoconfiguration()` asserts the annotations
 * on the production bean methods themselves.
 */
public class RelationshipRankExtensionPointsIT {

	private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
		.withConfiguration(AutoConfigurations.of(MirroredRankAutoconfiguration.class))
		.withUserConfiguration(MockDependenciesConfiguration.class);

	@Test(description = "Should register the DS rank service under its interface type")
	public void shouldRegisterRankServiceUnderInterfaceType() {
		contextRunner.run(ctx -> {
			assertThat(ctx).hasSingleBean(RelationshipRankService.class);
			assertThat(ctx.getBean(RelationshipRankService.class)).isInstanceOf(DefaultRelationshipRankService.class);
		});
	}

	@Test(description = "Should register the DS link service under its interface type")
	public void shouldRegisterLinkServiceUnderInterfaceType() {
		contextRunner.run(ctx -> assertThat(ctx).hasSingleBean(RelationshipLinkService.class));
	}

	@Test(description = "Should register the DS link order repository as the only one when no project repository is present")
	public void shouldRegisterOnlyDataServicesLinkOrderRepositoryWhenNoCustomRepositoryPresent() {
		contextRunner.run(ctx -> assertThat(ctx.getBean(RecordedRepositories.class).repositories())
			.singleElement()
			.isInstanceOf(DefaultLinkOrderRepository.class));
	}

	@Test(description = "Should inject a project link order repository ahead of the DS default, following @Order precedence")
	public void shouldInjectCustomLinkOrderRepositoryBeforeDataServicesDefault() {
		contextRunner
			.withUserConfiguration(CustomLinkOrderRepositoryConfiguration.class)
			.run(ctx -> {
				List<LinkOrderRepository> repositories = ctx.getBean(RecordedRepositories.class).repositories();
				assertThat(repositories).hasSize(2);
				assertThat(repositories.get(0))
					.isSameAs(ctx.getBean(CustomLinkOrderRepositoryConfiguration.CUSTOM_BEAN_NAME, LinkOrderRepository.class));
				assertThat(repositories.get(1)).isInstanceOf(DefaultLinkOrderRepository.class);
			});
	}

	@Test(description = "Should declare the extension point annotations on the production autoconfiguration itself")
	public void shouldDeclareExtensionPointAnnotationsOnAutoconfiguration() throws NoSuchMethodException {
		Method linkService = findBeanMethod("relationshipLinkService");
		assertThat(linkService.getAnnotation(ConditionalOnMissingBean.class)).isNull();
		assertThat(linkService.getReturnType()).isEqualTo(RelationshipLinkService.class);

		Method rankService = findBeanMethod("relationshipRankService");
		assertThat(rankService.getAnnotation(ConditionalOnMissingBean.class)).isNull();
		assertThat(rankService.getReturnType()).isEqualTo(RelationshipRankService.class);

		Method linkOrderRepository = findBeanMethod("dataServicesLinkOrderRepository");
		assertThat(linkOrderRepository.getAnnotation(Order.class)).isNotNull();
		assertThat(linkOrderRepository.getAnnotation(Order.class).value()).isEqualTo(Ordered.LOWEST_PRECEDENCE);
		assertThat(linkOrderRepository.getReturnType()).isEqualTo(LinkOrderRepository.class);

		assertThat(findBeanMethod("aggregatedLinkOrderRepository").getReturnType()).isEqualTo(AggregatedLinkOrderRepository.class);
	}

	@Test(description = "Should keep the aggregator out of the LinkOrderRepository hierarchy so it can never route to itself")
	public void shouldKeepAggregatorOutOfLinkOrderRepositoryHierarchy() {
		assertThat(LinkOrderRepository.class.isAssignableFrom(AggregatedLinkOrderRepository.class)).isFalse();
	}

	@Test(description = "Should not include the aggregator in the injected LinkOrderRepository list")
	public void shouldNotIncludeAggregatorInInjectedRepositoryList() {
		contextRunner.run(ctx -> {
			assertThat(ctx).hasSingleBean(AggregatedLinkOrderRepository.class);
			assertThat(ctx.getBean(RecordedRepositories.class).repositories())
				.noneMatch(AggregatedLinkOrderRepository.class::isInstance);
		});
	}

	private static Method findBeanMethod(String name) {
		return Arrays.stream(DataServicesCoreAutoconfiguration.class.getDeclaredMethods())
			.filter(method -> method.getName().equals(name))
			.findFirst()
			.orElseThrow(() -> new AssertionError(
				"Bean method [%s] not found on %s".formatted(name, DataServicesCoreAutoconfiguration.class.getName())));
	}

	/**
	 * Holds the `LinkOrderRepository` list exactly as Spring injected it, so a test can assert the precedence.
	 *
	 * @param repositories the injected repositories, in `@Order` precedence
	 */
	record RecordedRepositories(List<LinkOrderRepository> repositories) {}

	/**
	 * Mirrors the three relevant bean definitions of `DataServicesCoreAutoconfiguration`.
	 *
	 * Kept deliberately minimal: only the annotations under test and the dependencies needed to instantiate the
	 * beans. `shouldDeclareExtensionPointAnnotationsOnAutoconfiguration()` guards against drift from the original.
	 */
	@Configuration
	static class MirroredRankAutoconfiguration {

		@Order(Ordered.LOWEST_PRECEDENCE)
		@Bean public LinkOrderRepository dataServicesLinkOrderRepository(RelationshipLinkRepository relationshipLinkRepository) {
			return new DefaultLinkOrderRepository(relationshipLinkRepository);
		}

		@Bean public AggregatedLinkOrderRepository aggregatedLinkOrderRepository(List<LinkOrderRepository> linkOrderRepositories) {
			return new AggregatedLinkOrderRepository(linkOrderRepositories);
		}

		@Bean public RelationshipRankService relationshipRankService(
			AggregatedLinkOrderRepository aggregatedLinkOrderRepository,
			RelationshipLinkRepository relationshipLinkRepository,
			DataServicesCoreProperties dataServicesCoreProperties,
			IModelLoader<RelationshipModel> relationshipModelLoader
		) {
			return new DefaultRelationshipRankService(aggregatedLinkOrderRepository, relationshipLinkRepository,
				dataServicesCoreProperties, relationshipModelLoader);
		}

		@Bean public RelationshipLinkService relationshipLinkService() {
			return Mockito.mock(RelationshipLinkService.class);
		}

		@Bean public RecordedRepositories recordedRepositories(List<LinkOrderRepository> linkOrderRepositories) {
			return new RecordedRepositories(linkOrderRepositories);
		}
	}

	/**
	 * Provides mock implementations of the dependencies the mirrored beans require.
	 */
	@Configuration
	static class MockDependenciesConfiguration {

		@Bean public RelationshipLinkRepository relationshipLinkRepository() {
			return Mockito.mock(RelationshipLinkRepository.class);
		}

		@Bean public DataServicesCoreProperties dataServicesCoreProperties() {
			return new DataServicesCoreProperties();
		}

		@Bean public IModelLoader<RelationshipModel> relationshipModelLoader() {
			return Mockito.mock(IModelLoader.class);
		}
	}

	/**
	 * Simulates a project contributing its own `LinkOrderRepository` for the relationship links it stores itself.
	 *
	 * The Data Services repository sits at `Ordered.LOWEST_PRECEDENCE` and accepts every model, so a project
	 * repository must sort ahead of it to ever be consulted.
	 */
	@Configuration
	static class CustomLinkOrderRepositoryConfiguration {

		static final String CUSTOM_BEAN_NAME = "customLinkOrderRepository";

		@Order(Ordered.HIGHEST_PRECEDENCE)
		@Bean(CUSTOM_BEAN_NAME) public LinkOrderRepository customLinkOrderRepository() {
			return Mockito.mock(LinkOrderRepository.class);
		}
	}
}
