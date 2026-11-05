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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.infinispan.commons.marshall.JavaSerializationMarshaller;
import org.infinispan.configuration.cache.CacheMode;
import org.infinispan.configuration.cache.ConfigurationBuilder;
import org.infinispan.configuration.global.GlobalConfigurationBuilder;
import org.infinispan.configuration.parsing.ConfigurationBuilderHolder;
import org.infinispan.configuration.parsing.ParserRegistry;
import org.infinispan.manager.DefaultCacheManager;
import org.infinispan.manager.EmbeddedCacheManager;
import org.infinispan.spring.embedded.provider.SpringEmbeddedCacheManager;
import org.infinispan.spring.starter.embedded.InfinispanEmbeddedAutoConfiguration;
import org.infinispan.spring.starter.embedded.InfinispanGlobalConfigurationCustomizer;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import lombok.extern.slf4j.Slf4j;

/**
 * Infinispan cache configuration for DataServices.
 *
 * Activates the Infinispan embedded cache manager when `spring.cache.type=infinispan`.
 * In a full Spring Boot application context the Infinispan starter's
 * {@link InfinispanEmbeddedAutoConfiguration} creates the {@link EmbeddedCacheManager} from
 * the deployment XML configured via `infinispan.embedded.configXml`.
 * This class runs after that auto-configuration, applies cache definitions from the appropriate
 * caches XML, and exposes a {@link SpringEmbeddedCacheManager} bean named `cacheManager`
 * that integrates Infinispan with Spring Cache.
 *
 * Two deployment XMLs are shipped:
 *
 * - `infinispan.xml` (default) — clustered, JGroups TCP transport with DNS_PING discovery.
 * - `infinispan-local.xml` — no `++<transport>++` element, hence no JGroups transport,
 * no failure-detection socket and no diagnostics channel. Intended for single-node
 * deployments, local development and applications that embed Data Services.
 * Opt in via the `dataservices-local_cache` profile or by setting
 * `infinispan.embedded.configXml=infinispan-local.xml` explicitly.
 *
 * Cache definitions (names, TTL, maxCount, cache mode) are kept separate from the deployment
 * configuration, in two files:
 *
 * - `infinispan-internal-ds-caches.xml` — internal, not meant to be overridden. Holds the Data
 * Services caches and the UAA-owned caches, and acts as the fallback.
 * - `infinispan-caches.xml` — project-facing. A cache declared here replaces the one of the same
 * name in the internal file; every cache not declared here comes from the internal file.
 *
 * The cache mode is resolved as follows:
 *
 * - clustered manager (`isClustered() == true`): the mode declared per cache in the XML is used,
 * `INVALIDATION_SYNC` for every cache shipped with Data Services.
 * - local manager (`isClustered() == false`): every cache is forced to `LOCAL` — in-process only,
 * no JGroups. What integration tests without network transport use.
 *
 * When only this class is loaded (e.g. in unit tests with `ApplicationContextRunner`)
 * and no {@link EmbeddedCacheManager} is present, an in-memory {@link DefaultCacheManager} is
 * created as a fallback via the {@link #infinispanEmbeddedCacheManager} bean.
 *
 * When the `no_cache` profile is active, `application-dataservices-no_cache.properties`
 * sets `spring.cache.type=none`, which disables this configuration class entirely.
 * No Infinispan beans are created in that case.
 *
 * @see SpringEmbeddedCacheManager
 * @see InfinispanEmbeddedAutoConfiguration
 */
@Slf4j
@Configuration
@ConditionalOnProperty(name = "spring.cache.type", havingValue = "infinispan")
@AutoConfigureAfter(InfinispanEmbeddedAutoConfiguration.class)
public class InfinispanCacheConfiguration {

	static final String CACHES_CONFIG_XML = "infinispan-caches.xml";
	static final String INTERNAL_CACHES_CONFIG_XML = "infinispan-internal-ds-caches.xml";

