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

import java.io.IOException;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testng.Assert;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.AbstractSpringContextIT;
import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties.Initialization.Migration.OrphanedRelationshipLinks.Mode;
import com.mgmtp.a12.dataservices.constants.DocumentModelConstants;
import com.mgmtp.a12.dataservices.constants.PathConstants;
import com.mgmtp.a12.dataservices.constants.RelationshipModelConstants;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.relationship.RelationshipLinkService;
import com.mgmtp.a12.dataservices.relationship.spec.LinkDescriptor;
import com.mgmtp.a12.dataservices.relationship.spec.RelationshipRoleSpec;

/**
 * Exercises the orphan repair against hand-inserted relationship rows by invoking the shipped
 * migration step itself, not a copy of its logic, so that a change breaking the repair breaks this
 * test too.
 *
 * Only the relational path is covered here - every document in this test lives in the `DOCUMENT`
 * table. That a link whose document is served by a project's own `IDocumentRepository` survives the
 * repair is covered by the migration step's unit test, which can register such a repository without
 * reconfiguring the Spring context.
 *
 * `RELATIONSHIP_ORDER` has no document-reference column of its own - it is a `@SecondaryTable` of
 * `RELATIONSHIP_ROLE`, sharing its primary key - so every assertion here joins back to
 * `RELATIONSHIP_ROLE` to reach it.
 */
public class OrphanedLinkRepairIT extends AbstractSpringContextIT {

	private static final String ORPHANED_CONTRACT_ROLE_DOCREF = "Contract/does-not-exist-contract";
	private static final String ORPHANED_PARTNER_ROLE_DOCREF = "BusinessPartner/does-not-exist-partner";
	private static final String ORPHANED_LINK_DOCUMENT_DOCREF =
		RelationshipModelConstants.CONTRACT_COINSURED_BUSINESS_PARTNER_MODEL + "/does-not-exist-link-document";

	@Autowired
	private RelationshipLinkService relationshipLinkService;

	@Autowired
	private OrphanedRelationshipLinkRepairMigrationStep orphanedLinkRepair;

	private JdbcTemplate jdbcTemplate;

	@BeforeMethod
	public void setUp() throws IOException {
		cleanUpTestEnvironment();
		jdbcTemplate = new JdbcTemplate(dataSource);
		// the repair is off by default, so every test that expects it to act has to ask for it
		configureRepairMode(Mode.REPAIR);
		modelsFunctions.createModel(PathConstants.BUSINESS_PARTNER_SUPER_DOCUMENT_MODEL_PATH);
		modelsFunctions.createModel(PathConstants.BUSINESS_PARTNER_DOCUMENT_MODEL_PATH);
		modelsFunctions.createModel(PathConstants.CONTRACT_DOCUMENT_MODEL_PATH);
		modelsFunctions.createModel(PathConstants.COINSURED_ADDITIONAL_PARTNER_DOCUMENT_MODEL_PATH);
		createModel(resourceFunctions.loadResource(PathConstants.CONTRACT_COINSURED_BUSINESS_PARTNER_RELATIONSHIP_MODEL_PATH));
	}

	/**
	 * Restores the shipped default on the shared context's properties bean, so that no other test
	 * sharing the context inherits a repair that was switched on here.
	 */
	@AfterMethod
	public void tearDown() {
		configureRepairMode(Mode.DISABLED);
	}

	@Test(
		description = "Should delete only the orphaned relationship link, role and order rows when the repair statements run"
	)
	public void shouldDeleteOnlyOrphanedRowsWhenRepairRuns() {
		// given
		String orphanedLinkId = insertOrphanedLink();

		// when
		runRepair();

		// then
		Assert.assertEquals(countById("RELATIONSHIP_LINK", orphanedLinkId), 0L, "Expected the orphaned link row to be removed");
		Assert.assertEquals(countRoleRowsByRelationshipId(orphanedLinkId), 0L, "Expected the orphaned role rows to be removed");
		Assert.assertEquals(countOrderRowsByRelationshipId(orphanedLinkId), 0L, "Expected the orphaned order rows to be removed");
	}

	@Test(
		description = "Should leave an intact link, its roles and its order rows untouched when the repair statements run alongside orphaned rows"
	)
	public void shouldLeaveIntactLinksUntouchedWhenRepairRuns() {
		// given
		String intactLinkId = createIntactLink(createContractDocument(), createPartnerDocument());

		insertOrphanedLink();

		// when
		runRepair();

		// then
		Assert.assertEquals(countById("RELATIONSHIP_LINK", intactLinkId), 1L, "Expected the intact link row to survive the repair");
		Assert.assertEquals(countRoleRowsByRelationshipId(intactLinkId), 2L, "Expected both role rows of the intact link to survive the repair");
		Assert.assertEquals(countOrderRowsByRelationshipId(intactLinkId), 2L, "Expected both order rows of the intact link to survive the repair");
	}

