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
import java.util.Map;
import java.util.Optional;

import org.mockito.Mock;
import org.mockito.testng.MockitoTestNGListener;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Listeners;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.model.persistence.IModelLoader;
import com.mgmtp.a12.dataservices.relationship.RelationshipLink;
import com.mgmtp.a12.dataservices.relationship.RelationshipRole;
import com.mgmtp.a12.dataservices.relationship.model.EntityCharacteristics;
import com.mgmtp.a12.dataservices.relationship.model.RelationshipModel;
import com.mgmtp.a12.dataservices.relationship.persistence.internal.DefaultRelationshipLinkRepository;
import com.mgmtp.a12.dataservices.relationship.spec.LinkDescriptor;
import com.mgmtp.a12.dataservices.relationship.spec.LinkPosition;
import com.mgmtp.a12.dataservices.relationship.spec.RelationshipRoleSpec;
import com.mgmtp.a12.dataservices.rpc.RpcException;

import static com.mgmtp.a12.dataservices.relationship.spec.LinkPosition.BOTTOM;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;
import static org.testng.Assert.fail;

@Listeners(MockitoTestNGListener.class)
public class RelationshipRankServiceTest {

	@Mock private DefaultRelationshipLinkRepository relationshipLinkRepository;
	@Mock private DataServicesCoreProperties dataServicesCoreProperties;
	@Mock private IModelLoader<RelationshipModel> relationshipModelLoader;

	private RelationshipRankService relationshipRankService;

	@BeforeMethod
	public void setUp() {
		DataServicesCoreProperties.Relationships.SequenceRank defaultSequenceRankConfig = new DataServicesCoreProperties.Relationships.SequenceRank();
		defaultSequenceRankConfig.setEnabled(false);
		DataServicesCoreProperties.Relationships defaultRelationshipsConfig = new DataServicesCoreProperties.Relationships();
		defaultRelationshipsConfig.setSequenceRank(defaultSequenceRankConfig);
		when(dataServicesCoreProperties.getRelationships()).thenReturn(defaultRelationshipsConfig);

		relationshipRankService = new RelationshipRankService(relationshipLinkRepository, dataServicesCoreProperties, relationshipModelLoader);
	}

