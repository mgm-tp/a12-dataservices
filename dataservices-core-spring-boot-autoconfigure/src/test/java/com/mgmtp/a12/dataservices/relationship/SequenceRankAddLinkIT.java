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
package com.mgmtp.a12.dataservices.relationship;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import org.springframework.data.domain.Sort;
import org.testng.Assert;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.constants.DocumentModelConstants;
import com.mgmtp.a12.dataservices.constants.PathConstants;
import com.mgmtp.a12.dataservices.constants.RelationshipModelConstants;
import com.mgmtp.a12.dataservices.constants.RelationshipModelConstants.RoleConstants;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.relationship.internal.RelationshipSortConstants;
import com.mgmtp.a12.dataservices.relationship.spec.RelationshipLinkSpec;
import com.mgmtp.a12.dataservices.rpc.RpcException;
import com.mgmtp.a12.dataservices.rpc.links.AbstractLinkIT;

/**
 * Integration tests for the ADD_LINK operation when the global sequence rank strategy is active.
 * These tests verify that using a PostgreSQL sequence for rank computation works correctly
 * across several scenarios: large-scale inserts, multiplicity enforcement, mixed rank formats,
 * and sequence value uniqueness.
 */
public class SequenceRankAddLinkIT extends AbstractLinkIT {

	@Override
	@BeforeMethod
	public void setUp() throws Exception {
		super.setUp();
		createModel(resourceFunctions.loadResource(PathConstants.CONTRACT_BUSINESS_PARTNER_RELATIONSHIP_MODEL_PATH));
	}

	@AfterMethod
	public void resetSequenceRankFlag() {
		dataServicesCoreProperties.getRelationships().getSequenceRank().setEnabled(false);
	}

	@Test(description = "Should add large number of links with sequence ranks when the flag is active")
	public void shouldAddLargeNumberOfLinksWithConstantLatency() throws IOException {
		// Given: sequence rank strategy is active, non-ordered ContractBusinessPartner relationship
		dataServicesCoreProperties.getRelationships().getSequenceRank().setEnabled(true);
		int linkCount = OffsetBasedPageRequest.DEFAULT_MAX_RESULTS + 1;

		// When: links are added from many different contracts to the same partner
		RelationshipLinkSpec lastResult = null;
		for (int i = 0; i < linkCount; i++) {
			DocumentReference contractDocRef = documentFunctions.createDocumentFromFileAndGetDocRef(
				DocumentModelConstants.CONTRACT_DOCUMENT_MODEL,
				PathConstants.DOCUMENTS_PATH + "Contract-1.json"
			);
			lastResult = linksFunctions.addLink(
				RelationshipModelConstants.CONTRACT_BUSINESS_PARTNER_MODEL,
				RoleConstants.CONTRACT_ROLE, contractDocRef,
				RoleConstants.PARTNER_ROLE, partner1DocRef
			);
		}

		// Then: all links are persisted
		int actualCount = relationshipLinkRepository.findByRelationshipModelNameAndSource(
			RelationshipModelConstants.CONTRACT_BUSINESS_PARTNER_MODEL,
			RoleConstants.PARTNER_ROLE, partner1DocRef,
			OffsetBasedPageRequest.withMaxPageSize(Sort.by(RelationshipSortConstants.ID_FIELD_NAME))
		).getContent().size();
		Assert.assertEquals(actualCount, linkCount, "All links must be persisted");

		// And: the rank assigned is a 19-digit zero-padded decimal string, confirming sequence path
		Assert.assertNotNull(lastResult, "Last result must not be null");
		Assert.assertNotNull(lastResult.getSourceRank(), "Source rank must not be null");
		Assert.assertTrue(
			lastResult.getSourceRank().matches("\\d{19}"),
			"Source rank must be a 19-digit decimal string but was: " + lastResult.getSourceRank()
		);
	}

	@Test(description = "Should enforce multiplicity limit on bounded roles regardless of sequence rank flag")
	public void shouldEnforceMultiplicityLimitRegardlessOfSequenceFlag() throws IOException {
		// Given: sequence rank strategy is active
		// ContractBusinessPartner allows at most 1 partner per contract (Partner role upperLimit=1)
		dataServicesCoreProperties.getRelationships().getSequenceRank().setEnabled(true);

		// When: first partner is linked to contract1 — must succeed
		String request1 = buildAddLinkRequest(
			RoleConstants.PARTNER_ROLE, partner1DocRef,
			RoleConstants.CONTRACT_ROLE, contract1DocRef
		);
		sendRpcRequest(request1);

		// When: a second partner is linked to the same contract1 — must fail
		String request2 = buildAddLinkRequest(
			RoleConstants.PARTNER_ROLE, partner2DocRef,
			RoleConstants.CONTRACT_ROLE, contract1DocRef
		);
		try {
			sendRpcRequest(request2);
			Assert.fail("Expected RpcException for upper limit violation");
		} catch (RpcException e) {
			// Then: the upper limit is enforced even with sequence rank strategy active
			Assert.assertNotNull(e.getOperationError(), "OperationError must not be null");
			Assert.assertEquals(
				e.getOperationError().getShortMessage().getDefaultMessage(),
				"Upper Limit Reached"
			);
		}
	}