	@Test(
		description = "Should delete the whole link including the role row that still resolves when only one of its roles is orphaned"
	)
	public void shouldDeleteWholeLinkWhenOnlyOneRoleIsOrphaned() {
		// given
		DocumentReference contractDocRef = createContractDocument();
		DocumentReference partnerDocRef = createPartnerDocument();
		String intactLinkId = createIntactLink(contractDocRef, partnerDocRef);
		// the shape the capped cascade actually leaves behind: one role points at the deleted
		// document, its sibling still resolves
		String halfOrphanedLinkId = insertLink(null, contractDocRef.toString(), ORPHANED_PARTNER_ROLE_DOCREF);

		// when
		runRepair();

		// then
		Assert.assertEquals(countById("RELATIONSHIP_LINK", halfOrphanedLinkId), 0L,
			"Expected the half-orphaned link row to be removed");
		Assert.assertEquals(countRoleRowsByRelationshipId(halfOrphanedLinkId), 0L,
			"Expected both role rows of the half-orphaned link to be removed, including the one that still resolves - a link cannot outlive one of its ends");
		Assert.assertEquals(countOrderRowsByRelationshipId(halfOrphanedLinkId), 0L,
			"Expected both order rows of the half-orphaned link to be removed");
		Assert.assertEquals(countById("RELATIONSHIP_LINK", intactLinkId), 1L,
			"Expected the intact link sharing both documents to survive the repair");
		Assert.assertEquals(countRoleRowsByRelationshipId(intactLinkId), 2L,
			"Expected both role rows of the intact link to survive the repair");
		Assert.assertEquals(countOrderRowsByRelationshipId(intactLinkId), 2L,
			"Expected both order rows of the intact link to survive the repair");
	}

	@Test(
		description = "Should delete the link when its own link document reference names a document that no longer exists"
	)
	public void shouldDeleteLinkWhenItsLinkDocumentIsMissing() {
		// given: both roles resolve, only the link's own link document is gone
		DocumentReference contractDocRef = createContractDocument();
		DocumentReference partnerDocRef = createPartnerDocument();
		String intactLinkId = createIntactLink(contractDocRef, partnerDocRef);
		String linkWithMissingLinkDocumentId =
			insertLink(ORPHANED_LINK_DOCUMENT_DOCREF, contractDocRef.toString(), partnerDocRef.toString());

		// when
		runRepair();

		// then
		Assert.assertEquals(countById("RELATIONSHIP_LINK", linkWithMissingLinkDocumentId), 0L,
			"Expected the link with the dangling link document reference to be removed");
		Assert.assertEquals(countRoleRowsByRelationshipId(linkWithMissingLinkDocumentId), 0L,
			"Expected the role rows of the link with the dangling link document reference to be removed");
		Assert.assertEquals(countOrderRowsByRelationshipId(linkWithMissingLinkDocumentId), 0L,
			"Expected the order rows of the link with the dangling link document reference to be removed");
		Assert.assertEquals(countById("RELATIONSHIP_LINK", intactLinkId), 1L,
			"Expected the intact link, whose own link document still resolves, to survive the repair");
	}

	@Test(
		description = "Should delete the link document of an orphaned link so that the repair leaves no orphaned document behind"
	)
	public void shouldDeleteLinkDocumentOfOrphanedLink() {
		// given: a link whose link document is intact, orphaned through one of its role documents
		DocumentReference contractDocRef = createContractDocument();
		DocumentReference linkDocumentDocRef = createLinkDocument();
		String orphanedLinkId = insertLink(linkDocumentDocRef.toString(), contractDocRef.toString(), ORPHANED_PARTNER_ROLE_DOCREF);

		Assert.assertEquals(countDocument(linkDocumentDocRef), 1L, "Expected the link document to exist before the repair");

		// when
		runRepair();

		// then
		Assert.assertEquals(countById("RELATIONSHIP_LINK", orphanedLinkId), 0L, "Expected the orphaned link row to be removed");
		Assert.assertEquals(countDocument(linkDocumentDocRef), 0L,
			"Expected the link document of the orphaned link to be deleted with it, instead of being left behind as an orphaned document");
	}

	@Test(
		description = "Should leave every orphaned row in place when the repair is disabled"
	)
	public void shouldLeaveOrphanedRowsUntouchedWhenRepairIsDisabled() {
		// given: the shipped default, which is what an upgrading project gets without opting in
		configureRepairMode(Mode.DISABLED);
		String orphanedLinkId = insertOrphanedLink();

		// when
		runRepair();

		// then
		Assert.assertEquals(countById("RELATIONSHIP_LINK", orphanedLinkId), 1L, "Expected the orphaned link row to survive the disabled repair");
		Assert.assertEquals(countRoleRowsByRelationshipId(orphanedLinkId), 2L, "Expected the orphaned role rows to survive the disabled repair");
		Assert.assertEquals(countOrderRowsByRelationshipId(orphanedLinkId), 2L, "Expected the orphaned order rows to survive the disabled repair");
	}

