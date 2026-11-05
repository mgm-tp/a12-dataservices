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
package com.mgmtp.a12.dataservices.query.indexing.internal;

import java.util.List;
import java.util.Map;

import org.mockito.Mockito;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.AbstractDataServicesCoreTest;
import com.mgmtp.a12.kernel.md.model.api.fieldtypes.IEnumerationType;

import static org.testng.Assert.assertEquals;

public class DocumentSearchIndexHelperTest extends AbstractDataServicesCoreTest {

	@Test(description = "Should index enum values by their string value")
	public void shouldIndexEnumValuesByValue() {
		// Given
		IEnumerationType.IEnumValue approved = enumValue("approved");
		IEnumerationType.IEnumValue rejected = enumValue("rejected");
		IEnumerationType enumType = Mockito.mock(IEnumerationType.class);
		Mockito.when(enumType.getValues()).thenReturn(List.of(approved, rejected));

		// When
		Map<String, IEnumerationType.IEnumValue> valuesByValue = DocumentSearchIndexHelper.indexEnumValuesByValue(enumType);

		// Then
		assertEquals(valuesByValue, Map.of("approved", approved, "rejected", rejected));
	}

	@Test(description = "Should query getValues() only once when indexing enum values, not once per lookup")
	public void shouldQueryGetValuesOnlyOnceWhenIndexingEnumValues() {
		// Given
		IEnumerationType.IEnumValue approved = enumValue("approved");
		IEnumerationType enumType = Mockito.mock(IEnumerationType.class);
		Mockito.when(enumType.getValues()).thenReturn(List.of(approved));

		// When
		DocumentSearchIndexHelper.indexEnumValuesByValue(enumType);

		// Then
		Mockito.verify(enumType, Mockito.times(1)).getValues();
	}

	private static IEnumerationType.IEnumValue enumValue(String value) {
		IEnumerationType.IEnumValue enumValue = Mockito.mock(IEnumerationType.IEnumValue.class);
		Mockito.when(enumValue.getValue()).thenReturn(value);
		return enumValue;
	}
}
