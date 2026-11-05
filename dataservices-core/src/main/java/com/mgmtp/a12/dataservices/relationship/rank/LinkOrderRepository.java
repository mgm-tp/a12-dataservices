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
package com.mgmtp.a12.dataservices.relationship.rank;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.LongFunction;

import com.mgmtp.a12.dataservices.relationship.Order;

/**
 * SPI: supplies the link-order data that {@link RelationshipRankService} needs to compute ranks.
 *
 * Implement this to back ranking with a store other than the Data Services relationship tables, for example a
 * project's own schema. Selection follows the
 * {@link com.mgmtp.a12.dataservices.document.persistence.IDocumentRepository} pattern: the first implementation (by
 * Spring's `@Order`) whose {@link #supports(String)} accepts the relationship model wins; the Data Services default
 * accepts everything at the lowest precedence.
 *
 * Every operation reads one {@link LinkDirection} and answers with the ranks its links hold under that direction's
 * role. Ranks are compared lexicographically and that order is the link order (see {@link ComputedRank}), so an
 * implementation cannot redefine it — only choose which ranks it answers with.
 *
 * Deliberately not `@OnlyForUsage`: this interface is meant to be implemented outside Data Services, so adding a
 * method to it is a breaking change.
 */
public interface LinkOrderRepository {

	/**
	 * Whether this implementation stores the links of the given relationship model.
	 *
	 * @param relationshipModel the name of the relationship model; never `null`
	 * @return `true` if the other operations of this instance can answer for that model
	 */
	boolean supports(String relationshipModel);

	/**
	 * Counts the links in the direction.
	 *
	 * @param direction the links to read; never `null`
	 * @return the number of links, `0` if the collection is empty
	 */
	long countLinks(LinkDirection direction);

	/**
	 * Returns the rank of the direction's boundary link — the first one for {@link Order#ASC}, the last one for
	 * {@link Order#DESC}.
	 *
	 * The direction reads from the new link's source role, so the ranks to answer with are the ones its links hold
	 * under that role — never the ranks they hold at their other end. Which end is asked for follows from the
	 * requested link position, so unlike {@link #findComplementaryBoundaryRange(LinkDirection)} this one leaves the
	 * implementation no say in where the link lands.
	 *
	 * @param direction the links read from the new link's source role; never `null`
	 * @param order which end of the collection to read; never `null`
	 * @return the boundary rank, or empty if the collection holds no links
	 */
	Optional<String> findBoundaryRank(LinkDirection direction, Order order);

	/**
	 * Returns the range the complementary rank of a link joining this collection has to fall into.
	 *
	 * The direction reads from the new link's target role, so the ranks to answer with are the ones its links hold
	 * under that role — never the ranks they hold at their other end.
	 *
	 * Where the new link lands is this method's choice, since no requested link position reaches the complementary
	 * side: {@link RankRange#after(String)} with the last rank appends behind the links already there,
	 * {@link RankRange#before(String)} with the first rank puts it ahead of them, {@link RankRange#UNBOUNDED} answers
	 * an empty collection. Data Services appends.
	 *
	 * @param direction the links read from the new link's target role; never `null`
	 * @return the range the new complementary rank has to fall into; never `null`
	 */
	RankRange findComplementaryBoundaryRange(LinkDirection direction);

	/**
	 * Returns the rank the identified link holds in the direction.
	 *
	 * Returns empty — never throws — whenever `linkId` does not identify a link read in this direction, for any
	 * reason: no such link exists, it is read in a different one, or the id cannot be parsed by this implementation
	 * at all. {@link RelationshipRankService} tells "unknown predecessor" from "empty collection" itself and raises the
	 * predecessor-not-found error accordingly, so an exception raised here would replace that error with a
	 * different one.
	 *
	 * @param direction the links to read; never `null`
	 * @param linkId the id of the link to look up; never `null`
	 * @return the link's rank in this direction, or empty if it has none here
	 */
	Optional<String> findRank(LinkDirection direction, String linkId);

	/**
	 * Returns the lowest rank in the direction that sorts strictly after `rank`.
	 *
	 * @param direction the links to read; never `null`
	 * @param rank the rank to look behind; never `null`
	 * @return the next rank, or empty if `rank` is the last one in the collection
	 */
	Optional<String> findNextRankAfter(LinkDirection direction, String rank);

	/**
	 * Replaces the ranks of the direction's links with the ranks `newRanks` produces for the collection's link count,
	 * assigned in ascending order of the links' current ranks. Used to defragment a collection that has run out of
	 * ranks between two neighbors.
	 *
	 * @param direction the links to read; never `null`
	 * @param newRanks produces exactly as many ranks as the collection holds links; never `null`
	 * @return the number of links re-ranked
	 */
	int replaceRanks(LinkDirection direction, LongFunction<List<String>> newRanks);

	/**
	 * Returns every direction of the relationship model that currently holds at least one link.
	 *
	 * @param relationshipModel the name of the relationship model; never `null`
	 * @return the directions, an empty set if the model has no links; never `null`
	 */
	Set<LinkDirection> findDirections(String relationshipModel);
}
