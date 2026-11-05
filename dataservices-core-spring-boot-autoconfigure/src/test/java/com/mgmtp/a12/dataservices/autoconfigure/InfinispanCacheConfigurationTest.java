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

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

import org.infinispan.configuration.cache.CacheMode;
import org.infinispan.configuration.cache.Configuration;
import org.infinispan.configuration.global.GlobalConfiguration;
import org.infinispan.configuration.global.GlobalConfigurationBuilder;
import org.infinispan.manager.EmbeddedCacheManager;
import org.infinispan.spring.embedded.provider.SpringEmbeddedCacheManager;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.ClassPathResource;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link InfinispanCacheConfiguration} bean creation, profile-based exclusion
 * and the network exposure of the shipped deployment configurations.
 */
public class InfinispanCacheConfigurationTest {

	private static final String CACHE_PROPERTIES = "dataservices-common_cache.properties";
	private static final String LOCAL_CACHE_PROFILE_PROPERTIES = "application-dataservices-local_cache.properties";
	private static final String CONFIG_XML_PROPERTY = "infinispan.embedded.configXml";
	private static final String DEFAULT_CONFIG_XML = "infinispan.xml";
	private static final String LOCAL_CONFIG_XML = "infinispan-local.xml";
	private static final String MODES_CACHES_XML = "infinispan-caches-modes-test.xml";
	private static final String OVERRIDE_CACHES_XML = "infinispan-caches-override-test.xml";
	private static final String INTERNAL_CACHES_XML = InfinispanCacheConfiguration.INTERNAL_CACHES_CONFIG_XML;

	private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
		.withConfiguration(AutoConfigurations.of(InfinispanCacheConfiguration.class));

	@Test(description = "Should create SpringEmbeddedCacheManager bean when no_cache profile is not active")
	public void shouldCreateSpringEmbeddedCacheManagerBean() {
		// Given: no_cache profile is not active (default context runner)

		// When / Then
		contextRunner
			.withPropertyValues("spring.cache.type=infinispan")
			.run(ctx -> assertThat(ctx).hasSingleBean(SpringEmbeddedCacheManager.class));
	}

	@Test(description = "Should not create Infinispan beans when no_cache profile is active")
	public void shouldNotCreateInfinispanBeansWhenNoCacheProfileIsActive() {
		// Given: no_cache profile is active

		// When / Then
		contextRunner
			.withPropertyValues("spring.cache.type=none", "spring.profiles.active=no_cache")
			.run(ctx -> {
				assertThat(ctx).doesNotHaveBean(SpringEmbeddedCacheManager.class);
				assertThat(ctx).doesNotHaveBean(EmbeddedCacheManager.class);
			});
	}

	@Test(description = "Should not start a JGroups transport with the transport-free deployment configuration")
	public void shouldNotStartJGroupsTransportWithLocalConfiguration() {
		// Given: the deployment XML selected by the dataservices-local_cache profile

		// When / Then
		contextRunner
			.withPropertyValues("spring.cache.type=infinispan", CONFIG_XML_PROPERTY + "=" + LOCAL_CONFIG_XML)
			.run(ctx -> {
				assertThat(ctx).hasNotFailed();
				EmbeddedCacheManager embeddedCacheManager = ctx.getBean(EmbeddedCacheManager.class);
				assertThat(embeddedCacheManager.getCacheManagerConfiguration().isClustered())
					.as("%s must run Infinispan in LOCAL mode, without any network socket", LOCAL_CONFIG_XML)
					.isFalse();
			});
	}

	@Test(description = "Should keep the clustered deployment configuration as the shipped default")
	public void shouldDeclareClusteredConfigurationAsDefault() throws IOException {
		// Given / When
		Properties cacheProperties = loadProperties(CACHE_PROPERTIES);

		// Then
		assertThat(cacheProperties.getProperty(CONFIG_XML_PROPERTY))
			.as("%s must keep the clustered configuration as default, so that existing deployments are unaffected", CACHE_PROPERTIES)
			.isEqualTo(DEFAULT_CONFIG_XML);
	}

