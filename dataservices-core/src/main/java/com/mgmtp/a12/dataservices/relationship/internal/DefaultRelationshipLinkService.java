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
package com.mgmtp.a12.dataservices.relationship.internal;

import java.io.StringReader;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.jetbrains.annotations.NotNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

import com.mgmtp.a12.dataservices.common.exception.NotFoundException;
import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.DocumentService;
import com.mgmtp.a12.dataservices.document.support.DocumentSupport;
import com.mgmtp.a12.dataservices.exception.ExceptionCodes;
import com.mgmtp.a12.dataservices.exception.ExceptionKeys;
import com.mgmtp.a12.dataservices.exception.IntegrityException;
import com.mgmtp.a12.dataservices.model.relationship.persistence.RelationshipModelLoader;
import com.mgmtp.a12.dataservices.relationship.OffsetBasedPageRequest;
import com.mgmtp.a12.dataservices.relationship.RelationshipLink;
import com.mgmtp.a12.dataservices.relationship.RelationshipLinkService;
import com.mgmtp.a12.dataservices.relationship.RelationshipLinkSpecification;
import com.mgmtp.a12.dataservices.relationship.RelationshipRole;
import com.mgmtp.a12.dataservices.relationship.events.RelationshipLinkAfterCreateEvent;
import com.mgmtp.a12.dataservices.relationship.events.RelationshipLinkAfterDeleteEvent;
import com.mgmtp.a12.dataservices.relationship.events.RelationshipLinkAfterUpdateEvent;
import com.mgmtp.a12.dataservices.relationship.exception.RelationshipValidationException;
import com.mgmtp.a12.dataservices.relationship.factory.RelationshipLinkFactory;
import com.mgmtp.a12.dataservices.relationship.model.RelationshipModel;
import com.mgmtp.a12.dataservices.relationship.persistence.RelationshipLinkRepository;
import com.mgmtp.a12.dataservices.relationship.spec.LinkDescriptor;
import com.mgmtp.a12.dataservices.relationship.validation.RelationshipValidationSupport;
import com.mgmtp.a12.kernel.md.document.apiV2.immutable.DocumentV2;

import jakarta.annotation.Nullable;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import static com.mgmtp.a12.dataservices.relationship.internal.RelationshipSortConstants.ID_FIELD_NAME;

@Slf4j
@RequiredArgsConstructor
public class DefaultRelationshipLinkService implements RelationshipLinkService {

	static final int CASCADE_DELETE_CHUNK_SIZE = 500;

	/**
	 * Number of relationship link ids {@link #deleteByRoleDocRefs} loads per iteration, initialised to
	 * `CASCADE_DELETE_CHUNK_SIZE`.
	 *
	 * It is not loop state: the cascade reads it and never writes it, so the nested document delete
	 * that re-enters {@link #deleteByRoleDocRefs} is unaffected.
	 */
	private int cascadeDeleteChunkSize = CASCADE_DELETE_CHUNK_SIZE;

	private final RelationshipLinkRepository repository;
	private final RelationshipLinkFactory relationshipLinkFactory;
	private final RelationshipModelLoader modelLoader;
	private final DocumentSupport documentSupport;
	private final DataServicesCoreProperties properties;
	private final ApplicationEventPublisher eventPublisher;
	private final DocumentService documentService;
	private final RelationshipValidationSupport relationshipValidationSupport;

	@Transactional
	@Override public RelationshipLink create(@NonNull LinkDescriptor linkDescriptor) {
		RelationshipLink relationshipLink = relationshipLinkFactory.createLink(linkDescriptor, null);
		return createInRepository(relationshipLink);
	}