	/**
	 * Tests that the exception message includes the relationship model name, source role, and document reference
	 * when the predecessor link cannot be found in the list of existing links.
	 */
	@Test(description = "Should include model name, role, and document reference in exception message when predecessor link is not found")
	public void shouldIncludeModelNameRoleAndDocRefInMessageWhenPredecessorLinkNotFound() {
		// Given: a ranked relationship "myLinkModel" with role "insured", document reference "Policy/abc123"
		//        a list of existing links that does NOT contain predecessorRef "missing-id"
		String relationshipModelName = "myLinkModel";
		String sourceRole = "insured";
		DocumentReference docRef = new DocumentReference("Policy", "abc123");
		String missingPredecessorRef = "missing-id";

		RelationshipRoleSpec sourceRoleSpec = mock(RelationshipRoleSpec.class);
		when(sourceRoleSpec.getRole()).thenReturn(sourceRole);
		when(sourceRoleSpec.getDocRef()).thenReturn(docRef);

		LinkDescriptor linkDescriptor = mock(LinkDescriptor.class);
		when(linkDescriptor.getRelationshipModel()).thenReturn(relationshipModelName);
		when(linkDescriptor.getSourceRole()).thenReturn(sourceRoleSpec);
		when(linkDescriptor.getPredecessorLinkRef()).thenReturn(missingPredecessorRef);

		// countByRole returns > 0 so that the predecessor-not-found exception is thrown;
		// findRoleOrderByLinkIdAndModelAndRoleNameAndDocRef returns empty by default (Mockito default for Optional)
		when(relationshipLinkRepository.countByRole(eq(relationshipModelName), eq(sourceRole), eq(docRef))).thenReturn(1L);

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
		DataServicesCoreProperties.Relationships.SequenceRank sequenceRankConfig = new DataServicesCoreProperties.Relationships.SequenceRank();
		sequenceRankConfig.setEnabled(true);
		DataServicesCoreProperties.Relationships relationshipsConfig = new DataServicesCoreProperties.Relationships();
		relationshipsConfig.setSequenceRank(sequenceRankConfig);
		when(dataServicesCoreProperties.getRelationships()).thenReturn(relationshipsConfig);

		when(relationshipLinkRepository.nextRankSequenceValue()).thenReturn(42L);

		EntityCharacteristics sourceCharacteristics = new EntityCharacteristics();
		sourceCharacteristics.setRole("insured");
		RelationshipModel mockModel = mock(RelationshipModel.class);
		when(mockModel.getEntityCharacteristicsFromRole("insured")).thenReturn(sourceCharacteristics);
		when(relationshipModelLoader.loadModel("myLinkModel")).thenReturn(mockModel);

		RelationshipRankService serviceWithSequenceRank = new RelationshipRankService(relationshipLinkRepository, dataServicesCoreProperties, relationshipModelLoader);

		RelationshipRoleSpec sourceRoleSpec = mock(RelationshipRoleSpec.class);
		when(sourceRoleSpec.getRole()).thenReturn("insured");

		RelationshipRoleSpec targetRoleSpec = mock(RelationshipRoleSpec.class);

		LinkDescriptor linkDescriptor = new LinkDescriptor("myLinkModel", List.of(sourceRoleSpec, targetRoleSpec), LinkPosition.BOTTOM);

		// When
		ComputedRank result = serviceWithSequenceRank.computeRank(linkDescriptor);

		// Then: result contains a 19-digit zero-padded decimal string; no boundary query is issued
		assertTrue(result.getOrderRank().matches("\\d{19}"), "Order rank should be a 19-digit zero-padded string, but was: " + result.getOrderRank());
		assertTrue(result.getComplementaryOrderRank().matches("\\d{19}"), "Complementary rank should be a 19-digit zero-padded string, but was: " + result.getComplementaryOrderRank());
		verify(relationshipLinkRepository, never()).findByRelationshipModelNameAndSource(any(), any(), any(), any(Pageable.class));
	}

	@Test(description = "Should use string-based rank when sequenceRank flag is inactive")
	public void shouldUseStringBasedRankWhenSequenceRankFlagIsInactive() {
		// Given: sequenceRank.enabled = false (default)
		DataServicesCoreProperties.Relationships.SequenceRank sequenceRankConfig = new DataServicesCoreProperties.Relationships.SequenceRank();
		sequenceRankConfig.setEnabled(false);
		DataServicesCoreProperties.Relationships relationshipsConfig = new DataServicesCoreProperties.Relationships();
		relationshipsConfig.setSequenceRank(sequenceRankConfig);
		when(dataServicesCoreProperties.getRelationships()).thenReturn(relationshipsConfig);

		RelationshipRankService serviceWithFlagInactive = new RelationshipRankService(relationshipLinkRepository, dataServicesCoreProperties, relationshipModelLoader);

		String relationshipModelName = "myLinkModel";
		String sourceRole = "insured";
		DocumentReference docRef = new DocumentReference("Policy", "abc123");

		RelationshipRoleSpec sourceRoleSpec = mock(RelationshipRoleSpec.class);
		when(sourceRoleSpec.getRole()).thenReturn(sourceRole);
		when(sourceRoleSpec.getDocRef()).thenReturn(docRef);

		RelationshipRoleSpec targetRoleSpec = mock(RelationshipRoleSpec.class);
		when(targetRoleSpec.getRole()).thenReturn("policyholder");
		when(targetRoleSpec.getDocRef()).thenReturn(new DocumentReference("Contract", "xyz789"));

		LinkDescriptor linkDescriptor = new LinkDescriptor(relationshipModelName, List.of(sourceRoleSpec, targetRoleSpec), LinkPosition.BOTTOM);

		// When
		ComputedRank result = serviceWithFlagInactive.computeRank(linkDescriptor);

		// Then: result is a non-numeric string rank; boundary queries are used as before
		assertFalse(result.getOrderRank().matches("\\d{19}"), "Order rank should not be a 19-digit sequence string when flag is inactive, but was: " + result.getOrderRank());
		verify(relationshipLinkRepository, never()).nextRankSequenceValue();
	}

