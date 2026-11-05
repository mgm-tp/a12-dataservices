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

import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.testng.annotations.Test;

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
import com.mgmtp.a12.kernel.md.rt.api.IDocumentDynamicServiceConfig;
import com.mgmtp.a12.kernel.md.rt.api.IDocumentRtService;
import com.mgmtp.a12.kernel.md.rt.api.IDocumentServiceConfig;
import com.mgmtp.a12.kernel.md.rt.api.IModelCodeCache;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Verifies that {@link KernelConfiguration} registers all kernel beans and respects
 * `@ConditionalOnMissingBean` overrides.
 */
public class KernelConfigurationTest {

	private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
		.withConfiguration(AutoConfigurations.of(KernelConfiguration.class))
		.withUserConfiguration(StubCollaboratorsConfig.class);

	@Test(enabled = true, description = "All 10 kernel beans are registered when the context loads with minimal stub collaborators")
	public void shouldRegisterAllKernelBeansWhenContextLoads() {
		contextRunner.run(ctx -> {
			assertThat(ctx).hasSingleBean(DocumentSerializationConfig.class);
			assertThat(ctx).hasSingleBean(DocumentDeserializationConfig.class);
			assertThat(ctx).hasSingleBean(IDocumentModelService.class);
			assertThat(ctx).hasSingleBean(DocumentModelServiceFactory.class);
			assertThat(ctx).hasSingleBean(IDocumentModelSerializer.class);
			assertThat(ctx).hasSingleBean(DocumentRtServiceFactory.class);
			assertThat(ctx).hasSingleBean(IDocumentRtService.class);
			assertThat(ctx).hasSingleBean(IValidationCodeGeneratorConfig.class);
			assertThat(ctx).hasSingleBean(DocumentServiceFactory.class);
			assertThat(ctx).hasSingleBean(IDocumentV2Serializer.class);
		});
	}

	@Test(enabled = true, description = "DocumentSerializationConfig has skipTransientFields=true when skipTransientFields.enabled is not configured")
	public void shouldSkipTransientFieldsByDefaultWhenSkipEnabledIsNull() {
		contextRunner.run(ctx -> {
			DocumentSerializationConfig config = ctx.getBean(DocumentSerializationConfig.class);
			assertThat(config.isSkipTransientFields()).isTrue();
		});
	}

	@Test(enabled = true, description = "DocumentSerializationConfig has skipTransientFields=false when skipTransientFields.enabled is explicitly false")
	public void shouldNotSkipTransientFieldsWhenSkipEnabledIsFalse() {
		contextRunner
			.withPropertyValues("mgmtp.a12.kernel.document.serialization.skip-transient-fields.enabled=false")
			.run(ctx -> {
				DocumentSerializationConfig config = ctx.getBean(DocumentSerializationConfig.class);
				assertThat(config.isSkipTransientFields()).isFalse();
			});
	}

	@Test(enabled = true, description = "DocumentSerializationConfig has skipTransientFields=true when skipTransientFields.enabled is explicitly true")
	public void shouldSkipTransientFieldsWhenSkipEnabledIsTrue() {
		contextRunner
			.withPropertyValues("mgmtp.a12.kernel.document.serialization.skip-transient-fields.enabled=true")
			.run(ctx -> {
				DocumentSerializationConfig config = ctx.getBean(DocumentSerializationConfig.class);
				assertThat(config.isSkipTransientFields()).isTrue();
			});
	}

	@Test(enabled = true, description = "DocumentSerializationConfig and DocumentDeserializationConfig both use the configured serialization format")
	public void shouldApplyConfiguredSerializationFormatWhenFormatIsSet() {
		contextRunner
			.withPropertyValues("mgmtp.a12.kernel.document.serialization.format=JSON")
			.run(ctx -> {
				DocumentSerializationConfig serConfig = ctx.getBean(DocumentSerializationConfig.class);
				DocumentDeserializationConfig deserConfig = ctx.getBean(DocumentDeserializationConfig.class);
				assertThat(serConfig.getFormat()).isEqualTo(DocumentSerializationConfig.Format.JSON);
				assertThat(deserConfig.getFormat()).isEqualTo(DocumentSerializationConfig.Format.JSON);
			});
	}

