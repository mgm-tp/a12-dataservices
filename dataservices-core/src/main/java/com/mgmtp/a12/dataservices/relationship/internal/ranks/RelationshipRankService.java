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
import java.util.stream.Stream;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.tuple.ImmutablePair;
import org.apache.commons.lang3.tuple.ImmutableTriple;
import org.apache.commons.lang3.tuple.Pair;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.exception.ExceptionCodes;
import com.mgmtp.a12.dataservices.exception.ExceptionKeys;
import com.mgmtp.a12.dataservices.model.persistence.IModelLoader;
import com.mgmtp.a12.dataservices.relationship.Order;
import com.mgmtp.a12.dataservices.relationship.RelationshipLink;
import com.mgmtp.a12.dataservices.relationship.RelationshipRole;
import com.mgmtp.a12.dataservices.relationship.model.EntityCharacteristics;
import com.mgmtp.a12.dataservices.relationship.model.RelationshipModel;
import com.mgmtp.a12.dataservices.relationship.persistence.internal.DefaultRelationshipLinkRepository;
import com.mgmtp.a12.dataservices.relationship.spec.LinkDescriptor;
import com.mgmtp.a12.dataservices.relationship.spec.RelationshipRoleSpec;
import com.mgmtp.a12.dataservices.rpc.RpcExceptionSupport;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import static com.mgmtp.a12.dataservices.relationship.Order.ASC;
import static com.mgmtp.a12.dataservices.relationship.Order.DESC;
import static com.mgmtp.a12.dataservices.relationship.internal.RelationshipSortConstants.ORDER_BY_ROLES_SORT_COLUMNS;
import static com.mgmtp.a12.dataservices.relationship.spec.LinkPosition.BOTTOM;
import static com.mgmtp.a12.dataservices.relationship.spec.LinkPosition.TOP;

/**
 * Service interface for managing relationship ranks within a system.
 * This interface defines methods for calculating and updating ranks associated with
 * relationship links.
 **/
@Slf4j
@RequiredArgsConstructor
public class RelationshipRankService {
	private final DefaultRelationshipLinkRepository relationshipLinkRepository;
	private final DataServicesCoreProperties dataServicesCoreProperties;
	private final IModelLoader<RelationshipModel> relationshipModelLoader;

	private static String extractOrder(Optional<? extends RelationshipLink> link, String role) {
		return link
			.map(RelationshipLink::getRoles)
			.map(e -> e.get(role))
			.map(RelationshipRole::getOrder)
			.orElse(null);
	}

	/**
	 * Refreshes the ranks of relationship links associated with the specified role in the document
	 * referenced by the given relationship model name and document reference.
	 *
	 * @param relationshipModelName the name of the relationship model
	 * @param role the role name
	 * @param docRef the document reference
	 * @return the number of relationship ranks refreshed
	 */
	@Transactional
	public int refreshRanks(String relationshipModelName, String role, DocumentReference docRef) {
		return relationshipLinkRepository.reorder(relationshipModelName, role, docRef, RelationshipRankComputer::spreadEqually);
	}

	/**
	 * Refreshes the ranks of relationship links associated with the specified relationship model name.
	 *
	 * @param relationshipModelName the name of the relationship model
	 * @return the number of relationship ranks refreshed
	 */
	@Transactional
	public long refreshRanks(String relationshipModelName) {
		return relationshipLinkRepository.findByRelationshipModelName(relationshipModelName, null).stream()
			.flatMap(this::entitiesToTripleWithRmModelName)
			.distinct()
			.filter(this::isOrderedByRanks)
			.mapToLong(t -> refreshRanks(t.getLeft(), t.getMiddle(), t.getRight()))
			.sum();
	}

	// Returns false if sequence ranking is configured and the role is not ordered; in all other cases normal ranking is applied.
	private boolean isOrderedByRanks(ImmutableTriple<String, String, DocumentReference> triple) {
		if (dataServicesCoreProperties.getRelationships().getSequenceRank().isEnabled() && !isRoleOrdered(triple)) {
			log.debug("Sequence ranking is turned on, and role [{}] of model [{}] is not ordered => sequence ranking is applied",
				triple.getMiddle(), triple.getLeft());
			return false;
		}
		return true;
	}

	private boolean isRoleOrdered(ImmutableTriple<String, String, DocumentReference> triple) {
		return Boolean.TRUE.equals(
			relationshipModelLoader.loadModel(triple.getLeft())
				.getEntityCharacteristicsFromRole(triple.getMiddle())
				.getOrdered()
		);
	}

	/**
	 * Computes the rank for the specified relationship link, representing the order of a relationship.
	 *
	 * When the global sequence rank strategy is active AND the source role of the relationship is not
	 * ordered, both the source rank and the complementary rank are obtained from the PostgreSQL sequence
	 * `relationship_link_rank_seq` and returned as 19-digit zero-padded decimal strings. `LinkPosition`
	 * and `predecessorLinkRef` are silently ignored in this mode.
	 *
	 * For ordered relationships the sequence rank strategy is never applied regardless of the flag,
	 * because ordered relationships rely on `LinkPosition` and `predecessorLinkRef` to control placement.
	 *
	 * When the strategy is inactive or the role is ordered, the existing string-based algorithm is used.
	 *
	 * @param linkDescriptor the relationship link description
	 * @return the computed rank as a string representation
	 */
	@Transactional
	public ComputedRank computeRank(LinkDescriptor linkDescriptor) {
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
		return String.format("%019d", relationshipLinkRepository.nextRankSequenceValue());
	}

