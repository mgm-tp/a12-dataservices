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

import java.util.List;
import java.util.Locale;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.PropertySource;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.core.context.SecurityContextHolder;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.mgmtp.a12.dataservices.autoconfigure.kernel.internal.KernelPropertiesTransientFieldsBridge;
import com.mgmtp.a12.dataservices.cdd.internal.CddSkeletonFactory;
import com.mgmtp.a12.dataservices.client.rpc.RequestBuilderFactory;
import com.mgmtp.a12.dataservices.common.anonymizing.Anonymizer;
import com.mgmtp.a12.dataservices.common.anonymizing.RuntimeSwitchingAnonymizer;
import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;
import com.mgmtp.a12.dataservices.configuration.ExposePropertiesToActuator;
import com.mgmtp.a12.dataservices.configuration.internal.ConfigurationPropertiesData;
import com.mgmtp.a12.dataservices.configuration.internal.MonitoredPropertiesData;
import com.mgmtp.a12.dataservices.configuration.internal.validation.validator.JsonRpcPropertiesValidator;
import com.mgmtp.a12.dataservices.document.IDataServicesDocumentMetadataExtractor;
import com.mgmtp.a12.dataservices.document.internal.DefaultDataServicesDocumentMetadataExtractor;
import com.mgmtp.a12.dataservices.document.internal.KernelDocumentSerializer;
import com.mgmtp.a12.dataservices.document.persistence.internal.AggregatedDocumentRepository;
import com.mgmtp.a12.dataservices.document.persistence.internal.DefaultDocumentService;
import com.mgmtp.a12.dataservices.document.support.DocumentSupport;
import com.mgmtp.a12.dataservices.initialization.internal.ModelImportConfiguration;
import com.mgmtp.a12.dataservices.kernel.configuration.KernelConfiguration;
import com.mgmtp.a12.dataservices.model.document.IValidationCodeProvider;
import com.mgmtp.a12.dataservices.model.document.internal.ValidationCodeGenerator;
import com.mgmtp.a12.dataservices.model.internal.DataServicesDocumentDynamicServiceConfig;
import com.mgmtp.a12.dataservices.model.internal.DataServicesDocumentModelServiceFactory;
import com.mgmtp.a12.dataservices.model.internal.DataServicesModelCodeCache;
import com.mgmtp.a12.dataservices.model.internal.DefaultModelTypeService;
import com.mgmtp.a12.dataservices.model.persistence.IModelLoader;
import com.mgmtp.a12.dataservices.model.relationship.persistence.RelationshipModelLoader;
import com.mgmtp.a12.dataservices.query.internal.marshalling.QuerySubtypeProvider;
import com.mgmtp.a12.dataservices.relationship.internal.DefaultRelationshipValidationSupport;
import com.mgmtp.a12.dataservices.utils.internal.GenericUtils;
import com.mgmtp.a12.dataservices.relationship.factory.RelationshipLinkFactory;
import com.mgmtp.a12.dataservices.relationship.RelationshipLinkService;
import com.mgmtp.a12.dataservices.relationship.internal.DefaultRelationshipLinkFactory;
import com.mgmtp.a12.dataservices.relationship.internal.DefaultRelationshipLinkService;
import com.mgmtp.a12.dataservices.relationship.internal.DocumentDeletionListener;
import com.mgmtp.a12.dataservices.relationship.internal.ranks.AggregatedLinkOrderRepository;
import com.mgmtp.a12.dataservices.relationship.internal.ranks.DefaultLinkOrderRepository;
import com.mgmtp.a12.dataservices.relationship.internal.ranks.DefaultRelationshipRankService;
import com.mgmtp.a12.dataservices.relationship.rank.LinkOrderRepository;
import com.mgmtp.a12.dataservices.relationship.rank.RelationshipRankService;
import com.mgmtp.a12.dataservices.relationship.model.RelationshipModel;
import com.mgmtp.a12.dataservices.relationship.model.RelationshipModelSerializer;
import com.mgmtp.a12.dataservices.relationship.model.internal.DefaultRelationshipModelSerializer;
import com.mgmtp.a12.dataservices.relationship.persistence.RelationshipLinkRepository;
import com.mgmtp.a12.dataservices.relationship.persistence.internal.jpa.repository.RelationshipLinkJpaRepository;
import com.mgmtp.a12.dataservices.relationship.validation.RelationshipValidationSupport;
import com.mgmtp.a12.dataservices.rpc.internal.marshalling.DataServicesJacksonModule;
import com.mgmtp.a12.dataservices.state.VersionInfo;
import com.mgmtp.a12.kernel.md.document.apiV2.immutable.DocumentV2;
import com.mgmtp.a12.kernel.md.facade.DocumentModelServiceFactory;
import com.mgmtp.a12.kernel.md.model.a12internal.services.DocumentModelService;
import com.mgmtp.a12.kernel.md.model.api.IDocumentModel;
import com.mgmtp.a12.kernel.md.model.api.services.IDocumentModelService;
import com.mgmtp.a12.kernel.md.model.api.services.IValidationCodeGeneratorConfig;
import com.mgmtp.a12.kernel.md.rt.api.IDocumentServiceConfig;
import com.mgmtp.a12.model.header.DefaultHeaderParser;
import com.mgmtp.a12.model.header.HeaderParser;
import com.mgmtp.a12.model.serialization.DefaultJsonSerializationFactory;
import com.mgmtp.a12.model.serialization.DefaultXmlModelTypeIdentifier;
import com.mgmtp.a12.model.serialization.DefaultXmlSerializerFactory;
import com.mgmtp.a12.model.serialization.JsonSerializationFactory;
import com.mgmtp.a12.model.serialization.ModelTypeIdentifier;
import com.mgmtp.a12.model.serialization.XmlSerializerFactory;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.module.SimpleModule;