	/**
	 * Deserialization allow list of the caches shipped by Data Services; projects add their own entries.
	 *
	 * TODO A12S-7240: let every classpath contributor supply its own allow list, so that Data Services
	 * no longer hard-codes entries for types it does not own and a project does not need Java code to
	 * extend the list.
	 */
	static final List<String> SERIALIZATION_ALLOW_LIST_REGEXPS = List.of(
		"java\\.util\\..*",
		"java\\.lang\\..*",
		"com\\.mgmtp\\.a12\\.uaa\\..*",
		"org\\.springframework\\.security\\.saml2\\..*");

	/**
	 * Creates a fallback {@link EmbeddedCacheManager} when none is provided by the Infinispan
	 * Spring Boot starter. This bean is only created when no {@link EmbeddedCacheManager} is
	 * already present in the context (e.g. in unit tests that load only this configuration class).
	 *
	 * If `infinispan.embedded.configXml` is set to a non-empty value, the manager is
	 * bootstrapped from that XML file (resolved as a classpath resource). Otherwise, an
	 * in-memory manager with default global configuration is used.
	 *
	 * @param configXml the classpath location of the deployment XML, empty string if not set
	 * @return the started embedded cache manager (stopped on context close via `destroyMethod`)
	 * @throws IOException if the XML file cannot be read
	 */
	@Bean(destroyMethod = "stop")
	@ConditionalOnMissingBean(EmbeddedCacheManager.class)
	public EmbeddedCacheManager infinispanEmbeddedCacheManager(@Value("${infinispan.embedded.configXml:}") String configXml) throws IOException {
		return isCmlConfigAvailable(configXml)
			? prepareXmlConfigCacheManager(configXml)
			: prepareDefaultConfigCacheManager();
	}

	private static boolean isCmlConfigAvailable(String configXml) {
		return configXml != null && !configXml.isEmpty();
	}

	private static @NonNull DefaultCacheManager prepareXmlConfigCacheManager(String configXml) throws IOException {
		ConfigurationBuilderHolder holder = new ParserRegistry().parseFile(configXml);
		GlobalConfigurationBuilder globalConfigurationBuilder = holder.getGlobalConfigurationBuilder();
		if (globalConfigurationBuilder.serialization().getMarshaller() == null) {
			globalConfigurationBuilder.serialization().marshaller(new JavaSerializationMarshaller());
		}
		allowRequiredSerializationClasses(globalConfigurationBuilder);
		log.debug("Infinispan EmbeddedCacheManager created from config: {}", configXml);
		return new DefaultCacheManager(holder);
	}

	private static @NonNull DefaultCacheManager prepareDefaultConfigCacheManager() {
		GlobalConfigurationBuilder globalConfigurationBuilder = new GlobalConfigurationBuilder();
		globalConfigurationBuilder.serialization().marshaller(new JavaSerializationMarshaller());
		allowRequiredSerializationClasses(globalConfigurationBuilder);
		log.debug("Infinispan EmbeddedCacheManager created with default (in-memory) configuration");
		return new DefaultCacheManager(globalConfigurationBuilder.build());
	}

	/**
	 * Creates the {@link SpringEmbeddedCacheManager} bean that integrates Infinispan with
	 * Spring Cache. Named `cacheManager` to align with the Spring Cache convention.
	 *
	 * Before wrapping the manager, applies all named cache definitions from
	 * `infinispan-caches.xml` via {@link EmbeddedCacheManager#defineConfiguration}.
	 *
	 * @param embeddedCacheManager the Infinispan embedded cache manager
	 * @return the Spring Cache-compatible cache manager
	 * @throws IOException if `infinispan-caches.xml` cannot be read
	 */
	@Bean("cacheManager")
	public SpringEmbeddedCacheManager cacheManager(EmbeddedCacheManager embeddedCacheManager) throws IOException {
		defineCaches(embeddedCacheManager, INTERNAL_CACHES_CONFIG_XML, CACHES_CONFIG_XML);
		return new SpringEmbeddedCacheManager(embeddedCacheManager);
	}

