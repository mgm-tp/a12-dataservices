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
package com.mgmtp.a12.dataservices.attachment.persitence.internal.contentstore;

import java.io.ByteArrayInputStream;
import java.io.InputStream;

import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;
import org.testng.Assert;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.contentstore.ContentPersistenceResult;
import com.mgmtp.a12.contentstore.service.ContentStoreService;
import com.mgmtp.a12.dataservices.attachment.TypeOfTheContent;
import com.mgmtp.a12.dataservices.attachment.persitence.internal.ThumbnailUtil;
import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;

public class EmbeddedContentStoreAttachmentRepositoryTest {

	private static final String ATTACHMENT_ID = "attachment-id";
	private static final String FILE_NAME = "report.pdf";
	private static final String CUSTOM_HEADERS = "X-Document-Origin: scanner-42";

	private ContentStoreService contentStoreService;
	private EmbeddedContentStoreAttachmentRepository attachmentRepository;

	@BeforeMethod public void setUp() {
		contentStoreService = Mockito.mock(ContentStoreService.class);
		attachmentRepository = new EmbeddedContentStoreAttachmentRepository(contentStoreService, new DataServicesCoreProperties(),
			Mappers.getMapper(ContentStoreMapper.class));
		Mockito.when(contentStoreService.saveContent(anyString(), any(), any(InputStream.class), any(), any(),
			ArgumentMatchers.nullable(String.class))).thenReturn(new ContentPersistenceResult());
		Mockito.when(contentStoreService.saveContent(anyString(), any(), any(InputStream.class), any(), any()))
			.thenReturn(new ContentPersistenceResult());
	}

	@Test(description = "Should forward the custom headers to the content store when an attachment is persisted")
	public void shouldForwardCustomHeadersWhenAttachmentIsPersisted() {
		attachmentRepository.create(ATTACHMENT_ID, content(), FILE_NAME, TypeOfTheContent.ATTACHMENT_SECURED, null, CUSTOM_HEADERS);

		ArgumentCaptor<String> customHeadersCaptor = ArgumentCaptor.forClass(String.class);
		Mockito.verify(contentStoreService)
			.saveContent(eq(ATTACHMENT_ID), any(), any(InputStream.class), eq(FILE_NAME), ArgumentMatchers.isNull(), customHeadersCaptor.capture());
		Assert.assertEquals(customHeadersCaptor.getValue(), CUSTOM_HEADERS);
	}

	@Test(description = "Should forward no custom headers when the five argument create is used")
	public void shouldForwardNoCustomHeadersWhenFiveArgumentCreateIsUsed() {
		attachmentRepository.create(ATTACHMENT_ID, content(), FILE_NAME, TypeOfTheContent.ATTACHMENT_PUBLIC, null);

		ArgumentCaptor<String> customHeadersCaptor = ArgumentCaptor.forClass(String.class);
		Mockito.verify(contentStoreService)
			.saveContent(eq(ATTACHMENT_ID), any(), any(InputStream.class), eq(FILE_NAME), ArgumentMatchers.isNull(), customHeadersCaptor.capture());
		Assert.assertNull(customHeadersCaptor.getValue());
	}

	@Test(description = "Should never forward custom headers when a thumbnail is persisted")
	public void shouldNeverForwardCustomHeadersWhenThumbnailIsPersisted() {
		attachmentRepository.create(ATTACHMENT_ID, content(), FILE_NAME, TypeOfTheContent.ATTACHMENT_THUMBNAIL, null, CUSTOM_HEADERS);

		Mockito.verify(contentStoreService)
			.saveContent(eq(ATTACHMENT_ID), any(), any(InputStream.class), eq(ATTACHMENT_ID), eq(ThumbnailUtil.getImageMimeType()));
		Mockito.verify(contentStoreService, Mockito.never())
			.saveContent(anyString(), any(), any(InputStream.class), any(), any(), ArgumentMatchers.nullable(String.class));
	}

	private static InputStream content() {
		return new ByteArrayInputStream("content".getBytes());
	}
}
