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

import java.util.Optional;

import org.apache.commons.lang3.StringUtils;
import org.springframework.transaction.annotation.Transactional;

import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.exception.ExceptionCodes;
import com.mgmtp.a12.dataservices.exception.ExceptionKeys;
import com.mgmtp.a12.dataservices.model.persistence.IModelLoader;
import com.mgmtp.a12.dataservices.relationship.model.EntityCharacteristics;
import com.mgmtp.a12.dataservices.relationship.model.RelationshipModel;
import com.mgmtp.a12.dataservices.relationship.persistence.RelationshipLinkRepository;
import com.mgmtp.a12.dataservices.relationship.rank.ComputedRank;
import com.mgmtp.a12.dataservices.relationship.rank.LinkOrderRepository;
import com.mgmtp.a12.dataservices.relationship.rank.LinkDirection;
import com.mgmtp.a12.dataservices.relationship.rank.RankRange;
import com.mgmtp.a12.dataservices.relationship.rank.RelationshipRankService;
import com.mgmtp.a12.dataservices.relationship.spec.LinkDescriptor;
import com.mgmtp.a12.dataservices.relationship.spec.RelationshipRoleSpec;
import com.mgmtp.a12.dataservices.rpc.RpcExceptionSupport;

import jakarta.annotation.Nullable;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import static com.mgmtp.a12.dataservices.relationship.Order.ASC;
import static com.mgmtp.a12.dataservices.relationship.Order.DESC;
import static com.mgmtp.a12.dataservices.relationship.spec.LinkPosition.BOTTOM;
import static com.mgmtp.a12.dataservices.relationship.spec.LinkPosition.TOP;

/**
 * The Data Services implementation of {@link RelationshipRankService}.
 *
 * Reads the neighboring links it needs through {@link AggregatedLinkOrderRepository}, which routes every lookup to
 * the {@link LinkOrderRepository} that supports the relationship model at hand, so the ranking works over whichever
 * store holds the links. The algorithm, the boundary semantics and the out-of-ranks policy live here and are not
 * part of the SPI.
 */
@Slf4j
@RequiredArgsConstructor
public class DefaultRelationshipRankService implements RelationshipRankService {

	private final AggregatedLinkOrderRepository linkOrderRepository;
	/**
	 * Only for the rank sequence of the sequence-rank strategy. That sequence is a rank generator, not link
	 * storage — the values it hands out are written to whichever store holds the link — so it is deliberately not
	 * part of {@link LinkOrderRepository}.
	 */
	private final RelationshipLinkRepository rankSequenceRepository;
	private final DataServicesCoreProperties dataServicesCoreProperties;
	private final IModelLoader<RelationshipModel> relationshipModelLoader;

	@Transactional
	@Override public int refreshRanks(String relationshipModelName, String role, DocumentReference docRef) {
		return linkOrderRepository.replaceRanks(new LinkDirection(relationshipModelName, role, docRef),
			RelationshipRankComputer::spreadEqually);
	}

	@Transactional
	@Override public long refreshRanks(String relationshipModelName) {
		return linkOrderRepository.findDirections(relationshipModelName).stream()
			.filter(this::isOrderedByRanks)
			.mapToLong(direction -> refreshRanks(direction.relationshipModel(), direction.role(), direction.docRef()))
			.sum();
	}

	// Returns false if sequence ranking is configured and the role is not ordered; in all other cases normal ranking is applied.
	private boolean isOrderedByRanks(LinkDirection direction) {
		if (dataServicesCoreProperties.getRelationships().getSequenceRank().isEnabled() && !isRoleOrdered(direction)) {
			log.debug("Sequence ranking is turned on, and role [{}] of model [{}] is not ordered => sequence ranking is applied",
				direction.role(), direction.relationshipModel());
			return false;
		}
		return true;
	}

	private boolean isRoleOrdered(LinkDirection direction) {
		return Boolean.TRUE.equals(
			relationshipModelLoader.loadModel(direction.relationshipModel())
				.getEntityCharacteristicsFromRole(direction.role())
				.getOrdered()
		);
	}

	@Transactional
	@Override public ComputedRank computeRank(LinkDescriptor linkDescriptor) {
		if (dataServicesCoreProperties.getRelationships().getSequenceRank().isEnabled()
			&& !isSourceRoleOrdered(linkDescriptor)) {
			return new ComputedRank(computeSequenceRank(), computeSequenceRank());
		}
		String orderRank = computeOrderRank(linkDescriptor);
		String complementaryOrderRank = computeComplementaryOrderRank(linkDescriptor);

		return new ComputedRank(orderRank, complementaryOrderRank);
	}