	@Test(description = "Should skip re-ranking for unordered role when sequenceRank flag is active")
	public void shouldSkipRefreshForUnorderedRoleWhenSequenceRankEnabled() {
		// Given: sequenceRank.enabled = true, role with ordered = null (unordered by default)
		DataServicesCoreProperties.Relationships.SequenceRank sequenceRankConfig = new DataServicesCoreProperties.Relationships.SequenceRank();
		sequenceRankConfig.setEnabled(true);
		DataServicesCoreProperties.Relationships relationshipsConfig = new DataServicesCoreProperties.Relationships();
		relationshipsConfig.setSequenceRank(sequenceRankConfig);
		when(dataServicesCoreProperties.getRelationships()).thenReturn(relationshipsConfig);

		DocumentReference docRef = new DocumentReference("Policy", "abc123");
		RelationshipRole role = mock(RelationshipRole.class);
		when(role.getName()).thenReturn("insured");
		when(role.getDocRef()).thenReturn(docRef);

		RelationshipLink link = mock(RelationshipLink.class);
		when(link.getRelationshipModel()).thenReturn("myLinkModel");
		org.mockito.Mockito.doReturn(Map.of("insured", role)).when(link).getRoles();

		org.mockito.Mockito.doReturn(new PageImpl<>(List.of(link)))
			.when(relationshipLinkRepository)
			.findByRelationshipModelName(eq("myLinkModel"), any());

		EntityCharacteristics characteristics = new EntityCharacteristics();
		// ordered is null — unordered role; getOrdered() must not throw NullPointerException
		RelationshipModel mockModel = mock(RelationshipModel.class);
		when(mockModel.getEntityCharacteristicsFromRole("insured")).thenReturn(characteristics);
		when(relationshipModelLoader.loadModel("myLinkModel")).thenReturn(mockModel);

		// When
		long result = relationshipRankService.refreshRanks("myLinkModel");

		// Then: no re-ranking performed; reorder is never called
		assertEquals(result, 0L);
		verify(relationshipLinkRepository, never()).reorder(any(), any(), any(), any());
	}

	@Test(description = "Should re-rank ordered role when sequenceRank flag is active")
	public void shouldRefreshForOrderedRoleWhenSequenceRankEnabled() {
		// Given: sequenceRank.enabled = true, role with ordered = true
		DataServicesCoreProperties.Relationships.SequenceRank sequenceRankConfig = new DataServicesCoreProperties.Relationships.SequenceRank();
		sequenceRankConfig.setEnabled(true);
		DataServicesCoreProperties.Relationships relationshipsConfig = new DataServicesCoreProperties.Relationships();
		relationshipsConfig.setSequenceRank(sequenceRankConfig);
		when(dataServicesCoreProperties.getRelationships()).thenReturn(relationshipsConfig);

		DocumentReference docRef = new DocumentReference("Policy", "abc123");
		RelationshipRole role = mock(RelationshipRole.class);
		when(role.getName()).thenReturn("insured");
		when(role.getDocRef()).thenReturn(docRef);

		RelationshipLink link = mock(RelationshipLink.class);
		when(link.getRelationshipModel()).thenReturn("myLinkModel");
		org.mockito.Mockito.doReturn(Map.of("insured", role)).when(link).getRoles();

		org.mockito.Mockito.doReturn(new PageImpl<>(List.of(link)))
			.when(relationshipLinkRepository)
			.findByRelationshipModelName(eq("myLinkModel"), any());

		EntityCharacteristics characteristics = new EntityCharacteristics();
		characteristics.setOrdered(true);
		RelationshipModel mockModel = mock(RelationshipModel.class);
		when(mockModel.getEntityCharacteristicsFromRole("insured")).thenReturn(characteristics);
		when(relationshipModelLoader.loadModel("myLinkModel")).thenReturn(mockModel);

		when(relationshipLinkRepository.reorder(eq("myLinkModel"), eq("insured"), eq(docRef), any())).thenReturn(3);

		// When
		long result = relationshipRankService.refreshRanks("myLinkModel");

		// Then: re-ranking performed for the ordered role
		assertEquals(result, 3L);
		verify(relationshipLinkRepository).reorder(eq("myLinkModel"), eq("insured"), eq(docRef), any());
	}

