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
package com.mgmtp.a12.dataservices.document.operation.internal;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.apache.commons.lang3.reflect.FieldUtils;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.mockito.testng.MockitoTestNGListener;
import org.testng.Assert;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Listeners;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.attachment.AttachmentReferenceType;
import com.mgmtp.a12.dataservices.attachment.AttachmentThumbnailUrl;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.entity.AttachmentHeaderEntity;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.entity.AttachmentReferenceEntity;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.repository.AttachmentReferenceJpaRepository;
import com.mgmtp.a12.dataservices.attachment.persitence.internal.ThumbnailUtil;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.utils.internal.LoadedDocumentReferencesContextHolder;

@Listeners(MockitoTestNGListener.class)
public class LoadThumbnailUrlsOperationTest {

	@InjectMocks LoadThumbnailUrlsOperation loadThumbnailUrlsOperation;

	@Mock private ThumbnailUtil thumbnailUtil;
	@Mock private AttachmentReferenceJpaRepository attachmentReferenceJpaRepository;

	@BeforeMethod void init() throws IllegalAccessException {
		FieldUtils.writeField(loadThumbnailUrlsOperation, "thumbnailUtilOpt", Optional.of(thumbnailUtil), true);
	}

	@Test(description = "Should issue exactly one batched repository query when thumbnails for multiple documents are loaded")
	public void shouldIssueExactlyOneQueryWhenMultipleDocumentsAreLoaded() {
		Set<DocumentReference> documentReferences = Set.of(
			new DocumentReference("BusinessPartner", "1"),
			new DocumentReference("BusinessPartner", "2"),
			new DocumentReference("BusinessPartner", "3"),
			new DocumentReference("BusinessPartner", "4"),
			new DocumentReference("BusinessPartner", "5"));

		try (MockedStatic<LoadedDocumentReferencesContextHolder> mockedLoadedDocumentReferencesContextHolder = Mockito.mockStatic(
			LoadedDocumentReferencesContextHolder.class)) {
			mockedLoadedDocumentReferencesContextHolder.when(LoadedDocumentReferencesContextHolder::getAllDocumentReferences).thenReturn(documentReferences);
			Mockito.when(attachmentReferenceJpaRepository.findAllByTypeAndReferenceInFetchHeader(ArgumentMatchers.eq(AttachmentReferenceType.DOCUMENT),
				ArgumentMatchers.any())).thenReturn(List.of());

			loadThumbnailUrlsOperation.rpc();

			Mockito.verify(attachmentReferenceJpaRepository, Mockito.times(1))
				.findAllByTypeAndReferenceInFetchHeader(ArgumentMatchers.eq(AttachmentReferenceType.DOCUMENT),
					ArgumentMatchers.argThat(references -> references.size() == 5));
			Mockito.verify(attachmentReferenceJpaRepository, Mockito.never()).findAllByTypeAndReference(ArgumentMatchers.any(), ArgumentMatchers.any());
		}
	}

	@Test(description = "Should group thumbnail URLs by document reference when multiple documents have attachments")
	public void shouldGroupThumbnailUrlsByDocumentReferenceWhenMultipleDocumentsHaveAttachments() {
		DocumentReference doc1 = new DocumentReference("BusinessPartner", "1");
		DocumentReference doc2 = new DocumentReference("BusinessPartner", "2");
		DocumentReference doc3 = new DocumentReference("BusinessPartner", "3");

		List<AttachmentReferenceEntity> references = List.of(
			referenceEntity(doc1.toString(), "attachment-1"),
			referenceEntity(doc1.toString(), "attachment-2"),
			referenceEntity(doc2.toString(), "attachment-3"),
			referenceEntity(doc3.toString(), "attachment-4"),
			referenceEntity(doc3.toString(), "attachment-5"));

		try (MockedStatic<LoadedDocumentReferencesContextHolder> mockedLoadedDocumentReferencesContextHolder = Mockito.mockStatic(
			LoadedDocumentReferencesContextHolder.class)) {
			mockedLoadedDocumentReferencesContextHolder.when(LoadedDocumentReferencesContextHolder::getAllDocumentReferences)
				.thenReturn(Set.of(doc1, doc2, doc3));
			Mockito.when(attachmentReferenceJpaRepository.findAllByTypeAndReferenceInFetchHeader(ArgumentMatchers.eq(AttachmentReferenceType.DOCUMENT),
				ArgumentMatchers.any())).thenReturn(references);
			Mockito.when(thumbnailUtil.getThumbnailUrl(ArgumentMatchers.any(AttachmentHeaderEntity.class)))
				.thenReturn(AttachmentThumbnailUrl.builder().build());

			Map<String, Map<String, AttachmentThumbnailUrl>> result = loadThumbnailUrlsOperation.rpc();

			Assert.assertEquals(result.size(), 3);
			Assert.assertEquals(result.get(doc1.toString()).keySet(), Set.of("attachment-1", "attachment-2"));
			Assert.assertEquals(result.get(doc2.toString()).keySet(), Set.of("attachment-3"));
			Assert.assertEquals(result.get(doc3.toString()).keySet(), Set.of("attachment-4", "attachment-5"));
		}
	}

