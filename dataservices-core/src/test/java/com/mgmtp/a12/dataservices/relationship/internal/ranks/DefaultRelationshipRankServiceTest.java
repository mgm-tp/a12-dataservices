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

import org.mockito.Mock;
import org.mockito.testng.MockitoTestNGListener;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Listeners;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.model.persistence.IModelLoader;
import com.mgmtp.a12.dataservices.relationship.model.EntityCharacteristics;
import com.mgmtp.a12.dataservices.relationship.model.RelationshipModel;
import com.mgmtp.a12.dataservices.relationship.persistence.RelationshipLinkRepository;
import com.mgmtp.a12.dataservices.relationship.rank.ComputedRank;
import com.mgmtp.a12.dataservices.relationship.rank.LinkDirection;
import com.mgmtp.a12.dataservices.relationship.rank.RankRange;
import com.mgmtp.a12.dataservices.relationship.rank.RelationshipRankService;
import com.mgmtp.a12.dataservices.relationship.spec.LinkDescriptor;
import com.mgmtp.a12.dataservices.relationship.spec.LinkPosition;
import com.mgmtp.a12.dataservices.relationship.spec.RelationshipRoleSpec;
import com.mgmtp.a12.dataservices.rpc.RpcException;

import static com.mgmtp.a12.dataservices.relationship.Order.ASC;
import static com.mgmtp.a12.dataservices.relationship.Order.DESC;
import static com.mgmtp.a12.dataservices.relationship.spec.LinkPosition.BOTTOM;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;
import static org.testng.Assert.fail;

@Listeners(MockitoTestNGListener.class)
public class DefaultRelationshipRankServiceTest {

	@Mock private AggregatedLinkOrderRepository linkOrderRepository;
	@Mock private RelationshipLinkRepository rankSequenceRepository;
	@Mock private DataServicesCoreProperties dataServicesCoreProperties;
	@Mock private IModelLoader<RelationshipModel> relationshipModelLoader;

	private RelationshipRankService relationshipRankService;

	@BeforeMethod
	public void setUp() {
		sequenceRank(false);
		relationshipRankService = newService();
	}

	private RelationshipRankService newService() {
		return new DefaultRelationshipRankService(linkOrderRepository, rankSequenceRepository, dataServicesCoreProperties,
			relationshipModelLoader);
	}

	private void sequenceRank(boolean enabled) {
		DataServicesCoreProperties.Relationships.SequenceRank sequenceRankConfig = new DataServicesCoreProperties.Relationships.SequenceRank();
		sequenceRankConfig.setEnabled(enabled);
		DataServicesCoreProperties.Relationships relationshipsConfig = new DataServicesCoreProperties.Relationships();
		relationshipsConfig.setSequenceRank(sequenceRankConfig);
		when(dataServicesCoreProperties.getRelationships()).thenReturn(relationshipsConfig);
	}

	private void modelWithRoleOrdered(String relationshipModelName, String role, Boolean ordered) {
		EntityCharacteristics characteristics = new EntityCharacteristics();
		characteristics.setRole(role);
		characteristics.setOrdered(ordered);
		RelationshipModel mockModel = mock(RelationshipModel.class);
		when(mockModel.getEntityCharacteristicsFromRole(role)).thenReturn(characteristics);
		when(relationshipModelLoader.loadModel(relationshipModelName)).thenReturn(mockModel);
	}

	private static RelationshipRoleSpec roleSpec(String role, DocumentReference docRef) {
		RelationshipRoleSpec spec = mock(RelationshipRoleSpec.class);
		when(spec.getRole()).thenReturn(role);
		when(spec.getDocRef()).thenReturn(docRef);
		return spec;
	}