	@Test(description = "Should re-rank all roles when sequenceRank flag is inactive")
	public void shouldRefreshAllRolesWhenSequenceRankDisabled() {
		// Given: sequenceRank.enabled = false (default from setUp), role with ordered = null
		DocumentReference docRef = new DocumentReference("Policy", "abc123");
		RelationshipRole role = mock(RelationshipRole.class);
		when(role.getName()).thenReturn("insured");
		when(role.getDocRef()).thenReturn(docRef);

		RelationshipLink link = mock(RelationshipLink.class);
		when(link.getRelationshipModel()).thenReturn("myLinkModel");
		org.mockito.Mockito.doReturn(Map.of("insured", role)).when(link).getRoles();

		org.mockito.Mockito.doReturn(new PageImpl<>(List.of(link)))
			.when(relationshipLinkRepository)
			.findByRelationshipModelName(eq("myLinkModel"), any());

		when(relationshipLinkRepository.reorder(eq("myLinkModel"), eq("insured"), eq(docRef), any())).thenReturn(2);

		// When
		long result = relationshipRankService.refreshRanks("myLinkModel");

		// Then: re-ranking performed regardless of ordered flag
		assertEquals(result, 2L);
		verify(relationshipLinkRepository).reorder(eq("myLinkModel"), eq("insured"), eq(docRef), any());
	}

	@Test(description = "Should silently ignore LinkPosition and predecessorLinkRef when sequenceRank flag is active and role is not ordered")
	public void shouldSilentlyIgnoreLinkPositionAndPredecessorLinkRefWhenSequenceRankFlagIsActive() {
		// Given: sequenceRank.enabled = true, source role "insured" is not ordered, linkDescriptor has predecessorLinkRef and position = TOP
		DataServicesCoreProperties.Relationships.SequenceRank sequenceRankConfig = new DataServicesCoreProperties.Relationships.SequenceRank();
		sequenceRankConfig.setEnabled(true);
		DataServicesCoreProperties.Relationships relationshipsConfig = new DataServicesCoreProperties.Relationships();
		relationshipsConfig.setSequenceRank(sequenceRankConfig);
		when(dataServicesCoreProperties.getRelationships()).thenReturn(relationshipsConfig);

		when(relationshipLinkRepository.nextRankSequenceValue()).thenReturn(100L);

		EntityCharacteristics sourceCharacteristics = new EntityCharacteristics();
		sourceCharacteristics.setRole("insured");
		RelationshipModel mockModel = mock(RelationshipModel.class);
		when(mockModel.getEntityCharacteristicsFromRole("insured")).thenReturn(sourceCharacteristics);
		when(relationshipModelLoader.loadModel("myLinkModel")).thenReturn(mockModel);

		RelationshipRankService serviceWithSequenceRank =
			new RelationshipRankService(relationshipLinkRepository, dataServicesCoreProperties, relationshipModelLoader);

		RelationshipRoleSpec sourceRoleSpec = mock(RelationshipRoleSpec.class);
		when(sourceRoleSpec.getRole()).thenReturn("insured");

		RelationshipRoleSpec targetRoleSpec = mock(RelationshipRoleSpec.class);

		// linkDescriptor has predecessorLinkRef and position = TOP
		LinkDescriptor linkDescriptor =
			new LinkDescriptor("myLinkModel", List.of(sourceRoleSpec, targetRoleSpec), null, "predecessor-ref-123", LinkPosition.TOP);

		// When: no exception is thrown
		ComputedRank result = serviceWithSequenceRank.computeRank(linkDescriptor);

		// Then: findLinksInBetween is not called (no findByRelationshipModelNameAndSource); result is a valid 19-digit zero-padded string
		verify(relationshipLinkRepository, never()).findByRelationshipModelNameAndSource(any(), any(), any(), any(Pageable.class));
		assertTrue(result.getOrderRank().matches("\\d{19}"), "Order rank should be a 19-digit zero-padded string, but was: " + result.getOrderRank());
		assertTrue(result.getComplementaryOrderRank().matches("\\d{19}"),
			"Complementary rank should be a 19-digit zero-padded string, but was: " + result.getComplementaryOrderRank());
	}

