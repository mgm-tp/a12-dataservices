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
package com.mgmtp.a12.dataservices.document.uniqueconstraint;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.testng.Assert;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.AbstractSpringContextIT;
import com.mgmtp.a12.dataservices.constants.PathConstants;
import com.mgmtp.a12.dataservices.document.persistence.internal.DocumentUniqueConstraintJpaRepository;
import com.mgmtp.a12.dataservices.document.uniqueconstraint.internal.DefaultDocumentUniquenessCriteriaService;

/**
 * Integration tests proving that a contributed `DocumentUniquenessCriteriaService` is selected ahead of the built-in
 * fallback in a running Spring context.
 *
 * The scenario of two implementations claiming the same Document Model at the same precedence needs a context
 * in which the competing bean exists, so it lives in {@link AmbiguousDocumentUniquenessCriteriaServiceIT}.
 */
public class DocumentUniquenessCriteriaServicePrecedenceIT extends AbstractSpringContextIT {

	private static final String INSURANCE_CLAIM_SUPER_MODEL_PATH = "/models/document/InsuranceClaimSuper.json";
	private static final String HEALTH_CLAIM_MODEL_PATH = "/models/document/HealthClaim.json";
	private static final String PROPERTY_CLAIM_MODEL_PATH = "/models/document/PropertyClaim.json";
	private static final String HEALTH_CLAIM_DOCUMENT_PATH = PathConstants.DOCUMENTS_PATH + "HealthClaim-1.json";
	private static final String PROPERTY_CLAIM_DOCUMENT_PATH = PathConstants.DOCUMENTS_PATH + "PropertyClaim-1.json";
	private static final String HEALTH_CLAIM_MODEL = "HealthClaim";
	private static final String PROPERTY_CLAIM_MODEL = "PropertyClaim";

	@Autowired private List<DocumentUniquenessCriteriaService> documentUniquenessCriteriaServices;
	@Autowired private DefaultDocumentUniquenessCriteriaService builtInValidator;
	@Autowired private TestHealthClaimUniquenessCriteriaService testHealthClaimUniquenessCriteriaService;
	@Autowired private DocumentUniqueConstraintJpaRepository documentUniqueConstraintJpaRepository;

	@Override
	protected void initializeWithSecurityBypass() throws Exception {
		modelsFunctions.createModel(INSURANCE_CLAIM_SUPER_MODEL_PATH);
		modelsFunctions.createModel(HEALTH_CLAIM_MODEL_PATH);
		modelsFunctions.createModel(PROPERTY_CLAIM_MODEL_PATH);
	}

	@Test(enabled = true, description = "Should order the built-in validator last when the validators are injected as a list")
	public void shouldOrderBuiltInValidatorLastWhenValidatorsAreInjectedAsList() {
		// Given / When
		DocumentUniquenessCriteriaService last = documentUniquenessCriteriaServices.getLast();

		// Then
		Assert.assertSame(last, builtInValidator);
	}

	@Test(enabled = true, description = "Should select the extension validator when it supports the Document Model")
	public void shouldSelectExtensionValidatorWhenItSupportsTheDocumentModel() {
		// Given
		createDocument(HEALTH_CLAIM_MODEL, HEALTH_CLAIM_DOCUMENT_PATH);

		// When / Then
		Assert.assertFalse(testHealthClaimUniquenessCriteriaService.insertedDocRefs().isEmpty());
	}

	@Test(enabled = true, description = "Should fall back to the built-in validator when no extension supports the Document Model")
	public void shouldFallBackToBuiltInValidatorWhenNoExtensionSupportsTheDocumentModel() {
		// Given
		createDocument(PROPERTY_CLAIM_MODEL, PROPERTY_CLAIM_DOCUMENT_PATH);

		// When / Then
		Assert.assertFalse(documentUniqueConstraintJpaRepository.findAll().isEmpty());
	}

	@Test(enabled = true, description = "Should not write tracking rows when the extension validator handles the Document Model")
	public void shouldNotWriteTrackingRowsWhenExtensionValidatorHandlesTheDocumentModel() {
		// Given
		createDocument(HEALTH_CLAIM_MODEL, HEALTH_CLAIM_DOCUMENT_PATH);

		// When
		long trackingRows = documentUniqueConstraintJpaRepository.findAll().stream()
			.filter(entity -> HEALTH_CLAIM_MODEL.equals(entity.getModelName()))
			.count();

		// Then
		Assert.assertEquals(trackingRows, 0L);
	}

}
