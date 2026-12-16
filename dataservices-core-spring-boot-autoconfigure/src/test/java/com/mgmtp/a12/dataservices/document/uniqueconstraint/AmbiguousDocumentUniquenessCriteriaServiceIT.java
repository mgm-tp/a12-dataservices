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

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ContextConfiguration;
import org.testng.Assert;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.AbstractSpringContextIT;
import com.mgmtp.a12.dataservices.EmbeddedPostgresInitializer;
import com.mgmtp.a12.dataservices.constants.PathConstants;
import com.mgmtp.a12.dataservices.document.persistence.internal.DocumentUniqueConstraintJpaRepository;

/**
 * Integration test for two contributed `DocumentUniquenessCriteriaService` implementations that claim the same
 * Document Model at the same precedence: the selection between them falls back to the bean order of the
 * Spring context, and the dispatch goes through to one of the two instead of failing or reaching the
 * built-in fallback.
 *
 * The competing implementation is gated behind its own property, which is evaluated while the context is
 * built. This test therefore needs a context of its own; the remaining precedence scenarios live in
 * {@link DocumentUniquenessCriteriaServicePrecedenceIT}.
 */
@ContextConfiguration(initializers = EmbeddedPostgresInitializer.class)
@SpringBootTest(properties = { "mgmtp.a12.dataservices.test.uniqueness.ambiguousValidatorEnabled=true" })
public class AmbiguousDocumentUniquenessCriteriaServiceIT extends AbstractSpringContextIT {

	private static final String INSURANCE_CLAIM_SUPER_MODEL_PATH = "/models/document/InsuranceClaimSuper.json";
	private static final String HEALTH_CLAIM_MODEL_PATH = "/models/document/HealthClaim.json";
	private static final String HEALTH_CLAIM_DOCUMENT_PATH = PathConstants.DOCUMENTS_PATH + "HealthClaim-1.json";
	private static final String HEALTH_CLAIM_MODEL = "HealthClaim";

	@Autowired private DocumentUniqueConstraintJpaRepository documentUniqueConstraintJpaRepository;

	@Override
	protected void initializeWithSecurityBypass() throws Exception {
		modelsFunctions.createModel(INSURANCE_CLAIM_SUPER_MODEL_PATH);
		modelsFunctions.createModel(HEALTH_CLAIM_MODEL_PATH);
	}

	@Test(description = "Should dispatch to one of the extension validators when two of them claim the same Document Model at the same precedence")
	public void shouldDispatchToExtensionValidatorWhenTwoClaimSameModelAtSamePrecedence() {
		// Given / When
		createDocument(HEALTH_CLAIM_MODEL, HEALTH_CLAIM_DOCUMENT_PATH);

		// Then the built-in fallback never saw the document: whichever of the two competing implementations
		// the bean order selected, it is one of them and not the fallback.
		Assert.assertTrue(documentUniqueConstraintJpaRepository.findAll().isEmpty());
	}
}
