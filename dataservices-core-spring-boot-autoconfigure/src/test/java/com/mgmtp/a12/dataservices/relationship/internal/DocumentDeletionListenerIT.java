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

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.constants.DocumentModelConstants;
import com.mgmtp.a12.dataservices.constants.PathConstants;
import com.mgmtp.a12.dataservices.constants.RelationshipModelConstants;
import com.mgmtp.a12.dataservices.document.DataServicesDocument;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.DocumentService;
import com.mgmtp.a12.dataservices.exception.IntegrityException;
import com.mgmtp.a12.dataservices.relationship.OffsetBasedPageRequest;
import com.mgmtp.a12.dataservices.relationship.RelationshipLink;
import com.mgmtp.a12.dataservices.relationship.RelationshipLinkService;
import com.mgmtp.a12.dataservices.relationship.persistence.RelationshipLinkRepository;
import com.mgmtp.a12.dataservices.relationship.spec.LinkDescriptor;
import com.mgmtp.a12.dataservices.relationship.spec.RelationshipRoleSpec;
import com.mgmtp.a12.dataservices.rpc.links.AbstractLinkIT;

public class DocumentDeletionListenerIT extends AbstractLinkIT {

	/**
	 * Chunk size the cascade is lowered to while the multi-chunk test runs.
	 *
	 * The production default of `CASCADE_DELETE_CHUNK_SIZE` would require a fixture of more than 500
	 * links, and `createLinks` costs two documents per link. Lowering the chunk size instead exercises
	 * the identical loop at a fixture size the test environment can afford.
	 */
	private static final int REDUCED_CASCADE_DELETE_CHUNK_SIZE = 5;

	private static final String REENTRANT_LINK_DOCUMENT_MODEL = "ReentrantLinkDocument";
	private static final String REENTRANT_LINK_DOCUMENT_SOURCE_ROLE = "LinkDocumentRole";
	private static final String REENTRANT_LINK_DOCUMENT_TARGET_ROLE = "PartnerRole";

	private static final String REENTRANT_LINK_DOCUMENT_MODEL_CONTENT = """
		{
		  "header": {
		    "id": "%s",
		    "modelType": "relationship",
		    "modelVersion": "4.0.0",
		    "locales": [ { "code": "en" } ],
		    "labels": [ { "locale": "en", "text": "Reentrant link document" } ],
		    "modelReferences": [
		      { "purpose": "Document model", "modelType": "document", "alias": "LinkDocumentRole", "reference": "CoInsuredAdditionalFields" },
		      { "purpose": "Document model", "modelType": "document", "alias": "PartnerRole", "reference": "BusinessPartnerSuper" }
		    ],
		    "annotations": [ { "name": "roles", "value": "admin,guest,ModelRead" } ]
		  },
		  "content": {
		    "labels": [ { "locale": "en", "text": "Reentrant link document" } ],
		    "duplicatesAllowed": true,
		    "entityCharacteristics": [
		      {
		        "role": "%s",
		        "labels": [ { "locale": "en", "text": "Link document" } ],
		        "documentModel": "CoInsuredAdditionalFields",
		        "ordered": false,
		        "linkConstraints": { "multiplicity": { "unbounded": true, "upperLimit": null } }
		      },
		      {
		        "role": "%s",
		        "labels": [ { "locale": "en", "text": "Partner" } ],
		        "documentModel": "BusinessPartnerSuper",
		        "ordered": false,
		        "linkConstraints": { "multiplicity": { "unbounded": true, "upperLimit": null } }
		      }
		    ]
		  }
		}
		""".formatted(REENTRANT_LINK_DOCUMENT_MODEL, REENTRANT_LINK_DOCUMENT_SOURCE_ROLE, REENTRANT_LINK_DOCUMENT_TARGET_ROLE);

	@Autowired
	private DocumentService documentService;

	@Autowired
	private RelationshipLinkService relationshipLinkService;

	@Autowired
	private DefaultRelationshipLinkService defaultRelationshipLinkService;

	@Test(expectedExceptions = IntegrityException.class)
	public void onDeleteDocument_documentIsUsedAsLinkDocument() {
		// given
		DataServicesDocument coInsuredAdditionalFields = createDocument(DocumentModelConstants.COINSURED_ADDITIONAL_FIELDS_MODEL, PathConstants.DOCUMENTS_PATH + "CoInsuredAdditionalFields-1.json");
		createPartnerContractLinkWithLinkDocRef(contract1DocRef, partner1DocRef, coInsuredAdditionalFields.getMetadata().getDocRef());

		// then
		documentService.delete(coInsuredAdditionalFields.getMetadata().getDocRef());
	}