	@Transactional
	@Override public RelationshipLink create(@NonNull LinkDescriptor linkDescriptor, @NonNull String linkDocument) {
		RelationshipModel relationshipModel = modelLoader.loadModel(linkDescriptor.getRelationshipModel());
		String linkDocumentModelName = relationshipModel.getContent().getLinkDocumentModel();
		DocumentReference docRef = createLinkDocument(linkDocumentModelName, linkDocument);
		if (Objects.equals(linkDocumentModelName, docRef.getDocumentModelName())) {
			RelationshipLink newLink = relationshipLinkFactory.createLink(linkDescriptor, docRef);
			return createInRepository(newLink);
		} else {
			throw new AssertionError("Link document model mismatch for relationship %s and document %s. Expected model is %s.".formatted(
				relationshipModel.getHeader().getId(), docRef, linkDocumentModelName));
		}
	}

	@Transactional
	@Override public RelationshipLink create(@NonNull LinkDescriptor linkDescriptor, @NonNull DocumentReference linkDocRef) {
		RelationshipLink relationshipLink = relationshipLinkFactory.createLink(linkDescriptor, linkDocRef);
		return createInRepository(relationshipLink);
	}

	@Transactional
	@Override public RelationshipLink replaceLinkDocument(@NonNull String id, @NonNull LinkDescriptor linkDescriptor, @Nullable String linkDocument) {
		String relationshipModelName = linkDescriptor.getRelationshipModel();
		RelationshipModel relationshipModel = modelLoader.loadModel(relationshipModelName);

		RelationshipLink relationshipLink = load(id);
		DocumentReference originalLinkDocumentDocRef = relationshipLink.getLinkDocumentDocRef();

		relationshipValidationSupport.validateLinkCharacteristic(linkDescriptor);
		relationshipValidationSupport.validateLink(relationshipLink, linkDescriptor);
		relationshipValidationSupport.validateLinkDocument(linkDocument, relationshipModel);

		DocumentReference newLinkDocRef = (Objects.isNull(linkDocument) || linkDocument.isBlank()) ?
			null :
			createLinkDocument(relationshipModel.getContent().getLinkDocumentModel(), linkDocument);

		relationshipLink.setLinkDocumentDocRef(newLinkDocRef);

		if (Objects.nonNull(originalLinkDocumentDocRef)) {
			documentService.delete(originalLinkDocumentDocRef);
		}

		RelationshipLink updatedLink = repository.update(id, relationshipLink);

		eventPublisher.publishEvent(new RelationshipLinkAfterUpdateEvent(relationshipModel, relationshipLink));

		log.debug("Relationship Link has been modified for relationship [{}] between documents {}", relationshipLink.getRelationshipModel(),
			updatedLink.getRoles().values().stream().map(RelationshipRole::getDocRef).toArray());

		return updatedLink;
	}

	@Transactional
	@Override public RelationshipLink exchangeLinkEndpoints(@NonNull LinkDescriptor linkDescriptor, @NonNull String linkId) {
		RelationshipModel targetRelationshipModel = modelLoader.loadModel(linkDescriptor.getRelationshipModel());
		RelationshipLink originalLink = load(linkId);

		boolean modelMatches = targetRelationshipModel.getHeader().getId().equals(originalLink.getRelationshipModel());

		if (!modelMatches) {
			throw new RelationshipValidationException(
				new RelationshipValidationException.Builder(
					ExceptionCodes.RELATIONSHIP_RELINK_DOCUMENT_NOT_COMPATIBLE_EXCEPTION_CODE,
					ExceptionKeys.RELATIONSHIP_RELINK_DOCUMENT_NOT_COMPATIBLE_ERROR_KEY,
					"Relink outside of relationship model is not allowed",
					"Relink outside of relationship model is not allowed"
				)
			);
		}

		RelationshipLink relationshipLink = relationshipLinkFactory.createLink(linkDescriptor, originalLink.getLinkDocumentDocRef());
		RelationshipLink newLink = createInRepository(relationshipLink);

		originalLink.setLinkDocumentDocRef(null);
		delete(originalLink.getId());
		return newLink;
	}

