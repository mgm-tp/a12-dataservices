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
package com.mgmtp.a12.dataservices.attachment.persitence.internal;

import java.util.Optional;

import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.testng.MockitoTestNGListener;
import org.testng.Assert;
import org.testng.annotations.Listeners;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.attachment.AttachmentHeader;
import com.mgmtp.a12.dataservices.attachment.AttachmentService;
import com.mgmtp.a12.dataservices.attachment.AttachmentThumbnailUrl;
import com.mgmtp.a12.dataservices.attachment.AttachmentUrl;
import com.mgmtp.a12.dataservices.attachment.ThumbnailType;
import com.mgmtp.a12.dataservices.attachment.internal.AttachmentMapper;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.entity.AttachmentHeaderEntity;

@Listeners(MockitoTestNGListener.class)
public class ThumbnailUtilTest {

	@InjectMocks private ThumbnailUtil thumbnailUtil;

	@Mock private AttachmentService attachmentService;
	@Mock private AttachmentMapper attachmentMapper;

	@Test(description = "Should map the attachment header exactly once when resolving both thumbnail URLs for an entity")
	public void shouldMapHeaderExactlyOnceWhenResolvingBothThumbnailUrls() {
		AttachmentHeaderEntity entity = AttachmentHeaderEntity.builder().id("attachment-id").build();
		AttachmentHeader header = AttachmentHeader.builder().attachmentId("attachment-id").build();
		Mockito.when(attachmentMapper.toAttachmentHeaderWithoutCollections(entity)).thenReturn(header);

		thumbnailUtil.getThumbnailUrl(entity);

		Mockito.verify(attachmentMapper, Mockito.times(1)).toAttachmentHeaderWithoutCollections(entity);
	}

	@Test(description = "Should never use the collection-loading mapper method when resolving thumbnail URLs for an entity")
	public void shouldNeverUseCollectionLoadingMapperWhenResolvingThumbnailUrls() {
		AttachmentHeaderEntity entity = AttachmentHeaderEntity.builder().id("attachment-id").build();
		Mockito.when(attachmentMapper.toAttachmentHeaderWithoutCollections(entity))
			.thenReturn(AttachmentHeader.builder().attachmentId("attachment-id").build());

		thumbnailUtil.getThumbnailUrl(entity);

		Mockito.verify(attachmentMapper, Mockito.never()).toAttachmentHeader(ArgumentMatchers.any());
	}

	@Test(description = "Should resolve both thumbnail types with exactly two service calls for the same header instance")
	public void shouldResolveBothTypesWithExactlyTwoServiceCallsWhenHeaderGiven() {
		AttachmentHeaderEntity entity = AttachmentHeaderEntity.builder().id("attachment-id").build();
		AttachmentHeader header = AttachmentHeader.builder()
			.attachmentId("attachment-id")
			.thumbnailBigId("big-id")
			.thumbnailSmallId("small-id")
			.build();
		Mockito.when(attachmentMapper.toAttachmentHeaderWithoutCollections(entity)).thenReturn(header);
		Mockito.when(attachmentService.findThumbnailUrl(header, ThumbnailType.BIG)).thenReturn(Optional.of(new AttachmentUrl("big-url")));
		Mockito.when(attachmentService.findThumbnailUrl(header, ThumbnailType.SMALL)).thenReturn(Optional.of(new AttachmentUrl("small-url")));

		thumbnailUtil.getThumbnailUrl(entity);

		Mockito.verify(attachmentService, Mockito.times(1)).findThumbnailUrl(header, ThumbnailType.BIG);
		Mockito.verify(attachmentService, Mockito.times(1)).findThumbnailUrl(header, ThumbnailType.SMALL);
	}

	@Test(description = "Should return a null big thumbnail URL when the thumbnail big id is absent, while still resolving the small one")
	public void shouldReturnNullUrlWhenThumbnailIdIsAbsent() {
		AttachmentHeaderEntity entity = AttachmentHeaderEntity.builder().id("attachment-id").build();
		AttachmentHeader header = AttachmentHeader.builder().attachmentId("attachment-id").thumbnailSmallId("small-id").build();
		Mockito.when(attachmentMapper.toAttachmentHeaderWithoutCollections(entity)).thenReturn(header);
		Mockito.when(attachmentService.findThumbnailUrl(header, ThumbnailType.BIG)).thenReturn(Optional.empty());
		Mockito.when(attachmentService.findThumbnailUrl(header, ThumbnailType.SMALL)).thenReturn(Optional.of(new AttachmentUrl("small-url")));

		AttachmentThumbnailUrl result = thumbnailUtil.getThumbnailUrl(entity);

		Assert.assertNull(result.getBigThumbnailUrl());
		Assert.assertEquals(result.getSmallThumbnailUrl(), "small-url");
	}

	@Test(description = "Should resolve both thumbnail types through the attachment service when resolving by attachment id")
	public void shouldResolveBothTypesThroughAttachmentServiceWhenResolvingByAttachmentId() {
		Mockito.when(attachmentService.findThumbnailUrl("attachment-id", ThumbnailType.BIG)).thenReturn(Optional.of(new AttachmentUrl("big-url")));
		Mockito.when(attachmentService.findThumbnailUrl("attachment-id", ThumbnailType.SMALL)).thenReturn(Optional.of(new AttachmentUrl("small-url")));

		AttachmentThumbnailUrl result = thumbnailUtil.getThumbnailUrl("attachment-id");

		Assert.assertEquals(result.getBigThumbnailUrl(), "big-url");
		Assert.assertEquals(result.getSmallThumbnailUrl(), "small-url");
		Mockito.verify(attachmentMapper, Mockito.never()).toAttachmentHeader(ArgumentMatchers.any());
	}
}