	/**
	 * Tests that countByRole is used instead of findBoundaryRelationshipLinkEntity when evaluating complementary order.
	 */
	@Test(description = "Should use countByRole instead of boundary query when links exist for complementary order rank")
	public void shouldUseCountCheckForComplementaryOrderRankWhenLinksExist() {
		// Given: a link descriptor with BOTTOM position; countByRole returns 1 (links exist)
		String relationshipModelName = "myModel";
		String sourceRoleName = "source";
		String targetRoleName = "target";
		DocumentReference sourceDocRef = new DocumentReference("SourceModel", "src1");
		DocumentReference targetDocRef = new DocumentReference("TargetModel", "tgt1");

		RelationshipRoleSpec sourceRoleSpec = mock(RelationshipRoleSpec.class);
		when(sourceRoleSpec.getRole()).thenReturn(sourceRoleName);
		when(sourceRoleSpec.getDocRef()).thenReturn(sourceDocRef);

		RelationshipRoleSpec targetRoleSpec = mock(RelationshipRoleSpec.class);
		when(targetRoleSpec.getRole()).thenReturn(targetRoleName);
		when(targetRoleSpec.getDocRef()).thenReturn(targetDocRef);

		LinkDescriptor linkDescriptor = mock(LinkDescriptor.class);
		when(linkDescriptor.getRelationshipModel()).thenReturn(relationshipModelName);
		when(linkDescriptor.getSourceRole()).thenReturn(sourceRoleSpec);
		when(linkDescriptor.getTargetRole()).thenReturn(targetRoleSpec);
		when(linkDescriptor.getPredecessorLinkRef()).thenReturn(null);
		when(linkDescriptor.getPosition()).thenReturn(BOTTOM);

		when(relationshipLinkRepository.countByRole(eq(relationshipModelName), eq(sourceRoleName), eq(sourceDocRef))).thenReturn(1L);
		when(relationshipLinkRepository.findComplementaryBoundaryOrder(eq(relationshipModelName), eq(targetRoleName), eq(targetDocRef)))
			.thenReturn(Optional.empty());

		// When
		relationshipRankService.computeRank(linkDescriptor);

		// Then: countByRole is called for the source role, confirming the count-based check replaces the boundary query
		verify(relationshipLinkRepository).countByRole(eq(relationshipModelName), eq(sourceRoleName), eq(sourceDocRef));
	}

