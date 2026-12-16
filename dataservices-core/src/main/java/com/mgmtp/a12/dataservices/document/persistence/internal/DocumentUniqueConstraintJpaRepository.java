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
package com.mgmtp.a12.dataservices.document.persistence.internal;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.internal.entity.DocumentUniqueConstraintEntity;

public interface DocumentUniqueConstraintJpaRepository extends JpaRepository<DocumentUniqueConstraintEntity, Long> {

	/**
	 * Returns all unique constraint entries associated with the given document reference.
	 *
	 * @param documentReference the document reference identifying the document; must not be `null`.
	 * @return the list of entries for the given document reference; never `null`, may be empty.
	 */
	List<DocumentUniqueConstraintEntity> findByDocumentReference(DocumentReference documentReference);

	/**
	 * Returns all unique constraint entries whose model name, constraint name and field values hash
	 * are each contained in the given collections.
	 *
	 * Used for point-in-time uniqueness checks of several constraints in one round trip. The
	 * `IN` lists match cross-combinations, so callers must re-check the exact
	 * `(modelName, constraintName, fieldValuesHash)` triple on the result. For authoritative
	 * enforcement use `save()` with the database-level unique index instead.
	 *
	 * @param modelNames      the root model names in the hierarchy.
	 * @param constraintNames the names of the unique constraints.
	 * @param valuesHashes    the SHA-256 hashes of the constrained field values.
	 * @return list of matching entries; empty if no combination exists yet.
	 */
	List<DocumentUniqueConstraintEntity> findByModelNameInAndConstraintNameInAndFieldValuesHashIn(
		Collection<String> modelNames, Collection<String> constraintNames, Collection<String> valuesHashes);

	/**
	 * Deletes all unique constraint entries associated with the given document reference.
	 *
	 * @param documentReference the document reference identifying the document; must not be `null`.
	 */
	void deleteByDocumentReference(DocumentReference documentReference);

	/**
	 * Deletes all entries of the given topmost Document Model with one SQL statement.
	 *
	 * The method uses an explicit query, because a derived delete method loads each entity and deletes the entries
	 * one by one.
	 *
	 * @param modelName the name of the topmost Document Model, as stored in `model_name`; must not be `null`.
	 * @return the number of deleted entries.
	 */
	@Modifying
	@Query("DELETE FROM DocumentUniqueConstraintEntity WHERE modelName = :modelName")
	int deleteByModelName(@Param("modelName") String modelName);

	/**
	 * Deletes the entries of the given constraints of the given topmost Document Model with one SQL statement.
	 *
	 * The method uses an explicit query for the same reason as {@link #deleteByModelName(String)}.
	 *
	 * @param modelName the name of the topmost Document Model, as stored in `model_name`; must not be `null`.
	 * @param constraintNames the names of the constraints, as stored in `constraint_name`; must not be empty.
	 * @return the number of deleted entries.
	 */
	@Modifying
	@Query("DELETE FROM DocumentUniqueConstraintEntity WHERE modelName = :modelName AND constraintName IN :constraintNames")
	int deleteByModelNameAndConstraintNameIn(@Param("modelName") String modelName,
		@Param("constraintNames") Collection<String> constraintNames);

}
