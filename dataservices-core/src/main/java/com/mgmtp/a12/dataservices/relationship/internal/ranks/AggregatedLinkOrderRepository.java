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

import com.mgmtp.a12.dataservices.relationship.Order;
import com.mgmtp.a12.dataservices.relationship.rank.LinkOrderRepository;
import com.mgmtp.a12.dataservices.relationship.rank.LinkDirection;
import com.mgmtp.a12.dataservices.relationship.rank.RankRange;

import lombok.extern.slf4j.Slf4j;

/**
 * Routes each link-order lookup to the first registered {@link LinkOrderRepository} that supports the relationship
 * model in question, mirroring how {@link com.mgmtp.a12.dataservices.document.persistence.IDocumentRepository}
 * implementations are selected for documents.
 *
 * Deliberately not itself a {@link LinkOrderRepository}: the SPI is the contract a project implements for the links
 * it stores, whereas this class is the single routed view over all of them. Keeping the two types apart means the
 * aggregator can be injected unambiguously, and an implementation can never be routed to itself.
 *
 * The implementations arrive in Spring's `@Order` sequence, so a project's own store takes precedence over
 * {@link DefaultLinkOrderRepository}, which accepts everything at the lowest precedence.
 *
 * The registered implementations are logged at `INFO` on construction: a project implementation that is never
 * picked up — because its bean is not component-scanned, for instance — is otherwise indistinguishable from one
 * that declines the model, and the symptom is silently degraded ordering rather than an error.
 */
@Slf4j
public class AggregatedLinkOrderRepository {

	private final List<LinkOrderRepository> linkOrderRepositories;

	public AggregatedLinkOrderRepository(List<LinkOrderRepository> linkOrderRepositories) {
		this.linkOrderRepositories = linkOrderRepositories;
		log.info("Registered LinkOrderRepository implementations, in precedence order: {}",
			linkOrderRepositories.stream().map(repository -> repository.getClass().getName()).toList());
	}

	public long countLinks(LinkDirection direction) {
		return forModel(direction.relationshipModel()).countLinks(direction);
	}

	public Optional<String> findBoundaryRank(LinkDirection direction, Order order) {
		return forModel(direction.relationshipModel()).findBoundaryRank(direction, order);
	}

	public RankRange findComplementaryBoundaryRange(LinkDirection direction) {
		return forModel(direction.relationshipModel()).findComplementaryBoundaryRange(direction);
	}

	public Optional<String> findRank(LinkDirection direction, String linkId) {
		return forModel(direction.relationshipModel()).findRank(direction, linkId);
	}

	public Optional<String> findNextRankAfter(LinkDirection direction, String rank) {
		return forModel(direction.relationshipModel()).findNextRankAfter(direction, rank);
	}

	public int replaceRanks(LinkDirection direction, LongFunction<List<String>> newRanks) {
		return forModel(direction.relationshipModel()).replaceRanks(direction, newRanks);
	}

	public Set<LinkDirection> findDirections(String relationshipModel) {
		return forModel(relationshipModel).findDirections(relationshipModel);
	}

	private LinkOrderRepository forModel(String relationshipModel) {
		return linkOrderRepositories.stream()
			.filter(repository -> repository.supports(relationshipModel))
			.findFirst()
			.orElseThrow(() -> new IllegalStateException(
				"No LinkOrderRepository supports relationship model [%s]".formatted(relationshipModel)));
	}
}
