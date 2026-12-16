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
package com.mgmtp.a12.dataservices.query.internal;

import java.util.List;

import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.KernelTestSupport;
import com.mgmtp.a12.dataservices.TestResourcesDocumentModelResolver;
import com.mgmtp.a12.dataservices.query.internal.CdmFlatPathResolver.CdmRelationship;
import com.mgmtp.a12.dataservices.query.internal.CdmFlatPathResolver.FieldResolution;
import com.mgmtp.a12.kernel.md.model.api.IDocumentModel;

import static org.testng.Assert.assertEquals;

/**
 * Tests for {@link CdmFlatPathResolver} using real models from `dataservices-test-resources`.
 *
 * ContractCDM (models/cdm/ContractCDM.json):
 *
 * - ContractRoot — direct group (ContractName, …)
 * - ContractBusinessPartner — cdm.relationship=ContractBusinessPartner, cdm.targetRole=Partner,
 * cdm.targetDocumentModel=BusinessPartnerSuper
 * - - PartnerAddresses — cdm.relationship=PartnerAddresses, cdm.targetRole=Address,
 * cdm.targetDocumentModel=Address
 * - - PartnerPostalAddress — cdm.relationship=PartnerPostalAddress, cdm.targetRole=Address,
 * cdm.targetDocumentModel=Address
 * - ContractCoInsuredPartner — cdm.relationship=ContractCoInsuredPartner, cdm.targetRole=Partner,
 * cdm.targetDocumentModel=BusinessPartnerSuper
 * - - relationship — link document group, holds the CoInsuredAdditionalFields root group CoInsuredRoot
 *
 * These tests cover the path traversal only. {@link com.mgmtp.a12.dataservices.query.CddFlatFieldConstraintRewriter}
 * and its own test cover the Query API constructs built from a {@link FieldResolution}.
 */
public class CdmFlatPathResolverTest {

	private static final CdmRelationship BUSINESS_PARTNER =
		new CdmRelationship("ContractBusinessPartner", "Partner", "BusinessPartnerSuper");
	private static final CdmRelationship CO_INSURED_PARTNER =
		new CdmRelationship("ContractCoInsuredPartner", "Partner", "BusinessPartnerSuper");
	private static final CdmRelationship PARTNER_ADDRESSES =
		new CdmRelationship("PartnerAddresses", "Address", "Address");
	private static final CdmRelationship PARTNER_POSTAL_ADDRESS =
		new CdmRelationship("PartnerPostalAddress", "Address", "Address");

	private final TestResourcesDocumentModelResolver modelLoader =
		new TestResourcesDocumentModelResolver(KernelTestSupport.getInstance());
	private final CdmFlatPathResolver resolver = new CdmFlatPathResolver(modelLoader);
	private final IDocumentModel contractCdm = modelLoader.loadModel("ContractCDM");

	@DataProvider(name = "resolutionCases")
	public Object[][] resolutionCases() {
		return new Object[][] {
			// path stays in the root model
			{"/ContractRoot/ContractName", List.of(), "/ContractRoot/ContractName", false},
			// the leading separator is optional
			{"ContractRoot/ContractName", List.of(), "/ContractRoot/ContractName", false},
			// one relationship crossing: ContractCDM → BusinessPartnerSuper
			{"/ContractBusinessPartner/BusinessPartnerRoot/Name", List.of(BUSINESS_PARTNER), "/BusinessPartnerRoot/Name", false},
			// two relationship crossings via PartnerPostalAddress
			{"/ContractBusinessPartner/PartnerPostalAddress/AddressRoot/Country",
				List.of(BUSINESS_PARTNER, PARTNER_POSTAL_ADDRESS), "/AddressRoot/Country", false},
			// two relationship crossings via PartnerAddresses
			{"/ContractBusinessPartner/PartnerAddresses/AddressRoot/Country",
				List.of(BUSINESS_PARTNER, PARTNER_ADDRESSES), "/AddressRoot/Country", false},
			// the path enters the link document group
			{"/ContractCoInsuredPartner/relationship/CoInsuredRoot/Name",
				List.of(CO_INSURED_PARTNER), "/CoInsuredRoot/Name", true},
			// the link document group name alone is no link document path; it stays a target document path
			{"/ContractCoInsuredPartner/relationship", List.of(CO_INSURED_PARTNER), "/relationship", false},
			// an unknown first segment ends the traversal immediately and keeps the path as given
			{"/DoesNotExist/Foo", List.of(), "/DoesNotExist/Foo", false},
			// a segment that is unknown inside the target model keeps the remaining path of that model
			{"/ContractBusinessPartner/DoesNotExist/Foo", List.of(BUSINESS_PARTNER), "/DoesNotExist/Foo", false}
		};
	}

	@Test(dataProvider = "resolutionCases",
		description = "Should resolve a flat ContractCDM path to its relationship chain and model-relative field")
	public void shouldResolveFlatCdmPath(String path, List<CdmRelationship> expectedChain, String expectedField,
		boolean expectedLinkDocument) {

		FieldResolution resolution = resolver.resolve(path, contractCdm);

		assertEquals(resolution.chain(), expectedChain);
		assertEquals(resolution.field(), expectedField);
		assertEquals(resolution.linkDocument(), expectedLinkDocument);
	}

	@DataProvider(name = "emptyPathCases")
	public Object[][] emptyPathCases() {
		return new Object[][] {{null}, {""}, {"/"}};
	}

	@Test(dataProvider = "emptyPathCases",
		description = "Should resolve a path without any segment to the bare separator and an empty chain")
	public void shouldResolveEmptyPathToSeparator(String path) {
		FieldResolution resolution = resolver.resolve(path, contractCdm);

		assertEquals(resolution.chain(), List.of());
		assertEquals(resolution.field(), "/");
		assertEquals(resolution.linkDocument(), false);
	}
}