	@Transactional
	@Override public void delete(@NonNull String id) {
		RelationshipLink linkToDelete = repository.findById(id).orElse(null);
		if (Objects.isNull(linkToDelete)) {
			// Already gone - nothing to delete.
			return;
		}

		// Loaded for authorization and for the after-delete event; `null` if the model is gone.
		RelationshipModel relationshipModel = loadModelForDelete(linkToDelete);

		repository.delete(linkToDelete.getId());

		if (Objects.nonNull(linkToDelete.getLinkDocumentDocRef())) {
			// Deleting an already deleted link document is a no-op, so the call needs no guard. A
			// NotFoundException from here means the link document's model or its repository is gone;
			// it must propagate, because the participating transaction is rolled back either way.
			documentService.delete(linkToDelete.getLinkDocumentDocRef());
		}

		if (Objects.nonNull(relationshipModel)) {
			eventPublisher.publishEvent(new RelationshipLinkAfterDeleteEvent(relationshipModel, linkToDelete));
			log.debug("Relationship Link has been deleted for relationship [{}] between documents {}",
				relationshipModel.getHeader().getId(), linkToDelete.getRoles().values().stream().map(RelationshipRole::getDocRef).toArray());
		}
	}

	/**
	 * Loads the relationship model of a link that is about to be deleted, for the authorization check and
	 * for the after-delete event payload.
	 *
	 * Returns `null` when the model no longer exists. The link must still be removed in that case: a link
	 * whose model is gone can never be loaded, modified or deleted through the model-bound API again, so
	 * refusing to delete it would keep it - and its role rows - alive forever, outliving the documents it
	 * points at. Only the lookup failure is tolerated; an authorization denial propagates.
	 *
	 * @param link the link to be deleted; must not be `null`.
	 * @return the relationship model of `link`, or `null` if that model no longer exists.
	 */
	@Nullable private RelationshipModel loadModelForDelete(RelationshipLink link) {
		try {
			return modelLoader.loadModel(link.getRelationshipModel());
		} catch (NotFoundException ignored) {
			log.warn("Relationship model [{}] of link [{}] no longer exists - deleting the link without publishing an after-delete event",
				link.getRelationshipModel(), link.getId());
			return null;
		}
	}

	@Transactional
	@Override public void deleteAllByIds(@NonNull Set<String> ids) {
		ids.forEach(this::delete);
	}

	@Override public RelationshipLink load(@NonNull String id) throws NotFoundException {
		return repository.findById(id)
			.map(relationshipLink -> {
				// load model for authorization
				modelLoader.loadModel(relationshipLink.getRelationshipModel());
				return relationshipLink;
			})
			.orElseThrow(
				() -> new NotFoundException(ExceptionKeys.RELATIONSHIP_LINK_NOT_FOUND_ERROR_KEY, "Relationship link [%s] not found".formatted(id)));
	}

	@Override public Page<? extends RelationshipLink> load(@NonNull RelationshipLinkSpecification specification, Pageable pageable) {
		RelationshipModel model = modelLoader.loadModel(specification.getRelationshipModelName());
		Pageable newPage = enforcePage(pageable, properties.getQuery().getMaxLinksSize());

		return listLinks(specification, model, newPage);
	}


	@Transactional
	@Override public void deleteByRoleDocRefs(Collection<DocumentReference> documentReferences) {
		Set<String> previousChunkIds = null;
		while (true) {
			// Sorted by id, not unsorted: the progress check below compares the id set of consecutive
			// iterations, and without a stable row order two queries over the same stuck rows could
			// return different subsets, so the check would never fire and the loop would spin.
			Page<? extends RelationshipLink> chunk = repository.findAllByRoleDocRef(
				documentReferences, OffsetBasedPageRequest.firstPage(cascadeDeleteChunkSize, Sort.by(ID_FIELD_NAME)));
			if (!chunk.hasContent()) {
				break;
			}

			Set<String> chunkIds = chunk.getContent().stream().map(RelationshipLink::getId)
				.collect(Collectors.toCollection(LinkedHashSet::new));
			// Fail closed rather than leaving the rows behind. Throwing rolls the enclosing document
			// delete back, so a document is never deleted while links still point at it.
			if (chunkIds.equals(previousChunkIds)) {
				throw new IntegrityException(
					"Relationship link cascade delete made no progress for document references %s - %d link(s) could not be removed: %s"
						.formatted(documentReferences, chunkIds.size(), chunkIds));
			}
			previousChunkIds = chunkIds;

			deleteAllByIds(chunkIds);
			repository.flush();
		}
	}

