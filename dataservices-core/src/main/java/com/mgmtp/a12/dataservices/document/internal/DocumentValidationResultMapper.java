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
package com.mgmtp.a12.dataservices.document.internal;

import java.util.Collection;
import java.util.List;

import com.mgmtp.a12.dataservices.document.DocumentValidationResult;
import com.mgmtp.a12.kernel.md.document.apiV2.PartiallyKnownDocumentMultiPointer;
import com.mgmtp.a12.kernel.md.rt.a12internal.service.LocalizationKeyFactory;
import com.mgmtp.a12.kernel.md.rt.api.IDocumentValidationResult;
import com.mgmtp.a12.kernel.md.rt.api.IMessage;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class DocumentValidationResultMapper {

	public static List<DocumentValidationResult> toDocumentValidationResults(IDocumentValidationResult documentValidationResult,
		String documentModelId) {
		return documentValidationResult.getMessages().stream()
			.map(message -> toDocumentValidationResult(message, documentModelId))
			.toList();
	}

	public static DocumentValidationResult toDocumentValidationResult(IMessage message, String documentModelId) {
		return DocumentValidationResult.builder()
			.errorText(message.getErrorText())
			.errorCode(message.getErrorCode())
			.messageType(message.getMessageType().name())
			.severityType(message.getSeverity().name())
			.rulePath(message.getRulePath().orElse(null))
			.errorFieldPointer(message.getErrorFieldPointer().toString())
			.referencedFieldsPointers(toPointerStrings(message.getReferencedFieldsPointers()))
			.refOmissionErrorResponsiblePointers(toPointerStrings(message.getRefOmissionErrorResponsiblePointers()))
			.errorTextKey(approximateErrorTextKey(message, documentModelId))
			.build();
	}

	private static List<String> toPointerStrings(Collection<PartiallyKnownDocumentMultiPointer> pointers) {
		return pointers.stream()
			.map(PartiallyKnownDocumentMultiPointer::toString)
			.toList();
	}

	/**
	 * Derives the localization key of the given message, the Java counterpart of the key of the first entry of a
	 * TypeScript ++Message.errorText++.
	 *
	 * The key is an approximation: fallback keys are not emitted, and for some formal errors the key is ambiguous
	 * because the concrete variant depends on the format definition of the validated field, which is not part of the
	 * kernel message.
	 *
	 * @param message the kernel message to derive the key for; must not be null.
	 * @param documentModelId the id of the document model that was validated; may be null.
	 * @return The localization key, or null when it cannot be derived.
	 */
	private static String approximateErrorTextKey(IMessage message, String documentModelId) {
		if (documentModelId != null) {
			try {
				return LocalizationKeyFactory.approximateLocalizationKeyFromMessage(message, documentModelId);
			} catch (RuntimeException e) {
				// the key is a best effort hint, it must never keep an otherwise valid document from being saved
				log.warn("Could not derive the localization key for validation message with error code [{}]", message.getErrorCode(), e);
			}
		}
		return null;
	}
}
