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
package com.mgmtp.a12.dataservices.attachment.internal;

import java.time.Instant;
import java.util.AbstractList;
import java.util.List;

import org.mapstruct.factory.Mappers;
import org.mockito.Mockito;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.attachment.AttachmentAnnotation;
import com.mgmtp.a12.dataservices.attachment.AttachmentHeader;
import com.mgmtp.a12.dataservices.attachment.AttachmentHeaderSpec;
import com.mgmtp.a12.dataservices.attachment.AttachmentReferenceType;
import com.mgmtp.a12.dataservices.attachment.TypeOfTheContent;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.entity.AttachmentAnnotationEntity;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.entity.AttachmentHeaderEntity;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.entity.AttachmentReferenceEntity;
import com.mgmtp.a12.dataservices.document.DocumentReference;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

public class AttachmentMapperTest {

	private final AttachmentMapper attachmentMapper = Mappers.getMapper(AttachmentMapper.class);

	@Test(description = "Should return empty references and annotations collections when mapping without collections")
	public void shouldReturnEmptyCollectionsWhenMappingWithoutCollections() {
		AttachmentHeaderEntity entity = AttachmentHeaderEntity.builder()
			.id("attachment-id")
			.fileName("file")
			.build();

		AttachmentHeader header = attachmentMapper.toAttachmentHeaderWithoutCollections(entity);

		assertEquals(header.getReferences(), List.of());
		assertEquals(header.getAnnotations(), List.of());
	}

	@Test(description = "Should never access the lazy references and annotations collections of the entity when mapping without collections")
	public void shouldNotAccessLazyCollectionsWhenMappingWithoutCollections() {
		AttachmentHeaderEntity entity = Mockito.mock(AttachmentHeaderEntity.class);
		Mockito.when(entity.getId()).thenReturn("attachment-id");
		Mockito.when(entity.getFileName()).thenReturn("file");

		attachmentMapper.toAttachmentHeaderWithoutCollections(entity);

		Mockito.verify(entity, Mockito.never()).getReferences();
		Mockito.verify(entity, Mockito.never()).getAnnotations();
	}

	@Test(description = "Should map all scalar fields identically to the full mapper, including the typeOfTheContent enum conversion")
	public void shouldMapAllScalarFieldsIdenticallyToFullMapper() {
		AttachmentHeaderEntity entity = AttachmentHeaderEntity.builder()
			.id("attachment-id")
			.thumbnailBigId("big")
			.thumbnailSmallId("small")
			.fileName("file")
			.createdAt(Instant.now())
			.createdBy("creator")
			.modifiedAt(Instant.now())
			.modifiedBy("modifier")
			.mimeType("image/png")
			.size(10L)
			.typeOfTheContent(TypeOfTheContent.ATTACHMENT_SECURED.toString())
			.references(List.of())
			.annotations(List.of())
			.build();

		AttachmentHeader fullHeader = attachmentMapper.toAttachmentHeader(entity);
		AttachmentHeader withoutCollectionsHeader = attachmentMapper.toAttachmentHeaderWithoutCollections(entity);

		assertEquals(withoutCollectionsHeader.getAttachmentId(), fullHeader.getAttachmentId());
		assertEquals(withoutCollectionsHeader.getThumbnailBigId(), fullHeader.getThumbnailBigId());
		assertEquals(withoutCollectionsHeader.getThumbnailSmallId(), fullHeader.getThumbnailSmallId());
		assertEquals(withoutCollectionsHeader.getFilename(), fullHeader.getFilename());
		assertEquals(withoutCollectionsHeader.getCreatedAt(), fullHeader.getCreatedAt());
		assertEquals(withoutCollectionsHeader.getCreatedBy(), fullHeader.getCreatedBy());
		assertEquals(withoutCollectionsHeader.getModifiedAt(), fullHeader.getModifiedAt());
		assertEquals(withoutCollectionsHeader.getModifiedBy(), fullHeader.getModifiedBy());
		assertEquals(withoutCollectionsHeader.getMimeType(), fullHeader.getMimeType());
		assertEquals(withoutCollectionsHeader.getSize(), fullHeader.getSize());
		assertEquals(withoutCollectionsHeader.getTypeOfTheContent(), fullHeader.getTypeOfTheContent());
	}

