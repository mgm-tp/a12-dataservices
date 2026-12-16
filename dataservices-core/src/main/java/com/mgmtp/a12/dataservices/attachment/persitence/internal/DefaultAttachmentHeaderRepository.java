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

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import org.apache.commons.lang3.time.StopWatch;
import org.hibernate.NonUniqueObjectException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import com.mgmtp.a12.dataservices.attachment.AttachmentAnnotation;
import com.mgmtp.a12.dataservices.attachment.AttachmentHeader;
import com.mgmtp.a12.dataservices.attachment.AttachmentReference;
import com.mgmtp.a12.dataservices.attachment.AttachmentReferenceType;
import com.mgmtp.a12.dataservices.attachment.TypeOfTheContent;
import com.mgmtp.a12.dataservices.attachment.internal.AttachmentMapper;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.entity.AttachmentAnnotationEntity;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.entity.AttachmentHeaderEntity;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.entity.AttachmentReferenceEntity;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.repository.AttachmentHeaderJpaRepository;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.repository.AttachmentReferenceJpaRepository;
import com.mgmtp.a12.dataservices.attachment.persitence.AttachmentHeaderRepository;
import com.mgmtp.a12.dataservices.common.exception.NotFoundException;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.exception.ExceptionKeys;
import com.mgmtp.a12.dataservices.exception.ExceptionMessages;
import com.mgmtp.a12.dataservices.exception.IntegrityException;
import com.mgmtp.a12.dataservices.internal.DocumentationDiagram;
import com.mgmtp.a12.dataservices.reference.GenericReference;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@DocumentationDiagram
@RequiredArgsConstructor @Slf4j
public class DefaultAttachmentHeaderRepository implements AttachmentHeaderRepository {

	private final AttachmentHeaderJpaRepository attachmentHeaderJpaRepository;
	private final AttachmentReferenceJpaRepository attachmentReferenceJpaRepository;
	private final AttachmentMapper attachmentMapper;

	@Transactional
	@Override public void create(@NonNull AttachmentHeader header) {
		StopWatch stopWatch = StopWatch.createStarted();
		if (header.getTypeOfTheContent() == null) {
			header.setTypeOfTheContent(TypeOfTheContent.ATTACHMENT_SECURED);
		}
		AttachmentHeaderEntity headerEntity = attachmentMapper.toAttachmentHeaderEntity(header);
		try {
			// `headerEntity` is new, so Spring Data runs `persist` and never merges into a stored row.
			attachmentHeaderJpaRepository.saveAndFlush(headerEntity);
		} catch (DataIntegrityViolationException e) {
			// The Spring Data proxy wraps the Hibernate exception. `persist` throws `NonUniqueObjectException` if this transaction
			// already manages an entity with the Attachment Identifier. `flush` throws `ConstraintViolationException` if the row already exists.
			if (e.getCause() instanceof NonUniqueObjectException || e.getCause() instanceof ConstraintViolationException) {
				log.debug("Attachment header [{}] cannot be created because of a constraint violation", header.getAttachmentId(), e);
				throw new IntegrityException(ExceptionKeys.ATTACHMENT_INTEGRITY_ERROR_KEY,
					ExceptionMessages.ATTACHMENT_ID_IN_USE_MESSAGE.formatted(header.getAttachmentId()), e);
			}
			throw e;
		}
		log.trace("Attachment header [{}] saved to database in [{}] ms", header.getAttachmentId(), stopWatch.getTime());
	}

	@Transactional
	@Override public AttachmentHeader replaceAnnotations(@NonNull String attachmentId, @NonNull List<AttachmentAnnotation> annotations) {
		StopWatch stopWatch = StopWatch.createStarted();
		AttachmentHeaderEntity headerEntity = attachmentHeaderJpaRepository.findById(attachmentId)
			.orElseThrow(() -> new NotFoundException(ExceptionKeys.ATTACHMENT_NOT_FOUND_ERROR_KEY,
				"Unable to replace the annotations of attachment %s.".formatted(attachmentId)));
		List<AttachmentAnnotationEntity> newAnnotations = attachmentMapper.buildAttachmentAnnotationEntities(annotations);
		if (headerEntity.getAnnotations() == null) {
			headerEntity.setAnnotations(new ArrayList<>(newAnnotations));
		} else {
			// Keep the collection instance, because `orphanRemoval` deletes the annotations that this call removes.
			headerEntity.getAnnotations().clear();
			headerEntity.getAnnotations().addAll(newAnnotations);
		}
		AttachmentHeader header = attachmentMapper.toAttachmentHeader(attachmentHeaderJpaRepository.saveAndFlush(headerEntity));
		log.trace("Annotations of attachment header [{}] replaced in database in [{}] ms", attachmentId, stopWatch.getTime());
		return header;
	}

	@Transactional(readOnly = true)
	@Override public boolean exists(@NonNull String attachmentId) {
		return attachmentHeaderJpaRepository.existsById(attachmentId);
	}

	@Transactional(readOnly = true)
	@Override public Optional<AttachmentHeader> findById(@NonNull String attachmentId) {
		return findHeaderByIdInternal(attachmentId, attachmentMapper::toAttachmentHeader);
	}

