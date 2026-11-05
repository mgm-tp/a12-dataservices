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
package com.mgmtp.a12.dataservices.relationship.internal.ranks;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.LongFunction;

import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Sort;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.relationship.Order;
import com.mgmtp.a12.dataservices.relationship.internal.DataServicesRelationshipLink;
import com.mgmtp.a12.dataservices.relationship.internal.DataServicesRelationshipRole;
import com.mgmtp.a12.dataservices.relationship.persistence.RelationshipLinkRepository;
import com.mgmtp.a12.dataservices.relationship.rank.LinkDirection;
import com.mgmtp.a12.dataservices.relationship.rank.RankRange;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tests the Data Services default `LinkOrderRepository`, which answers the rank service's order lookups from the
 * relationship link repository.
 */
public class DefaultLinkOrderRepositoryTest {

	private static final String RELATIONSHIP_MODEL = "PolicyToInsured";
	private static final String SOURCE_ROLE = "policy";
	private static final String TARGET_ROLE = "insured";
	private static final DocumentReference DOC_REF = new DocumentReference("Policy", "doc-001");

	private RelationshipLinkRepository relationshipLinkRepository;
	private DefaultLinkOrderRepository linkOrderRepository;
	private LinkDirection direction;

	@BeforeMethod
	public void setUp() {
		relationshipLinkRepository = mock(RelationshipLinkRepository.class);
		linkOrderRepository = new DefaultLinkOrderRepository(relationshipLinkRepository);
		direction = new LinkDirection(RELATIONSHIP_MODEL, SOURCE_ROLE, DOC_REF);
	}

	@Test(description = "Should support every relationship model when acting as the Data Services default")
	public void shouldSupportEveryRelationshipModelWhenActingAsDefault() {
		assertThat(linkOrderRepository.supports(RELATIONSHIP_MODEL)).isTrue();
		assertThat(linkOrderRepository.supports("AnyOtherModel")).isTrue();
	}

	@Test(description = "Should count links of the direction when counting links")
	public void shouldCountLinksOfScopeWhenCountingLinks() {
		when(relationshipLinkRepository.countByRole(RELATIONSHIP_MODEL, SOURCE_ROLE, DOC_REF)).thenReturn(3L);

		assertThat(linkOrderRepository.countLinks(direction)).isEqualTo(3L);
	}

	@Test(description = "Should return the boundary link's rank of the direction's role when finding the boundary rank")
	public void shouldReturnRankOfScopeRoleWhenFindingBoundaryRank() {
		DataServicesRelationshipLink link = new DataServicesRelationshipLink(RELATIONSHIP_MODEL);
		link.addRole(new DataServicesRelationshipRole(SOURCE_ROLE, DOC_REF, "sourceRank"));
		link.addRole(new DataServicesRelationshipRole(TARGET_ROLE, new DocumentReference("Insured", "doc-002"), "targetRank"));
		doReturn(Optional.of(link)).when(relationshipLinkRepository)
			.findFirstByRelationshipModelNameAndSource(eq(RELATIONSHIP_MODEL), eq(SOURCE_ROLE), eq(DOC_REF), any(Sort.class));

		assertThat(linkOrderRepository.findBoundaryRank(direction, Order.DESC)).contains("sourceRank");
	}

	@Test(description = "Should return empty when the direction holds no links and the boundary rank is requested")
	public void shouldReturnEmptyWhenScopeHoldsNoLinksAndBoundaryRankRequested() {
		doReturn(Optional.empty()).when(relationshipLinkRepository)
			.findFirstByRelationshipModelNameAndSource(eq(RELATIONSHIP_MODEL), eq(SOURCE_ROLE), eq(DOC_REF), any(Sort.class));

		assertThat(linkOrderRepository.findBoundaryRank(direction, Order.ASC)).isEmpty();
	}

	@Test(description = "Should append behind the complementary boundary order when finding the complementary boundary range")
	public void shouldAppendBehindComplementaryBoundaryOrderWhenFindingComplementaryBoundaryRange() {
		when(relationshipLinkRepository.findComplementaryBoundaryOrder(RELATIONSHIP_MODEL, SOURCE_ROLE, DOC_REF))
			.thenReturn(Optional.of("complementaryRank"));

		assertThat(linkOrderRepository.findComplementaryBoundaryRange(direction)).isEqualTo(RankRange.after("complementaryRank"));
	}