/**
 * Core autoconfiguration for the DataServices module.
 *
 * Registers core factories and services for document models, serialization, anonymization,
 * relationship handling, Jackson customization, and auxiliary infrastructure beans.
 *
 * The inner {@link DocumentModelServiceFactoryConfiguration} member class is intentional: Spring
 * processes member classes before `@Import`-ed classes, so the DataServices-specific
 * {@link DocumentModelServiceFactory} is registered before {@link KernelConfiguration}'s
 * `@ConditionalOnMissingBean` default is evaluated, ensuring the caching subclass wins.
 */
@Import(KernelConfiguration.class)
@RequiredArgsConstructor
@PropertySource({ "classpath:dataservices-common_jpa.properties",
	"classpath:dataservices-common_quartz.properties", "classpath:dataservices-common_cache.properties",
	"classpath:dataservices-common_liquibase.properties", "classpath:services-version.properties" })
@EnableScheduling @EnableCaching
@Configuration public class DataServicesCoreAutoconfiguration {

	/**
	 * Registers the DataServices-specific {@link DocumentModelServiceFactory} as a member class so
	 * that it is processed before `@Import`-ed {@link KernelConfiguration}, causing the kernel's
	 * `@ConditionalOnMissingBean` default to back off in favour of this caching subclass.
	 */
	@Configuration
	static class DocumentModelServiceFactoryConfiguration {

		@ConditionalOnMissingBean
		@Bean
		public DocumentModelServiceFactory documentModelServiceFactory() {
			return new DataServicesDocumentModelServiceFactory();
		}
	}

	@Value("${groupId}")
	private String groupId;
	@Value("${artifactId}")
	private String artifactId;

	@Value("${a12DataservicesVersion}")
	private String a12DataservicesVersion;

	@Value("${a12ClassicVersion}")
	private String a12ClassicVersion;

	static {
		SecurityContextHolder.setStrategyName(SecurityContextHolder.MODE_INHERITABLETHREADLOCAL);
	}

	@ExposePropertiesToActuator
	@ConfigurationProperties(DataServicesCoreProperties.PROPERTIES_PREFIX)
	@Bean DataServicesCoreProperties dataServicesCoreProperties() {
		return new DataServicesCoreProperties();
	}

	@Bean ConfigurationPropertiesData configurationPropertiesData(ApplicationContext applicationContext) {
		return new ConfigurationPropertiesData(applicationContext);
	}