	@Test(expectedExceptions = IntegrityException.class)
	public void onDeleteMultiDocuments_documentIsUsedAsLinkDocument() {
		// given
		DataServicesDocument coInsuredAdditionalFields1 = createDocument(DocumentModelConstants.COINSURED_ADDITIONAL_FIELDS_MODEL, PathConstants.DOCUMENTS_PATH + "CoInsuredAdditionalFields-1.json");
		DataServicesDocument coInsuredAdditionalFields2 = createDocument(DocumentModelConstants.COINSURED_ADDITIONAL_FIELDS_MODEL, PathConstants.DOCUMENTS_PATH + "CoInsuredAdditionalFields-1.json");
		createPartnerContractLinkWithLinkDocRef(contract1DocRef, partner1DocRef, coInsuredAdditionalFields1.getMetadata().getDocRef());

		// then
		documentService.deleteAll(List.of(coInsuredAdditionalFields1.getMetadata().getDocRef(), coInsuredAdditionalFields2.getMetadata().getDocRef()));
	}

	/**
	 * Link counts bracketing `OffsetBasedPageRequest.DEFAULT_MAX_RESULTS`, the cap that used to
	 * truncate the delete cascade: one below it, exactly it, and one above it.
	 *
	 * Counts further above the cap add no coverage - the only other threshold on this path is
	 * `DefaultRelationshipLinkService.CASCADE_DELETE_CHUNK_SIZE`, which
	 * {@link #shouldRunLoopMoreThanOnceWhenLinkCountExceedsChunkSize} covers on its own.
	 *
	 * @return the link counts to delete a document with, one per invocation
	 */
	@DataProvider(name = "linkCountsAroundTheDefaultMaxResultsCap")
	public Object[][] linkCountsAroundTheDefaultMaxResultsCap() {
		return new Object[][] {
			{ OffsetBasedPageRequest.DEFAULT_MAX_RESULTS - 1 },
			{ OffsetBasedPageRequest.DEFAULT_MAX_RESULTS },
			{ OffsetBasedPageRequest.DEFAULT_MAX_RESULTS + 1 }
		};
	}

	@Test(
		dataProvider = "linkCountsAroundTheDefaultMaxResultsCap",
		description = "Should remove all relationship link, role and order rows when deleting a document whose link count sits around the default max results cap"
	)
	public void shouldRemoveAllLinkRowsWhenDeletingDocumentWithLinkCount(int linkCount) {
		// given
		DocumentReference partnerDocRef = createDocument(DocumentModelConstants.BUSINESS_PARTNER_DOCUMENT_MODEL, PathConstants.DOCUMENTS_PATH + "BusinessPartnerSuper-1.json")
			.getMetadata().getDocRef();
		createLinks(partnerDocRef, linkCount);

		// when
		documentService.delete(partnerDocRef);

		// then
		assertNoLinkRowsReference(partnerDocRef);
	}

	@Test(
		description = "Should remove all relationship link, role and order rows for every document when multi-deleting fifty documents with three links each"
	)
	public void shouldRemoveAllLinkRowsWhenMultiDeletingFiftyDocumentsWithThreeLinksEach() {
		// given
		int documentCount = 50;
		int linksPerDocument = 3;
		List<DocumentReference> partnerDocRefs = new ArrayList<>(documentCount);
		for (int i = 0; i < documentCount; i++) {
			DocumentReference partnerDocRef = createDocument(DocumentModelConstants.BUSINESS_PARTNER_DOCUMENT_MODEL, PathConstants.DOCUMENTS_PATH + "BusinessPartnerSuper-1.json")
				.getMetadata().getDocRef();
			createLinks(partnerDocRef, linksPerDocument);
			partnerDocRefs.add(partnerDocRef);
		}

		// when
		documentService.deleteAll(partnerDocRefs);

		// then
		partnerDocRefs.forEach(this::assertNoLinkRowsReference);
	}

	@Test(
		description = "Should query relationship link ids in more than one disjoint chunk when the deleted document's link count exceeds the chunk size"
	)
	public void shouldRunLoopMoreThanOnceWhenLinkCountExceedsChunkSize() {
		// given
		DocumentReference partnerDocRef = createDocument(DocumentModelConstants.BUSINESS_PARTNER_DOCUMENT_MODEL, PathConstants.DOCUMENTS_PATH + "BusinessPartnerSuper-1.json")
			.getMetadata().getDocRef();
		int linkCount = REDUCED_CASCADE_DELETE_CHUNK_SIZE + 2;
		createLinks(partnerDocRef, linkCount);

		List<Set<String>> capturedChunks = new ArrayList<>();
		RelationshipLinkRepository recordingRepository = recordingChunksOf(capturedChunks);

		// when
		runWithFieldOverwritten("repository", recordingRepository, defaultRelationshipLinkService,
			() -> runWithFieldOverwritten("cascadeDeleteChunkSize", REDUCED_CASCADE_DELETE_CHUNK_SIZE, defaultRelationshipLinkService,
				() -> documentService.delete(partnerDocRef)));

		// then
		assertNoLinkRowsReference(partnerDocRef);

		List<Set<String>> nonEmptyChunks = capturedChunks.stream().filter(chunk -> !chunk.isEmpty()).toList();
		Assert.assertTrue(nonEmptyChunks.size() >= 2, "Expected at least two non-empty chunks but captured " + capturedChunks);
		Assert.assertTrue(Collections.disjoint(nonEmptyChunks.get(0), nonEmptyChunks.get(1)),
			"Expected the first two non-empty captured chunks to contain disjoint relationship link ids but got " + capturedChunks);
	}