	/**
	 * Tests that the exception message includes the relationship model name, source role, and document reference
	 * when the predecessor link cannot be found in the collection.
	 */
	@Test(description = "Should include model name, role, and document reference in exception message when predecessor link is not found")
	public void shouldIncludeModelNameRoleAndDocRefInMessageWhenPredecessorLinkNotFound() {
		// Given: a ranked relationship "myLinkModel" with role "insured", document reference "Policy/abc123"
		//        whose collection does NOT contain predecessorRef "missing-id"
		String relationshipModelName = "myLinkModel";
		String sourceRole = "insured";
		DocumentReference docRef = new DocumentReference("Policy", "abc123");
		String missingPredecessorRef = "missing-id";

		RelationshipRoleSpec sourceRoleSpec = roleSpec(sourceRole, docRef);
		LinkDescriptor linkDescriptor = mock(LinkDescriptor.class);
		when(linkDescriptor.getRelationshipModel()).thenReturn(relationshipModelName);
		when(linkDescriptor.getSourceRole()).thenReturn(sourceRoleSpec);
		when(linkDescriptor.getTargetPredecessorLinkRef()).thenReturn(missingPredecessorRef);

		// countLinks returns > 0 so that the predecessor-not-found exception is thrown;
		// findRank returns empty by default (Mockito default for Optional)
		when(linkOrderRepository.countLinks(new LinkDirection(relationshipModelName, sourceRole, docRef))).thenReturn(1L);

		// When / Then
		try {
			relationshipRankService.computeRank(linkDescriptor);
			fail("Expected RpcException to be thrown");
		} catch (RpcException e) {
			String message = e.getOperationError().getLongMessage().getDefaultMessage();
			assertTrue(message.contains(relationshipModelName), "Message should contain relationship model name: " + message);
			assertTrue(message.contains(sourceRole), "Message should contain source role: " + message);
			assertTrue(message.contains(docRef.toString()), "Message should contain document reference: " + message);
			assertTrue(message.contains(missingPredecessorRef), "Message should contain missing predecessor ref: " + message);
		}
	}

	@Test(description = "Should return sequence-based rank when sequenceRank flag is active and role is not ordered")
	public void shouldReturnSequenceBasedRankWhenSequenceRankFlagIsActive() {
		// Given: sequenceRank.enabled = true, source role "insured" is not ordered
		sequenceRank(true);
		when(rankSequenceRepository.nextRankSequenceValue()).thenReturn(42L);
		modelWithRoleOrdered("myLinkModel", "insured", null);

		RelationshipRankService serviceWithSequenceRank = newService();

		RelationshipRoleSpec sourceRoleSpec = mock(RelationshipRoleSpec.class);
		when(sourceRoleSpec.getRole()).thenReturn("insured");
		RelationshipRoleSpec targetRoleSpec = mock(RelationshipRoleSpec.class);

		LinkDescriptor linkDescriptor = new LinkDescriptor("myLinkModel", List.of(sourceRoleSpec, targetRoleSpec), LinkPosition.BOTTOM);

		// When
		ComputedRank result = serviceWithSequenceRank.computeRank(linkDescriptor);

		// Then: result contains a 19-digit zero-padded decimal string; no boundary query is issued
		assertTrue(result.orderRank().matches("\\d{19}"), "Order rank should be a 19-digit zero-padded string, but was: " + result.orderRank());
		assertTrue(result.complementaryOrderRank().matches("\\d{19}"),
			"Complementary rank should be a 19-digit zero-padded string, but was: " + result.complementaryOrderRank());
		verify(linkOrderRepository, never()).findBoundaryRank(any(), any());
	}

	@Test(description = "Should use string-based rank when sequenceRank flag is inactive")
	public void shouldUseStringBasedRankWhenSequenceRankFlagIsInactive() {
		// Given: sequenceRank.enabled = false (default)
		sequenceRank(false);
		RelationshipRankService serviceWithFlagInactive = newService();

		String relationshipModelName = "myLinkModel";
		DocumentReference docRef = new DocumentReference("Policy", "abc123");

		LinkDescriptor linkDescriptor = new LinkDescriptor(relationshipModelName,
			List.of(roleSpec("insured", docRef), roleSpec("policyholder", new DocumentReference("Contract", "xyz789"))),
			LinkPosition.BOTTOM);
		when(linkOrderRepository.findComplementaryBoundaryRange(any())).thenReturn(RankRange.UNBOUNDED);

		// When
		ComputedRank result = serviceWithFlagInactive.computeRank(linkDescriptor);

		// Then: result is a non-numeric string rank; boundary queries are used as before
		assertFalse(result.orderRank().matches("\\d{19}"),
			"Order rank should not be a 19-digit sequence string when flag is inactive, but was: " + result.orderRank());
		verify(rankSequenceRepository, never()).nextRankSequenceValue();
	}