	@Bean MonitoredPropertiesData monitorPropertiesData(ApplicationContext applicationContext, ConfigurableEnvironment environment) {
		return new MonitoredPropertiesData(applicationContext, environment);
	}

	/**
	 * Provides a cache for generated DataServices model code.
	 *
	 * @return The {@link DataServicesModelCodeCache}.
	 */
	@ConditionalOnMissingBean
	@Bean public DataServicesModelCodeCache dataServicesModelCodeCache() {
		return new DataServicesModelCodeCache();
	}

	/**
	 * Provides dynamic document service configuration backed by the model code cache.
	 *
	 * @param modelCodeCache Cache storing generated model code.
	 * @return The {@link IDocumentServiceConfig}.
	 */
	@ConditionalOnMissingBean(IDocumentServiceConfig.class)
	@Bean public IDocumentServiceConfig dataServicesDocumentDynamicServiceConfig(DataServicesModelCodeCache modelCodeCache) {
		return new DataServicesDocumentDynamicServiceConfig(modelCodeCache);
	}

	/**
	 * Provides the validation code loader which generates validation code for models.
	 *
	 * @param iDocumentModelService Service exposing document models.
	 * @param validationCodeGeneratorConfig Configuration for code generation.
	 * @param documentModelLoader Loader for models from persistence.
	 * @return The {@link IValidationCodeProvider}.
	 */
	@ConditionalOnMissingBean(IValidationCodeProvider.class)
	@Bean public IValidationCodeProvider validationCodeLoader(IDocumentModelService iDocumentModelService,
		IValidationCodeGeneratorConfig validationCodeGeneratorConfig, IModelLoader<IDocumentModel> documentModelLoader) {
		return new ValidationCodeGenerator(iDocumentModelService, validationCodeGeneratorConfig, documentModelLoader);
	}

	/**
	 * Provides internal document model service implementation.
	 *
	 * @return The {@link DocumentModelService}.
	 */
	@Bean public DocumentModelService documentModelService() {
		return new DocumentModelService();
	}

	/**
	 * Provides the XML model type identifier.
	 *
	 * @return The {@link ModelTypeIdentifier}.
	 */
	// TODO A12S-6447: Remove if not used anymore
	@Bean public ModelTypeIdentifier xmlModelTypeIdentifier() {
		return new DefaultXmlModelTypeIdentifier();
	}

	/**
	 * Provides the XML serializer factory.
	 *
	 * @return The {@link XmlSerializerFactory}.
	 */
	@Bean public XmlSerializerFactory xmlSerializerFactory() {
		return new DefaultXmlSerializerFactory();
	}

	/**
	 * Provides the JSON serializer factory.
	 *
	 * @return The {@link JsonSerializationFactory}.
	 */
	@Bean public JsonSerializationFactory jsonSerializerFactory() {
		return new DefaultJsonSerializationFactory();
	}

	/**
	 * Provides an anonymizer that can be switched at runtime based on properties.
	 *
	 * @param coreProperties Core properties controlling anonymization.
	 * @return The {@link Anonymizer}.
	 */
	@Bean public Anonymizer anonymizer(DataServicesCoreProperties coreProperties) {
		return new RuntimeSwitchingAnonymizer(coreProperties.getLogging().getAnonymization().isEnabled());
	}

	/**
	 * Exposes version information for the DataServices module.
	 *
	 * @return The {@link VersionInfo}.
	 */
	@Bean public VersionInfo versionInfo() {
		return new VersionInfo(groupId, artifactId, a12DataservicesVersion, a12ClassicVersion);
	}

	/**
	 * Provides the header parser used by DataServices.
	 *
	 * @return The {@link HeaderParser}.
	 */
	@Bean public HeaderParser headerParser() {
		return new DefaultHeaderParser();
	}

	/**
	 * Provides the {@link RelationshipModelSerializer} used to serialize and deserialize relationship models.
	 *
	 * @param objectMapper The Jackson {@link ObjectMapper} for JSON processing.
	 * @return The {@link RelationshipModelSerializer}.
	 */
	@ConditionalOnMissingBean
	@Bean public RelationshipModelSerializer relationshipModelSerializer(ObjectMapper objectMapper) {
		return new DefaultRelationshipModelSerializer(objectMapper);
	}

