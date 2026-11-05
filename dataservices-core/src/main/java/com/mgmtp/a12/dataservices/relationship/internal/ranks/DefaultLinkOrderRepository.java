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

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.LongFunction;
import java.util.stream.Collectors;

import org.springframework.data.domain.Sort;

import com.mgmtp.a12.dataservices.relationship.Order;
import com.mgmtp.a12.dataservices.relationship.RelationshipLink;
import com.mgmtp.a12.dataservices.relationship.RelationshipRole;
import com.mgmtp.a12.dataservices.relationship.persistence.RelationshipLinkRepository;
import com.mgmtp.a12.dataservices.relationship.rank.LinkOrderRepository;
import com.mgmtp.a12.dataservices.relationship.rank.LinkDirection;
import com.mgmtp.a12.dataservices.relationship.rank.RankRange;

import lombok.RequiredArgsConstructor;

import static com.mgmtp.a12.dataservices.relationship.internal.RelationshipSortConstants.ORDER_BY_ROLES_SORT_COLUMNS;

/**
 * The Data Services default {@link LinkOrderRepository}: reads the link order from the relationship link repository
 * Data Services itself is wired with.
 *
 * Accepts every relationship model and is registered at the lowest precedence, so a project that brings its own
 * implementation for the models it stores is always asked first.
 *
 * The physical sort columns of the Data Services schema stay inside this class — they are an implementation detail
 * of this store, not part of the SPI contract.
 */
@RequiredArgsConstructor
public class DefaultLinkOrderRepository implements LinkOrderRepository {

	private final RelationshipLinkRepository relationshipLinkRepository;

	@Override public boolean supports(String relationshipModel) {
		return true;
	}

	@Override public long countLinks(LinkDirection direction) {
		return relationshipLinkRepository.countByRole(direction.relationshipModel(), direction.role(), direction.docRef());
	}

	@Override public Optional<String> findBoundaryRank(LinkDirection direction, Order order) {
		return relationshipLinkRepository
			.findFirstByRelationshipModelNameAndSource(direction.relationshipModel(), direction.role(), direction.docRef(),
				Sort.by(Arrays.stream(ORDER_BY_ROLES_SORT_COLUMNS).map(order::getOrder).toList()))
			.map(RelationshipLink::getRoles)
			.map(roles -> roles.get(direction.role()))
			.map(RelationshipRole::getOrder);
	}

	/**
	 * {@inheritDoc}
	 *
	 * Data Services appends, so the range starts at the greatest rank stored for the direction's own role — the
	 * delegate's `Complementary` refers to the direction the caller passes, not to a second role to follow.
	 */
	@Override public RankRange findComplementaryBoundaryRange(LinkDirection direction) {
		return RankRange.after(
			relationshipLinkRepository.findComplementaryBoundaryOrder(direction.relationshipModel(), direction.role(), direction.docRef()).orElse(null));
	}

	@Override public Optional<String> findRank(LinkDirection direction, String linkId) {
		return relationshipLinkRepository.findRoleOrder(linkId, direction.relationshipModel(), direction.role(), direction.docRef());
	}

	@Override public Optional<String> findNextRankAfter(LinkDirection direction, String rank) {
		return relationshipLinkRepository.findRoleOrderAfter(direction.relationshipModel(), direction.role(), direction.docRef(), rank);
	}

	@Override public int replaceRanks(LinkDirection direction, LongFunction<List<String>> newRanks) {
		return relationshipLinkRepository.reorder(direction.relationshipModel(), direction.role(), direction.docRef(), newRanks);
	}

	@Override public Set<LinkDirection> findDirections(String relationshipModel) {
		return relationshipLinkRepository.findByRelationshipModelName(relationshipModel, null).stream()
			.flatMap(link -> List.<RelationshipRole>copyOf(link.getRoles().values()).stream()
				.map(role -> new LinkDirection(link.getRelationshipModel(), role.getName(), role.getDocRef())))
			.collect(Collectors.toSet());
	}
}