	@Test(description = "Should skip re-ranking for unordered role when sequenceRank flag is active")
	public void shouldSkipRefreshForUnorderedRoleWhenSequenceRankEnabled() {
		// Given: sequenceRank.enabled = true, role with ordered = null (unordered by default)
		sequenceRank(true);
		DocumentReference docRef = new DocumentReference("Policy", "abc123");
		when(linkOrderRepository.findDirections("myLinkModel")).thenReturn(Set.of(new LinkDirection("myLinkModel", "insured", docRef)));
		// ordered is null — unordered role; getOrdered() must not throw NullPointerException
		modelWithRoleOrdered("myLinkModel", "insured", null);

		// When
		long result = relationshipRankService.refreshRanks("myLinkModel");

		// Then: no re-ranking performed; replaceRanks is never called
		assertEquals(result, 0L);
		verify(linkOrderRepository, never()).replaceRanks(any(), any());
	}

	@Test(description = "Should re-rank ordered role when sequenceRank flag is active")
	public void shouldRefreshForOrderedRoleWhenSequenceRankEnabled() {
		// Given: sequenceRank.enabled = true, role with ordered = true
		sequenceRank(true);
		DocumentReference docRef = new DocumentReference("Policy", "abc123");
		LinkDirection direction = new LinkDirection("myLinkModel", "insured", docRef);
		when(linkOrderRepository.findDirections("myLinkModel")).thenReturn(Set.of(direction));
		modelWithRoleOrdered("myLinkModel", "insured", true);
		when(linkOrderRepository.replaceRanks(eq(direction), any())).thenReturn(3);

		// When
		long result = relationshipRankService.refreshRanks("myLinkModel");

		// Then: re-ranking performed for the ordered role
		assertEquals(result, 3L);
		verify(linkOrderRepository).replaceRanks(eq(direction), any());
	}

	@Test(description = "Should re-rank all roles when sequenceRank flag is inactive")
	public void shouldRefreshAllRolesWhenSequenceRankDisabled() {
		// Given: sequenceRank.enabled = false (default from setUp), role with ordered = null
		DocumentReference docRef = new DocumentReference("Policy", "abc123");
		LinkDirection direction = new LinkDirection("myLinkModel", "insured", docRef);
		when(linkOrderRepository.findDirections("myLinkModel")).thenReturn(Set.of(direction));
		when(linkOrderRepository.replaceRanks(eq(direction), any())).thenReturn(2);

		// When
		long result = relationshipRankService.refreshRanks("myLinkModel");

		// Then: re-ranking performed regardless of ordered flag
		assertEquals(result, 2L);
		verify(linkOrderRepository).replaceRanks(eq(direction), any());
	}

	@Test(description = "Should silently ignore LinkPosition and predecessorLinkRef when sequenceRank flag is active and role is not ordered")
	public void shouldSilentlyIgnoreLinkPositionAndPredecessorLinkRefWhenSequenceRankFlagIsActive() {
		// Given: sequenceRank.enabled = true, source role "insured" is not ordered,
		//        linkDescriptor has predecessorLinkRef and position = TOP
		sequenceRank(true);
		when(rankSequenceRepository.nextRankSequenceValue()).thenReturn(100L);
		modelWithRoleOrdered("myLinkModel", "insured", null);

		RelationshipRankService serviceWithSequenceRank = newService();

		RelationshipRoleSpec sourceRoleSpec = mock(RelationshipRoleSpec.class);
		when(sourceRoleSpec.getRole()).thenReturn("insured");
		RelationshipRoleSpec targetRoleSpec = mock(RelationshipRoleSpec.class);

		// linkDescriptor has predecessorLinkRef and position = TOP
		LinkDescriptor linkDescriptor =
			new LinkDescriptor("myLinkModel", List.of(sourceRoleSpec, targetRoleSpec), null, "predecessor-ref-123", LinkPosition.TOP);

		// When: no exception is thrown
		ComputedRank result = serviceWithSequenceRank.computeRank(linkDescriptor);

		// Then: the predecessor is never looked up; result is a valid 19-digit zero-padded string
		verify(linkOrderRepository, never()).findRank(any(), any());
		assertTrue(result.orderRank().matches("\\d{19}"), "Order rank should be a 19-digit zero-padded string, but was: " + result.orderRank());
		assertTrue(result.complementaryOrderRank().matches("\\d{19}"),
			"Complementary rank should be a 19-digit zero-padded string, but was: " + result.complementaryOrderRank());
	}