	/**
	 * Tests that null is used as the boundary document reference when no links exist.
	 */
	@Test(description = "Should use null as boundary document reference for complementary order rank when no links exist")
	public void shouldUseNullBoundaryDocRefForComplementaryOrderRankWhenNoLinksExist() {
		// Given: a link descriptor with BOTTOM position; countByRole returns 0 (no links)
		String relationshipModelName = "myModel";
		String sourceRoleName = "source";
		String targetRoleName = "target";
		DocumentReference sourceDocRef = new DocumentReference("SourceModel", "src1");
		DocumentReference targetDocRef = new DocumentReference("TargetModel", "tgt1");

		RelationshipRoleSpec sourceRoleSpec = mock(RelationshipRoleSpec.class);
		when(sourceRoleSpec.getRole()).thenReturn(sourceRoleName);
		when(sourceRoleSpec.getDocRef()).thenReturn(sourceDocRef);

		RelationshipRoleSpec targetRoleSpec = mock(RelationshipRoleSpec.class);
		when(targetRoleSpec.getRole()).thenReturn(targetRoleName);
		when(targetRoleSpec.getDocRef()).thenReturn(targetDocRef);

		LinkDescriptor linkDescriptor = mock(LinkDescriptor.class);
		when(linkDescriptor.getRelationshipModel()).thenReturn(relationshipModelName);
		when(linkDescriptor.getSourceRole()).thenReturn(sourceRoleSpec);
		when(linkDescriptor.getTargetRole()).thenReturn(targetRoleSpec);
		when(linkDescriptor.getPredecessorLinkRef()).thenReturn(null);
		when(linkDescriptor.getPosition()).thenReturn(BOTTOM);

		// countByRole returns 0: no links exist, so boundaryDocRef must be null
		when(relationshipLinkRepository.countByRole(eq(relationshipModelName), eq(sourceRoleName), eq(sourceDocRef))).thenReturn(0L);
		// Return a saturated rank to force OutOfRanksException so refreshRanks is exercised
		when(relationshipLinkRepository.findComplementaryBoundaryOrder(eq(relationshipModelName), eq(targetRoleName), eq(targetDocRef)))
			.thenReturn(Optional.of("~".repeat(255)));
		when(relationshipLinkRepository.reorder(any(), any(), any(), any())).thenReturn(0);

		// When / Then: rank space is exhausted, so NoAvailableRanksException is expected
		try {
			relationshipRankService.computeRank(linkDescriptor);
			fail("Expected NoAvailableRanksException to be thrown");
		} catch (NoAvailableRanksException e) {
			// expected
		}

		// Verify reorder was called with null docRef, confirming boundaryDocRef was null when no links exist
		verify(relationshipLinkRepository).reorder(eq(relationshipModelName), eq(sourceRoleName), isNull(), any());
	}

	/**
	 * Tests that findFirstByRelationshipModelNameAndSource is used for boundary lookups without issuing a count query.
	 */
	@Test(description = "Should use findFirstByRelationshipModelNameAndSource without issuing a count query when finding boundary link")
	public void shouldUseFindFirstMethodForBoundaryLookupWithoutCountQuery() {
		// Given: a link descriptor with position BOTTOM; repository returns an Optional via the new findFirst method
		String relationshipModelName = "myModel";
		String sourceRoleName = "source";
		String targetRoleName = "target";
		DocumentReference sourceDocRef = new DocumentReference("SourceModel", "src1");
		DocumentReference targetDocRef = new DocumentReference("TargetModel", "tgt1");

		RelationshipRoleSpec sourceRoleSpec = mock(RelationshipRoleSpec.class);
		when(sourceRoleSpec.getRole()).thenReturn(sourceRoleName);
		when(sourceRoleSpec.getDocRef()).thenReturn(sourceDocRef);

		RelationshipRoleSpec targetRoleSpec = mock(RelationshipRoleSpec.class);
		when(targetRoleSpec.getRole()).thenReturn(targetRoleName);
		when(targetRoleSpec.getDocRef()).thenReturn(targetDocRef);

		LinkDescriptor linkDescriptor = mock(LinkDescriptor.class);
		when(linkDescriptor.getRelationshipModel()).thenReturn(relationshipModelName);
		when(linkDescriptor.getSourceRole()).thenReturn(sourceRoleSpec);
		when(linkDescriptor.getTargetRole()).thenReturn(targetRoleSpec);
		when(linkDescriptor.getPredecessorLinkRef()).thenReturn(null);
		when(linkDescriptor.getPosition()).thenReturn(BOTTOM);

		// countByRole for complementary order computation
		when(relationshipLinkRepository.countByRole(eq(relationshipModelName), eq(sourceRoleName), eq(sourceDocRef))).thenReturn(1L);
		// findFirstByRelationshipModelNameAndSource returns empty Optional (no boundary link found)
		org.mockito.Mockito.doReturn(Optional.empty())
			.when(relationshipLinkRepository)
			.findFirstByRelationshipModelNameAndSource(eq(relationshipModelName), eq(sourceRoleName), eq(sourceDocRef), any(Sort.class));
		when(relationshipLinkRepository.findComplementaryBoundaryOrder(eq(relationshipModelName), eq(targetRoleName), eq(targetDocRef)))
			.thenReturn(Optional.empty());

		// When
		relationshipRankService.computeRank(linkDescriptor);

		// Then: findFirstByRelationshipModelNameAndSource is called (new Slice-based method)
		verify(relationshipLinkRepository).findFirstByRelationshipModelNameAndSource(eq(relationshipModelName), eq(sourceRoleName), eq(sourceDocRef), any(Sort.class));
		// findByRelationshipModelNameAndSource (Page variant) is NOT called inside findBoundaryRelationshipLinkEntity
		verify(relationshipLinkRepository, org.mockito.Mockito.never())
			.findByRelationshipModelNameAndSource(any(), any(), any(DocumentReference.class), any(Pageable.class));
	}

