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
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.testng.Assert;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.InitialITConfiguration;
import com.mgmtp.a12.dataservices.common.events.CommonDataServicesEventListener;
import com.mgmtp.a12.dataservices.constants.DocumentModelConstants;
import com.mgmtp.a12.dataservices.constants.PathConstants;
import com.mgmtp.a12.dataservices.constants.RelationshipModelConstants;
import com.mgmtp.a12.dataservices.constants.RelationshipModelConstants.RoleConstants;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.query.DocumentTreeNodeType;
import com.mgmtp.a12.dataservices.query.DocumentTreeResult;
import com.mgmtp.a12.dataservices.query.topology.QueryRoot;
import com.mgmtp.a12.dataservices.relationship.events.RelationshipLinkAfterCreateEvent;
import com.mgmtp.a12.dataservices.relationship.events.RelationshipLinkAfterDeleteEvent;
import com.mgmtp.a12.dataservices.relationship.events.RelationshipLinkAfterUpdateEvent;
import com.mgmtp.a12.dataservices.relationship.persistence.RelationshipLinkRepository;
import com.mgmtp.a12.dataservices.relationship.rank.LinkOrderRepository;
import com.mgmtp.a12.dataservices.relationship.rank.LinkDirection;
import com.mgmtp.a12.dataservices.relationship.rank.RankRange;
import com.mgmtp.a12.dataservices.relationship.rank.RelationshipRankService;
import com.mgmtp.a12.dataservices.relationship.spec.RelationshipLinkSpec;
import com.mgmtp.a12.dataservices.rpc.JsonRpc2Response;
import com.mgmtp.a12.dataservices.rpc.links.RpcOrderedLinkIT;
import com.mgmtp.a12.dataservices.rpc.query.PagedResultSet;

/**
 * Runs the link-ordering scenarios against a project-provided {@link LinkOrderRepository} and asserts the order is
 * the one the Data Services default produces.
 *
 * Covers the SPI contract, not the wiring — {@link RelationshipRankExtensionPointsIT} covers which bean wins. Since
 * {@link MirroringLinkOrderRepository} answers from its own data, a rank semantic that only holds for the Data
 * Services schema shows up here as a wrong link order.
 */
@SpringBootTest(classes = { InitialITConfiguration.class, ProjectLinkOrderRepositoryIT.ProjectStoreConfiguration.class })
public class ProjectLinkOrderRepositoryIT extends RpcOrderedLinkIT {

	@Autowired private MirroringLinkOrderRepository projectLinkOrderRepository;

	@Autowired private RelationshipRankService relationshipRankService;

	@Override
	@BeforeMethod
	public void setUp() throws Exception {
		super.setUp();
		projectLinkOrderRepository.clear();
	}

	@Test(description = "Should order the links of one document top down when the project repository serves the model")
	public void shouldOrderLinksLastOnTopWhenProjectRepositoryServesTheModel() throws IOException {
		String link1 = addLinkWithoutPositionNorPredecessor(contract1DocRef);
		String link2 = addLinkWithoutPositionNorPredecessor(contract2DocRef);
		String link3 = addLinkWithoutPositionNorPredecessor(contract3DocRef);

		Assert.assertTrue(projectLinkOrderRepository.servedLookups() > 0,
			"The project repository was never asked, so this test would pass on the Data Services default alone");
		assertQueryIsOrdered(link3, link2, link1);
	}

	@Test(description = "Should order the links of the complementary side by their complementary ranks")
	public void shouldOrderComplementarySideWhenProjectRepositoryServesTheModel() throws IOException {
		addLink(partner1DocRef, contract1DocRef);
		addLink(partner2DocRef, contract1DocRef);
		addLink(partner3DocRef, contract1DocRef);
		addLink(partner4DocRef, contract1DocRef);
		addLink(partner5DocRef, contract1DocRef);

		assertSourcesOrderedForContract(contract1DocRef, partner1DocRef, partner2DocRef, partner3DocRef, partner4DocRef, partner5DocRef);
	}

	@Test(description = "Should place new links ahead of the complementary collection when the project repository ranges backwards")
	public void shouldPlaceComplementaryLinksAheadWhenProjectRepositoryRangesBackwards() throws IOException {
		projectLinkOrderRepository.placeComplementaryLinks(Order.DESC);

		addLink(partner1DocRef, contract1DocRef);
		addLink(partner2DocRef, contract1DocRef);
		addLink(partner3DocRef, contract1DocRef);

		assertSourcesOrderedForContract(contract1DocRef, partner3DocRef, partner2DocRef, partner1DocRef);
	}

