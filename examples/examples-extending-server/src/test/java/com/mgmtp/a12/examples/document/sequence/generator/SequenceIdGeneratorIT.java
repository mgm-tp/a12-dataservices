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
package com.mgmtp.a12.examples.document.sequence.generator;

import java.io.IOException;

import org.mockito.Mockito;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.exception.ExceptionCodes;
import com.mgmtp.a12.dataservices.exception.ExceptionMessages;
import com.mgmtp.a12.dataservices.exception.IntegrityException;
import com.mgmtp.a12.examples.AbstractITBase;
import com.mgmtp.a12.kernel.md.document.apiV2.immutable.DocumentV2;

import static org.mockito.ArgumentMatchers.any;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;
import static org.testng.Assert.expectThrows;
import static com.mgmtp.a12.dataservices.constants.DocumentModelConstants.CONTRACT_DOCUMENT_MODEL;
import static com.mgmtp.a12.dataservices.constants.PathConstants.CONTRACT_DOCUMENT_MODEL_PATH;

@TestPropertySource(properties = "com.mgmtp.a12.examples.documents.sequence-id-generator.enabled=true")
public class SequenceIdGeneratorIT extends AbstractITBase {

	@MockitoSpyBean private SequenceIdGenerator sequenceIdGenerator;

	@Test public void testDocumentReference() throws IOException {
		modelsFunctions.createModel(CONTRACT_DOCUMENT_MODEL_PATH);
		documentFunctions.createDocumentFromFileAndGetDocRef(CONTRACT_DOCUMENT_MODEL, CONTRACT_DOCUMENT_FILE);

		// verify custom bean was called
		Mockito.verify(sequenceIdGenerator, Mockito.times(1)).generateId(any(DocumentV2.class));
	}

	@Test(description = "Should fail with the Document Id message when the sequence returns a Document Id that is in use")
	public void shouldFailCreateWhenSequenceReturnsDocumentIdInUse() throws IOException {
		try {
			// Given
			modelsFunctions.createModel(CONTRACT_DOCUMENT_MODEL_PATH);
			DocumentReference storedDocRef = documentFunctions.createDocumentFromFileAndGetDocRef(CONTRACT_DOCUMENT_MODEL, CONTRACT_DOCUMENT_FILE);
			// The next value of the sequence becomes the Document Id of the stored Document.
			new JdbcTemplate(dataSource).queryForObject("select setval('document_seq', ?, false)", Long.class, Long.parseLong(storedDocRef.getDocumentId()));

			// When
			IntegrityException exception = expectThrows(IntegrityException.class,
				() -> documentFunctions.createDocumentFromFileAndGetDocRef(CONTRACT_DOCUMENT_MODEL, CONTRACT_DOCUMENT_FILE));

			// Then
			assertEquals(exception.getCode(), ExceptionCodes.INTEGRITY_EXCEPTION_CODE);
			assertEquals(exception.getMessage(), ExceptionMessages.DOCUMENT_ID_IN_USE_MESSAGE.formatted(storedDocRef.getDocumentId()));
			assertTrue(documentService.load(storedDocRef).isPresent());
		} finally {
			testEnvironmentCleaner.cleanUpTestEnvironment(dataSource, cacheManager);
		}
	}
}