	/**
	 * Scans the application classpath for classes annotated with `@QueryOperator` and
	 * `@QueryAggregationFunction` and exposes them as a {@link QuerySubtypeProvider} bean.
	 *
	 * @param applicationContext Spring application context used to derive the scan scope.
	 * @return the provider; never null.
	 */
	@Bean
	public QuerySubtypeProvider querySubtypeProvider(ApplicationContext applicationContext) {
		return new QuerySubtypeProvider(GenericUtils.getApplicationReflections(applicationContext));
	}

	/**
	 * Provides the Jackson module that registers DataServices-specific serializers, deserializers,
	 * and subtypes for query operators and aggregation functions.
	 *
	 * @param querySubtypeProvider provider of discovered query operator and aggregation function subtypes.
	 * @return The {@link DataServicesJacksonModule}.
	 */
	@ConditionalOnMissingBean
	@Bean
	public DataServicesJacksonModule dataServicesJacksonModule(QuerySubtypeProvider querySubtypeProvider) {
		return new DataServicesJacksonModule(querySubtypeProvider.getSubtypes());
	}

	/**
	 * Customizes the Jackson {@link tools.jackson.databind.ObjectMapper} for DataServices.
	 *
	 * Configures field-based serialization (ignoring getters/setters/constructors) so that
	 * Lombok-generated classes with `@Builder` and `@NonNull` fields work correctly.
	 * Also enables propagation of the `transient` marker and registers DataServices modules.
	 *
	 * @param kernelDocumentSerializer Serializer for {@link com.mgmtp.a12.kernel.md.document.apiV2.immutable.DocumentV2}.
	 * @param dataServicesJacksonModule Module with DataServices serializers and subtypes.
	 * @return The customizer applied to the Jackson builder.
	 */
	@Bean
	public JsonMapperBuilderCustomizer jackson3Customizer(
		KernelDocumentSerializer kernelDocumentSerializer,
		DataServicesJacksonModule dataServicesJacksonModule) {
		return builder -> {
			builder.enable(MapperFeature.PROPAGATE_TRANSIENT_MARKER)
				.changeDefaultVisibility(vc -> vc
					.withFieldVisibility(JsonAutoDetect.Visibility.PUBLIC_ONLY)
					.withGetterVisibility(JsonAutoDetect.Visibility.PUBLIC_ONLY)
					.withSetterVisibility(JsonAutoDetect.Visibility.PUBLIC_ONLY)
					.withCreatorVisibility(JsonAutoDetect.Visibility.NONE))
				.addModule(new SimpleModule().addSerializer(DocumentV2.class, kernelDocumentSerializer))
				.addModule(dataServicesJacksonModule);
		};
	}

	@Bean RequestBuilderFactory requestBuilderFactory(ObjectMapper objectMapper) {
		return new RequestBuilderFactory(objectMapper);
	}

	/**
	 * Provides model import configuration bound from core properties.
	 *
	 * @param coreProperties Core properties providing initialization import settings.
	 * @return The {@link ModelImportConfiguration}.
	 */
	@Bean public ModelImportConfiguration modelImportConfiguration(DataServicesCoreProperties coreProperties) {
		DataServicesCoreProperties.Initialization.Import.Model models = coreProperties.getInitialization().getImport().getModels();
		ModelImportConfiguration config = ModelImportConfiguration.builder()
			.overwriteDocumentModels(models.getOverwrite().getDocumentModels().isEnabled())
			.overwriteModelsDefault(models.getOverwrite().isEnabled())
			.paths(models.getPath())
			.modelTypes(models.getTypesToClear())
			.build();
		config.setOverwriteModels(models.getOverwrite().getModels());
		return config;
	}