	/**
	 * Tests that a count is used instead of a boundary lookup when evaluating the complementary order.
	 */
	@Test(description = "Should use a link count instead of a boundary query when links exist for complementary order rank")
	public void shouldUseCountCheckForComplementaryOrderRankWhenLinksExist() {
		// Given: a link descriptor with BOTTOM position; countLinks returns 1 (links exist)
		String relationshipModelName = "myModel";
		String sourceRoleName = "source";
		String targetRoleName = "target";
		DocumentReference sourceDocRef = new DocumentReference("SourceModel", "src1");
		DocumentReference targetDocRef = new DocumentReference("TargetModel", "tgt1");
		LinkDirection sourceScope = new LinkDirection(relationshipModelName, sourceRoleName, sourceDocRef);

		RelationshipRoleSpec sourceRoleSpec = roleSpec(sourceRoleName, sourceDocRef);
		RelationshipRoleSpec targetRoleSpec = roleSpec(targetRoleName, targetDocRef);
		LinkDescriptor linkDescriptor = mock(LinkDescriptor.class);
		when(linkDescriptor.getRelationshipModel()).thenReturn(relationshipModelName);
		when(linkDescriptor.getSourceRole()).thenReturn(sourceRoleSpec);
		when(linkDescriptor.getTargetRole()).thenReturn(targetRoleSpec);
		when(linkDescriptor.getTargetPredecessorLinkRef()).thenReturn(null);
		when(linkDescriptor.getTargetPosition()).thenReturn(BOTTOM);

		when(linkOrderRepository.countLinks(sourceScope)).thenReturn(1L);
		when(linkOrderRepository.findComplementaryBoundaryRange(new LinkDirection(relationshipModelName, targetRoleName, targetDocRef)))
			.thenReturn(RankRange.UNBOUNDED);

		// When
		relationshipRankService.computeRank(linkDescriptor);

		// Then: the count is taken for the source direction, confirming the count-based check replaces the boundary query
		verify(linkOrderRepository).countLinks(sourceScope);
	}

	/**
	 * Tests that no defragmentation is attempted for the complementary order rank when the collection holds no links.
	 */
	@Test(description = "Should skip defragmentation of the complementary order rank when no links exist")
	public void shouldSkipDefragmentationForComplementaryOrderRankWhenNoLinksExist() {
		// Given: a link descriptor with BOTTOM position; countLinks returns 0 (no links)
		String relationshipModelName = "myModel";
		String sourceRoleName = "source";
		String targetRoleName = "target";
		DocumentReference sourceDocRef = new DocumentReference("SourceModel", "src1");
		DocumentReference targetDocRef = new DocumentReference("TargetModel", "tgt1");

		RelationshipRoleSpec sourceRoleSpec = roleSpec(sourceRoleName, sourceDocRef);
		RelationshipRoleSpec targetRoleSpec = roleSpec(targetRoleName, targetDocRef);
		LinkDescriptor linkDescriptor = mock(LinkDescriptor.class);
		when(linkDescriptor.getRelationshipModel()).thenReturn(relationshipModelName);
		when(linkDescriptor.getSourceRole()).thenReturn(sourceRoleSpec);
		when(linkDescriptor.getTargetRole()).thenReturn(targetRoleSpec);
		when(linkDescriptor.getTargetPredecessorLinkRef()).thenReturn(null);
		when(linkDescriptor.getTargetPosition()).thenReturn(BOTTOM);

		// countLinks returns 0: no links exist, so there is no collection to defragment
		when(linkOrderRepository.countLinks(new LinkDirection(relationshipModelName, sourceRoleName, sourceDocRef))).thenReturn(0L);
		// Return a saturated rank to force OutOfRanksException so the defragmentation fallback is exercised
		when(linkOrderRepository.findComplementaryBoundaryRange(new LinkDirection(relationshipModelName, targetRoleName, targetDocRef)))
			.thenReturn(RankRange.after("~".repeat(255)));

		// When / Then: rank space is exhausted, so NoAvailableRanksException is expected
		try {
			relationshipRankService.computeRank(linkDescriptor);
			fail("Expected NoAvailableRanksException to be thrown");
		} catch (NoAvailableRanksException e) {
			// expected
		}

		// Verify no defragmentation was attempted: an empty collection has no ranks to spread
		verify(linkOrderRepository, never()).replaceRanks(any(), any());
	}