	@Test(description = "Should give every link of the complementary collection a rank of its own")
	public void shouldProduceUniqueComplementaryRanksWhenProjectRepositoryServesTheModel() throws IOException {
		addLink(partner1DocRef, contract1DocRef);
		addLink(partner2DocRef, contract1DocRef);
		addLink(partner3DocRef, contract1DocRef);

		List<String> complementaryRanks = projectLinkOrderRepository.ranksOf(
			new LinkDirection(RelationshipModelConstants.CONTRACT_COINSURED_BUSINESS_PARTNER_MODEL, RoleConstants.CONTRACT_ROLE, contract1DocRef));

		Assert.assertEquals(complementaryRanks.size(), 3, "Expected one complementary rank per link");
		Assert.assertEquals(Set.copyOf(complementaryRanks).size(), complementaryRanks.size(),
			"All complementary rank values must be unique but were: " + complementaryRanks);
	}

	@Test(description = "Should honour position and predecessor when the project repository serves the model")
	public void shouldPlaceLinkAtRequestedPositionWhenProjectRepositoryServesTheModel() throws IOException {
		String bottom = addLinkWithPositionAndPredecessor(contract1DocRef, "BOTTOM", "");
		String top = addLinkWithPositionAndPredecessor(contract2DocRef, "TOP", "");
		String afterTop = addLinkWithPositionAndPredecessor(contract3DocRef, "BOTTOM", top);

		assertQueryIsOrdered(top, afterTop, bottom);
	}

	@Test(description = "Should keep the link order when the ranks of the project repository are refreshed")
	public void shouldKeepOrderWhenRanksAreRefreshed() throws IOException {
		String link1 = addLinkWithPositionAndPredecessor(contract1DocRef, "BOTTOM", "");
		String link2 = addLinkWithPositionAndPredecessor(contract2DocRef, "BOTTOM", link1);
		String link3 = addLinkWithPositionAndPredecessor(contract3DocRef, "BOTTOM", link2);

		long refreshed = relationshipRankService.refreshRanks(RelationshipModelConstants.CONTRACT_COINSURED_BUSINESS_PARTNER_MODEL);

		Assert.assertEquals(refreshed, 6, "Expected both roles of all three links to be re-ranked");
		assertQueryIsOrdered(link1, link2, link3);
	}

	@Test(
		description = "Should reassign ranks for all links of a relationship when the link count exceeds the default max results cap"
	)
	public void shouldReassignAllRanksWhenLinkCountExceedsDefaultMaxResults() throws IOException {
		int linkCount = OffsetBasedPageRequest.DEFAULT_MAX_RESULTS + 1;
		List<String> linkIds = new ArrayList<>(linkCount);
		for (int i = 0; i < linkCount; i++) {
			DocumentReference contractDocRef = documentFunctions.createDocumentFromFileAndGetDocRef(
				DocumentModelConstants.CONTRACT_DOCUMENT_MODEL, PathConstants.DOCUMENTS_PATH + "Contract-1.json");
			linkIds.add(addLinkWithoutPositionNorPredecessor(contractDocRef));
		}

		Map<String, String> ranksBeforeRefresh = partnerSideRanksByLinkId(linkCount);
		List<String> linkOrderBeforeRefresh = sortedByRank(ranksBeforeRefresh);

		long refreshed = relationshipRankService.refreshRanks(RelationshipModelConstants.CONTRACT_COINSURED_BUSINESS_PARTNER_MODEL);
		Assert.assertEquals(refreshed, linkCount * 2L, "Expected both roles of all %d links to be re-ranked".formatted(linkCount));

		Map<String, String> ranksAfterRefresh = partnerSideRanksByLinkId(linkCount);

		ranksBeforeRefresh.forEach((linkId, rankBefore) -> Assert.assertNotEquals(ranksAfterRefresh.get(linkId), rankBefore,
			"Expected link [%s] to receive a freshly assigned rank instead of keeping its stale pre-refresh value".formatted(linkId)));
		Assert.assertEquals(Set.copyOf(ranksAfterRefresh.values()).size(), linkCount,
			"Expected every link to receive a unique rank after reordering");

		List<String> linkOrderAfterRefresh = sortedByRank(ranksAfterRefresh);
		Assert.assertEquals(linkOrderAfterRefresh, linkOrderBeforeRefresh,
			"Expected the links' relative order to be preserved when their ranks are reassigned, not permuted");
	}

	/**
	 * Sorts link ids by their associated rank, ascending.
	 *
	 * @param ranksByLinkId the rank, keyed by link id
	 * @return the link ids in ascending rank order
	 */
	private static List<String> sortedByRank(Map<String, String> ranksByLinkId) {
		return ranksByLinkId.entrySet().stream()
			.sorted(Map.Entry.comparingByValue())
			.map(Map.Entry::getKey)
			.toList();
	}