	@Test(description = "Should report an unbounded range when the complementary collection holds no links")
	public void shouldReportUnboundedRangeWhenComplementaryCollectionIsEmpty() {
		when(relationshipLinkRepository.findComplementaryBoundaryOrder(RELATIONSHIP_MODEL, SOURCE_ROLE, DOC_REF))
			.thenReturn(Optional.empty());

		assertThat(linkOrderRepository.findComplementaryBoundaryRange(direction)).isEqualTo(RankRange.UNBOUNDED);
	}

	@Test(description = "Should read the role order of the link when finding its rank")
	public void shouldReadRoleOrderOfLinkWhenFindingItsRank() {
		when(relationshipLinkRepository.findRoleOrder("link-1", RELATIONSHIP_MODEL, SOURCE_ROLE, DOC_REF))
			.thenReturn(Optional.of("linkRank"));

		assertThat(linkOrderRepository.findRank(direction, "link-1")).contains("linkRank");
	}

	@Test(description = "Should return empty when the link is unknown in the direction and its rank is requested")
	public void shouldReturnEmptyWhenLinkUnknownInScopeAndRankRequested() {
		when(relationshipLinkRepository.findRoleOrder("unknown", RELATIONSHIP_MODEL, SOURCE_ROLE, DOC_REF))
			.thenReturn(Optional.empty());

		assertThat(linkOrderRepository.findRank(direction, "unknown")).isEmpty();
	}

	@Test(description = "Should read the next role order when finding the rank after a given one")
	public void shouldReadNextRoleOrderWhenFindingRankAfterGivenOne() {
		when(relationshipLinkRepository.findRoleOrderAfter(RELATIONSHIP_MODEL, SOURCE_ROLE, DOC_REF, "rank-1"))
			.thenReturn(Optional.of("rank-2"));

		assertThat(linkOrderRepository.findNextRankAfter(direction, "rank-1")).contains("rank-2");
	}

	@Test(description = "Should reorder the direction's links when replacing ranks")
	public void shouldReorderScopeLinksWhenReplacingRanks() {
		LongFunction<List<String>> newRanks = count -> List.of("a", "b");
		when(relationshipLinkRepository.reorder(RELATIONSHIP_MODEL, SOURCE_ROLE, DOC_REF, newRanks)).thenReturn(2);

		assertThat(linkOrderRepository.replaceRanks(direction, newRanks)).isEqualTo(2);
		verify(relationshipLinkRepository).reorder(RELATIONSHIP_MODEL, SOURCE_ROLE, DOC_REF, newRanks);
	}

	@Test(description = "Should collect the distinct role-read collections when finding directions")
	public void shouldCollectDistinctCollectionsWhenFindingScopes() {
		DocumentReference insuredDocRef = new DocumentReference("Insured", "doc-002");
		DataServicesRelationshipLink firstLink = new DataServicesRelationshipLink(RELATIONSHIP_MODEL);
		firstLink.addRole(new DataServicesRelationshipRole(SOURCE_ROLE, DOC_REF, "rank-1"));
		firstLink.addRole(new DataServicesRelationshipRole(TARGET_ROLE, insuredDocRef, "rank-2"));
		DataServicesRelationshipLink secondLink = new DataServicesRelationshipLink(RELATIONSHIP_MODEL);
		secondLink.addRole(new DataServicesRelationshipRole(SOURCE_ROLE, DOC_REF, "rank-3"));
		secondLink.addRole(new DataServicesRelationshipRole(TARGET_ROLE, insuredDocRef, "rank-4"));
		doReturn(new PageImpl<>(List.of(firstLink, secondLink))).when(relationshipLinkRepository)
			.findByRelationshipModelName(RELATIONSHIP_MODEL, null);

		Set<LinkDirection> directions = linkOrderRepository.findDirections(RELATIONSHIP_MODEL);

		assertThat(directions).containsExactlyInAnyOrder(
			new LinkDirection(RELATIONSHIP_MODEL, SOURCE_ROLE, DOC_REF),
			new LinkDirection(RELATIONSHIP_MODEL, TARGET_ROLE, insuredDocRef));
	}
}