	@Override public long countByLinkDocumentDocRefIn(Collection<DocumentReference> documentReferences) {
		return repository.countByLinkInDocumentDocRefs(documentReferences);
	}

	@Override public long countLinksInDirection(String relationshipModelName, RelationshipRole sourceRole, RelationshipRole targetRole) {
		return repository.countByRoles(relationshipModelName, sourceRole, targetRole);
	}

	@Override public long countLinksForDocumentInRole(@NonNull String relationshipModelName, @NonNull String role, @NonNull DocumentReference docRef) {
		return repository.countByRole(relationshipModelName, role, docRef);
	}

	@Override public long countByRelationshipModel(String relationshipModelName) {
		return repository.countByRelationshipModel(relationshipModelName);
	}

	private DocumentReference createLinkDocument(String linkDocumentModel, String linkDocumentContent) {
		DocumentV2 linkDoc = documentSupport.convertJSONToDocument(linkDocumentModel, new StringReader(linkDocumentContent));
		return documentService.create(linkDoc, null).getMetadata().getDocRef();
	}

	private static Pageable enforcePage(Pageable pageable, Integer maxResultsPerPage) {
		return pageable.getPageSize() > maxResultsPerPage ? PageRequest.of(pageable.getPageNumber(), maxResultsPerPage, pageable.getSort()) : pageable;
	}

	private void checkRoleNameExistInModel(String roleName, RelationshipModel relationshipModel) {
		relationshipModel.getEntityCharacteristicsFromRole(roleName);
	}

	private RelationshipLink createInRepository(RelationshipLink relationshipLink) {
		RelationshipLink createdLink = repository.create(relationshipLink);
		RelationshipModel relationshipModel = modelLoader.loadModel(relationshipLink.getRelationshipModel());
		eventPublisher.publishEvent(new RelationshipLinkAfterCreateEvent(relationshipModel, createdLink));
		if (log.isDebugEnabled()) {
			log.debug("Relationship Link has been created for relationship [{}] between documents {}",
				relationshipModel.getHeader().getId(),
				relationshipLink.getRoles().values().stream().map(RelationshipRole::getDocRef).toArray());
		}
		return createdLink;
	}

	private Page<? extends RelationshipLink> listLinks(@NotNull RelationshipLinkSpecification specification, RelationshipModel model,
		Pageable page) {
		if (Objects.isNull(specification.getTargetFilter()) && Objects.isNull(specification.getSourceFilter())) {
			return repository.findByRelationshipModelName(specification.getRelationshipModelName(), page);
		}

		checkRoleNameExistInModel(specification.getSourceFilter().name(), model);
		if (Objects.isNull(specification.getTargetFilter())) {
			return repository.findByRelationshipModelNameAndSource(
				specification.getRelationshipModelName(),
				specification.getSourceFilter().name(),
				specification.getSourceFilter().docRef(),
				page
			);
		}

		checkRoleNameExistInModel(specification.getTargetFilter().name(), model);
		return repository.findByRelationshipModelNameAndSourceAndTarget(
			specification.getRelationshipModelName(),
			specification.getSourceFilter().name(),
			specification.getSourceFilter().docRef(),
			specification.getTargetFilter().name(),
			specification.getTargetFilter().docRef(),
			page
		);
	}
}