	/**
	 * Reads the `Partner`-role rank of every link between `partner1DocRef` and its contracts through
	 * an unlimited page request, bypassing the default page-size cap so that a link count above it
	 * cannot hide a stale or missing rank.
	 *
	 * The rank itself is read per link through {@link RelationshipLinkRepository#findRoleOrder}: the
	 * `roles` collection of the returned links is lazily mapped and its persistence session is already
	 * closed once the repository call returns, so reading it here would fail instead of asserting.
	 *
	 * @param expectedLinkCount the number of links expected to be visible
	 * @return the persisted rank of the `Partner` role, keyed by link id
	 */
	private Map<String, String> partnerSideRanksByLinkId(int expectedLinkCount) {
		List<? extends RelationshipLink> links = relationshipLinkRepository.findByRelationshipModelNameAndSource(
			RelationshipModelConstants.CONTRACT_COINSURED_BUSINESS_PARTNER_MODEL,
			RoleConstants.PARTNER_ROLE,
			partner1DocRef,
			OffsetBasedPageRequest.withMaxPageSize()
		).getContent();
		Assert.assertEquals(links.size(), expectedLinkCount, "Expected every link to be visible through an unlimited page request");
		return links.stream().map(RelationshipLink::getId).collect(Collectors.toMap(linkId -> linkId, this::partnerSideRankOf));
	}

	/**
	 * Reads the persisted `Partner`-role rank of a single link.
	 *
	 * @param linkId the id of the link to read
	 * @return the rank held by the `Partner` role of that link
	 */
	private String partnerSideRankOf(String linkId) {
		return relationshipLinkRepository.findRoleOrder(
			linkId,
			RelationshipModelConstants.CONTRACT_COINSURED_BUSINESS_PARTNER_MODEL,
			RoleConstants.PARTNER_ROLE,
			partner1DocRef
		).orElseThrow(() -> new AssertionError("Expected link [%s] to carry a persisted Partner role rank".formatted(linkId)));
	}

	private void assertSourcesOrderedForContract(DocumentReference contractDocRef, DocumentReference... expectedSources) {
		QueryRoot queryLink = constructQueryLink(DocumentModelConstants.CONTRACT_DOCUMENT_MODEL, contractDocRef, RoleConstants.PARTNER_ROLE);
		PagedResultSet<DocumentTreeResult> result = queryOperation.rpc(queryLink, null);
		Assert.assertEquals(result.getFullSize(), expectedSources.length);
		List<DocumentTreeResult> children = result.getLinks().stream()
			.filter(link -> link.getType() == DocumentTreeNodeType.CHILD)
			.toList();

		for (int i = 0; i < expectedSources.length; i++) {
			Assert.assertEquals(children.get(i).getTargetDocRef(), expectedSources[i], "On position #%d there is".formatted(i));
		}
	}

	private String addLink(DocumentReference sourceDocRef, DocumentReference targetDocRef) throws IOException {
		String template = loadResourceFromClasspathAsString(PathConstants.RPC_PATH + "add/add_link_head.json");
		String request = template.formatted(RoleConstants.PARTNER_ROLE, sourceDocRef, RoleConstants.CONTRACT_ROLE, targetDocRef, "");
		JsonRpc2Response rpcResponse = sendRpcRequest(request).getFirst();
		return convertResponse(rpcResponse.getResult().toString(), RelationshipLinkSpec.class).getId();
	}

	@Configuration(proxyBeanMethods = false)
	static class ProjectStoreConfiguration {

		@Bean
		@org.springframework.core.annotation.Order(Ordered.HIGHEST_PRECEDENCE)
		MirroringLinkOrderRepository projectLinkOrderRepository(RelationshipLinkRepository relationshipLinkRepository) {
			return new MirroringLinkOrderRepository(relationshipLinkRepository);
		}
	}

	/**
	 * A project store for the links of one relationship model, kept in memory and fed by the link lifecycle events a
	 * project would use to maintain its own schema.
	 *
	 * Reads are answered from {@link #rolesByLinkId} alone, with no access to the Data Services tables and no
	 * knowledge of their sort columns. Only {@link #replaceRanks(LinkDirection, LongFunction)} goes through Data
	 * Services, so the tables the query operation reads stay authoritative for the assertions.
	 *
	 * {@link #complementaryPlacement} switches which end of the complementary collection new links land at — the
	 * choice {@link #findComplementaryBoundaryRange(LinkDirection)} exists to give a project.
	 */
	static class MirroringLinkOrderRepository implements LinkOrderRepository {

		private static final String MODEL = RelationshipModelConstants.CONTRACT_COINSURED_BUSINESS_PARTNER_MODEL;

		private final RelationshipLinkRepository relationshipLinkRepository;

		private final Map<String, List<MirroredRole>> rolesByLinkId = new ConcurrentHashMap<>();

		private long servedLookups;

		private Order complementaryPlacement = Order.ASC;

		MirroringLinkOrderRepository(RelationshipLinkRepository relationshipLinkRepository) {
			this.relationshipLinkRepository = relationshipLinkRepository;
		}

