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
package com.mgmtp.a12.dataservices.document;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Document Validation Result class. Contains information about a validation error or warning to be displayed to the user.
 *
 * The validation flavour of a {@link DocumentReport}.
 *
 * Instances are meant to be created with the builder; the all-args constructor is private and new fields are only
 * reachable through the builder.
 */
@Getter @NoArgsConstructor @AllArgsConstructor(access = AccessLevel.PRIVATE) @Builder
public class DocumentValidationResult implements DocumentReport, Serializable {

	@Serial private static final long serialVersionUID = 1L;

	private String errorText;
	private String errorCode;
	private String messageType;
	private String rulePath;
	/**
	 * Paths of the referenced fields, each carrying the repetition index of every path element, for example
	 * `/A[1]/B[2]`. Indices are one based, `0` is the wildcard for all repetitions and `-5` a repetition that could
	 * not be determined.
	 */
	private List<String> referencedFieldsPointers;
	private String severityType;
	/**
	 * Path of the field the message is about, carrying the repetition index of every path element, for example
	 * `/A[1]/B[2]`. Same notation as `referencedFieldsPointers`.
	 */
	private String errorFieldPointer;
	/**
	 * Paths of the fields responsible for a reference omission, in the same notation as `referencedFieldsPointers`.
	 */
	private List<String> refOmissionErrorResponsiblePointers;

	/**
	 * Localization key approximated for this message.
	 *
	 * The value is an approximation: fallback keys are not emitted, and for some formal errors the key is ambiguous
	 * because the concrete variant depends on the format definition of the field, which is not part of the underlying
	 * kernel message.
	 */
	private String errorTextKey;

	/**
	 * Creates a result without an `errorTextKey`.
	 *
	 * Retains the constructor signature of the releases before `errorTextKey` was introduced.
	 *
	 * @param errorText the message text; may be null.
	 * @param errorCode the message code; may be null.
	 * @param messageType the message type; may be null.
	 * @param rulePath the path of the rule that produced the message; may be null.
	 * @param referencedFieldsPointers the paths of the referenced fields; may be null.
	 * @param severityType the severity of the message; may be null.
	 * @param errorFieldPointer the path of the field the message is about; may be null.
	 * @param refOmissionErrorResponsiblePointers the paths of the fields responsible for a reference omission; may be
	 * null.
	 * @deprecated use the builder instead, which also covers `errorTextKey`.
	 */
	@Deprecated(since = "39.0.4")
	public DocumentValidationResult(String errorText, String errorCode, String messageType, String rulePath,
			List<String> referencedFieldsPointers, String severityType, String errorFieldPointer,
			List<String> refOmissionErrorResponsiblePointers) {
		this(errorText, errorCode, messageType, rulePath, referencedFieldsPointers, severityType, errorFieldPointer,
				refOmissionErrorResponsiblePointers, null);
	}
}