	@Test(enabled = true, description = "A user-provided DocumentSerializationConfig bean overrides the autoconfigured default")
	public void shouldBackOffDocumentSerializationConfigWhenUserBeanPresent() {
		contextRunner
			.withUserConfiguration(CustomSerializationConfig.class)
			.run(ctx -> {
				assertThat(ctx).hasSingleBean(DocumentSerializationConfig.class);
				DocumentSerializationConfig config = ctx.getBean(DocumentSerializationConfig.class);
				assertThat(config.isSkipTransientFields()).isFalse();
			});
	}

	@Test(enabled = true, description = "A user-provided DocumentDeserializationConfig bean overrides the autoconfigured default")
	public void shouldBackOffDocumentDeserializationConfigWhenUserBeanPresent() {
		contextRunner
			.withUserConfiguration(CustomDeserializationConfig.class)
			.run(ctx -> {
				assertThat(ctx).hasSingleBean(DocumentDeserializationConfig.class);
				DocumentDeserializationConfig config = ctx.getBean(DocumentDeserializationConfig.class);
				assertThat(config.isRemoveEmptyFieldsAndGroups()).isFalse();
			});
	}

	@Test(enabled = true, description = "A user-provided DocumentModelServiceFactory bean overrides the autoconfigured default, verifying ConditionalOnMissingBean for factory beans")
	public void shouldBackOffDocumentModelServiceFactoryWhenUserBeanPresent() {
		DocumentModelServiceFactory customFactory = mock(DocumentModelServiceFactory.class);
		contextRunner
			.withBean(DocumentModelServiceFactory.class, () -> customFactory)
			.run(ctx -> {
				assertThat(ctx).hasSingleBean(DocumentModelServiceFactory.class);
				assertThat(ctx.getBean(DocumentModelServiceFactory.class)).isSameAs(customFactory);
			});
	}

	@Test(enabled = true, description = "A user-provided IDocumentRtService bean overrides the autoconfigured default, verifying ConditionalOnMissingBean for derived beans")
	public void shouldBackOffIDocumentRtServiceWhenUserBeanPresent() {
		IDocumentRtService customService = mock(IDocumentRtService.class);
		contextRunner
			.withBean(IDocumentRtService.class, () -> customService)
			.run(ctx -> {
				assertThat(ctx).hasSingleBean(IDocumentRtService.class);
				assertThat(ctx.getBean(IDocumentRtService.class)).isSameAs(customService);
			});
	}


	/**
	 * Provides stub beans for the DataServices-side collaborators required by the kernel beans.
	 */
	@Configuration
	static class StubCollaboratorsConfig {

		@Bean public IDocumentModelResolver iDocumentModelResolver() {
			return mock(IDocumentModelResolver.class);
		}

		@Bean public IDocumentServiceConfig iDocumentServiceConfig() {
			IDocumentDynamicServiceConfig config = mock(IDocumentDynamicServiceConfig.class);
			when(config.getCache()).thenReturn(mock(IModelCodeCache.class));
			when(config.getLabelProvider()).thenReturn(java.util.Optional.empty());
			when(config.getModelIdProvider()).thenReturn(java.util.Optional.empty());
			return config;
		}
	}

	/**
	 * User-defined DocumentSerializationConfig to test ConditionalOnMissingBean back-off.
	 */
	@Configuration
	static class CustomSerializationConfig {

		@Bean public DocumentSerializationConfig documentJsonSerializationConfig() {
			return DocumentSerializationConfig.builder()
				.format(DocumentSerializationConfig.Format.JSON)
				.skipTransientFields(false)
				.build();
		}
	}

	/**
	 * User-defined DocumentDeserializationConfig to test ConditionalOnMissingBean back-off.
	 */
	@Configuration
	static class CustomDeserializationConfig {

		@Bean public DocumentDeserializationConfig documentJsonDeserializationConfig() {
			return DocumentDeserializationConfig.builder()
				.format(DocumentSerializationConfig.Format.JSON)
				.removeEmptyFieldsAndGroups(false)
				.build();
		}
	}
}