		void placeComplementaryLinks(Order placement) {
			complementaryPlacement = placement;
		}

		@CommonDataServicesEventListener public void onLinkCreated(RelationshipLinkAfterCreateEvent event) {
			mirror(event.getLink());
		}

		@CommonDataServicesEventListener public void onLinkUpdated(RelationshipLinkAfterUpdateEvent event) {
			mirror(event.getLink());
		}

		@CommonDataServicesEventListener public void onLinkDeleted(RelationshipLinkAfterDeleteEvent event) {
			rolesByLinkId.remove(event.getLink().getId());
		}

		void clear() {
			rolesByLinkId.clear();
			servedLookups = 0;
			complementaryPlacement = Order.ASC;
		}

		long servedLookups() {
			return servedLookups;
		}

		List<String> ranksOf(LinkDirection direction) {
			return rolesInDirection(direction).map(MirroredRole::rank).toList();
		}

		@Override public boolean supports(String relationshipModel) {
			return MODEL.equals(relationshipModel);
		}

		@Override public long countLinks(LinkDirection direction) {
			return rolesInDirection(direction).count();
		}

		@Override public Optional<String> findBoundaryRank(LinkDirection direction, Order order) {
			Stream<String> ranks = rolesInDirection(direction).map(MirroredRole::rank);
			return order == Order.ASC ? ranks.min(Comparator.naturalOrder()) : ranks.max(Comparator.naturalOrder());
		}

		@Override public RankRange findComplementaryBoundaryRange(LinkDirection direction) {
			Stream<String> ranks = rolesInDirection(direction).map(MirroredRole::rank);
			return complementaryPlacement == Order.ASC
				? RankRange.after(ranks.max(Comparator.naturalOrder()).orElse(null))
				: RankRange.before(ranks.min(Comparator.naturalOrder()).orElse(null));
		}

		@Override public Optional<String> findRank(LinkDirection direction, String linkId) {
			return rolesInDirection(direction)
				.filter(role -> role.linkId().equals(linkId))
				.findFirst()
				.map(MirroredRole::rank);
		}

		@Override public Optional<String> findNextRankAfter(LinkDirection direction, String rank) {
			return rolesInDirection(direction)
				.map(MirroredRole::rank)
				.filter(candidate -> candidate.compareTo(rank) > 0)
				.min(Comparator.naturalOrder());
		}

		@Override public int replaceRanks(LinkDirection direction, LongFunction<List<String>> newRanks) {
			int replaced = relationshipLinkRepository.reorder(direction.relationshipModel(), direction.role(), direction.docRef(), newRanks);

			List<MirroredRole> ordered = rolesInDirection(direction).sorted(Comparator.comparing(MirroredRole::rank)).toList();
			List<String> freshRanks = newRanks.apply(ordered.size());
			for (int i = 0; i < ordered.size(); i++) {
				replaceRank(ordered.get(i), freshRanks.get(i));
			}
			return replaced;
		}

		@Override public Set<LinkDirection> findDirections(String relationshipModel) {
			return rolesByLinkId.values().stream()
				.flatMap(List::stream)
				.filter(role -> role.relationshipModel().equals(relationshipModel))
				.map(role -> new LinkDirection(role.relationshipModel(), role.role(), role.docRef()))
				.collect(Collectors.toUnmodifiableSet());
		}

		private void mirror(RelationshipLink link) {
			if (!supports(link.getRelationshipModel())) {
				return;
			}
			rolesByLinkId.put(link.getId(), link.getRoles().values().stream()
				.map(role -> new MirroredRole(link.getId(), link.getRelationshipModel(), role.getName(), role.getDocRef(), role.getOrder()))
				.toList());
		}

		private void replaceRank(MirroredRole role, String rank) {
			rolesByLinkId.computeIfPresent(role.linkId(), (linkId, roles) -> roles.stream()
				.map(candidate -> candidate.equals(role) ? candidate.withRank(rank) : candidate)
				.toList());
		}

		private Stream<MirroredRole> rolesInDirection(LinkDirection direction) {
			servedLookups++;
			return rolesByLinkId.values().stream()
				.flatMap(List::stream)
				.filter(role -> role.relationshipModel().equals(direction.relationshipModel()))
				.filter(role -> role.role().equals(direction.role()))
				.filter(role -> role.docRef().equals(direction.docRef()))
				.filter(role -> role.rank() != null);
		}
	}

	/**
	 * One side of a mirrored link: the rank `linkId` holds under `role` at `docRef`.
	 */
	record MirroredRole(String linkId, String relationshipModel, String role, DocumentReference docRef, String rank) {

		MirroredRole withRank(String newRank) {
			return new MirroredRole(linkId, relationshipModel, role, docRef, newRank);
		}
	}
}
