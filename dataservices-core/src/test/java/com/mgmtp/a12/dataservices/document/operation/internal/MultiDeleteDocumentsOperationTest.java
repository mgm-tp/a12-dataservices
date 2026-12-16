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
package com.mgmtp.a12.dataservices.document.operation.internal;

import java.util.List;
import java.util.stream.IntStream;

import org.mockito.Mockito;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.common.anonymizing.Anonymizer;
import com.mgmtp.a12.dataservices.common.exception.InvalidInputException;
import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;
import com.mgmtp.a12.dataservices.document.DocumentService;

import static org.mockito.Mockito.mock;
import static org.testng.Assert.assertThrows;

public class MultiDeleteDocumentsOperationTest {

	private MultiDeleteDocumentsOperation multiDeleteDocumentsOperation;
	private DocumentService documentService;
	private DataServicesCoreProperties dataServicesCoreProperties;

	@BeforeMethod public void setUp() {
		documentService = mock(DocumentService.class);
		Anonymizer anonymizer = mock(Anonymizer.class);
		dataServicesCoreProperties = new DataServicesCoreProperties();
		multiDeleteDocumentsOperation = new MultiDeleteDocumentsOperation(documentService, anonymizer, dataServicesCoreProperties);
	}

	@Test(description = "Should delete the documents when the collection is within the limit")
	public void shouldDeleteDocumentsWhenCollectionIsWithinLimit() {
		multiDeleteDocumentsOperation.rpc(List.of());

		Mockito.verify(documentService, Mockito.times(1)).deleteAll(List.of());
	}

	@Test(description = "Should refuse the call when the collection exceeds the multi delete limit")
	public void shouldRefuseCallWhenCollectionExceedsLimit() {
		dataServicesCoreProperties.getDocuments().getMultiDelete().setLimit(2);
		List<String> docRefs = IntStream.range(0, 3).mapToObj("Contract/%d"::formatted).toList();

		assertThrows(InvalidInputException.class, () -> multiDeleteDocumentsOperation.rpc(docRefs));

		Mockito.verifyNoInteractions(documentService);
	}
}