	@Test(description = "Should omit a document reference from the result when it has no attachments")
	public void shouldOmitDocumentReferenceWhenItHasNoAttachments() {
		DocumentReference doc1 = new DocumentReference("BusinessPartner", "1");
		DocumentReference doc2 = new DocumentReference("BusinessPartner", "2");
		DocumentReference doc3 = new DocumentReference("BusinessPartner", "3");

		List<AttachmentReferenceEntity> references = List.of(
			referenceEntity(doc1.toString(), "attachment-1"),
			referenceEntity(doc2.toString(), "attachment-2"));

		try (MockedStatic<LoadedDocumentReferencesContextHolder> mockedLoadedDocumentReferencesContextHolder = Mockito.mockStatic(
			LoadedDocumentReferencesContextHolder.class)) {
			mockedLoadedDocumentReferencesContextHolder.when(LoadedDocumentReferencesContextHolder::getAllDocumentReferences)
				.thenReturn(Set.of(doc1, doc2, doc3));
			Mockito.when(attachmentReferenceJpaRepository.findAllByTypeAndReferenceInFetchHeader(ArgumentMatchers.eq(AttachmentReferenceType.DOCUMENT),
				ArgumentMatchers.any())).thenReturn(references);
			Mockito.when(thumbnailUtil.getThumbnailUrl(ArgumentMatchers.any(AttachmentHeaderEntity.class)))
				.thenReturn(AttachmentThumbnailUrl.builder().build());

			Map<String, Map<String, AttachmentThumbnailUrl>> result = loadThumbnailUrlsOperation.rpc();

			Assert.assertEquals(result.size(), 2);
			Assert.assertFalse(result.containsKey(doc3.toString()));
		}
	}

	@Test(description = "Should return an empty map and never query the repository when no document references are registered")
	public void shouldReturnEmptyMapWhenNoDocumentReferencesAreRegistered() {
		try (MockedStatic<LoadedDocumentReferencesContextHolder> mockedLoadedDocumentReferencesContextHolder = Mockito.mockStatic(
			LoadedDocumentReferencesContextHolder.class)) {
			mockedLoadedDocumentReferencesContextHolder.when(LoadedDocumentReferencesContextHolder::getAllDocumentReferences).thenReturn(Set.of());

			Map<String, Map<String, AttachmentThumbnailUrl>> result = loadThumbnailUrlsOperation.rpc();

			Assert.assertTrue(result.isEmpty());
			Mockito.verifyNoInteractions(attachmentReferenceJpaRepository);
		}
	}

