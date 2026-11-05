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

import lombok.NonNull;

/**
 * Which links to read and from which end: those of `relationshipModel` in which `role` is occupied by `docRef`, read
 * from that document towards the documents at their other end — the ones their ranks put in order.
 *
 * A link can be read from either end: from the document in its source role, where its place is given by its rank, or
 * from the document in its target role, where it is given by its complementary rank (see {@link ComputedRank}). For a
 * link from `partner1` as `Partner` to `contract5` as `Contract`, those are `(Partner, partner1)`, ordering contract5
 * among partner1's contracts, and `(Contract, contract5)`, ordering partner1 among contract5's partners.
 *
 * @param relationshipModel the name of the relationship model; never `null`
 * @param role the role the reading starts at — the link's source role when its rank is asked for, its target role
 *        when its complementary rank is; never `null`
 * @param docRef the document occupying that role in every link read this way; never `null`
 */
public record LinkDirection(@NonNull String relationshipModel, @NonNull String role, @NonNull DocumentReference docRef) {
}