	/**
	 * Tests that a boundary lookup is issued for the collection's end, without a count query.
	 */
	@Test(description = "Should look up the boundary rank without issuing a count query when finding the boundary link")
	public void shouldUseBoundaryRankLookupWithoutCountQuery() {
		// Given: a link descriptor with position BOTTOM; the repository reports no boundary rank
		String relationshipModelName = "myModel";
		String sourceRoleName = "source";
		String targetRoleName = "target";
		DocumentReference sourceDocRef = new DocumentReference("SourceModel", "src1");
		DocumentReference targetDocRef = new DocumentReference("TargetModel", "tgt1");
		LinkDirection sourceScope = new LinkDirection(relationshipModelName, sourceRoleName, sourceDocRef);

		RelationshipRoleSpec sourceRoleSpec = roleSpec(sourceRoleName, sourceDocRef);
		RelationshipRoleSpec targetRoleSpec = roleSpec(targetRoleName, targetDocRef);
		LinkDescriptor linkDescriptor = mock(LinkDescriptor.class);
		when(linkDescriptor.getRelationshipModel()).thenReturn(relationshipModelName);
		when(linkDescriptor.getSourceRole()).thenReturn(sourceRoleSpec);
		when(linkDescriptor.getTargetRole()).thenReturn(targetRoleSpec);
		when(linkDescriptor.getTargetPredecessorLinkRef()).thenReturn(null);
		when(linkDescriptor.getTargetPosition()).thenReturn(BOTTOM);

		when(linkOrderRepository.countLinks(sourceScope)).thenReturn(1L);
		when(linkOrderRepository.findBoundaryRank(sourceScope, DESC)).thenReturn(Optional.empty());
		when(linkOrderRepository.findComplementaryBoundaryRange(new LinkDirection(relationshipModelName, targetRoleName, targetDocRef)))
			.thenReturn(RankRange.UNBOUNDED);

		// When
		relationshipRankService.computeRank(linkDescriptor);

		// Then: the bottom boundary is read, and only that end of the collection
		verify(linkOrderRepository).findBoundaryRank(sourceScope, DESC);
		verify(linkOrderRepository, never()).findBoundaryRank(sourceScope, ASC);
	}

	/**
	 * Tests that two targeted queries are used when a predecessor is given, rather than loading the collection.
	 */
	@Test(description = "Should use two targeted rank queries instead of loading all links when predecessor is specified")
	public void shouldUseTwoTargetedQueriesForPredecessorBasedRank() {
		// Given
		String relationshipModelName = "myLinkModel";
		String sourceRoleName = "source";
		String targetRoleName = "target";
		String predecessorLinkRef = "predecessor-id";
		String predecessorOrderValue = "mOrder";
		String successorOrderValue = "nOrder";
		DocumentReference sourceDocRef = new DocumentReference("SourceModel", "src1");
		DocumentReference targetDocRef = new DocumentReference("TargetModel", "tgt1");
		LinkDirection sourceScope = new LinkDirection(relationshipModelName, sourceRoleName, sourceDocRef);

		RelationshipRoleSpec sourceRoleSpec = roleSpec(sourceRoleName, sourceDocRef);
		RelationshipRoleSpec targetRoleSpec = roleSpec(targetRoleName, targetDocRef);
		LinkDescriptor linkDescriptor = mock(LinkDescriptor.class);
		when(linkDescriptor.getRelationshipModel()).thenReturn(relationshipModelName);
		when(linkDescriptor.getSourceRole()).thenReturn(sourceRoleSpec);
		when(linkDescriptor.getTargetRole()).thenReturn(targetRoleSpec);
		when(linkDescriptor.getTargetPredecessorLinkRef()).thenReturn(predecessorLinkRef);

		when(linkOrderRepository.findRank(sourceScope, predecessorLinkRef)).thenReturn(Optional.of(predecessorOrderValue));
		when(linkOrderRepository.findNextRankAfter(sourceScope, predecessorOrderValue)).thenReturn(Optional.of(successorOrderValue));
		when(linkOrderRepository.countLinks(sourceScope)).thenReturn(1L);
		when(linkOrderRepository.findComplementaryBoundaryRange(new LinkDirection(relationshipModelName, targetRoleName, targetDocRef)))
			.thenReturn(RankRange.UNBOUNDED);

		// When
		relationshipRankService.computeRank(linkDescriptor);

		// Then: both targeted lookups are used, and no boundary scan is issued
		verify(linkOrderRepository).findRank(sourceScope, predecessorLinkRef);
		verify(linkOrderRepository).findNextRankAfter(sourceScope, predecessorOrderValue);
		verify(linkOrderRepository, never()).findBoundaryRank(any(), any());
	}