	/**
	 * Provides the {@link RelationshipLinkService}.
	 *
	 * Exposed under its interface type so that callers — inside and outside Data Services — depend on
	 * {@link RelationshipLinkService} rather than on the implementation class.
	 *
	 * @param repository Repository for relationship links.
	 * @param relationshipLinkFactory Factory creating relationship links.
	 * @param modelLoader Loader for relationship models.
	 * @param documentSupport Support services for document handling.
	 * @param properties Core properties controlling relationship behavior.
	 * @param eventPublisher Publishes relationship events.
	 * @param defaultDocumentService Default document service.
	 * @param relationshipValidationSupport Validation support for relationship links.
	 * @return The {@link RelationshipLinkService}.
	 */
	@Bean public RelationshipLinkService relationshipLinkService(
		RelationshipLinkRepository repository,
		RelationshipLinkFactory relationshipLinkFactory,
		RelationshipModelLoader modelLoader,
		DocumentSupport documentSupport,
		DataServicesCoreProperties properties,
		ApplicationEventPublisher eventPublisher,
		DefaultDocumentService defaultDocumentService,
		RelationshipValidationSupport relationshipValidationSupport
	) {
		return new DefaultRelationshipLinkService(
			repository,
			relationshipLinkFactory,
			modelLoader,
			documentSupport,
			properties,
			eventPublisher,
			defaultDocumentService,
			relationshipValidationSupport);
	}

	/**
	 * Registers a listener that reacts to document deletion in order to update relationships.
	 *
	 * @param relationshipLinkService Service managing relationship links.
	 * @param relationshipLinkJpaRepository JPA repository for relationship links.
	 * @return The {@link DocumentDeletionListener}.
	 */
	@Bean public DocumentDeletionListener documentDeletionListener(RelationshipLinkService relationshipLinkService,
		RelationshipLinkJpaRepository relationshipLinkJpaRepository) {
		return new DocumentDeletionListener(relationshipLinkService, relationshipLinkJpaRepository, dataServicesCoreProperties());
	}

	/**
	 * Provides the {@link RelationshipLinkFactory}.
	 *
	 * @param relationshipRankService Service calculating relationship ranks.
	 * @param relationshipValidationSupport Support for relationship validation.
	 * @return The {@link RelationshipLinkFactory}.
	 */
	@Bean public RelationshipLinkFactory relationshipLinkFactory(
		RelationshipRankService relationshipRankService,
		RelationshipValidationSupport relationshipValidationSupport
	) {
		return new DefaultRelationshipLinkFactory(relationshipRankService, relationshipValidationSupport);
	}

	/**
	 * Provides the Data Services {@link LinkOrderRepository}, which reads the link order from the relationship link
	 * repository.
	 *
	 * Registered at the lowest precedence and accepting every relationship model, so that an implementation
	 * contributed by a project — which supports only the models it stores itself — is always consulted first.
	 *
	 * @param relationshipLinkRepository Repository for relationship links.
	 * @return The default {@link LinkOrderRepository}.
	 */
	@Order(Ordered.LOWEST_PRECEDENCE)
	@Bean public LinkOrderRepository dataServicesLinkOrderRepository(RelationshipLinkRepository relationshipLinkRepository) {
		return new DefaultLinkOrderRepository(relationshipLinkRepository);
	}

	/**
	 * Provides the routed view over all registered {@link LinkOrderRepository} implementations.
	 *
	 * Not a {@link LinkOrderRepository} itself, so it can be injected unambiguously alongside the implementations
	 * it routes to.
	 *
	 * @param linkOrderRepositories All registered link-order repositories, in `@Order` precedence.
	 * @return The {@link AggregatedLinkOrderRepository}.
	 */
	@Bean public AggregatedLinkOrderRepository aggregatedLinkOrderRepository(List<LinkOrderRepository> linkOrderRepositories) {
		return new AggregatedLinkOrderRepository(linkOrderRepositories);
	}

