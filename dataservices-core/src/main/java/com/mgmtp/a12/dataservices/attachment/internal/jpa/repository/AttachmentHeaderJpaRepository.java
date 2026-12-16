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
package com.mgmtp.a12.dataservices.attachment.internal.jpa.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.mgmtp.a12.dataservices.attachment.internal.jpa.entity.AttachmentHeaderEntity;

public interface AttachmentHeaderJpaRepository extends JpaRepository<AttachmentHeaderEntity, String> {

	/**
	 * Loads a header together with its `references` in a single query. The `annotations` collection stays uninitialized.
	 *
	 * @param attachmentId The attachment identifier.
	 * @return An {@link Optional} containing the entity if found; otherwise empty.
	 */
	@EntityGraph(attributePaths = "references")
	Optional<AttachmentHeaderEntity> findWithReferencesById(String attachmentId);

	@Query("SELECT attachment FROM AttachmentHeaderEntity attachment LEFT JOIN AttachmentReferenceEntity reference on attachment.id = reference.attachmentHeader.id "
		+ "LEFT JOIN DirtyAttachmentEntity dirty on attachment.id = dirty.attachmentId "
		+ "WHERE attachment.modifiedAt < :threshold GROUP BY attachment HAVING COUNT (reference) = 0 AND COUNT (dirty) = 0")
	List<AttachmentHeaderEntity> findUnassignedAndNotDirtyAttachmentsOlderThan(@Param("threshold") Instant threshold);

	List<AttachmentHeaderEntity> findByCreatedAtBefore(Instant threshold);
}