	/**
	 * Tests that two targeted queries replace the unpaged load when a predecessor is given.
	 */
	@Test(description = "Should use two targeted role-order queries instead of loading all links when predecessor is specified")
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

		RelationshipRoleSpec sourceRoleSpec = mock(RelationshipRoleSpec.class);
		when(sourceRoleSpec.getRole()).thenReturn(sourceRoleName);
		when(sourceRoleSpec.getDocRef()).thenReturn(sourceDocRef);

		RelationshipRoleSpec targetRoleSpec = mock(RelationshipRoleSpec.class);
		when(targetRoleSpec.getRole()).thenReturn(targetRoleName);
		when(targetRoleSpec.getDocRef()).thenReturn(targetDocRef);

		LinkDescriptor linkDescriptor = mock(LinkDescriptor.class);
		when(linkDescriptor.getRelationshipModel()).thenReturn(relationshipModelName);
		when(linkDescriptor.getSourceRole()).thenReturn(sourceRoleSpec);
		when(linkDescriptor.getTargetRole()).thenReturn(targetRoleSpec);
		when(linkDescriptor.getPredecessorLinkRef()).thenReturn(predecessorLinkRef);

		when(relationshipLinkRepository.findRoleOrderByLinkIdAndModelAndRoleNameAndDocRef(
			eq(predecessorLinkRef), eq(relationshipModelName), eq(sourceRoleName), eq(sourceDocRef)))
			.thenReturn(Optional.of(predecessorOrderValue));
		when(relationshipLinkRepository.findNextRoleOrderAfterValue(
			eq(relationshipModelName), eq(sourceRoleName), eq(sourceDocRef), eq(predecessorOrderValue)))
			.thenReturn(Optional.of(successorOrderValue));
		when(relationshipLinkRepository.countByRole(eq(relationshipModelName), eq(sourceRoleName), eq(sourceDocRef))).thenReturn(1L);
		when(relationshipLinkRepository.findComplementaryBoundaryOrder(eq(relationshipModelName), eq(targetRoleName), eq(targetDocRef)))
			.thenReturn(Optional.empty());

		// When
		relationshipRankService.computeRank(linkDescriptor);

		// Then: both targeted JPQL methods are called; the full-load Page variant is NOT called
		verify(relationshipLinkRepository).findRoleOrderByLinkIdAndModelAndRoleNameAndDocRef(
			eq(predecessorLinkRef), eq(relationshipModelName), eq(sourceRoleName), eq(sourceDocRef));
		verify(relationshipLinkRepository).findNextRoleOrderAfterValue(
			eq(relationshipModelName), eq(sourceRoleName), eq(sourceDocRef), eq(predecessorOrderValue));
		verify(relationshipLinkRepository, org.mockito.Mockito.never())
			.findByRelationshipModelNameAndSource(any(), any(), any(DocumentReference.class), any(Pageable.class));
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

		RelationshipRoleSpec sourceRoleSpec = mock(RelationshipRoleSpec.class);
		when(sourceRoleSpec.getRole()).thenReturn(sourceRoleName);
		when(sourceRoleSpec.getDocRef()).thenReturn(sourceDocRef);