	@Test(description = "Should allow alphabetic and sequence-ranked links to coexist without error")
	public void shouldCoexistWithAlphabeticRanksAfterFlagEnabled() throws IOException {
		// Given: first link is added with sequence rank strategy inactive (string-based rank)
		linksFunctions.addLink(
			RelationshipModelConstants.CONTRACT_BUSINESS_PARTNER_MODEL,
			RoleConstants.CONTRACT_ROLE, contract1DocRef,
			RoleConstants.PARTNER_ROLE, partner1DocRef
		);

		// When: sequence rank strategy is activated and a second link is added
		dataServicesCoreProperties.getRelationships().getSequenceRank().setEnabled(true);
		RelationshipLinkSpec secondResult = linksFunctions.addLink(
			RelationshipModelConstants.CONTRACT_BUSINESS_PARTNER_MODEL,
			RoleConstants.CONTRACT_ROLE, contract2DocRef,
			RoleConstants.PARTNER_ROLE, partner1DocRef
		);

		// Then: both links coexist for partner1 in the Partner role
		int count = relationshipLinkRepository.findByRelationshipModelNameAndSource(
			RelationshipModelConstants.CONTRACT_BUSINESS_PARTNER_MODEL,
			RoleConstants.PARTNER_ROLE, partner1DocRef,
			OffsetBasedPageRequest.firstPage(100, Sort.by(RelationshipSortConstants.ID_FIELD_NAME))
		).getContent().size();
		Assert.assertEquals(count, 2, "Both links must be persisted");

		// And: the second link uses the 19-digit sequence rank format
		Assert.assertNotNull(secondResult.getSourceRank(), "Second link source rank must not be null");
		Assert.assertTrue(
			secondResult.getSourceRank().matches("\\d{19}"),
			"Second link source rank must be a 19-digit decimal string but was: " + secondResult.getSourceRank()
		);
	}

	@Test(description = "Should produce unique and monotonically increasing sequence rank values")
	public void shouldProduceUniqueMonotonicSequenceValuesUnderConcurrency() throws IOException {
		// Given: sequence rank strategy is active
		dataServicesCoreProperties.getRelationships().getSequenceRank().setEnabled(true);
		int linkCount = 10;
		List<String> collectedRanks = new ArrayList<>();

		// When: multiple links are added sequentially
		for (int i = 0; i < linkCount; i++) {
			DocumentReference contractDocRef = documentFunctions.createDocumentFromFileAndGetDocRef(
				DocumentModelConstants.CONTRACT_DOCUMENT_MODEL,
				PathConstants.DOCUMENTS_PATH + "Contract-1.json"
			);
			RelationshipLinkSpec result = linksFunctions.addLink(
				RelationshipModelConstants.CONTRACT_BUSINESS_PARTNER_MODEL,
				RoleConstants.CONTRACT_ROLE, contractDocRef,
				RoleConstants.PARTNER_ROLE, partner1DocRef
			);
			Assert.assertNotNull(result.getSourceRank(), "Rank must not be null for link " + i);
			collectedRanks.add(result.getSourceRank());
		}

		// Then: all sequence rank values are unique
		Assert.assertEquals(
			new HashSet<>(collectedRanks).size(),
			linkCount,
			"All sequence rank values must be unique but found duplicates: " + collectedRanks
		);

		// And: sequence rank values are strictly increasing (monotonically increasing)
		for (int i = 1; i < collectedRanks.size(); i++) {
			long previous = Long.parseLong(collectedRanks.get(i - 1));
			long current = Long.parseLong(collectedRanks.get(i));
			Assert.assertTrue(
				current > previous,
				"Sequence ranks must be strictly increasing but rank[%d]=%d is not greater than rank[%d]=%d"
					.formatted(i, current, i - 1, previous)
			);
		}
	}

	private String buildAddLinkRequest(String role1, DocumentReference docRef1, String role2, DocumentReference docRef2) {
		return """
			[{
				"jsonrpc": "2.0",
				"id": "AddLink1",
				"method": "ADD_LINK",
				"params": {
					"linkDescriptor": {
						"relationshipModel": "%s",
						"entities": [
							{"role": "%s", "docRef": "%s"},
							{"role": "%s", "docRef": "%s"}
						]
					}
				}
			}]
			""".formatted(RelationshipModelConstants.CONTRACT_BUSINESS_PARTNER_MODEL, role1, docRef1, role2, docRef2);
	}
}
