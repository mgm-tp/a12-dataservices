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
package com.mgmtp.a12.contentstore.server.rest;

import com.mgmtp.a12.contentstore.AbstractSpringContextServerTests;
import com.mgmtp.a12.contentstore.configuration.ContentStoreProperties;
import com.mgmtp.a12.contentstore.events.ContentBeforeCreateEvent;
import com.mgmtp.a12.contentstore.service.ContentStoreService;
import com.mgmtp.a12.dataservices.common.content.CustomHeaders;
import com.mgmtp.a12.dataservices.common.events.CommonDataServicesEventListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static com.mgmtp.a12.contentstore.server.rest.constants.Constants.CONTENT_ENDPOINT_PATH;
import static com.mgmtp.a12.contentstore.server.rest.constants.Constants.DOWNLOAD_ENDPOINT_PATH;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class ContentStorePublicControllerTest extends AbstractSpringContextServerTests {

	@Autowired
	private WebApplicationContext context;
	@Autowired
	public ContentStoreProperties contentStoreProperties;
	@Autowired
	private ContentStoreService contentStoreService;
	@Autowired
	private CustomHeadersEventListener customHeadersEventListener;

	private MockMvc mockMvc;

	@BeforeMethod
	public void setUp() {
		mockMvc = MockMvcBuilders.webAppContextSetup(this.context)
				.alwaysDo(print())
				.build();
	}

	@Test
	public void downloadPublicContent() throws Exception {
		String contentId = UUID.randomUUID().toString();
		String persistentType = "public";
		createContent(contentId, persistentType);

		mockMvc.perform(MockMvcRequestBuilders
						.get(contentStoreProperties.getServer().getContextPath() + DOWNLOAD_ENDPOINT_PATH + "/" + contentId)
						.queryParam("cacheDuration", "5000"))
				.andExpect(status().isOk())
				.andExpect(header().string("Cache-Control", "max-age=%s, must-revalidate, public".formatted(5000)))
				.andExpect(content().string("randomStr"));

		mockMvc.perform(MockMvcRequestBuilders
						.get(contentStoreProperties.getServer().getContextPath() + DOWNLOAD_ENDPOINT_PATH + "/" + contentId))
				.andExpect(status().isOk())
				.andExpect(header().string("Cache-Control", "max-age=%s, must-revalidate, public".formatted(3600)))
				.andExpect(content().string("randomStr"));

		mockMvc.perform(MockMvcRequestBuilders
						.get(contentStoreProperties.getServer().getContextPath() + DOWNLOAD_ENDPOINT_PATH + "/" + contentId)
						.queryParam("cacheDuration", "-1"))
				.andExpect(status().isOk())
				.andExpect(header().string("Cache-Control", "max-age=%s, must-revalidate, public".formatted(Integer.MAX_VALUE)))
				.andExpect(content().string("randomStr"));


	}

	@Test
	public void downloadPublicContentWithNoCached() throws Exception {
		String contentId = UUID.randomUUID().toString();
		String persistentType = "public";
		createContent(contentId, persistentType);

		mockMvc.perform(MockMvcRequestBuilders
						.get(contentStoreProperties.getServer().getContextPath() + DOWNLOAD_ENDPOINT_PATH + "/" + contentId)
						.queryParam("cacheDuration", "0")
				)
				.andExpect(status().isOk())
				.andExpect(header().string("Cache-Control", "max-age=%s, must-revalidate, public".formatted(0)))
				.andExpect(content().string("randomStr"));
	}

	@Test
	public void downloadPrivateContent() throws Exception {
		String contentId = UUID.randomUUID().toString();

		mockMvc.perform(MockMvcRequestBuilders
						.get(DOWNLOAD_ENDPOINT_PATH + "/" + contentId))
				.andExpect(status().isNotFound());
	}

	private MockHttpServletResponse createContent(String contentId, String persistentType) throws Exception {
		return mockMvc.perform(MockMvcRequestBuilders
						.post(contentStoreProperties.getServer().getContextPath() + CONTENT_ENDPOINT_PATH)
						.queryParam("contentId", contentId)
						.queryParam("persistentType", persistentType)
						.characterEncoding(StandardCharsets.UTF_8)
						.content("randomStr".getBytes(StandardCharsets.UTF_8))
						.contentType(MediaType.TEXT_PLAIN))
				.andReturn().getResponse();
	}

	private void createContentWithCustomHeaders(String contentId, String persistentType, Map<String, String> customHeaders) {
		customHeadersEventListener.registerCustomHeaders(contentId, customHeaders);
		contentStoreService.saveContent(contentId, persistentType,
			new ByteArrayInputStream("randomStr".getBytes(StandardCharsets.UTF_8)), "filename.txt", MediaType.TEXT_PLAIN_VALUE);
	}

	private void createContentWithCustomHeaders(String contentId, String persistentType, String customHeaders) {
		contentStoreService.saveContent(contentId, persistentType,
			new ByteArrayInputStream("randomStr".getBytes(StandardCharsets.UTF_8)), "filename.txt", MediaType.TEXT_PLAIN_VALUE, customHeaders);
	}

	@Test(
		description = "Should add a custom header to the download response"
	)
	public void shouldAddCustomHeaderToDownloadResponse() throws Exception {
		String contentId = UUID.randomUUID().toString();
		createContentWithCustomHeaders(contentId, "public", Map.of("X-Custom-Header", "custom-value"));

		mockMvc.perform(MockMvcRequestBuilders
						.get(contentStoreProperties.getServer().getContextPath() + DOWNLOAD_ENDPOINT_PATH + "/" + contentId))
				.andExpect(status().isOk())
				.andExpect(header().string("X-Custom-Header", "custom-value"));
	}

	@Test(
		description = "Should emit a custom header once per line when the stored headers carry its name twice"
	)
	public void shouldEmitCustomHeaderTwiceWhenNameIsStoredTwice() throws Exception {
		String contentId = UUID.randomUUID().toString();
		createContentWithCustomHeaders(contentId, "public", CustomHeaders.builder()
			.header("X-Origin", "first")
			.header("X-Origin", "second")
			.build());

		mockMvc.perform(MockMvcRequestBuilders
						.get(contentStoreProperties.getServer().getContextPath() + DOWNLOAD_ENDPOINT_PATH + "/" + contentId))
				.andExpect(status().isOk())
				.andExpect(header().stringValues("X-Origin", "first", "second"));
	}

	@Test(
		description = "Should overwrite Content-Type when a custom header of that name is present"
	)
	public void shouldOverwriteContentTypeWhenCustomHeaderPresent() throws Exception {
		String contentId = UUID.randomUUID().toString();
		createContentWithCustomHeaders(contentId, "public", Map.of("Content-Type", "application/custom-type"));

		mockMvc.perform(MockMvcRequestBuilders
						.get(contentStoreProperties.getServer().getContextPath() + DOWNLOAD_ENDPOINT_PATH + "/" + contentId))
				.andExpect(status().isOk())
				.andExpect(header().string("Content-Type", "application/custom-type"));
	}

	@Test(
		description = "Should overwrite Content-Disposition when a custom header of that name is present"
	)
	public void shouldOverwriteContentDispositionWhenCustomHeaderPresent() throws Exception {
		String contentId = UUID.randomUUID().toString();
		createContentWithCustomHeaders(contentId, "public", Map.of("Content-Disposition", "inline; filename=\"custom.txt\""));

		mockMvc.perform(MockMvcRequestBuilders
						.get(contentStoreProperties.getServer().getContextPath() + DOWNLOAD_ENDPOINT_PATH + "/" + contentId))
				.andExpect(status().isOk())
				.andExpect(header().string("Content-Disposition", "inline; filename=\"custom.txt\""));
	}

	@Test(
		description = "Should overwrite Cache-Control when a custom header of that name is present"
	)
	public void shouldOverwriteCacheControlWhenCustomHeaderPresent() throws Exception {
		String contentId = UUID.randomUUID().toString();
		createContentWithCustomHeaders(contentId, "public", Map.of("Cache-Control", "no-cache"));

		mockMvc.perform(MockMvcRequestBuilders
						.get(contentStoreProperties.getServer().getContextPath() + DOWNLOAD_ENDPOINT_PATH + "/" + contentId))
				.andExpect(status().isOk())
				.andExpect(header().string("Cache-Control", "no-cache"));
	}

	@Test(
		description = "Should leave the response unchanged when the custom header map is empty"
	)
	public void shouldLeaveResponseUnchangedWhenCustomHeaderMapEmpty() throws Exception {
		String contentId = UUID.randomUUID().toString();
		String persistentType = "public";
		createContent(contentId, persistentType);

		mockMvc.perform(MockMvcRequestBuilders
						.get(contentStoreProperties.getServer().getContextPath() + DOWNLOAD_ENDPOINT_PATH + "/" + contentId)
						.queryParam("cacheDuration", "5000"))
				.andExpect(status().isOk())
				.andExpect(header().string("Cache-Control", "max-age=%s, must-revalidate, public".formatted(5000)))
				.andExpect(content().string("randomStr"));
	}

	@Test(
		description = "Should emit a custom header value verbatim, without escaping"
	)
	public void shouldEmitCustomHeaderValueVerbatim() throws Exception {
		String contentId = UUID.randomUUID().toString();
		// Whitespace around a value is not part of it - the multi-line format strips it, exactly as HTTP does.
		String verbatimValue = "value with spaces, \"quotes\", a colon: and a semicolon;";
		createContentWithCustomHeaders(contentId, "public", Map.of("X-Verbatim-Header", verbatimValue));

		mockMvc.perform(MockMvcRequestBuilders
						.get(contentStoreProperties.getServer().getContextPath() + DOWNLOAD_ENDPOINT_PATH + "/" + contentId))
				.andExpect(status().isOk())
				.andExpect(header().string("X-Verbatim-Header", verbatimValue));
	}

	@TestConfiguration
	static class CustomHeadersEventListenerConfiguration {

		@Bean
		CustomHeadersEventListener customHeadersEventListener() {
			return new CustomHeadersEventListener();
		}
	}

	/**
	 * Test-only listener allowing a test to inject custom headers into a `ContentBeforeCreateEvent` for a given
	 * content id, exercising the same extension point a customer event listener would use.
	 */
	static class CustomHeadersEventListener {

		private final Map<String, Map<String, String>> customHeadersByContentId = new ConcurrentHashMap<>();

		void registerCustomHeaders(String contentId, Map<String, String> customHeaders) {
			customHeadersByContentId.put(contentId, customHeaders);
		}

		@Order(Ordered.HIGHEST_PRECEDENCE)
		@CommonDataServicesEventListener public void onContentBeforeCreate(ContentBeforeCreateEvent event) {
			Map<String, String> customHeaders = customHeadersByContentId.remove(event.getContentId());
			if (customHeaders != null) {
				customHeaders.forEach(event.getCustomHeaders()::header);
			}
		}
	}
}
