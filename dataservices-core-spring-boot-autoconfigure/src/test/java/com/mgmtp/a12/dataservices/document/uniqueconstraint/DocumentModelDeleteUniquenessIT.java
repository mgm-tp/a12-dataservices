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

import org.springframework.beans.factory.annotation.Autowired;
import org.testng.Assert;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.AbstractSpringContextIT;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.persistence.internal.DocumentUniqueConstraintJpaRepository;
import com.mgmtp.a12.dataservices.exception.UniqueConstraintViolationException;

/**
 * Integration tests proving that the deletion of a Document Model keeps the data that enforces the Document Unique
 * Constraints of the documents that remain in the database.
 *
 * The Document Model `PropertyClaim` is handled by the built-in validator. It is the topmost model of the constraint
 * `uniqueByPropertyAddress`, so the rows of that constraint are stored under `PropertyClaim`. The constraint
 * `uniqueByClaimNumber` is inherited from the abstract parent `InsuranceClaimSuper`, so its rows are stored under the
 * parent.
 */
public class DocumentModelDeleteUniquenessIT extends AbstractSpringContextIT {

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

	@Autowired private DocumentUniqueConstraintJpaRepository documentUniqueConstraintJpaRepository;

	@Override
	protected void initializeWithSecurityBypass() throws Exception {
		modelsFunctions.createModel(INSURANCE_CLAIM_SUPER_MODEL_PATH);
		modelsFunctions.createModel(HEALTH_CLAIM_MODEL_PATH);
		modelsFunctions.createModel(PROPERTY_CLAIM_MODEL_PATH);
	}

	@AfterMethod(alwaysRun = true)
	public void restoreDeletedDocumentModel() {
		if (!modelHeaderJpaRepository.existsById(PROPERTY_CLAIM_MODEL)) {
			modelsFunctions.createModel(PROPERTY_CLAIM_MODEL_PATH);
		}
	}

	@Test(description = "Should keep the unique constraint rows when the Document Model is deleted")
	public void shouldKeepUniqueConstraintRowsWhenDocumentModelIsDeleted() {
		// Given
		DocumentReference docRef = createPropertyClaim("PC-DEL-0001", "Delete Street 1, Prague");
		long rowsBefore = countRows(PROPERTY_CLAIM_MODEL, docRef);
		Assert.assertEquals(rowsBefore, 1L);

		// When
		modelService.delete(PROPERTY_CLAIM_MODEL);

		// Then
		Assert.assertEquals(countRows(PROPERTY_CLAIM_MODEL, docRef), rowsBefore);
	}

	@Test(description = "Should refuse a duplicate document when the deleted Document Model is imported again")
	public void shouldRefuseDuplicateWhenDocumentModelIsImportedAgain() {
		// Given
		String propertyAddress = "Reimport Street 2, Prague";
		createPropertyClaim("PC-DEL-0002", propertyAddress);
		modelService.delete(PROPERTY_CLAIM_MODEL);
		modelsFunctions.createModel(PROPERTY_CLAIM_MODEL_PATH);

		// When
		UniqueConstraintViolationException exception = Assert.expectThrows(UniqueConstraintViolationException.class,
			() -> createPropertyClaim("PC-DEL-0003", propertyAddress));

		// Then
		Assert.assertEquals(exception.getConstraintName(), PROPERTY_ADDRESS_CONSTRAINT);
		Assert.assertEquals(exception.getModelName(), PROPERTY_CLAIM_MODEL);
	}

	@Test(description = "Should keep the unique constraint rows of other Document Models when a Document Model is deleted")
	public void shouldKeepRowsOfOtherModelsWhenDocumentModelIsDeleted() {
		// Given
		DocumentReference docRef = createPropertyClaim("PC-DEL-0004", "Other Street 4, Prague");
		long parentRowsBefore = countRows(INSURANCE_CLAIM_SUPER_MODEL, docRef);
		Assert.assertEquals(parentRowsBefore, 1L);

		// When
		modelService.delete(PROPERTY_CLAIM_MODEL);

		// Then
		Assert.assertEquals(countRows(INSURANCE_CLAIM_SUPER_MODEL, docRef), parentRowsBefore);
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