	@Test(description = "Should select the transport-free deployment configuration in the local_cache profile")
	public void shouldSelectTransportFreeConfigurationInLocalCacheProfile() throws IOException {
		// Given / When
		Properties profileProperties = loadProperties(LOCAL_CACHE_PROFILE_PROPERTIES);

		// Then
		assertThat(profileProperties.getProperty(CONFIG_XML_PROPERTY))
			.as("%s must switch to the transport-free configuration; this is how single-node setups opt out of JGroups",
				LOCAL_CACHE_PROFILE_PROPERTIES)
			.isEqualTo(LOCAL_CONFIG_XML);
	}

	@Test(description = "Should keep the cache mode declared in the caches XML when the cache manager has transport")
	public void shouldKeepDeclaredCacheModeWhenCacheManagerIsClustered() throws IOException {
		// Given
		EmbeddedCacheManager embeddedCacheManager = mock(EmbeddedCacheManager.class);
		when(embeddedCacheManager.getCacheManagerConfiguration())
			.thenReturn(new GlobalConfigurationBuilder().clusteredDefault().build());

		// When
		InfinispanCacheConfiguration.defineCaches(embeddedCacheManager, INTERNAL_CACHES_XML, MODES_CACHES_XML);

		// Then
		ArgumentCaptor<Configuration> definedConfiguration = ArgumentCaptor.forClass(Configuration.class);
		verify(embeddedCacheManager).defineConfiguration(eq("replicatedTestCache"), definedConfiguration.capture());
		assertThat(definedConfiguration.getValue().clustering().cacheMode())
			.as("the cache mode declared in %s must survive to the cache manager", MODES_CACHES_XML)
			.isEqualTo(CacheMode.REPL_SYNC);
	}

	@Test(description = "Should let infinispan-caches.xml override a cache of the internal caches XML")
	public void shouldLetProjectCachesXmlOverrideInternalCachesXml() throws IOException {
		// Given
		EmbeddedCacheManager embeddedCacheManager = mock(EmbeddedCacheManager.class);
		when(embeddedCacheManager.getCacheManagerConfiguration())
			.thenReturn(new GlobalConfigurationBuilder().clusteredDefault().build());

		// When
		InfinispanCacheConfiguration.defineCaches(embeddedCacheManager, INTERNAL_CACHES_XML, OVERRIDE_CACHES_XML);

		// Then: the overriding declaration wins
		ArgumentCaptor<Configuration> definedConfiguration = ArgumentCaptor.forClass(Configuration.class);
		verify(embeddedCacheManager).defineConfiguration(eq("tokenCache"), definedConfiguration.capture());
		assertThat(definedConfiguration.getValue().expiration().lifespan())
			.as("%s must take precedence over %s for a cache of the same name", OVERRIDE_CACHES_XML, INTERNAL_CACHES_XML)
			.isEqualTo(1234L);

		// Then: a cache only present in the internal file is still defined
		verify(embeddedCacheManager).defineConfiguration(eq("codeChallengeCache"), any(Configuration.class));
	}

	@Test(description = "Should contribute the serialization allow list and leave it extensible by further customizers")
	public void shouldContributeExtensibleSerializationAllowList() {
		// Given
		GlobalConfigurationBuilder globalConfigurationBuilder = new GlobalConfigurationBuilder();

		// When: the Infinispan starter applies the Data Services customizer, then a project's own
		new InfinispanCacheConfiguration().dataServicesSerializationCustomizer().customize(globalConfigurationBuilder);
		globalConfigurationBuilder.serialization().allowList().addRegexp("com.example.myproject.*");

		// Then
		GlobalConfiguration globalConfiguration = globalConfigurationBuilder.build();
		assertThat(globalConfiguration.serialization().allowList().getRegexps())
			.as("a project must be able to add entries without repeating the Data Services ones")
			.containsAll(InfinispanCacheConfiguration.SERIALIZATION_ALLOW_LIST_REGEXPS)
			.contains("com.example.myproject.*");
	}

	private static Properties loadProperties(String location) throws IOException {
		Properties properties = new Properties();
		try (InputStream in = new ClassPathResource(location).getInputStream()) {
			properties.load(in);
		}
		return properties;
	}
}