	@Test(description = "Should keep the first entry when duplicate attachment ids are returned for one document")
	public void shouldKeepFirstEntryWhenDuplicateAttachmentIdsAreReturnedForOneDocument() {
		DocumentReference doc1 = new DocumentReference("BusinessPartner", "1");
		AttachmentHeaderEntity header = AttachmentHeaderEntity.builder().id("attachment-1").build();
		AttachmentReferenceEntity firstReference = AttachmentReferenceEntity.builder()
			.reference(doc1.toString())
			.type(AttachmentReferenceType.DOCUMENT)
			.attachmentHeader(header)
			.build();
		AttachmentReferenceEntity secondReference = AttachmentReferenceEntity.builder()
			.reference(doc1.toString())
			.type(AttachmentReferenceType.DOCUMENT)
			.attachmentHeader(header)
			.build();
		AttachmentThumbnailUrl firstUrl = AttachmentThumbnailUrl.builder().bigThumbnailUrl("first").build();
		AttachmentThumbnailUrl secondUrl = AttachmentThumbnailUrl.builder().bigThumbnailUrl("second").build();

		try (MockedStatic<LoadedDocumentReferencesContextHolder> mockedLoadedDocumentReferencesContextHolder = Mockito.mockStatic(
			LoadedDocumentReferencesContextHolder.class)) {
			mockedLoadedDocumentReferencesContextHolder.when(LoadedDocumentReferencesContextHolder::getAllDocumentReferences).thenReturn(Set.of(doc1));
			Mockito.when(attachmentReferenceJpaRepository.findAllByTypeAndReferenceInFetchHeader(ArgumentMatchers.eq(AttachmentReferenceType.DOCUMENT),
				ArgumentMatchers.any())).thenReturn(List.of(firstReference, secondReference));
			Mockito.when(thumbnailUtil.getThumbnailUrl(header)).thenReturn(firstUrl, secondUrl);

			Map<String, Map<String, AttachmentThumbnailUrl>> result = loadThumbnailUrlsOperation.rpc();

			Assert.assertEquals(result.get(doc1.toString()).get("attachment-1"), firstUrl);
		}
	}

	@Test(description = "Should return the same attachment for every document referencing it")
	public void shouldReturnSameAttachmentForEveryDocumentReferencingIt() {
		DocumentReference doc1 = new DocumentReference("BusinessPartner", "1");
		DocumentReference doc2 = new DocumentReference("BusinessPartner", "2");
		DocumentReference doc3 = new DocumentReference("BusinessPartner", "3");
		AttachmentHeaderEntity header = AttachmentHeaderEntity.builder().id("shared-attachment").build();
		AttachmentThumbnailUrl thumbnailUrl = AttachmentThumbnailUrl.builder().bigThumbnailUrl("shared").build();

		List<AttachmentReferenceEntity> references = List.of(
			AttachmentReferenceEntity.builder().reference(doc1.toString()).type(AttachmentReferenceType.DOCUMENT).attachmentHeader(header).build(),
			AttachmentReferenceEntity.builder().reference(doc2.toString()).type(AttachmentReferenceType.DOCUMENT).attachmentHeader(header).build(),
			AttachmentReferenceEntity.builder().reference(doc3.toString()).type(AttachmentReferenceType.DOCUMENT).attachmentHeader(header).build());

		try (MockedStatic<LoadedDocumentReferencesContextHolder> mockedLoadedDocumentReferencesContextHolder = Mockito.mockStatic(
			LoadedDocumentReferencesContextHolder.class)) {
			mockedLoadedDocumentReferencesContextHolder.when(LoadedDocumentReferencesContextHolder::getAllDocumentReferences)
				.thenReturn(Set.of(doc1, doc2, doc3));
			Mockito.when(attachmentReferenceJpaRepository.findAllByTypeAndReferenceInFetchHeader(ArgumentMatchers.eq(AttachmentReferenceType.DOCUMENT),
				ArgumentMatchers.any())).thenReturn(references);
			Mockito.when(thumbnailUtil.getThumbnailUrl(header)).thenReturn(thumbnailUrl);

			Map<String, Map<String, AttachmentThumbnailUrl>> result = loadThumbnailUrlsOperation.rpc();

			Assert.assertEquals(result.size(), 3);
			for (DocumentReference doc : List.of(doc1, doc2, doc3)) {
				Assert.assertEquals(result.get(doc.toString()).get("shared-attachment"), thumbnailUrl);
			}
		}
	}

	@Test(description = "Should return an empty map and never touch the holder or repository when no ThumbnailUtil bean is present")
	public void shouldReturnEmptyMapWhenThumbnailUtilBeanIsAbsent() throws IllegalAccessException {
		FieldUtils.writeField(loadThumbnailUrlsOperation, "thumbnailUtilOpt", Optional.empty(), true);

		try (MockedStatic<LoadedDocumentReferencesContextHolder> mockedLoadedDocumentReferencesContextHolder = Mockito.mockStatic(
			LoadedDocumentReferencesContextHolder.class)) {
			Map<String, Map<String, AttachmentThumbnailUrl>> result = loadThumbnailUrlsOperation.rpc();

			mockedLoadedDocumentReferencesContextHolder.verifyNoInteractions();
			Mockito.verifyNoInteractions(attachmentReferenceJpaRepository);
			Assert.assertTrue(result.isEmpty());
		}
	}

