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
package com.mgmtp.a12.contentstore.content.internal.jpa.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor
@Table(name = "CONTENT_HEADER")
@Entity
public class ContentHeaderEntity {

	@Column(name = "ID")
	@Id @NotNull private String id;

	@Column(name = "PERSISTENT_TYPE")
	@NotNull private String persistentType;
	@Column(name = "CONTENT_TYPE")
	@NotBlank private String contentType;

	/**
	 * The custom HTTP response headers of the content, as the multi-line string they were passed in as - see
	 * {@link com.mgmtp.a12.dataservices.common.content.CustomHeaders}. Stored verbatim, `null` or blank if the
	 * content has none.
	 */
	@Column(name = "CUSTOM_HEADERS")
	private String customHeaders;

	public ContentHeaderEntity(String id, String persistentType, String contentType) {
		this(id, persistentType, contentType, null);
	}

	public ContentHeaderEntity copy(ContentHeaderEntity entity) {
		this.id = entity.getId();
		this.persistentType = entity.getPersistentType();
		this.contentType = entity.getContentType();
		this.customHeaders = entity.getCustomHeaders();
		return this;
	}
}