	@Transactional(readOnly = true)
	@Override public Optional<AttachmentHeader> findByIdWithoutCollections(@NonNull String attachmentId) {
		return findHeaderByIdInternal(attachmentId, attachmentMapper::toAttachmentHeaderWithoutCollections);
	}

	private Optional<AttachmentHeader> findHeaderByIdInternal(String attachmentId, Function<AttachmentHeaderEntity, AttachmentHeader> mapper) {
		StopWatch stopWatch = StopWatch.createStarted();
		Optional<AttachmentHeader> attachmentHeader = attachmentHeaderJpaRepository.findById(attachmentId).map(mapper);
		log.trace("Attachment header [{}] loaded from database in [{}] ms", attachmentId, stopWatch.getTime());
		return attachmentHeader;
	}

	@Transactional(readOnly = true)
	@Override public Optional<AttachmentHeader> findByIdWithReferences(@NonNull String attachmentId) {
		StopWatch stopWatch = StopWatch.createStarted();
		Optional<AttachmentHeader> attachmentHeader = attachmentHeaderJpaRepository.findWithReferencesById(attachmentId)
			.map(attachmentMapper::toAttachmentHeaderWithoutAnnotations);
		log.trace("Attachment header [{}] loaded from database without annotations in [{}] ms", attachmentId, stopWatch.getTime());
		return attachmentHeader;
	}

	@Transactional(readOnly = true)
	@Override public List<AttachmentHeader> findUnassignedAttachmentsOlderThan(Instant threshold) {
		StopWatch stopWatch = StopWatch.createStarted();
		List<AttachmentHeader> attachmentHeaders = attachmentHeaderJpaRepository.findUnassignedAndNotDirtyAttachmentsOlderThan(threshold)
			.stream()
			.map(attachmentMapper::toAttachmentHeader)
			.toList();
		log.trace("Attachment headers for unassigned attachments older than [{}] loaded from database in [{}] ms", threshold, stopWatch.getTime());
		return attachmentHeaders;
	}

	@Transactional
	@Override public void delete(@NonNull String attachmentId) {
		StopWatch stopWatch = StopWatch.createStarted();
		attachmentHeaderJpaRepository.findById(attachmentId)
			.ifPresent(entity -> {
				attachmentReferenceJpaRepository.deleteAllInBatch(entity.removeAllReferences());
				attachmentHeaderJpaRepository.delete(entity);
			});
		log.trace("Attachment header of attachment [{}] deleted from database in [{}] ms", attachmentId, stopWatch.getTime());
	}

	@Transactional
	@Override public void addReference(@NonNull AttachmentHeader header, @NonNull AttachmentReference<?> reference) {
		StopWatch stopWatch = StopWatch.createStarted();
		AttachmentHeaderEntity headerEntity = attachmentHeaderJpaRepository.findById(header.getAttachmentId())
			.orElseThrow(() -> new NotFoundException(ExceptionKeys.ATTACHMENT_GENERAL_ERROR_KEY,
			"Unable to assign attachment %s to final destination.".formatted(header.getAttachmentId())));
		attachmentReferenceJpaRepository.save(headerEntity.addReference(attachmentMapper.buildAttachmentReferenceEntity(reference)));
		log.trace("Attachment reference for attachment header [{}] stored in database in [{}] ms", header.getAttachmentId(), stopWatch.getTime());
	}

	@Transactional
	@Override public void removeReference(@NonNull AttachmentHeader header, @NonNull AttachmentReference<? extends GenericReference> reference) {
		StopWatch stopWatch = StopWatch.createStarted();
		attachmentReferenceJpaRepository.findByAttachmentHeaderIdAndReference(header.getAttachmentId(), reference.getReference().toString())
			.ifPresent(attachmentReferenceEntity -> {
				AttachmentHeaderEntity attachmentHeaderEntity = attachmentReferenceEntity.getAttachmentHeader();
				AttachmentReferenceEntity entity = attachmentHeaderEntity.removeReference(attachmentReferenceEntity);
				attachmentReferenceJpaRepository.delete(entity);
			});
		log.trace("Attachment reference for attachment header [{}] removed from database in [{}] ms", header.getAttachmentId(), stopWatch.getTime());
	}

	@Override public List<AttachmentReferenceEntity> findAndRemoveReferencesFor(@NonNull Collection<DocumentReference> documentReferences) {
		List<AttachmentReferenceEntity> attachmentReferences = attachmentReferenceJpaRepository.findAllByTypeAndReferenceIn(AttachmentReferenceType.DOCUMENT, documentReferences.stream().map(DocumentReference::toString).toList());
		attachmentReferenceJpaRepository.deleteAllInBatch(attachmentReferences);
		return attachmentReferences;
	}

	@Override public boolean referenceExists(@NonNull AttachmentHeader header, @NonNull AttachmentReference<? extends GenericReference> reference) {
		StopWatch stopWatch = StopWatch.createStarted();
		boolean result = attachmentReferenceJpaRepository.existsByAttachmentHeaderIdAndReference(header.getAttachmentId(), reference.getReference().toString());
		log.trace("Reference existence query executed for the attachment [{}] in [{}] ms", header.getAttachmentId(), stopWatch.getTime());
		return result;
	}
}