	@Test(
		description = "Should leave every orphaned row in place when the repair only detects"
	)
	public void shouldLeaveOrphanedRowsUntouchedWhenModeIsDetectOnly() {
		// given
		configureRepairMode(Mode.DETECT_ONLY);
		String orphanedLinkId = insertOrphanedLink();

		// when
		runRepair();

		// then: DETECT_ONLY reports, REPAIR is what removes data
		Assert.assertEquals(countById("RELATIONSHIP_LINK", orphanedLinkId), 1L, "Expected the orphaned link row to survive a detection-only run");
		Assert.assertEquals(countRoleRowsByRelationshipId(orphanedLinkId), 2L, "Expected the orphaned role rows to survive a detection-only run");
		Assert.assertEquals(countOrderRowsByRelationshipId(orphanedLinkId), 2L, "Expected the orphaned order rows to survive a detection-only run");
	}

	@Test(
		description = "Should keep the link document of an orphaned link when another link still uses it"
	)
	public void shouldKeepLinkDocumentStillUsedByAnotherLink() {
		// given: two links sharing one link document, only one of them orphaned
		DocumentReference contractDocRef = createContractDocument();
		DocumentReference partnerDocRef = createPartnerDocument();
		DocumentReference sharedLinkDocumentDocRef = createLinkDocument();
		String orphanedLinkId = insertLink(sharedLinkDocumentDocRef.toString(), contractDocRef.toString(), ORPHANED_PARTNER_ROLE_DOCREF);
		String intactLinkId = insertLink(sharedLinkDocumentDocRef.toString(), contractDocRef.toString(), partnerDocRef.toString());

		// when
		runRepair();

		// then
		Assert.assertEquals(countById("RELATIONSHIP_LINK", orphanedLinkId), 0L, "Expected the orphaned link row to be removed");
		Assert.assertEquals(countById("RELATIONSHIP_LINK", intactLinkId), 1L, "Expected the intact link sharing the link document to survive");
		Assert.assertEquals(countDocument(sharedLinkDocumentDocRef), 1L,
			"Expected the shared link document to survive, because the intact link still uses it");
	}

	/**
	 * Inserts one relationship link, its two roles and their order rows directly via SQL, with role
	 * document references that name no `DOCUMENT` row - the data shape this bug leaves behind when
	 * the cascade loop stops short of a document's link count.
	 *
	 * @return the id of the inserted, orphaned link
	 */
	private String insertOrphanedLink() {
		return insertLink(null, ORPHANED_CONTRACT_ROLE_DOCREF, ORPHANED_PARTNER_ROLE_DOCREF);
	}

	/**
	 * Inserts one relationship link, its two roles and their order rows directly via SQL, with the
	 * given document references. Going through SQL rather than {@link RelationshipLinkService} is
	 * what makes the dangling references possible in the first place - the service would reject them.
	 *
	 * @param linkDocumentDocRef the link's own `LINK_DOCUMENT_DOCREF`, or `null` for a link without
	 *                           a link document
	 * @param contractRoleDocRef the docref of the `Contract` role
	 * @param partnerRoleDocRef  the docref of the `BusinessPartner` role
	 * @return the id of the inserted link
	 */
	private String insertLink(String linkDocumentDocRef, String contractRoleDocRef, String partnerRoleDocRef) {
		String linkId = UUID.randomUUID().toString();
		String contractRoleId = UUID.randomUUID().toString();
		String partnerRoleId = UUID.randomUUID().toString();

		jdbcTemplate.update(
			"INSERT INTO RELATIONSHIP_LINK (ID, RELATIONSHIP_MODEL, CREATED_AT, LINK_DOCUMENT_DOCREF) VALUES (?, ?, CURRENT_TIMESTAMP, ?)",
			linkId, RelationshipModelConstants.CONTRACT_COINSURED_BUSINESS_PARTNER_MODEL, linkDocumentDocRef);

		jdbcTemplate.update(
			"INSERT INTO RELATIONSHIP_ROLE (ID, RELATIONSHIP_ID, ROLE_NAME, ROLE_DOCREF) VALUES (?, ?, ?, ?)",
			contractRoleId, linkId, RelationshipModelConstants.RoleConstants.CONTRACT_ROLE, contractRoleDocRef);
		jdbcTemplate.update(
			"INSERT INTO RELATIONSHIP_ROLE (ID, RELATIONSHIP_ID, ROLE_NAME, ROLE_DOCREF) VALUES (?, ?, ?, ?)",
			partnerRoleId, linkId, RelationshipModelConstants.RoleConstants.PARTNER_ROLE, partnerRoleDocRef);

		jdbcTemplate.update("INSERT INTO RELATIONSHIP_ORDER (ID, ROLE_ORDER) VALUES (?, ?)", contractRoleId, "0000000001");
		jdbcTemplate.update("INSERT INTO RELATIONSHIP_ORDER (ID, ROLE_ORDER) VALUES (?, ?)", partnerRoleId, "0000000002");

		return linkId;
	}

