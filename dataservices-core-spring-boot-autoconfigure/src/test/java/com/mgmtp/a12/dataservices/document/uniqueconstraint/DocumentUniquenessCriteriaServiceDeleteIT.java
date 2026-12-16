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

import java.io.StringReader;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.testng.Assert;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.AbstractSpringContextIT;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.persistence.internal.DocumentUniqueConstraintJpaRepository;
import com.mgmtp.a12.dataservices.exception.UniqueConstraintViolationException;
import com.mgmtp.a12.kernel.md.document.apiV2.immutable.DocumentV2;

/**
 * Integration tests for the delete methods of {@link DocumentUniquenessCriteriaService}. The tests call the methods in
 * the same way as a client.
 *
 * The built-in validator handles the Document Model `PropertyClaim`. `PropertyClaim` is the topmost model of the
 * constraint `uniqueByPropertyAddress`, so the rows of that constraint have `PropertyClaim` in `model_name`.
 * `PropertyClaim` inherits the constraint `uniqueByClaimNumber` from the abstract parent `InsuranceClaimSuper`, so
 * the rows of that constraint have `InsuranceClaimSuper` in `model_name`.
 */
public class DocumentUniquenessCriteriaServiceDeleteIT extends AbstractSpringContextIT {

	private static final String INSURANCE_CLAIM_SUPER_MODEL_PATH = "/models/document/InsuranceClaimSuper.json";
	private static final String HEALTH_CLAIM_MODEL_PATH = "/models/document/HealthClaim.json";
	private static final String PROPERTY_CLAIM_MODEL_PATH = "/models/document/PropertyClaim.json";
	private static final String INSURANCE_CLAIM_SUPER_MODEL = "InsuranceClaimSuper";
	private static final String PROPERTY_CLAIM_MODEL = "PropertyClaim";
	private static final String PROPERTY_ADDRESS_CONSTRAINT = "uniqueByPropertyAddress";
	private static final String PROPERTY_CLAIM_DOCUMENT_TEMPLATE = """
		{
			"InsuranceClaimRoot": {
				"ClaimDetails": {
					"ClaimNumber": "%s"
				},
				"PropertyDetails": {
					"PropertyAddress": "%s"
				}
			}
		}
		""";

	@Autowired private List<DocumentUniquenessCriteriaService> documentUniquenessCriteriaServices;
	@Autowired private DocumentUniqueConstraintJpaRepository documentUniqueConstraintJpaRepository;

	@Override
	protected void initializeWithSecurityBypass() throws Exception {
		modelsFunctions.createModel(INSURANCE_CLAIM_SUPER_MODEL_PATH);
		modelsFunctions.createModel(HEALTH_CLAIM_MODEL_PATH);
		modelsFunctions.createModel(PROPERTY_CLAIM_MODEL_PATH);
	}

	@Test(description = "Should delete only the rows of the given constraint when deleting by model and constraint name")
	public void shouldDeleteRowsOfOneConstraintWhenDeletingByModelAndConstraintName() {
		// Given
		DocumentReference docRef = createPropertyClaim("PC-SVC-0001", "Service Street 1, Prague");
		Assert.assertEquals(countRows(PROPERTY_CLAIM_MODEL, docRef), 1L);
		Assert.assertEquals(countRows(INSURANCE_CLAIM_SUPER_MODEL, docRef), 1L);

		// When
		validatorFor(PROPERTY_CLAIM_MODEL).deleteByModelAndConstraintNames(PROPERTY_CLAIM_MODEL, List.of(PROPERTY_ADDRESS_CONSTRAINT));

		// Then
		Assert.assertEquals(countRows(PROPERTY_CLAIM_MODEL, docRef), 0L);
		Assert.assertEquals(countRows(INSURANCE_CLAIM_SUPER_MODEL, docRef), 1L);
	}

	@Test(description = "Should delete the rows of the given topmost model only when deleting by model")
	public void shouldDeleteRowsOfTopmostModelOnlyWhenDeletingByModel() {
		// Given
		DocumentReference docRef = createPropertyClaim("PC-SVC-0002", "Service Street 2, Prague");

		// When
		validatorFor(PROPERTY_CLAIM_MODEL).deleteByModel(PROPERTY_CLAIM_MODEL);

		// Then
		Assert.assertEquals(countRows(PROPERTY_CLAIM_MODEL, docRef), 0L);
		Assert.assertEquals(countRows(INSURANCE_CLAIM_SUPER_MODEL, docRef), 1L);
	}

	@Test(description = "Should write the deleted rows again and refuse a duplicate when the document is updated after the delete")
	public void shouldRefuseDuplicateWhenDocumentIsUpdatedAfterDelete() {
		// Given
		String propertyAddress = "Service Street 3, Prague";
		DocumentReference docRef = createPropertyClaim("PC-SVC-0003", propertyAddress);
		validatorFor(PROPERTY_CLAIM_MODEL).deleteByModelAndConstraintNames(PROPERTY_CLAIM_MODEL, List.of(PROPERTY_ADDRESS_CONSTRAINT));

		// When
		DocumentV2 document = documentService.load(docRef).orElseThrow().getKernelDocument();
		documentService.update(docRef, document, defaultLocale);

		// Then
		Assert.assertEquals(countRows(PROPERTY_CLAIM_MODEL, docRef), 1L);
		UniqueConstraintViolationException exception = Assert.expectThrows(UniqueConstraintViolationException.class,
			() -> createPropertyClaim("PC-SVC-0004", propertyAddress));
		Assert.assertEquals(exception.getConstraintName(), PROPERTY_ADDRESS_CONSTRAINT);
	}

	private DocumentUniquenessCriteriaService validatorFor(String topmostModelName) {
		return documentUniquenessCriteriaServices.stream()
			.filter(validator -> validator.supports(topmostModelName))
			.findFirst()
			.orElseThrow();
	}

	private DocumentReference createPropertyClaim(String claimNumber, String propertyAddress) {
		String json = PROPERTY_CLAIM_DOCUMENT_TEMPLATE.formatted(claimNumber, propertyAddress);
		return documentService.create(documentSupport.convertJSONToDocument(PROPERTY_CLAIM_MODEL, new StringReader(json)), defaultLocale)
			.getMetadata().getDocRef();
	}

	private long countRows(String modelName, DocumentReference docRef) {
		return documentUniqueConstraintJpaRepository.findByDocumentReference(docRef).stream()
			.filter(entity -> modelName.equals(entity.getModelName()))
			.count();
	}

}
