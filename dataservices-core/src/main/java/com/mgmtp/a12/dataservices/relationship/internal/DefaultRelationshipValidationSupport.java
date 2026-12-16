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
package com.mgmtp.a12.dataservices.relationship.internal;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

import org.apache.commons.lang3.StringUtils;

import com.mgmtp.a12.dataservices.common.exception.NotFoundException;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.persistence.internal.AggregatedDocumentRepository;
import com.mgmtp.a12.dataservices.exception.ExceptionKeys;
import com.mgmtp.a12.dataservices.model.internal.DefaultModelTypeService;
import com.mgmtp.a12.dataservices.model.persistence.IModelLoader;
import com.mgmtp.a12.dataservices.relationship.RelationshipLink;
import com.mgmtp.a12.dataservices.relationship.exception.RelationshipInvalidLinkException;
import com.mgmtp.a12.dataservices.relationship.exception.RelationshipLinkDocumentMissingException;
import com.mgmtp.a12.dataservices.relationship.exception.RelationshipLinkDocumentModelMismatchException;
import com.mgmtp.a12.dataservices.relationship.exception.RelationshipLinkDocumentNotAllowedException;
import com.mgmtp.a12.dataservices.relationship.exception.RelationshipLinkEntityInvalidException;
import com.mgmtp.a12.dataservices.relationship.exception.RelationshipModelMismatchException;
import com.mgmtp.a12.dataservices.relationship.exception.RelationshipRoleDocumentNotFoundException;
import com.mgmtp.a12.dataservices.relationship.exception.RelationshipRoleMismatchException;
import com.mgmtp.a12.dataservices.relationship.exception.RelationshipRoleNameNotFoundException;
import com.mgmtp.a12.dataservices.relationship.exception.RelationshipValidationException;
import com.mgmtp.a12.dataservices.relationship.model.EntityCharacteristics;
import com.mgmtp.a12.dataservices.relationship.model.RelationshipModel;
import com.mgmtp.a12.dataservices.relationship.spec.LinkDescriptor;
import com.mgmtp.a12.dataservices.relationship.spec.RelationshipRoleSpec;
import com.mgmtp.a12.dataservices.relationship.validation.RelationshipValidationSupport;

import lombok.RequiredArgsConstructor;

/**
 * Providing support for validating relationship-related data.
 */
@RequiredArgsConstructor
public class DefaultRelationshipValidationSupport implements RelationshipValidationSupport {
	/**
	 * A link always connects exactly two roles: a source and a target.
	 */
	private static final int REQUIRED_ROLE_COUNT = 2;
	private static final String MISSING_LINK_DESCRIPTOR_TITLE = "Missing Link Descriptor";

	private final IModelLoader<RelationshipModel> modelLoader;
	private final AggregatedDocumentRepository aggregatedDocumentRepository;
	private final DefaultModelTypeService modelTypeService;

	@Override
	public void validateLinkCharacteristic(LinkDescriptor linkDescriptor) {
		if (linkDescriptor == null) {
			throw new RelationshipValidationException(ExceptionKeys.RELATIONSHIP_LINK_VALIDATION_ERROR_KEY, MISSING_LINK_DESCRIPTOR_TITLE,
				"The link descriptor is required.");
		}

		RelationshipRoleSpec sourceRole = linkDescriptor.getSourceRole();
		RelationshipRoleSpec targetRole = linkDescriptor.getTargetRole();
		int countOfDefinedRoles = (int) Stream.of(sourceRole, targetRole)
			.filter(Objects::nonNull)
			.count();
		if (countOfDefinedRoles != REQUIRED_ROLE_COUNT) {
			throw new RelationshipInvalidLinkException(countOfDefinedRoles).withAnonymityMessage("Relationship model is not valid.");
		}

		validateRoleSpec(sourceRole);
		validateRoleSpec(targetRole);
	}

	@Override
	public void validateLinkDocument(String linkDocument, RelationshipModel model) {
		if (StringUtils.isBlank(model.getContent().getLinkDocumentModel()) && (StringUtils.isNotBlank(linkDocument))) {
			throw new RelationshipLinkDocumentNotAllowedException(linkDocument).withAnonymityMessage("Link document is not valid.");
		}

		if (StringUtils.isNotBlank(model.getContent().getLinkDocumentModel()) && (StringUtils.isBlank(linkDocument))) {
			throw new RelationshipLinkDocumentMissingException(model.getContent().getLinkDocumentModel());
		}
	}

