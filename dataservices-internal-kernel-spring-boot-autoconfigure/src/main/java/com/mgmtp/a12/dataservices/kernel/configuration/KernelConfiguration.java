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
package com.mgmtp.a12.dataservices.kernel.configuration;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.mgmtp.a12.kernel.md.document.api.services.DocumentDeserializationConfig;
import com.mgmtp.a12.kernel.md.document.api.services.DocumentSerializationConfig;
import com.mgmtp.a12.kernel.md.document.apiV2.services.IDocumentV2Serializer;
import com.mgmtp.a12.kernel.md.facade.DocumentModelServiceFactory;
import com.mgmtp.a12.kernel.md.facade.DocumentRtServiceFactory;
import com.mgmtp.a12.kernel.md.facade.DocumentServiceFactory;
import com.mgmtp.a12.kernel.md.model.api.services.IDocumentModelResolver;
import com.mgmtp.a12.kernel.md.model.api.services.IDocumentModelSerializer;
import com.mgmtp.a12.kernel.md.model.api.services.IDocumentModelService;
import com.mgmtp.a12.kernel.md.model.api.services.IValidationCodeGeneratorConfig;
import com.mgmtp.a12.kernel.md.rt.api.IDocumentRtService;
import com.mgmtp.a12.kernel.md.rt.api.IDocumentServiceConfig;

/**
 * Spring `@Configuration` providing the kernel components of the A12 platform.
 *
 * Imported by `DataServicesCoreAutoconfiguration` rather than registered as a standalone
 * Spring Boot autoconfiguration. Registers {@link KernelProperties} and all kernel beans for
 * document model services, serialization, and runtime services. Every bean is guarded by
 * `@ConditionalOnMissingBean` so that application-level overrides take precedence.
 */
@EnableConfigurationProperties(KernelProperties.class)
@Configuration
public class KernelConfiguration {

	/**
	 * Provides the {@link DocumentDeserializationConfig} driven by `KernelProperties`.
	 *
	 * The serialization format is taken from
	 * `mgmtp.a12.kernel.document.serialization.format` (default: `JSON`).
	 *
	 * @param kernelProperties Bound kernel configuration properties.
	 * @return The {@link DocumentDeserializationConfig}.
	 */
	@ConditionalOnMissingBean
	@Bean
	public DocumentDeserializationConfig documentJsonDeserializationConfig(KernelProperties kernelProperties) {
		return DocumentDeserializationConfig.builder()
			.format(kernelProperties.getDocument().getSerialization().getFormat())
			.build();
	}

	/**
	 * Provides the {@link DocumentSerializationConfig} driven by `KernelProperties`.
	 *
	 * The serialization format is taken from
	 * `mgmtp.a12.kernel.document.serialization.format` (default: `JSON`).
	 * When `skipTransientFields.enabled` is `null` (not configured), transient fields
	 * are skipped by default, preserving existing skip-by-default behavior.
	 *
	 * @param kernelProperties Bound kernel configuration properties.
	 * @return The {@link DocumentSerializationConfig}.
	 */
	@ConditionalOnMissingBean
	@Bean
	public DocumentSerializationConfig documentJsonSerializationConfig(KernelProperties kernelProperties) {
		KernelProperties.SkipTransientFields skipTransientFields =
			kernelProperties.getDocument().getSerialization().getSkipTransientFields();
		boolean resolvedSkip = skipTransientFields.getEnabled() != null ? skipTransientFields.getEnabled() : true;
		return DocumentSerializationConfig.builder()
			.format(kernelProperties.getDocument().getSerialization().getFormat())
			.skipTransientFields(resolvedSkip)
			.build();
	}

	/**
	 * Provides the base {@link DocumentModelServiceFactory}.
	 *
	 * DataServices overrides this default via `@ConditionalOnMissingBean` in its own
	 * autoconfiguration, supplying a subclass with `@Cacheable` behavior.
	 *
	 * @return The {@link DocumentModelServiceFactory}.
	 */
	@ConditionalOnMissingBean
	@Bean
	public DocumentModelServiceFactory documentModelServiceFactory() {
		return new DocumentModelServiceFactory();
	}

	/**
	 * Provides the {@link IDocumentModelService}.
	 *
	 * @param documentModelServiceFactory Factory for document model services.
	 * @return The {@link IDocumentModelService}.
	 */
	@ConditionalOnMissingBean
	@Bean
	public IDocumentModelService iDocumentModelService(DocumentModelServiceFactory documentModelServiceFactory) {
		return documentModelServiceFactory.createDocumentModelService();
	}

	/**
	 * Provides the {@link IDocumentModelSerializer}.
	 *
	 * @param documentModelServiceFactory Factory to create the serializer.
	 * @return The {@link IDocumentModelSerializer}.
	 */
	@ConditionalOnMissingBean
	@Bean
	public IDocumentModelSerializer documentModelSerializer(DocumentModelServiceFactory documentModelServiceFactory) {
		return documentModelServiceFactory.createDocumentModelSerializer();
	}

	/**
	 * Provides the {@link DocumentRtServiceFactory}.
	 *
	 * @param documentModelResolver Resolver for document models.
	 * @return The {@link DocumentRtServiceFactory}.
	 */
	@ConditionalOnMissingBean
	@Bean
	public DocumentRtServiceFactory documentRtServiceFactory(IDocumentModelResolver documentModelResolver) {
		return new DocumentRtServiceFactory(documentModelResolver);
	}

	/**
	 * Provides the {@link IDocumentRtService}.
	 *
	 * @param documentRtServiceFactory Factory that builds RT services.
	 * @param documentServiceConfig Dynamic service configuration.
	 * @return The {@link IDocumentRtService}.
	 */
	@ConditionalOnMissingBean
	@Bean
	public IDocumentRtService iDocumentRtService(DocumentRtServiceFactory documentRtServiceFactory,
		IDocumentServiceConfig documentServiceConfig) {
		return documentRtServiceFactory.createDocumentRtService(documentServiceConfig);
	}

	/**
	 * Provides configuration for validation code generation.
	 *
	 * Returns a configuration that always targets JavaScript as the programming language.
	 *
	 * @return The {@link IValidationCodeGeneratorConfig}.
	 */
	@ConditionalOnMissingBean
	@Bean
	public IValidationCodeGeneratorConfig validationCodeGeneratorConfig() {
		return () -> IValidationCodeGeneratorConfig.ProgrammingLanguage.JAVASCRIPT;
	}

	/**
	 * Provides the {@link DocumentServiceFactory}.
	 *
	 * @param documentModelResolver Resolver for document models.
	 * @return The {@link DocumentServiceFactory}.
	 */
	@ConditionalOnMissingBean
	@Bean
	public DocumentServiceFactory documentServiceFactory(IDocumentModelResolver documentModelResolver) {
		return new DocumentServiceFactory(documentModelResolver);
	}

	/**
	 * Provides the {@link IDocumentV2Serializer}.
	 *
	 * @param documentServiceFactory Factory to create serializers.
	 * @return The {@link IDocumentV2Serializer}.
	 */
	@ConditionalOnMissingBean
	@Bean
	public IDocumentV2Serializer documentV2Serializer(DocumentServiceFactory documentServiceFactory) {
		return documentServiceFactory.createDocumentV2Serializer();
	}
}