	@Test(description = "Should resolve the thumbnail URL once per distinct attachment when several documents reference the same one")
	public void shouldResolveThumbnailUrlOncePerDistinctAttachmentWhenSeveralDocumentsReferenceIt() {
		DocumentReference doc1 = new DocumentReference("BusinessPartner", "1");
		DocumentReference doc2 = new DocumentReference("BusinessPartner", "2");
		DocumentReference doc3 = new DocumentReference("BusinessPartner", "3");
		AttachmentHeaderEntity header = AttachmentHeaderEntity.builder().id("shared-attachment").build();

		List<AttachmentReferenceEntity> references = List.of(
			AttachmentReferenceEntity.builder().reference(doc1.toString()).type(AttachmentReferenceType.DOCUMENT).attachmentHeader(header).build(),
			AttachmentReferenceEntity.builder().reference(doc2.toString()).type(AttachmentReferenceType.DOCUMENT).attachmentHeader(header).build(),
			AttachmentReferenceEntity.builder().reference(doc3.toString()).type(AttachmentReferenceType.DOCUMENT).attachmentHeader(header).build());

		try (MockedStatic<LoadedDocumentReferencesContextHolder> mockedLoadedDocumentReferencesContextHolder = Mockito.mockStatic(
			LoadedDocumentReferencesContextHolder.class)) {
			mockedLoadedDocumentReferencesContextHolder.when(LoadedDocumentReferencesContextHolder::getAllDocumentReferences)
				.thenReturn(Set.of(doc1, doc2, doc3));
			Mockito.when(attachmentReferenceJpaRepository.findAllByTypeAndReferenceInFetchHeader(ArgumentMatchers.eq(AttachmentReferenceType.DOCUMENT),
				ArgumentMatchers.any())).thenReturn(references);
			Mockito.when(thumbnailUtil.getThumbnailUrl(header)).thenReturn(AttachmentThumbnailUrl.builder().build());

			loadThumbnailUrlsOperation.rpc();

			Mockito.verify(thumbnailUtil, Mockito.times(1)).getThumbnailUrl(header);
		}
	}

	@Test(description = "Should split the query into chunks when more references are loaded than the database accepts per statement")
	public void shouldSplitQueryIntoChunksWhenReferenceCountExceedsStatementLimit() {
		Set<DocumentReference> documentReferences = IntStream.rangeClosed(0, AttachmentReferenceJpaRepository.MAX_REFERENCES_PER_QUERY)
			.mapToObj(index -> new DocumentReference("BusinessPartner", String.valueOf(index)))
			.collect(Collectors.toSet());

		try (MockedStatic<LoadedDocumentReferencesContextHolder> mockedLoadedDocumentReferencesContextHolder = Mockito.mockStatic(
			LoadedDocumentReferencesContextHolder.class)) {
			mockedLoadedDocumentReferencesContextHolder.when(LoadedDocumentReferencesContextHolder::getAllDocumentReferences).thenReturn(documentReferences);
			Mockito.when(attachmentReferenceJpaRepository.findAllByTypeAndReferenceInFetchHeader(ArgumentMatchers.eq(AttachmentReferenceType.DOCUMENT),
				ArgumentMatchers.any())).thenReturn(List.of());

			loadThumbnailUrlsOperation.rpc();

			Mockito.verify(attachmentReferenceJpaRepository, Mockito.times(2))
				.findAllByTypeAndReferenceInFetchHeader(ArgumentMatchers.eq(AttachmentReferenceType.DOCUMENT),
					ArgumentMatchers.argThat(chunk -> !chunk.isEmpty() && chunk.size() <= AttachmentReferenceJpaRepository.MAX_REFERENCES_PER_QUERY));
		}
	}

	private static AttachmentReferenceEntity referenceEntity(String reference, String attachmentHeaderId) {
		return AttachmentReferenceEntity.builder()
			.reference(reference)
			.type(AttachmentReferenceType.DOCUMENT)
			.attachmentHeader(AttachmentHeaderEntity.builder().id(attachmentHeaderId).build())
			.build();
	}
}