	/**
	 * Tests that (null, null) is returned when no links exist for the role during predecessor-based rank.
	 */
	@Test(description = "Should return null predecessor and null successor order when the role set is empty")
	public void shouldReturnNullNullOrderPairWhenRoleSetIsEmptyForPredecessorPath() {
		// Given
		String relationshipModelName = "myLinkModel";
		String sourceRoleName = "source";
		String targetRoleName = "target";
		String predecessorLinkRef = "predecessor-id";
		DocumentReference sourceDocRef = new DocumentReference("SourceModel", "src1");
		DocumentReference targetDocRef = new DocumentReference("TargetModel", "tgt1");
		LinkDirection sourceScope = new LinkDirection(relationshipModelName, sourceRoleName, sourceDocRef);

		RelationshipRoleSpec sourceRoleSpec = roleSpec(sourceRoleName, sourceDocRef);
		RelationshipRoleSpec targetRoleSpec = roleSpec(targetRoleName, targetDocRef);
		LinkDescriptor linkDescriptor = mock(LinkDescriptor.class);
		when(linkDescriptor.getRelationshipModel()).thenReturn(relationshipModelName);
		when(linkDescriptor.getSourceRole()).thenReturn(sourceRoleSpec);
		when(linkDescriptor.getTargetRole()).thenReturn(targetRoleSpec);
		when(linkDescriptor.getTargetPredecessorLinkRef()).thenReturn(predecessorLinkRef);

		// countLinks returns 0: the collection is empty, so (null, null) is used as the range
		// findRank returns Optional.empty() by default (Mockito default for Optional)
		when(linkOrderRepository.countLinks(sourceScope)).thenReturn(0L);
		when(linkOrderRepository.findComplementaryBoundaryRange(new LinkDirection(relationshipModelName, targetRoleName, targetDocRef)))
			.thenReturn(RankRange.UNBOUNDED);

		// When
		relationshipRankService.computeRank(linkDescriptor);

		// Then: no successor lookup is issued and the predecessor-not-found exception is NOT thrown
		verify(linkOrderRepository, never()).findNextRankAfter(any(), any());
	}

	/**
	 * Tests that null is returned as successor order when predecessor is the last link.
	 */
	@Test(description = "Should return null successor order when predecessor is the last link in the role")
	public void shouldReturnNullSuccessorOrderWhenPredecessorIsLastLink() {
		// Given
		String relationshipModelName = "myLinkModel";
		String sourceRoleName = "source";
		String targetRoleName = "target";
		String predecessorLinkRef = "predecessor-id";
		String predecessorOrderValue = "mOrder";
		DocumentReference sourceDocRef = new DocumentReference("SourceModel", "src1");
		DocumentReference targetDocRef = new DocumentReference("TargetModel", "tgt1");
		LinkDirection sourceScope = new LinkDirection(relationshipModelName, sourceRoleName, sourceDocRef);

		RelationshipRoleSpec sourceRoleSpec = roleSpec(sourceRoleName, sourceDocRef);
		RelationshipRoleSpec targetRoleSpec = roleSpec(targetRoleName, targetDocRef);
		LinkDescriptor linkDescriptor = mock(LinkDescriptor.class);
		when(linkDescriptor.getRelationshipModel()).thenReturn(relationshipModelName);
		when(linkDescriptor.getSourceRole()).thenReturn(sourceRoleSpec);
		when(linkDescriptor.getTargetRole()).thenReturn(targetRoleSpec);
		when(linkDescriptor.getTargetPredecessorLinkRef()).thenReturn(predecessorLinkRef);

		// The predecessor is found; findNextRankAfter returns empty (predecessor is the last link)
		when(linkOrderRepository.findRank(sourceScope, predecessorLinkRef)).thenReturn(Optional.of(predecessorOrderValue));
		when(linkOrderRepository.findNextRankAfter(sourceScope, predecessorOrderValue)).thenReturn(Optional.empty());
		when(linkOrderRepository.countLinks(sourceScope)).thenReturn(1L);
		when(linkOrderRepository.findComplementaryBoundaryRange(new LinkDirection(relationshipModelName, targetRoleName, targetDocRef)))
			.thenReturn(RankRange.UNBOUNDED);

		// When
		relationshipRankService.computeRank(linkDescriptor);

		// Then: findNextRankAfter was called (returning empty, so successor order is null)
		verify(linkOrderRepository).findNextRankAfter(sourceScope, predecessorOrderValue);
		verify(linkOrderRepository, never()).findBoundaryRank(any(), any());
	}
}