	@Test public void toHeaderSpecTest() {
		AttachmentHeader attachmentHeader = AttachmentHeader.builder()
			.attachmentId("attachmentId")
			.filename("test")
			.mimeType("docx")
			.size(12L)
			.annotations(List.of(new AttachmentAnnotation("test", "test")))
			.build();

		String bigThumbnailUrl = "bigThumbnailUrl";
		String smallThumbnailUrl = "smallThumbnailUrl";
		AttachmentHeaderSpec attachmentHeaderSpec = attachmentMapper.toHeaderSpec(attachmentHeader, bigThumbnailUrl, smallThumbnailUrl);

		assertEquals(attachmentHeader.getAttachmentId(), attachmentHeaderSpec.getAttachmentId());
		assertEquals(attachmentHeader.getFilename(), attachmentHeaderSpec.getFilename());
		assertEquals(attachmentHeader.getMimeType(), attachmentHeaderSpec.getMimeType());
		assertEquals(attachmentHeader.getSize(), attachmentHeaderSpec.getSize());
		assertEquals(attachmentHeader.getSize(), attachmentHeaderSpec.getSize());
		assertEquals(attachmentHeaderSpec.getBigThumbnailUrl(), bigThumbnailUrl);
		assertEquals(attachmentHeaderSpec.getSmallThumbnailUrl(), smallThumbnailUrl);
	}

	@Test(description = "Should map all scalar fields and references when mapping without annotations")
	public void shouldMapFieldsAndReferencesWhenMappingWithoutAnnotations() {
		AttachmentHeaderEntity entity = headerEntityBuilder()
			.annotations(List.of(AttachmentAnnotationEntity.builder().name("name").annotationValue("value").build()))
			.build();

		AttachmentHeader header = attachmentMapper.toAttachmentHeaderWithoutAnnotations(entity);

		assertEquals(header.getAttachmentId(), "attachmentId");
		assertEquals(header.getFilename(), "test.docx");
		assertEquals(header.getMimeType(), "application/msword");
		assertEquals(header.getSize(), Long.valueOf(12L));
		assertEquals(header.getThumbnailBigId(), "bigId");
		assertEquals(header.getThumbnailSmallId(), "smallId");
		assertEquals(header.getTypeOfTheContent(), TypeOfTheContent.ATTACHMENT_SECURED);
		assertEquals(header.getReferences().size(), 1);
		assertEquals(header.getReferences().get(0).getType(), AttachmentReferenceType.DOCUMENT);
		assertEquals(header.getReferences().get(0).getReference(), new DocumentReference("BusinessPartner/1"));
	}

	@Test(description = "Should return empty annotations when mapping without annotations")
	public void shouldReturnEmptyAnnotationsWhenMappingWithoutAnnotations() {
		AttachmentHeaderEntity entity = headerEntityBuilder()
			.annotations(List.of(AttachmentAnnotationEntity.builder().name("name").annotationValue("value").build()))
			.build();

		AttachmentHeader header = attachmentMapper.toAttachmentHeaderWithoutAnnotations(entity);

		assertTrue(header.getAnnotations().isEmpty());
	}

	@Test(description = "Should not touch the annotations collection when mapping without annotations")
	public void shouldNotTouchAnnotationsCollectionWhenMappingWithoutAnnotations() {
		AttachmentHeaderEntity entity = headerEntityBuilder().annotations(uninitializedCollection()).build();

		AttachmentHeader header = attachmentMapper.toAttachmentHeaderWithoutAnnotations(entity);

		assertTrue(header.getAnnotations().isEmpty());
	}

	private static AttachmentHeaderEntity.AttachmentHeaderEntityBuilder headerEntityBuilder() {
		return AttachmentHeaderEntity.builder()
			.id("attachmentId")
			.fileName("test.docx")
			.mimeType("application/msword")
			.size(12L)
			.thumbnailBigId("bigId")
			.thumbnailSmallId("smallId")
			.typeOfTheContent(TypeOfTheContent.ATTACHMENT_SECURED.name())
			.references(List.of(AttachmentReferenceEntity.builder()
				.type(AttachmentReferenceType.DOCUMENT)
				.reference("BusinessPartner/1")
				.build()));
	}

	/**
	 * Stands in for an uninitialized Hibernate collection: every access fails instead of triggering a lazy load.
	 */
	private static List<AttachmentAnnotationEntity> uninitializedCollection() {
		return new AbstractList<>() {

			@Override public AttachmentAnnotationEntity get(int index) {
				throw new IllegalStateException("annotations must not be accessed");
			}

			@Override public int size() {
				throw new IllegalStateException("annotations must not be accessed");
			}
		};
	}
}