	@Test(
		description = "Should complete the cascading delete without an IntegrityException when a deleted link's link document is itself linked as a role in a further relationship"
	)
	public void shouldCompleteRecursionWhenLinkDocumentIsItselfLinked() {
		// given
		DocumentReference partnerDocRef = createDocument(DocumentModelConstants.BUSINESS_PARTNER_DOCUMENT_MODEL, PathConstants.DOCUMENTS_PATH + "BusinessPartnerSuper-1.json")
			.getMetadata().getDocRef();
		int linkCount = OffsetBasedPageRequest.DEFAULT_MAX_RESULTS + 1;
		int reentrantLinkCount = 20;
		List<DocumentReference> linkDocRefs = createLinks(partnerDocRef, linkCount);

		createModel(REENTRANT_LINK_DOCUMENT_MODEL_CONTENT);
		List<DocumentReference> secondLevelPartnerDocRefs = new ArrayList<>(reentrantLinkCount);
		for (DocumentReference linkDocRef : linkDocRefs.subList(0, reentrantLinkCount)) {
			DocumentReference secondLevelPartnerDocRef = createDocument(DocumentModelConstants.BUSINESS_PARTNER_DOCUMENT_MODEL, PathConstants.DOCUMENTS_PATH + "BusinessPartnerSuper-1.json")
				.getMetadata().getDocRef();
			LinkDescriptor linkDescriptor = new LinkDescriptor();
			linkDescriptor.setRelationshipModel(REENTRANT_LINK_DOCUMENT_MODEL);
			linkDescriptor.setEntities(List.of(
				new RelationshipRoleSpec(REENTRANT_LINK_DOCUMENT_SOURCE_ROLE, linkDocRef),
				new RelationshipRoleSpec(REENTRANT_LINK_DOCUMENT_TARGET_ROLE, secondLevelPartnerDocRef)));
			relationshipLinkService.create(linkDescriptor);
			secondLevelPartnerDocRefs.add(secondLevelPartnerDocRef);
		}

		// when
		documentService.delete(partnerDocRef);

		// then
		assertNoLinkRowsReference(partnerDocRef);
		linkDocRefs.forEach(linkDocRef -> Assert.assertTrue(documentService.load(linkDocRef).isEmpty(),
			"Expected link document [%s] to be deleted together with its first-level relationship link".formatted(linkDocRef)));
		secondLevelPartnerDocRefs.forEach(this::assertNoLinkRowsReference);
	}

	/**
	 * Wraps the real `RelationshipLinkRepository` bean in a delegating proxy that appends the id set
	 * of every `findAllByRoleDocRef` result to `capturedChunks`, in call order, and otherwise behaves
	 * exactly like the bean.
	 *
	 * A `Mockito.spy` cannot be used here. The bean is a Spring CGLIB proxy, so a spy of it inherits
	 * `Advised`; while the stubbing is still half-built, Mockito's `SpringMockResolver` calls
	 * `getTargetSource()` on it to unwrap it, Mockito records that call as the one being stubbed, and
	 * the stubbing aborts with an `UnfinishedStubbingException`. Delegating to the bean itself also
	 * keeps its transactional advice in place, which a spy of the unwrapped target would drop.
	 *
	 * @param capturedChunks the list each returned chunk's id set is appended to
	 * @return a repository that delegates to the real bean and records the chunks on the side
	 */
	@SuppressWarnings("unchecked")
	private RelationshipLinkRepository recordingChunksOf(List<Set<String>> capturedChunks) {
		return (RelationshipLinkRepository) Proxy.newProxyInstance(
			getClass().getClassLoader(),
			new Class<?>[] { RelationshipLinkRepository.class },
			(proxy, method, args) -> {
				Object result;
				try {
					result = method.invoke(relationshipLinkRepository, args);
				} catch (InvocationTargetException e) {
					throw e.getCause();
				}
				if ("findAllByRoleDocRef".equals(method.getName())) {
					capturedChunks.add(((Page<? extends RelationshipLink>) result).getContent().stream()
						.map(RelationshipLink::getId)
						.collect(Collectors.toUnmodifiableSet()));
				}
				return result;
			});
	}

