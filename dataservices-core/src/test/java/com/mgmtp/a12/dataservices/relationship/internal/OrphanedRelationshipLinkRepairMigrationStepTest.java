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
import java.util.Map;
import java.util.Optional;

import org.mockito.InOrder;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;
import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties.Initialization.Migration.OrphanedRelationshipLinks.Mode;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.DocumentService;
import com.mgmtp.a12.dataservices.document.persistence.IDocumentRepository;
import com.mgmtp.a12.dataservices.relationship.RelationshipLink;
import com.mgmtp.a12.dataservices.relationship.RelationshipRole;
import com.mgmtp.a12.dataservices.relationship.persistence.RelationshipLinkRepository;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies that the orphan repair asks every registered document repository before deleting a link,
 * and that it only does so when a project has switched the repair on.
 *
 * Document persistence is a pluggable extension point, so the relational store not knowing a docref
 * does not mean the document is gone - a project's own repository may serve it. These tests pin the
 * rule that only a document no repository at all can produce makes its link an orphan.
 *
 * Unless a test says otherwise, the repair runs in `REPAIR` mode, so that the rules above are
 * exercised rather than the configuration gate in front of them.
 */
public class OrphanedRelationshipLinkRepairMigrationStepTest {

	/** Mirrors the candidate chunk size the migration step pages with. */
	private static final int CHUNK_SIZE = 100;

	private static final String ORPHANED_LINK_ID = "orphaned-link";
	private static final String CUSTOM_STORED_LINK_ID = "custom-stored-link";

	private static final DocumentReference RELATIONAL_DOC_REF = new DocumentReference("Contract", "contract-1");
	private static final DocumentReference CUSTOM_STORED_DOC_REF = new DocumentReference("InMemoryModel", "in-memory-1");
	private static final DocumentReference VANISHED_DOC_REF = new DocumentReference("Contract", "deleted-contract");
	private static final DocumentReference LINK_DOC_REF = new DocumentReference("CoInsuredAdditionalFields", "link-document-1");

	private RelationshipLinkRepository relationshipLinkRepository;
	private DocumentService documentService;
	private IDocumentRepository relationalDocumentRepository;
	private IDocumentRepository customDocumentRepository;
	private DataServicesCoreProperties dataServicesCoreProperties;

	@BeforeMethod
	public void setUp() {
		relationshipLinkRepository = mock(RelationshipLinkRepository.class);
		documentService = mock(DocumentService.class);
		relationalDocumentRepository = mock(IDocumentRepository.class);
		customDocumentRepository = mock(IDocumentRepository.class);
		dataServicesCoreProperties = new DataServicesCoreProperties();

		givenRepairMode(Mode.REPAIR);

		when(relationalDocumentRepository.existsByDocumentReference(RELATIONAL_DOC_REF)).thenReturn(true);
		when(customDocumentRepository.existsByDocumentReference(CUSTOM_STORED_DOC_REF)).thenReturn(true);
	}

	@Test(description = "Should delete a candidate link when no document repository can resolve its role document")
	public void shouldDeleteCandidateWhenNoRepositoryResolvesItsDocument() {
		// Given
		givenCandidates(ORPHANED_LINK_ID);
		givenLink(ORPHANED_LINK_ID, null, RELATIONAL_DOC_REF, VANISHED_DOC_REF);

		// When
		newRepairStep(relationalDocumentRepository, customDocumentRepository).repairOrphanedRelationshipLinks();

		// Then
		verify(relationshipLinkRepository).delete(ORPHANED_LINK_ID);
	}

	@Test(description = "Should keep a candidate link when a custom document repository still serves its role document")
	public void shouldKeepCandidateWhenCustomRepositoryServesItsDocument() {
		// Given: the relational store offers the link as a candidate because it has no row for the
		// document, but the project's own repository stores it
		givenCandidates(CUSTOM_STORED_LINK_ID);
		givenLink(CUSTOM_STORED_LINK_ID, null, RELATIONAL_DOC_REF, CUSTOM_STORED_DOC_REF);

		// When
		newRepairStep(relationalDocumentRepository, customDocumentRepository).repairOrphanedRelationshipLinks();

		// Then
		verify(relationshipLinkRepository, never()).delete(CUSTOM_STORED_LINK_ID);
	}

	@Test(description = "Should keep a candidate link when a custom document repository still serves its link document")
	public void shouldKeepCandidateWhenCustomRepositoryServesItsLinkDocument() {
		// Given
		givenCandidates(CUSTOM_STORED_LINK_ID);
		givenLink(CUSTOM_STORED_LINK_ID, CUSTOM_STORED_DOC_REF, RELATIONAL_DOC_REF, RELATIONAL_DOC_REF);

		// When
		newRepairStep(relationalDocumentRepository, customDocumentRepository).repairOrphanedRelationshipLinks();

		// Then
		verify(relationshipLinkRepository, never()).delete(CUSTOM_STORED_LINK_ID);
	}

