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

/**
 * The gap a new rank is generated into: strictly after `predecessorRank` and strictly before `successorRank`, in the
 * lexicographic order ranks are compared in (see {@link ComputedRank}).
 *
 * Either end may be `null` for unbounded, which is how a {@link LinkOrderRepository} says where a link joining a
 * collection belongs — see {@link #after(String)}, {@link #before(String)} and {@link #UNBOUNDED}.
 *
 * @param predecessorRank the rank the new one has to follow, or `null` if nothing has to precede it
 * @param successorRank the rank the new one has to precede, or `null` if nothing has to follow it
 */
public record RankRange(String predecessorRank, String successorRank) {

	/**
	 * The range of a collection that holds no links, whose first link can take any rank.
	 */
	public static final RankRange UNBOUNDED = new RankRange(null, null);

	/**
	 * Returns the range behind `rank`, where a link appended to a collection belongs.
	 *
	 * @param rank the last rank of the collection, or `null` if it holds no links
	 * @return the range after `rank`; never `null`
	 */
	public static RankRange after(String rank) {
		return new RankRange(rank, null);
	}

	/**
	 * Returns the range ahead of `rank`, where a link prepended to a collection belongs.
	 *
	 * @param rank the first rank of the collection, or `null` if it holds no links
	 * @return the range before `rank`; never `null`
	 */
	public static RankRange before(String rank) {
		return new RankRange(null, rank);
	}
}