	@Override
	public void validateLink(RelationshipLink relationshipLink, LinkDescriptor linkDescriptor) {
		String linkRelationshipModel = relationshipLink.getRelationshipModel();
		String expectedRelationshipModel = linkDescriptor.getRelationshipModel();

		if (linkRelationshipModel == null || !linkRelationshipModel.equals(expectedRelationshipModel)) {
			throw new RelationshipModelMismatchException(relationshipLink.getId(), linkRelationshipModel, expectedRelationshipModel);
		}

		validateRolePresentInLink(relationshipLink, linkDescriptor, linkDescriptor.getSourceRole());
		validateRolePresentInLink(relationshipLink, linkDescriptor, linkDescriptor.getTargetRole());
	}

	@Override
	public void validateLink(LinkDescriptor linkDescriptor, DocumentReference linkDocRef) {
		validateLinkCharacteristic(linkDescriptor);
		RelationshipModel model = modelLoader.loadModel(linkDescriptor.getRelationshipModel());
		validateRoleAgainstModel(linkDescriptor.getSourceRole(), model);
		validateRoleAgainstModel(linkDescriptor.getTargetRole(), model);
		validateLinkDocument(Objects.toString(linkDocRef, null), model);

		if (StringUtils.isNotBlank(linkDocRef) && !aggregatedDocumentRepository.existsByDocumentReference(linkDocRef)) {
			throw new NotFoundException(ExceptionKeys.RELATIONSHIP_LINK_NOT_FOUND_ERROR_KEY,
				"Link documentation " + linkDocRef + " not found");
		}
	}

	private static void validateRoleSpec(RelationshipRoleSpec relationshipRole) {
		String role = relationshipRole.getRole();
		if (StringUtils.isEmpty(role)) {
			throw new RelationshipLinkEntityInvalidException();
		}
		if (relationshipRole.getDocRef() == null) {
			throw new RelationshipLinkEntityInvalidException(role).withAnonymityMessage("Role is not valid.");
		}
	}

	private static void validateRolePresentInLink(RelationshipLink relationshipLink, LinkDescriptor linkDescriptor,
		RelationshipRoleSpec roleSpec) {
		boolean roleMatches = relationshipLink.getRoles().values().stream()
			.anyMatch(role -> Objects.equals(role.getName(), roleSpec.getRole())
				&& Objects.equals(role.getDocRef(), roleSpec.getDocRef()));

		if (!roleMatches) {
			List<RelationshipRoleSpec> requestedRoles = List.of(linkDescriptor.getSourceRole(), linkDescriptor.getTargetRole());
			throw new RelationshipRoleMismatchException(relationshipLink.getId(), relationshipLink.getRoles(), requestedRoles, roleSpec)
				.withAnonymityMessage("Validation of links failed.");
		}
	}

	private void validateRoleAgainstModel(RelationshipRoleSpec role, RelationshipModel relationshipModel) {
		String relationshipModelName = relationshipModel.getHeader().getId();

		if (!aggregatedDocumentRepository.existsByDocumentReference(role.getDocRef())) {
			throw new RelationshipRoleDocumentNotFoundException(relationshipModelName, role)
				.withAnonymityMessage("Validation of roles failed.");
		}

		String expectedDocumentModel = relationshipModel.getContent().getEntityCharacteristics().stream()
			.filter(characteristic -> Objects.equals(characteristic.getRole(), role.getRole()))
			.map(EntityCharacteristics::getDocumentModel)
			.findFirst()
			.orElseThrow(() -> new RelationshipRoleNameNotFoundException(relationshipModelName, role.getRole())
				.withAnonymityMessage("Validation of roles failed."));

		Set<String> modelNameAndSubtypes = modelTypeService.findModelNameAndAllSubtypes(expectedDocumentModel);

		if (!modelNameAndSubtypes.contains(role.getDocRef().getDocumentModelName())) {
			throw new RelationshipLinkDocumentModelMismatchException(
				relationshipModelName, role.getDocRef(), modelNameAndSubtypes);
		}
	}
}
