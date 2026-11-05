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
package com.mgmtp.a12.dataservices.model.persistence.internal.jpa.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.NativeQuery;

import com.mgmtp.a12.dataservices.model.persistence.internal.jpa.entity.ModelHeaderEntity;
import com.mgmtp.a12.model.header.Header;

public interface ModelHeaderJpaRepository extends JpaRepository<ModelHeaderEntity, String> {

	@Deprecated(since = "39.0.4", forRemoval = true)
	List<Header> findAllByModelTypeIn(List<String> modelTypes);

	List<Header> findAllByIdIn(Collection<String> modelNames);

	/**
	 * Loads a flat, two-column projection of every model header row: its id and model type.
	 *
	 * Loads no eager collection and no other header column, so this is the cheapest possible query
	 * shape for deriving model ids by type. Returns {@link ModelIdAndType} rows and is used by the
	 * startup seed and any later cache reload.
	 *
	 * @return the id and model type of every model header row; never `null`.
	 */
	@NativeQuery("select mh.id as id, mh.model_type as modelType from model_headers mh")
	List<ModelIdAndType> findAllIdsAndTypes();

	/**
	 * Flat, two-column projection of a model header row: its id and model type.
	 *
	 * Backs {@link #findAllIdsAndTypes()}, which loads no eager collection and no other header
	 * column.
	 *
	 * Hibernate maps a native query result onto a non-entity result class through the only
	 * constructor of matching arity, binding the selected columns _positionally_ -- the column
	 * aliases are not consulted. The component order here must therefore stay aligned with the
	 * select list of {@link #findAllIdsAndTypes()}; both components are `String`, so a mismatch
	 * would transpose values silently rather than fail.
	 *
	 * @param id        the model id; never `null`.
	 * @param modelType the model type; never `null`.
	 */
	record ModelIdAndType(String id, String modelType) {}

}