	/**
	 * Provides the {@link RelationshipRankService}.
	 *
	 * The ranking algorithm belongs to Data Services and is not meant to be replaced: a project that stores
	 * relationship links itself contributes a {@link LinkOrderRepository}, which is enough to have this service
	 * rank the links of that store.
	 *
	 * @param aggregatedLinkOrderRepository The routed view over all registered link-order repositories.
	 * @param relationshipLinkRepository Repository for relationship links, for the rank sequence only.
	 * @param dataServicesCoreProperties Configuration properties.
	 * @param relationshipModelLoader Loader for relationship models, used to inspect the `ordered` flag per role.
	 * @return The {@link RelationshipRankService}.
	 */
	@Bean public RelationshipRankService relationshipRankService(
		AggregatedLinkOrderRepository aggregatedLinkOrderRepository,
		RelationshipLinkRepository relationshipLinkRepository,
		DataServicesCoreProperties dataServicesCoreProperties,
		IModelLoader<RelationshipModel> relationshipModelLoader
	) {
		return new DefaultRelationshipRankService(aggregatedLinkOrderRepository, relationshipLinkRepository,
			dataServicesCoreProperties, relationshipModelLoader);
	}

	/**
	 * Provides support for relationship validation.
	 *
	 * Creates the default `RelationshipValidationSupport` bean only when no custom bean of this
	 * type is present in the application context. Customer projects may provide their own
	 * implementation to override the default validation behavior (for example, to skip validation
	 * during bulk import).
	 *
	 * @param modelLoader Loader for relationship models.
	 * @param aggregatedDocumentRepository Repository supporting aggregated documents.
	 * @param modelTypeService Service resolving model types.
	 * @return The {@link RelationshipValidationSupport}.
	 */
	@ConditionalOnMissingBean(RelationshipValidationSupport.class)
	@Bean public RelationshipValidationSupport relationshipValidationSupport(
		IModelLoader<RelationshipModel> modelLoader,
		AggregatedDocumentRepository aggregatedDocumentRepository,
		DefaultModelTypeService modelTypeService
	) {
		return new DefaultRelationshipValidationSupport(
			modelLoader, aggregatedDocumentRepository, modelTypeService);
	}

	/**
	 * Validator for JSON-RPC properties exposed as a static bean.
	 *
	 * @return The {@link JsonRpcPropertiesValidator}.
	 */
	@Bean(name = "jsonRpcPropertiesValidator")
	public static JsonRpcPropertiesValidator configurationPropertiesValidator() {
		return new JsonRpcPropertiesValidator();
	}

	/**
	 * Provides the {@link KernelPropertiesTransientFieldsBridge} that maps the deprecated
	 * `mgmtp.a12.dataservices.documents.persistTransientFields.enabled` to the new
	 * `mgmtp.a12.kernel.document.serialization.skipTransientFields.enabled` when the new key is not
	 * explicitly configured.
	 *
	 * @param coreProperties provider of the current {@link DataServicesCoreProperties}.
	 * @return the {@link KernelPropertiesTransientFieldsBridge}.
	 */
	@Bean
	public static KernelPropertiesTransientFieldsBridge kernelPropertiesTransientFieldsBridge(ObjectProvider<DataServicesCoreProperties> coreProperties) {
		return new KernelPropertiesTransientFieldsBridge(coreProperties::getObject);
	}

	@Bean Locale defautlLocale() {
		return Locale.US;
	}

	@ConditionalOnMissingBean
	@Bean IDataServicesDocumentMetadataExtractor iDataServicesDocumentMetadataExtractor() {
		return new DefaultDataServicesDocumentMetadataExtractor();
	}

	/**
	 * Provides a factory to build CDD skeletons based on relationship models and the link repository.
	 *
	 * @param relationshipModelLoader      Loader for {@link RelationshipModel}.
	 * @param relationshipLinkRepository   Repository for reading relationship links.
	 * @param dataServicesCoreProperties   Core configuration properties (used for page-size cap).
	 * @return The {@link CddSkeletonFactory}.
	 */
	@Bean public CddSkeletonFactory cddSkeletonFactory(IModelLoader<RelationshipModel> relationshipModelLoader,
		RelationshipLinkRepository relationshipLinkRepository,
		DataServicesCoreProperties dataServicesCoreProperties) {
		return new CddSkeletonFactory(relationshipLinkRepository, relationshipModelLoader, dataServicesCoreProperties);
	}

}