	private String computeOrderRank(LinkDescriptor linkDescriptor) {
		RelationshipRoleSpec sourceRole = linkDescriptor.getSourceRole();
		return findNextAvailableRank(linkDescriptor.getRelationshipModel(), sourceRole.getRole(), sourceRole.getDocRef(), findRangeForOrderRank(linkDescriptor));
	}

	private String computeComplementaryOrderRank(LinkDescriptor linkDescriptor) {
		String relationshipModelName = linkDescriptor.getRelationshipModel();
		RelationshipRoleSpec sourceRole = linkDescriptor.getSourceRole();
		RelationshipRoleSpec targetRole = linkDescriptor.getTargetRole();
		DocumentReference boundaryDocRef =
			relationshipLinkRepository.countByRole(relationshipModelName, sourceRole.getRole(), sourceRole.getDocRef()) > 0
				? sourceRole.getDocRef()
				: null;

		String boundaryComplementaryOrder =
			relationshipLinkRepository.findComplementaryBoundaryOrder(relationshipModelName, targetRole.getRole(), targetRole.getDocRef()).orElse(null);

		return findNextAvailableRank(relationshipModelName, sourceRole.getRole(), boundaryDocRef, new ImmutablePair<>(boundaryComplementaryOrder, null));
	}

	private Pair<String, String> findRangeForOrderRank(LinkDescriptor linkDescriptor) {
		String relationshipModelName = linkDescriptor.getRelationshipModel();
		String predecessorLinkRef = linkDescriptor.getPredecessorLinkRef();
		RelationshipRoleSpec sourceRole = linkDescriptor.getSourceRole();
		if (StringUtils.isNotBlank(predecessorLinkRef)) {
			return findLinksInBetween(relationshipModelName, sourceRole.getRole(), sourceRole.getDocRef(), predecessorLinkRef);
		} else if (BOTTOM.equals(linkDescriptor.getPosition())) {
			return new ImmutablePair<>(extractOrder(findBoundaryRelationshipLinkEntity(relationshipModelName, sourceRole.getDocRef(), sourceRole.getRole(), DESC), sourceRole.getRole()), null);
		} else if (TOP.equals(linkDescriptor.getPosition())) {
			return new ImmutablePair<>(null, extractOrder(findBoundaryRelationshipLinkEntity(relationshipModelName, sourceRole.getDocRef(), sourceRole.getRole(), ASC), sourceRole.getRole()));
		} else {
			throw new IllegalStateException();
		}
	}

	private Optional<? extends RelationshipLink> findBoundaryRelationshipLinkEntity(String relationshipModelName, DocumentReference roleDocRef,
		String role, Order order) {
		return relationshipLinkRepository.findFirstByRelationshipModelNameAndSource(relationshipModelName, role, roleDocRef,
			Sort.by(Arrays.stream(ORDER_BY_ROLES_SORT_COLUMNS).map(order::getOrder).toList()));
	}

	private Pair<String, String> findLinksInBetween(String relationshipModelName, String sourceRole, DocumentReference docRef, String predecessorRef) {
		Optional<String> predecessorOrder = relationshipLinkRepository.findRoleOrderByLinkIdAndModelAndRoleNameAndDocRef(predecessorRef, relationshipModelName,
			sourceRole, docRef);

		if (predecessorOrder.isEmpty()) {
			if (relationshipLinkRepository.countByRole(relationshipModelName, sourceRole, docRef) > 0) {
				throw RpcExceptionSupport.createException(
					ExceptionCodes.RELATIONSHIP_LINK_ADD_PREDECESSOR_LINK_NOT_FOUND_EXCEPTION_CODE,
					ExceptionKeys.RELATIONSHIP_LINK_ADD_PREDECESSOR_LINK_NOT_FOUND_ERROR_KEY,
					"Missing predecessor Link",
					"Predecessor link [%s] not found in relationship [%s] for role [%s] of document [%s]"
						.formatted(predecessorRef, relationshipModelName, sourceRole, docRef),
					null);
			}
			return new ImmutablePair<>(null, null);
		}

		String successorOrder = relationshipLinkRepository
			.findNextRoleOrderAfterValue(relationshipModelName, sourceRole, docRef, predecessorOrder.get())
			.orElse(null);

		return new ImmutablePair<>(predecessorOrder.get(), successorOrder);
	}

	private String findNextAvailableRank(String relationshipModelName, String role, DocumentReference docId, Pair<String, String> range) {
		try {
			return RelationshipRankComputer.computeRank(range);
		} catch (OutOfRanksException e) {
			refreshRanks(relationshipModelName, role, docId);
			try {
				return RelationshipRankComputer.computeRank(range);
			} catch (OutOfRanksException outOfRanksException) {
				throw new NoAvailableRanksException(outOfRanksException);
			}
		}
	}

	private Stream<ImmutableTriple<String, String, DocumentReference>> entitiesToTripleWithRmModelName(RelationshipLink link) {
		List<? extends RelationshipRole> immutableEntities = List.copyOf(link.getRoles().values());
		return immutableEntities.stream()
			.map(role -> new ImmutableTriple<>(link.getRelationshipModel(), role.getName(), role.getDocRef()));
	}
}