	@Test(description = "Should delete a candidate link whose document only a repository that is not registered would serve")
	public void shouldDeleteCandidateWhenTheServingRepositoryIsNotRegistered() {
		// Given: the same link as in the keep case, but the custom repository is absent from the
		// context - the repair can only account for repositories that are actually registered
		givenCandidates(CUSTOM_STORED_LINK_ID);
		givenLink(CUSTOM_STORED_LINK_ID, null, RELATIONAL_DOC_REF, CUSTOM_STORED_DOC_REF);

		// When
		newRepairStep(relationalDocumentRepository).repairOrphanedRelationshipLinks();

		// Then
		verify(relationshipLinkRepository).delete(CUSTOM_STORED_LINK_ID);
	}

	@Test(description = "Should delete the link document of an orphaned link, after the link row itself is gone")
	public void shouldDeleteLinkDocumentOfOrphanedLink() {
		// Given: the link is orphaned through a vanished role document, but still owns a link document
		givenCandidates(ORPHANED_LINK_ID);
		givenLink(ORPHANED_LINK_ID, LINK_DOC_REF, RELATIONAL_DOC_REF, VANISHED_DOC_REF);
		when(relationalDocumentRepository.existsByDocumentReference(LINK_DOC_REF)).thenReturn(true);
		when(relationshipLinkRepository.countByLinkInDocumentDocRefs(List.of(LINK_DOC_REF))).thenReturn(1L);

		// When
		newRepairStep(relationalDocumentRepository).repairOrphanedRelationshipLinks();

		// Then: deleting a document still referenced as a link document is rejected, so the link row
		// must be gone and flushed before the document deletion is attempted
		InOrder inOrder = inOrder(relationshipLinkRepository, documentService);
		inOrder.verify(relationshipLinkRepository).delete(ORPHANED_LINK_ID);
		inOrder.verify(relationshipLinkRepository).flush();
		inOrder.verify(documentService).delete(LINK_DOC_REF);
	}

	@Test(description = "Should keep a link document that another link still uses")
	public void shouldKeepLinkDocumentUsedByAnotherLink() {
		// Given
		givenCandidates(ORPHANED_LINK_ID);
		givenLink(ORPHANED_LINK_ID, LINK_DOC_REF, RELATIONAL_DOC_REF, VANISHED_DOC_REF);
		when(relationalDocumentRepository.existsByDocumentReference(LINK_DOC_REF)).thenReturn(true);
		when(relationshipLinkRepository.countByLinkInDocumentDocRefs(List.of(LINK_DOC_REF))).thenReturn(2L);

		// When
		newRepairStep(relationalDocumentRepository).repairOrphanedRelationshipLinks();

		// Then
		verify(relationshipLinkRepository).delete(ORPHANED_LINK_ID);
		verify(documentService, never()).delete(LINK_DOC_REF);
	}

	@Test(description = "Should not attempt to delete a link document that no repository can produce any more")
	public void shouldNotDeleteLinkDocumentThatIsAlreadyGone() {
		// Given: the vanished link document is what makes the link a candidate
		givenCandidates(ORPHANED_LINK_ID);
		givenLink(ORPHANED_LINK_ID, VANISHED_DOC_REF, RELATIONAL_DOC_REF, RELATIONAL_DOC_REF);

		// When
		newRepairStep(relationalDocumentRepository).repairOrphanedRelationshipLinks();

		// Then
		verify(relationshipLinkRepository).delete(ORPHANED_LINK_ID);
		verify(documentService, never()).delete(VANISHED_DOC_REF);
	}

	@Test(description = "Should advance past a kept candidate instead of offering it again forever")
	public void shouldAdvancePastKeptCandidate() {
		// Given: the candidate survives the repair, so it stays in the candidate set and would be
		// returned again unless the offset moves past it
		when(relationshipLinkRepository.findOrphanedLinkIdCandidates(0, CHUNK_SIZE)).thenReturn(List.of(CUSTOM_STORED_LINK_ID));
		when(relationshipLinkRepository.findOrphanedLinkIdCandidates(1, CHUNK_SIZE)).thenReturn(List.of());
		givenLink(CUSTOM_STORED_LINK_ID, null, RELATIONAL_DOC_REF, CUSTOM_STORED_DOC_REF);

		// When
		newRepairStep(relationalDocumentRepository, customDocumentRepository).repairOrphanedRelationshipLinks();

		// Then
		verify(relationshipLinkRepository).findOrphanedLinkIdCandidates(1, CHUNK_SIZE);
	}

