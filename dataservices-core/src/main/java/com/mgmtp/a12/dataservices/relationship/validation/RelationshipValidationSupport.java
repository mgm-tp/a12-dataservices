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
package com.mgmtp.a12.dataservices.relationship.validation;

import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.relationship.RelationshipLink;
import com.mgmtp.a12.dataservices.relationship.model.RelationshipModel;
import com.mgmtp.a12.dataservices.relationship.spec.LinkDescriptor;

/**
 * Support interface for relationship link validation.
 *
 * Provides the validation contract used when creating relationship links.
 *
 * Customer projects can provide their own implementation of this interface as a Spring bean
 * (for example, a no-operation implementation to skip validation during bulk import).
 * Data Services auto-configuration creates the default validation bean only when no other bean
 * of this type is present in the application context.
 *
 * For a no-operation example, see the _No-Operation Implementation_ section in the
 * _Relationship Validation_ chapter of the Data Services documentation
 * (`relationship_validation.adoc#relationship-validation-noop`).
 *
 * @see LinkDescriptor
 */
public interface RelationshipValidationSupport {

	/**
	 * Validates a relationship link before it is created.
	 *
	 * @param linkDescriptor the descriptor of the link to validate; must not be `null`
	 * @param linkDocRef     the document reference for the link document; may be `null`
	 * @throws com.mgmtp.a12.dataservices.relationship.exception.RelationshipInvalidLinkException
	 *         if the link descriptor is structurally invalid
	 */
	void validateLink(LinkDescriptor linkDescriptor, DocumentReference linkDocRef);

	/**
	 * Validates the structural characteristics of a link descriptor, such as the number of
	 * entities it defines and the validity of each entity's role.
	 *
	 * The default implementation performs no validation.
	 *
	 * @param linkDescriptor the descriptor of the link to validate; must not be `null`
	 * @throws com.mgmtp.a12.dataservices.relationship.exception.RelationshipInvalidLinkException
	 *         if the link descriptor does not define exactly two entities
	 * @throws com.mgmtp.a12.dataservices.relationship.exception.RelationshipLinkEntityInvalidException
	 *         if an entity's role is blank or its document reference is `null`
	 */
	default void validateLinkCharacteristic(LinkDescriptor linkDescriptor) {
	}

	/**
	 * Validates that an existing relationship link matches the relationship model and roles
	 * defined by a link descriptor.
	 *
	 * The default implementation performs no validation.
	 *
	 * @param relationshipLink the existing relationship link to validate; must not be `null`
	 * @param linkDescriptor   the descriptor the link is expected to match; must not be `null`
	 * @throws com.mgmtp.a12.dataservices.relationship.exception.RelationshipModelMismatchException
	 *         if the link's relationship model differs from the descriptor's
	 * @throws com.mgmtp.a12.dataservices.relationship.exception.RelationshipRoleMismatchException
	 *         if a role/document reference combination defined in the descriptor is not present
	 *         in the link
	 */
	default void validateLink(RelationshipLink relationshipLink, LinkDescriptor linkDescriptor) {
	}

	/**
	 * Validates that a link document is present or absent as required by the relationship model.
	 *
	 * The default implementation performs no validation.
	 *
	 * @param linkDocument the link document identifier to validate; may be blank
	 * @param model        the relationship model that determines whether a link document is
	 *                     required; must not be `null`
	 * @throws com.mgmtp.a12.dataservices.relationship.exception.RelationshipLinkDocumentMissingException
	 *         if the model requires a link document but none is given
	 */
	default void validateLinkDocument(String linkDocument, RelationshipModel model) {
	}
}
