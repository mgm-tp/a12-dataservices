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

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;
import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties.Initialization.Migration.OrphanedRelationshipLinks.Mode;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.DocumentService;
import com.mgmtp.a12.dataservices.document.persistence.IDocumentRepository;
import com.mgmtp.a12.dataservices.migration.MigrationStep;
import com.mgmtp.a12.dataservices.migration.MigrationTask;
import com.mgmtp.a12.dataservices.relationship.RelationshipLink;
import com.mgmtp.a12.dataservices.relationship.RelationshipRole;
import com.mgmtp.a12.dataservices.relationship.persistence.RelationshipLinkRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Deletes relationship links that an earlier version of the document delete cascade left behind.
 *
 * That cascade stopped after the first 100 links of a deleted document, so every further link kept
 * pointing at a document that no longer exists. Such a link is unreachable through the relationship
 * API and keeps its `RELATIONSHIP_ROLE` and `RELATIONSHIP_ORDER` rows alive with it.
 *
 * Deciding what is orphaned takes two steps, and the second one is what keeps the repair safe for
 * projects that store documents outside the relational store:
 *
 * . {@link RelationshipLinkRepository#findOrphanedLinkIdCandidates(int, int)} asks the link store
 *   for *candidates* - links whose docrefs it cannot resolve itself.
 * . Every candidate is then re-checked against *all* registered
 *   {@link IDocumentRepository} implementations. Document persistence is a pluggable extension
 *   point, so a docref the relational store does not know may still be served by a project's own
 *   repository. A link is deleted only when no repository at all can produce the document.
 *
 * The repair therefore cannot delete links whose documents live in a custom repository, and it is
 * limited to stores that implement the candidate query - the default implementation of that method
 * returns nothing, which opts a store out entirely.
 *
 * A link's own link document is deleted with it, the way
 * {@link com.mgmtp.a12.dataservices.relationship.RelationshipLinkService#delete(String)} does it,
 * so the repair does not trade orphaned links for orphaned link documents. It is skipped when
 * another link still uses the same link document, which would make the deletion fail.
 *
 * Nothing of this happens unless a project asks for it. The step is governed by
 * `mgmtp.a12.dataservices.initialization.migration.orphaned-relationship-links.mode`:
 *
 * - `DISABLED`, the default: the step does no work at all - it issues no query and deletes nothing.
 * - `DETECT_ONLY`: the candidate queries run and every orphaned link is reported in the log, but
 *   nothing is deleted.
 * - `REPAIR`: the orphaned links that were found are deleted.
 *
 * Detecting and deleting are two decisions rather than one, because the candidate queries walk the
 * whole link table and can delay server initialization on a large database, and because what this
 * step calls an orphan a project may still consider meaningful data. `DETECT_ONLY` shows what
 * `REPAIR` would delete before anything is deleted.
 *
 * The task therefore runs on every migration rather than once: it has to stay available for the run
 * in which a project selects a mode, and in `DISABLED` it returns without touching the database.
 *
 * The work happens inside the migration task's own transaction. A database with a very large number
 * of orphaned links consequently produces one correspondingly long-running transaction.
 */
@Slf4j
@RequiredArgsConstructor
@Component
@MigrationStep(
	name = "repairOrphanedRelationshipLinks",
	version = "39.2.0",
	author = "Data Services",
	description = "Detects, and when configured to do so deletes, relationship links whose documents no longer exist in any document repository."
)
public class OrphanedRelationshipLinkRepairMigrationStep {

	/**
	 * Number of candidate ids fetched per round. Candidates are rare - in a healthy database there
	 * are none at all - so this only bounds the single query that proves there is nothing to do.
	 */
	private static final int CANDIDATE_CHUNK_SIZE = 100;

	private final RelationshipLinkRepository relationshipLinkRepository;

	private final DocumentService documentService;

	private final List<IDocumentRepository> documentRepositories;

	private final DataServicesCoreProperties dataServicesCoreProperties;

	/**
	 * Walks the candidate links in chunks, reporting those no document repository can account for and,
	 * in `REPAIR` mode, deleting them.
	 *
	 * Returns without querying anything in `DISABLED` mode, which is the default.
	 *
	 * Links that stay in the database - intact candidates, and detected orphans in a `DETECT_ONLY`
	 * run - stay in the candidate set, so the offset advances past them; deleted ones disappear from
	 * it. The loop therefore terminates in either mode.
	 *
	 * The transaction is declared here rather than left to the migration runner, so that the roles
	 * of a candidate link - a lazily mapped collection - can still be read when the method is
	 * invoked directly.
	 */
	@Transactional
	@MigrationTask(name = "repairOrphanedRelationshipLinks", runAlways = true)
	public void repairOrphanedRelationshipLinks() {
		Mode mode = dataServicesCoreProperties.getInitialization().getMigration().getOrphanedRelationshipLinks().getMode();

		if (mode == Mode.DISABLED) {
			log.debug("Orphaned relationship link repair skipped: "
				+ "mgmtp.a12.dataservices.initialization.migration.orphaned-relationship-links.mode is {}", Mode.DISABLED);
			return;
		}

		boolean deletionEnabled = mode == Mode.REPAIR;

		int offset = 0;
		int keptCandidates = 0;
		int detectedLinks = 0;
		int deletedLinks = 0;

		while (true) {
			List<String> candidateIds = relationshipLinkRepository.findOrphanedLinkIdCandidates(offset, CANDIDATE_CHUNK_SIZE);
			if (candidateIds.isEmpty()) {
				break;
			}

			for (String candidateId : candidateIds) {
				Optional<? extends RelationshipLink> candidate = relationshipLinkRepository.findById(candidateId);
				if (candidate.isEmpty()) {
					// Gone in the meantime - nothing left to repair, and it will not be offered again.
					continue;
				}

				if (!isOrphaned(candidate.get())) {
					keptCandidates++;
					offset++;
					continue;
				}

				detectedLinks++;

				if (deletionEnabled) {
					deleteWithLinkDocument(candidate.get());
					deletedLinks++;
				} else {
					log.info("Orphaned relationship link [{}] detected, kept: "
						+ "mgmtp.a12.dataservices.initialization.migration.orphaned-relationship-links.mode is {}", candidateId, Mode.DETECT_ONLY);
					offset++;
				}
			}

			if (deletionEnabled) {
				relationshipLinkRepository.flush();
			}
		}

		log.info("Orphaned relationship link repair finished: mode={}, detectedLinks={}, deletedLinks={}, keptCandidates={}",
			mode, detectedLinks, deletedLinks, keptCandidates);
	}

	/**
	 * Deletes the link and, when it owns one that still exists, its link document.
	 *
	 * The order is the one {@link com.mgmtp.a12.dataservices.relationship.RelationshipLinkService}
	 * uses, and it is mandatory: deleting a document that is still the link document of some link is
	 * rejected with an `IntegrityException`. The link row is therefore removed and flushed first, so
	 * that the check guarding the document deletion no longer sees it.
	 *
	 * @param link the orphaned link to remove; must not be `null`
	 */
	private void deleteWithLinkDocument(RelationshipLink link) {
		DocumentReference linkDocumentDocRef = deletableLinkDocumentOf(link);

		relationshipLinkRepository.delete(link.getId());

		if (linkDocumentDocRef != null) {
			relationshipLinkRepository.flush();
			documentService.delete(linkDocumentDocRef);
		}
	}

	/**
	 * Returns the link document to delete along with the link, or `null` when there is nothing to
	 * delete.
	 *
	 * There is nothing to delete when the link has no link document, when no repository can produce
	 * it any more - that missing document is what made the link a candidate in the first place - or
	 * when another link still uses it. The last case is checked rather than provoked: letting the
	 * deletion fail would mark the migration's transaction rollback-only and take the whole repair
	 * down with it.
	 *
	 * @param link the orphaned link being removed; must not be `null`
	 * @return the link document reference to delete, or `null` if none should be deleted
	 */
	private DocumentReference deletableLinkDocumentOf(RelationshipLink link) {
		DocumentReference linkDocumentDocRef = link.getLinkDocumentDocRef();
		if (linkDocumentDocRef == null || isMissingFromEveryRepository(linkDocumentDocRef)) {
			return null;
		}

		long usingLinks = relationshipLinkRepository.countByLinkInDocumentDocRefs(List.of(linkDocumentDocRef));
		if (usingLinks > 1) {
			log.warn("Keeping link document {} of orphaned link [{}]: it is still used by {} other links",
				linkDocumentDocRef, link.getId(), usingLinks - 1);
			return null;
		}

		return linkDocumentDocRef;
	}

	/**
	 * A link is orphaned when any document it references - one of its roles, or its own link
	 * document - cannot be produced by any document repository.
	 *
	 * @param link the candidate link; must not be `null`
	 * @return `true` if the link references at least one document that no repository knows
	 */
	private boolean isOrphaned(RelationshipLink link) {
		return Stream.concat(
				Stream.ofNullable(link.getLinkDocumentDocRef()),
				link.getRoles().values().stream().map(RelationshipRole::getDocRef))
			.anyMatch(this::isMissingFromEveryRepository);
	}

	/**
	 * Asks every registered document repository, not just the relational one, whether it can produce
	 * the referenced document.
	 *
	 * @param docRef the document reference to resolve; must not be `null`
	 * @return `true` if no repository has the document
	 */
	private boolean isMissingFromEveryRepository(DocumentReference docRef) {
		boolean missing = documentRepositories.stream().noneMatch(repository -> repository.existsByDocumentReference(docRef));
		if (missing) {
			log.debug("No document repository can resolve docRef={}", docRef);
		}
		return missing;
	}
}
