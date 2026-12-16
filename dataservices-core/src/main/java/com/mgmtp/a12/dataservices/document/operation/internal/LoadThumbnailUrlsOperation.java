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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import com.mgmtp.a12.dataservices.attachment.AttachmentReferenceType;
import com.mgmtp.a12.dataservices.attachment.AttachmentThumbnailUrl;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.entity.AttachmentReferenceEntity;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.repository.AttachmentReferenceJpaRepository;
import com.mgmtp.a12.dataservices.attachment.persitence.internal.ThumbnailUtil;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.operation.CoreOperationConstants;
import com.mgmtp.a12.dataservices.rpc.RemoteOperation;
import com.mgmtp.a12.dataservices.utils.internal.LoadedDocumentReferencesContextHolder;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Internal operation to load thumbnails for attachments of all documents loaded in single web request. It is achieved by storing documents in request context
 * which is then processed to load thumbnails.
 */
@Slf4j
@RemoteOperation(name = CoreOperationConstants.LOAD_THUMBNAIL_URLS_INTERNAL_OPERATION, group = CoreOperationConstants.A12_INTERNAL_OPERATIONS_GROUP, isMutation = false)
@RequiredArgsConstructor
public class LoadThumbnailUrlsOperation {

	private final Optional<ThumbnailUtil> thumbnailUtilOpt;
	private final AttachmentReferenceJpaRepository attachmentReferenceJpaRepository;

	/**
	 * Method takes no parameters as documents are taken from request context.
	 *
	 * @return Returns a map where the keys are document references, and the values are
	 *  * maps with keys representing attachment IDs and values representing associated thumbnail URLs.
	 */
	public Map<String, Map<String, AttachmentThumbnailUrl>> rpc() {
		// When attachments are disabled and there is no ThumbnailUtil bean , dataservices still return an empty result.
		if (thumbnailUtilOpt.isEmpty()) {
			return new HashMap<>();
		}

		Set<DocumentReference> documentReferences = LoadedDocumentReferencesContextHolder.getAllDocumentReferences();
		if (documentReferences.isEmpty()) {
			return new HashMap<>();
		}

		List<String> references = documentReferences.stream()
			.map(DocumentReference::toString)
			.toList();
		ThumbnailUtil thumbnailUtil = thumbnailUtilOpt.get();

		List<AttachmentReferenceEntity> attachmentReferences = findAttachmentReferences(references);
		Map<String, AttachmentThumbnailUrl> thumbnailUrlsByAttachmentId = resolveThumbnailUrls(attachmentReferences, thumbnailUtil);

		return attachmentReferences.stream()
			.collect(Collectors.groupingBy(AttachmentReferenceEntity::getReference,
				Collectors.toMap(r -> r.getAttachmentHeader().getId(),
					r -> thumbnailUrlsByAttachmentId.get(r.getAttachmentHeader().getId()),
					(first, second) -> first)));
	}

	/**
	 * Queries the references in chunks, so that the `in` list never exceeds the maximum number of bind parameters of the database.
	 */
	private List<AttachmentReferenceEntity> findAttachmentReferences(List<String> references) {
		List<AttachmentReferenceEntity> attachmentReferences = new ArrayList<>();
		for (int offset = 0; offset < references.size(); offset += AttachmentReferenceJpaRepository.MAX_REFERENCES_PER_QUERY) {
			List<String> chunk = references.subList(offset, Math.min(offset + AttachmentReferenceJpaRepository.MAX_REFERENCES_PER_QUERY, references.size()));
			attachmentReferences.addAll(attachmentReferenceJpaRepository.findAllByTypeAndReferenceInFetchHeader(AttachmentReferenceType.DOCUMENT, chunk));
		}
		return attachmentReferences;
	}

	/**
	 * Resolves the thumbnail URLs once per distinct attachment, as several documents may reference the same attachment.
	 */
	private static Map<String, AttachmentThumbnailUrl> resolveThumbnailUrls(List<AttachmentReferenceEntity> attachmentReferences,
		ThumbnailUtil thumbnailUtil) {
		Map<String, AttachmentThumbnailUrl> thumbnailUrlsByAttachmentId = new HashMap<>();
		attachmentReferences.forEach(reference -> thumbnailUrlsByAttachmentId.computeIfAbsent(reference.getAttachmentHeader().getId(),
			attachmentId -> thumbnailUtil.getThumbnailUrl(reference.getAttachmentHeader())));
		return thumbnailUrlsByAttachmentId;
	}
}