	/**
	 * Defines the caches of both caches XMLs on the given manager. A cache declared in `cachesXml`
	 * replaces the one of the same name in `internalCachesXml`, which supplies every remaining cache
	 * as a fallback.
	 *
	 * The cache mode declared per cache is kept when the manager has a JGroups transport; without
	 * transport every cache is forced to `LOCAL`, since Infinispan rejects a clustered cache on a
	 * transport-less manager (ISPN000343).
	 *
	 * @param embeddedCacheManager the Infinispan embedded cache manager
	 * @param internalCachesXml the classpath location of the internal caches XML
	 * @param cachesXml the classpath location of the project-facing caches XML
	 * @throws IOException if either caches XML cannot be read
	 */
	static void defineCaches(EmbeddedCacheManager embeddedCacheManager, String internalCachesXml, String cachesXml) throws IOException {
		boolean clustered = embeddedCacheManager.getCacheManagerConfiguration().isClustered();

		Map<String, ConfigurationBuilder> infinispanRegionBuilders = new LinkedHashMap<>(parseCaches(internalCachesXml));
		infinispanRegionBuilders.putAll(parseCaches(cachesXml));

		infinispanRegionBuilders.forEach((name, builder) -> {
			if (!clustered) {
				builder.clustering().cacheMode(CacheMode.LOCAL);
			}
			embeddedCacheManager.defineConfiguration(name, builder.build());
		});

		if (clustered) {
			log.info("Infinispan cache modes applied from {} and {} — JGroups transport active, cache eviction is propagated across nodes. "
				+ "Single-node setups should activate the 'dataservices-local_cache' profile so that no cluster socket is opened",
				internalCachesXml, cachesXml);
		} else {
			log.info("Local mode enforced, all caches are converted to local");
		}
	}

	private static Map<String, ConfigurationBuilder> parseCaches(String cachesXml) throws IOException {
		return new ParserRegistry().parseFile(cachesXml).getNamedConfigurationBuilders();
	}

	/**
	 * Contributes the deserialization allow list for the types that Data Services and UAA put into
	 * replicating caches. Without it a replicated or distributed cache fails on the first cross-node
	 * write with `ISPN000936: Class '...' blocked by deserialization allow list`.
	 *
	 * The starter parses the deployment XML first and applies every
	 * {@link InfinispanGlobalConfigurationCustomizer} bean of the context afterwards, and allow list
	 * entries accumulate. An allow list declared in the deployment XML therefore survives, and a
	 * project extends the list with a customizer bean of its own — it must not repeat the entries
	 * added here:
	 *
	 * ```
	 * &#64;Bean
	 * InfinispanGlobalConfigurationCustomizer myProjectSerializationCustomizer() {
	 * 	return builder -> builder.serialization().allowList().addRegexp("com.example.myproject.*");
	 * }
	 * ```
	 *
	 * The allow list can also be extended from outside the application through the Infinispan system
	 * properties `infinispan.deserialization.allowlist.regexps` and
	 * `infinispan.deserialization.allowlist.classes`.
	 *
	 * The marshaller is not set here: the starter already installs a
	 * {@link JavaSerializationMarshaller} when the deployment XML configures none.
	 *
	 * TODO A12S-7240: let every classpath contributor supply its own allow list instead.
	 *
	 * @return the customizer applied to the global configuration before the cache manager is built
	 */
	@Bean
	public InfinispanGlobalConfigurationCustomizer dataServicesSerializationCustomizer() {
		return InfinispanCacheConfiguration::allowRequiredSerializationClasses;
	}

	private static void allowRequiredSerializationClasses(GlobalConfigurationBuilder builder) {
		SERIALIZATION_ALLOW_LIST_REGEXPS.forEach(regexp -> builder.serialization().allowList().addRegexp(regexp));
	}
}