	private boolean isSourceRoleOrdered(LinkDescriptor linkDescriptor) {
		RelationshipModel model = relationshipModelLoader.loadModel(linkDescriptor.getRelationshipModel());
		EntityCharacteristics ec = model.getEntityCharacteristicsFromRole(linkDescriptor.getSourceRole().getRole());
		return Boolean.TRUE.equals(ec.getOrdered());
	}

	private String computeSequenceRank() {
		return String.format("%019d", rankSequenceRepository.nextRankSequenceValue());
	}

	private String computeOrderRank(LinkDescriptor linkDescriptor) {
		RelationshipRoleSpec sourceRole = linkDescriptor.getSourceRole();
		return findNextAvailableRank(linkDescriptor.getRelationshipModel(), sourceRole.getRole(), sourceRole.getDocRef(),
			findRangeForOrderRank(linkDescriptor));
	}

	private String computeComplementaryOrderRank(LinkDescriptor linkDescriptor) {
		String relationshipModelName = linkDescriptor.getRelationshipModel();
		RelationshipRoleSpec sourceRole = linkDescriptor.getSourceRole();
		RelationshipRoleSpec targetRole = linkDescriptor.getTargetRole();
		DocumentReference boundaryDocRef =
			linkOrderRepository.countLinks(directionOf(relationshipModelName, sourceRole)) > 0
				? sourceRole.getDocRef()
				: null;

		// Where the link lands in its complementary collection is the store's call, so the range is taken as answered.
		RankRange complementaryRange = linkOrderRepository.findComplementaryBoundaryRange(directionOf(relationshipModelName, targetRole));

		return findNextAvailableRank(relationshipModelName, sourceRole.getRole(), boundaryDocRef, complementaryRange);
	}

	private RankRange findRangeForOrderRank(LinkDescriptor linkDescriptor) {
		String predecessorLinkRef = linkDescriptor.getTargetPredecessorLinkRef();
		LinkDirection direction = directionOf(linkDescriptor.getRelationshipModel(), linkDescriptor.getSourceRole());
		if (StringUtils.isNotBlank(predecessorLinkRef)) {
			return findLinksInBetween(direction, predecessorLinkRef);
		} else if (BOTTOM.equals(linkDescriptor.getTargetPosition())) {
			return RankRange.after(linkOrderRepository.findBoundaryRank(direction, DESC).orElse(null));
		} else if (TOP.equals(linkDescriptor.getTargetPosition())) {
			return RankRange.before(linkOrderRepository.findBoundaryRank(direction, ASC).orElse(null));
		} else {
			throw new IllegalStateException();
		}
	}

	private RankRange findLinksInBetween(LinkDirection direction, String predecessorRef) {
		Optional<String> predecessorOrder = linkOrderRepository.findRank(direction, predecessorRef);

		if (predecessorOrder.isEmpty()) {
			if (linkOrderRepository.countLinks(direction) > 0) {
				throw RpcExceptionSupport.createException(
					ExceptionCodes.RELATIONSHIP_LINK_ADD_PREDECESSOR_LINK_NOT_FOUND_EXCEPTION_CODE,
					ExceptionKeys.RELATIONSHIP_LINK_ADD_PREDECESSOR_LINK_NOT_FOUND_ERROR_KEY,
					"Missing predecessor Link",
					"Predecessor link [%s] not found in relationship [%s] for role [%s] of document [%s]"
						.formatted(predecessorRef, direction.relationshipModel(), direction.role(), direction.docRef()),
					null);
			}
			return RankRange.UNBOUNDED;
		}

		String successorOrder = linkOrderRepository.findNextRankAfter(direction, predecessorOrder.get()).orElse(null);

		return new RankRange(predecessorOrder.get(), successorOrder);
	}

	// docId is null when the collection to defragment holds no links at all, which only the complementary rank can hit.
	private String findNextAvailableRank(String relationshipModelName, String role, @Nullable DocumentReference docId,
		RankRange range) {
		try {
			return RelationshipRankComputer.computeRank(range);
		} catch (OutOfRanksException e) {
			if (docId == null) {
				// An empty collection has no ranks to spread, so defragmenting it cannot free the exhausted range.
				throw new NoAvailableRanksException(e);
			}
			refreshRanks(relationshipModelName, role, docId);
			try {
				return RelationshipRankComputer.computeRank(range);
			} catch (OutOfRanksException outOfRanksException) {
				throw new NoAvailableRanksException(outOfRanksException);
			}
		}
	}

	private static LinkDirection directionOf(String relationshipModelName, RelationshipRoleSpec role) {
		return new LinkDirection(relationshipModelName, role.getRole(), role.getDocRef());
	}
}
