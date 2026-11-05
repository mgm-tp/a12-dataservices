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

import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.relationship.spec.LinkDescriptor;
import com.mgmtp.a12.model.utils.OnlyForUsage;

/**
 * Computes and refreshes the ranks that order relationship links.
 *
 * Data Services registers an implementation as a Spring bean; inject this interface to obtain a rank outside the
 * regular link-creation path — {@link com.mgmtp.a12.dataservices.relationship.factory.RelationshipLinkFactory}
 * applies it on its own for every link it creates.
 *
 * Where the links are read from is not this service's concern: that is {@link LinkOrderRepository}, which a project
 * with its own link storage implements. The ranking algorithm, the boundary semantics and the defragmentation policy
 * stay with Data Services.
 *
 * @see LinkOrderRepository
 */
@OnlyForUsage
public interface RelationshipRankService {

	/**
	 * Computes the rank pair for a new link, honoring the descriptor's link position and predecessor.
	 *
	 * When the global sequence rank strategy is active (`mgmtp.a12.dataservices.relationships.sequenceRank.enabled`)
	 * AND the source role of the relationship is not ordered, both ranks are obtained from the database sequence
	 * `relationship_link_rank_seq` and returned as 19-digit zero-padded decimal strings. `LinkPosition` and
	 * `predecessorLinkRef` are silently ignored in this mode.
	 *
	 * For ordered relationships the sequence rank strategy is never applied regardless of the flag, because ordered
	 * relationships rely on `LinkPosition` and `predecessorLinkRef` to control placement.
	 *
	 * When the strategy is inactive or the role is ordered, the string-based ranking algorithm is used, which derives
	 * the rank from the neighboring ranks reported by {@link LinkOrderRepository}.
	 *
	 * @param linkDescriptor the description of the link to be created; must not be `null`
	 * @return the ranks to assign to the link's two roles; never `null`
	 */
	ComputedRank computeRank(LinkDescriptor linkDescriptor);

	/**
	 * Defragments the ranks of one role-anchored link collection, spreading them equally.
	 *
	 * @param relationshipModelName the name of the relationship model; must not be `null`
	 * @param role the name of the role the collection is anchored at; must not be `null`
	 * @param docRef the document the role refers to; must not be `null`
	 * @return the number of links re-ranked
	 */
	int refreshRanks(String relationshipModelName, String role, DocumentReference docRef);

	/**
	 * Defragments the ranks of every link collection of the relationship model.
	 *
	 * @param relationshipModelName the name of the relationship model; must not be `null`
	 * @return the number of links re-ranked
	 */
	long refreshRanks(String relationshipModelName);
}