		RelationshipRoleSpec targetRoleSpec = mock(RelationshipRoleSpec.class);
		when(targetRoleSpec.getRole()).thenReturn(targetRoleName);
		when(targetRoleSpec.getDocRef()).thenReturn(targetDocRef);

		LinkDescriptor linkDescriptor = mock(LinkDescriptor.class);
		when(linkDescriptor.getRelationshipModel()).thenReturn(relationshipModelName);
		when(linkDescriptor.getSourceRole()).thenReturn(sourceRoleSpec);
		when(linkDescriptor.getTargetRole()).thenReturn(targetRoleSpec);
		when(linkDescriptor.getPredecessorLinkRef()).thenReturn(predecessorLinkRef);

		// countByRole returns 0: the role set is empty, so (null, null) is used as the range
		// findRoleOrderByLinkIdAndModelAndRoleNameAndDocRef returns Optional.empty() by default (Mockito default for Optional)
		when(relationshipLinkRepository.countByRole(eq(relationshipModelName), eq(sourceRoleName), eq(sourceDocRef))).thenReturn(0L);
		when(relationshipLinkRepository.findComplementaryBoundaryOrder(eq(relationshipModelName), eq(targetRoleName), eq(targetDocRef)))
			.thenReturn(Optional.empty());

		// When
		relationshipRankService.computeRank(linkDescriptor);

		// Then: the full-load Page variant is NOT called; the predecessor-not-found exception is NOT thrown
		verify(relationshipLinkRepository, org.mockito.Mockito.never())
			.findByRelationshipModelNameAndSource(any(), any(), any(DocumentReference.class), any(Pageable.class));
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

		RelationshipRoleSpec sourceRoleSpec = mock(RelationshipRoleSpec.class);
		when(sourceRoleSpec.getRole()).thenReturn(sourceRoleName);
		when(sourceRoleSpec.getDocRef()).thenReturn(sourceDocRef);

		RelationshipRoleSpec targetRoleSpec = mock(RelationshipRoleSpec.class);
		when(targetRoleSpec.getRole()).thenReturn(targetRoleName);
		when(targetRoleSpec.getDocRef()).thenReturn(targetDocRef);

		LinkDescriptor linkDescriptor = mock(LinkDescriptor.class);
		when(linkDescriptor.getRelationshipModel()).thenReturn(relationshipModelName);
		when(linkDescriptor.getSourceRole()).thenReturn(sourceRoleSpec);
		when(linkDescriptor.getTargetRole()).thenReturn(targetRoleSpec);
		when(linkDescriptor.getPredecessorLinkRef()).thenReturn(predecessorLinkRef);

		// The predecessor is found; findNextRoleOrderAfterValue returns empty (predecessor is the last link)
		when(relationshipLinkRepository.findRoleOrderByLinkIdAndModelAndRoleNameAndDocRef(
			eq(predecessorLinkRef), eq(relationshipModelName), eq(sourceRoleName), eq(sourceDocRef)))
			.thenReturn(Optional.of(predecessorOrderValue));
		when(relationshipLinkRepository.findNextRoleOrderAfterValue(
			eq(relationshipModelName), eq(sourceRoleName), eq(sourceDocRef), eq(predecessorOrderValue)))
			.thenReturn(Optional.empty());
		when(relationshipLinkRepository.countByRole(eq(relationshipModelName), eq(sourceRoleName), eq(sourceDocRef))).thenReturn(1L);
		when(relationshipLinkRepository.findComplementaryBoundaryOrder(eq(relationshipModelName), eq(targetRoleName), eq(targetDocRef)))
			.thenReturn(Optional.empty());

		// When
		relationshipRankService.computeRank(linkDescriptor);

		// Then: findNextRoleOrderAfterValue was called (returning empty, so successor order is null)
		verify(relationshipLinkRepository).findNextRoleOrderAfterValue(
			eq(relationshipModelName), eq(sourceRoleName), eq(sourceDocRef), eq(predecessorOrderValue));
		verify(relationshipLinkRepository, org.mockito.Mockito.never())
			.findByRelationshipModelNameAndSource(any(), any(), any(DocumentReference.class), any(Pageable.class));
	}
}