	private void createPartnerContractLinkWithLinkDocRef(
		DocumentReference contractDocRef,
		DocumentReference partnerDocRef,
		DocumentReference linkDocRef
	) {
		LinkDescriptor linkDescriptor = new LinkDescriptor();
		linkDescriptor.setRelationshipModel(RelationshipModelConstants.CONTRACT_COINSURED_BUSINESS_PARTNER_MODEL);
		linkDescriptor.setEntities(List.of(
			new RelationshipRoleSpec(RelationshipModelConstants.RoleConstants.CONTRACT_ROLE, contractDocRef),
			new RelationshipRoleSpec(RelationshipModelConstants.RoleConstants.PARTNER_ROLE, partnerDocRef)));
		relationshipLinkService.create(linkDescriptor, linkDocRef);
	}

	/**
	 * Creates `count` `ContractCoInsuredPartner` links that all share `roleDocRef` in the `Partner`
	 * role, each with a freshly created `Contract` document in the `Contract` role and a freshly
	 * created `CoInsuredAdditionalFields` link document.
	 *
	 * `roleDocRef` is held fixed in the `Partner` role because its complementary `Contract` role has
	 * no multiplicity limit, while the `Partner` role is capped per contract - fixing the contract
	 * instead would hit that cap long before `count` links exist.
	 *
	 * @param roleDocRef the `Partner`-role document reference shared by every created link
	 * @param count the number of links to create
	 * @return the link document reference created for each of the `count` links, in creation order
	 */
	private List<DocumentReference> createLinks(DocumentReference roleDocRef, int count) {
		List<DocumentReference> linkDocRefs = new ArrayList<>(count);
		for (int i = 0; i < count; i++) {
			DocumentReference contractDocRef = createDocument(DocumentModelConstants.CONTRACT_DOCUMENT_MODEL, PathConstants.DOCUMENTS_PATH + "Contract-1.json")
				.getMetadata().getDocRef();
			DocumentReference linkDocRef = createDocument(DocumentModelConstants.COINSURED_ADDITIONAL_FIELDS_MODEL, PathConstants.DOCUMENTS_PATH + "CoInsuredAdditionalFields-1.json")
				.getMetadata().getDocRef();
			createPartnerContractLinkWithLinkDocRef(contractDocRef, roleDocRef, linkDocRef);
			linkDocRefs.add(linkDocRef);
		}
		return linkDocRefs;
	}

	/**
	 * Asserts, via native count queries that bypass the entity graph, that no `RELATIONSHIP_LINK`,
	 * `RELATIONSHIP_ROLE` or `RELATIONSHIP_ORDER` row still references `docRef` in any role.
	 *
	 * @param docRef the document reference expected to be fully removed from every relationship table
	 */
	private void assertNoLinkRowsReference(DocumentReference docRef) {
		Assert.assertEquals(
			countRows("RELATIONSHIP_LINK rl JOIN RELATIONSHIP_ROLE rr ON rl.ID = rr.RELATIONSHIP_ID", "rr.ROLE_DOCREF", docRef),
			0L,
			"Expected no RELATIONSHIP_LINK row to still reference [%s]".formatted(docRef));
		Assert.assertEquals(
			countRows("RELATIONSHIP_ROLE", "ROLE_DOCREF", docRef),
			0L,
			"Expected no RELATIONSHIP_ROLE row to still reference [%s]".formatted(docRef));
		Assert.assertEquals(
			countRows("RELATIONSHIP_ORDER ro JOIN RELATIONSHIP_ROLE rr ON ro.ID = rr.ID", "rr.ROLE_DOCREF", docRef),
			0L,
			"Expected no RELATIONSHIP_ORDER row to still reference [%s]".formatted(docRef));
	}

	/**
	 * Counts rows matching `column = docRef` with a plain JDBC query, bypassing the JPA entity graph
	 * and its `@SecondaryTable` mapping. `table` may be a single table name or a `JOIN` expression,
	 * which is how the `RELATIONSHIP_ORDER` table - which has no document-reference column of its
	 * own - is counted by joining back to `RELATIONSHIP_ROLE`.
	 *
	 * @param table the `FROM`-clause expression (a table name or a `JOIN` expression)
	 * @param column the column (optionally qualified) to match against `docRef`
	 * @param docRef the document reference to match
	 * @return the number of matching rows
	 */
	private long countRows(String table, String column, DocumentReference docRef) {
		JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
		Long count = jdbcTemplate.queryForObject(
			"SELECT COUNT(*) FROM " + table + " WHERE " + column + " = ?",
			Long.class,
			docRef.toString());
		return count == null ? 0L : count;
	}
}