	@Test(description = "Should skip a candidate that disappeared between the candidate query and the repair")
	public void shouldSkipCandidateThatDisappearedConcurrently() {
		// Given
		givenCandidates(ORPHANED_LINK_ID);
		when(relationshipLinkRepository.findById(ORPHANED_LINK_ID)).thenReturn(Optional.empty());

		// When
		newRepairStep(relationalDocumentRepository).repairOrphanedRelationshipLinks();

		// Then
		verify(relationshipLinkRepository, never()).delete(ORPHANED_LINK_ID);
	}

	@Test(description = "Should not even look for candidates when the repair is disabled")
	public void shouldDoNothingWhenModeIsDisabled() {
		// Given: the shipped default
		givenRepairMode(Mode.DISABLED);
		givenCandidates(ORPHANED_LINK_ID);
		givenLink(ORPHANED_LINK_ID, null, RELATIONAL_DOC_REF, VANISHED_DOC_REF);

		// When
		newRepairStep(relationalDocumentRepository).repairOrphanedRelationshipLinks();

		// Then: the candidate query is what can run long, so it must not be issued either
		verify(relationshipLinkRepository, never()).findOrphanedLinkIdCandidates(anyInt(), anyInt());
		verify(relationshipLinkRepository, never()).delete(ORPHANED_LINK_ID);
	}

	@Test(description = "Should report an orphaned link but keep it when the repair only detects")
	public void shouldDetectWithoutDeletingWhenModeIsDetectOnly() {
		// Given
		givenRepairMode(Mode.DETECT_ONLY);
		when(relationshipLinkRepository.findOrphanedLinkIdCandidates(0, CHUNK_SIZE)).thenReturn(List.of(ORPHANED_LINK_ID));
		when(relationshipLinkRepository.findOrphanedLinkIdCandidates(1, CHUNK_SIZE)).thenReturn(List.of());
		givenLink(ORPHANED_LINK_ID, LINK_DOC_REF, RELATIONAL_DOC_REF, VANISHED_DOC_REF);

		// When
		newRepairStep(relationalDocumentRepository).repairOrphanedRelationshipLinks();

		// Then: the detected link stays in the candidate set, so the offset has to advance past it
		verify(relationshipLinkRepository).findOrphanedLinkIdCandidates(1, CHUNK_SIZE);
		verify(relationshipLinkRepository, never()).delete(ORPHANED_LINK_ID);
		verify(documentService, never()).delete(LINK_DOC_REF);
	}

	private OrphanedRelationshipLinkRepairMigrationStep newRepairStep(IDocumentRepository... documentRepositories) {
		return new OrphanedRelationshipLinkRepairMigrationStep(relationshipLinkRepository, documentService, List.of(documentRepositories),
			dataServicesCoreProperties);
	}

	/**
	 * Selects the mode the repair runs in.
	 *
	 * @param mode the mode to configure
	 */
	private void givenRepairMode(Mode mode) {
		dataServicesCoreProperties.getInitialization().getMigration().getOrphanedRelationshipLinks().setMode(mode);
	}

	/**
	 * Makes the link store offer the given ids once, and nothing on any later round. Offsets that
	 * are not stubbed fall back to Mockito's empty-list default, which ends the loop.
	 *
	 * @param candidateIds the ids to offer as repair candidates
	 */
	private void givenCandidates(String... candidateIds) {
		when(relationshipLinkRepository.findOrphanedLinkIdCandidates(0, CHUNK_SIZE)).thenReturn(List.of(candidateIds), List.of());
	}

	/**
	 * Stubs a link with two roles and an optional link document.
	 *
	 * @param linkId             the id the link is found under
	 * @param linkDocumentDocRef the link's own link document reference, or `null` for none
	 * @param contractDocRef     the docref of the first role
	 * @param partnerDocRef      the docref of the second role
	 */
	private void givenLink(String linkId, DocumentReference linkDocumentDocRef, DocumentReference contractDocRef,
		DocumentReference partnerDocRef) {
		RelationshipLink link = mock(RelationshipLink.class);
		when(link.getId()).thenReturn(linkId);
		when(link.getLinkDocumentDocRef()).thenReturn(linkDocumentDocRef);
		when(link.getRoles()).thenAnswer(invocation -> Map.of(
			"Contract", roleWithDocRef(contractDocRef),
			"Partner", roleWithDocRef(partnerDocRef)));

		when(relationshipLinkRepository.findById(linkId)).thenAnswer(invocation -> Optional.of(link));
	}

	private RelationshipRole roleWithDocRef(DocumentReference docRef) {
		RelationshipRole role = mock(RelationshipRole.class);
		when(role.getDocRef()).thenReturn(docRef);
		return role;
	}
}
