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

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.mgmtp.a12.dataservices.attachment.AttachmentReferenceType;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.entity.AttachmentReferenceEntity;

public interface AttachmentReferenceJpaRepository extends JpaRepository<AttachmentReferenceEntity, String> {

	/**
	 * Maximum number of values a caller may pass to {@link #findAllByTypeAndReferenceInFetchHeader}.
	 * PostgreSQL encodes the bind parameter count of a statement as a signed 2-byte integer (32767 parameters);
	 * one of them is taken by `type`. Larger inputs must be split into several calls.
	 */
	int MAX_REFERENCES_PER_QUERY = 32_766;

	List<AttachmentReferenceEntity> findAllByTypeAndReference(AttachmentReferenceType type, String reference);

	List<AttachmentReferenceEntity> findAllByTypeAndReferenceIn(AttachmentReferenceType type, List<String> reference);

	/**
	 * Loads the references together with their attachment headers in a single query.
	 * Pass at most {@link #MAX_REFERENCES_PER_QUERY} references.
	 */
	@Query("select r from AttachmentReferenceEntity r join fetch r.attachmentHeader"
		+ " where r.type = :type and r.reference in :references")
	List<AttachmentReferenceEntity> findAllByTypeAndReferenceInFetchHeader(@Param("type") AttachmentReferenceType type,
		@Param("references") Collection<String> references);

	Optional<AttachmentReferenceEntity> findByAttachmentHeaderIdAndReference(String attachmentId, String reference);

	boolean existsByAttachmentHeaderIdAndReference(String attachmentId, String reference);
}