	/**
	 * Creates a link the regular way, through {@link RelationshipLinkService}, so that every docref
	 * it carries resolves to a live `DOCUMENT` row.
	 *
	 * The `ContractCoInsuredPartner` model declares `CoInsuredAdditionalFields` as its link document
	 * model, which makes a link document mandatory - creating the link without one is rejected by
	 * `DefaultRelationshipValidationSupport` before it ever reaches the database. A fresh link
	 * document is therefore created alongside each link, and because it resolves, it keeps the link
	 * out of the repair's garbage set.
	 *
	 * @param contractDocRef the docref of the `Contract` role
	 * @param partnerDocRef  the docref of the `BusinessPartner` role
	 * @return the id of the created link
	 */
	private String createIntactLink(DocumentReference contractDocRef, DocumentReference partnerDocRef) {
		LinkDescriptor linkDescriptor = new LinkDescriptor();
		linkDescriptor.setRelationshipModel(RelationshipModelConstants.CONTRACT_COINSURED_BUSINESS_PARTNER_MODEL);
		linkDescriptor.setEntities(List.of(
			new RelationshipRoleSpec(RelationshipModelConstants.RoleConstants.CONTRACT_ROLE, contractDocRef),
			new RelationshipRoleSpec(RelationshipModelConstants.RoleConstants.PARTNER_ROLE, partnerDocRef)));
		return relationshipLinkService.create(linkDescriptor, createLinkDocument()).getId();
	}

	private DocumentReference createLinkDocument() {
		return createDocument(DocumentModelConstants.COINSURED_ADDITIONAL_FIELDS_MODEL, PathConstants.DOCUMENTS_PATH + "CoInsuredAdditionalFields-1.json")
			.getMetadata().getDocRef();
	}

	private DocumentReference createContractDocument() {
		return createDocument(DocumentModelConstants.CONTRACT_DOCUMENT_MODEL, PathConstants.DOCUMENTS_PATH + "Contract-1.json")
			.getMetadata().getDocRef();
	}

	private DocumentReference createPartnerDocument() {
		return createDocument(DocumentModelConstants.BUSINESS_PARTNER_DOCUMENT_MODEL, PathConstants.DOCUMENTS_PATH + "BusinessPartnerSuper-1.json")
			.getMetadata().getDocRef();
	}

	/**
	 * Runs the shipped migration step, so that the repair under test is the one that ships rather
	 * than a restatement of it.
	 *
	 * The step is idempotent and carries its own transaction, so calling it straight from the test
	 * reproduces what the migration runner does on upgrade.
	 */
	private void runRepair() {
		orphanedLinkRepair.repairOrphanedRelationshipLinks();
	}

	/**
	 * Selects the mode the repair runs in, on the shared context's properties bean.
	 *
	 * {@link #setUp()} resets it before every test, so a test that switches the repair off cannot
	 * leak that state into the next one.
	 *
	 * @param mode the mode to configure
	 */
	private void configureRepairMode(Mode mode) {
		dataServicesCoreProperties.getInitialization().getMigration().getOrphanedRelationshipLinks().setMode(mode);
	}

	/**
	 * Counts `DOCUMENT` rows for the given reference, which the converter persists as model name and
	 * id in two separate columns.
	 *
	 * @param docRef the document reference to look for
	 * @return `1` if the document exists, `0` otherwise
	 */
	private long countDocument(DocumentReference docRef) {
		Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM DOCUMENT WHERE MODEL_NAME = ? AND ID = ?", Long.class,
			docRef.getDocumentModelName(), docRef.getDocumentId());
		return count == null ? 0L : count;
	}

	private long countById(String table, String id) {
		Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE ID = ?", Long.class, id);
		return count == null ? 0L : count;
	}

	private long countRoleRowsByRelationshipId(String linkId) {
		Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM RELATIONSHIP_ROLE WHERE RELATIONSHIP_ID = ?", Long.class, linkId);
		return count == null ? 0L : count;
	}

	private long countOrderRowsByRelationshipId(String linkId) {
		Long count = jdbcTemplate.queryForObject(
			"SELECT COUNT(*) FROM RELATIONSHIP_ORDER ro JOIN RELATIONSHIP_ROLE rr ON ro.ID = rr.ID WHERE rr.RELATIONSHIP_ID = ?",
			Long.class, linkId);
		return count == null ? 0L : count;
	}
}
