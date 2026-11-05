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
package com.mgmtp.a12.dataservices.initialization.internal;

import java.util.List;

import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.model.ModelService;
import com.mgmtp.a12.dataservices.model.persistence.internal.jpa.repository.ModelHeaderJpaRepository;
import com.mgmtp.a12.dataservices.model.persistence.internal.jpa.repository.ModelHeaderJpaRepository.ModelIdAndType;

import static org.mockito.Mockito.mock;
import static org.testng.Assert.assertEqualsNoOrder;

public class BusinessModelInitializerTest {

	private static final String DOCUMENT_MODEL_TYPE = "documentmodel";
	private static final String RELATIONSHIP_MODEL_TYPE = "relationshipmodel";
	private static final String ENUMERATION_MODEL_TYPE = "enumerationmodel";

	private static final ModelIdAndType CONTRACT = new ModelIdAndType("Contract", DOCUMENT_MODEL_TYPE);
	private static final ModelIdAndType BUSINESS_PARTNER = new ModelIdAndType("BusinessPartner", DOCUMENT_MODEL_TYPE);
	private static final ModelIdAndType CONTRACT_TO_PARTNER = new ModelIdAndType("ContractToPartner", RELATIONSHIP_MODEL_TYPE);
	private static final ModelIdAndType SALUTATION = new ModelIdAndType("Salutation", ENUMERATION_MODEL_TYPE);

	private BusinessModelInitializer businessModelInitializer;
	private ModelImportConfiguration configuration;
	private ModelHeaderJpaRepository modelHeaderRepository;
	private ModelService modelService;

	@BeforeMethod
	public void setUp() {
		configuration = ModelImportConfiguration.builder().build();
		modelHeaderRepository = mock(ModelHeaderJpaRepository.class);
		modelService = mock(ModelService.class);
		businessModelInitializer = new BusinessModelInitializer(configuration, mock(RuntimeModelImporter.class), modelHeaderRepository, modelService);
	}

	@Test(description = "Every persisted model is deleted when the configured model types are a single asterisk")
	public void shouldDeleteEveryPersistedModelWhenModelTypesAreSingleAsterisk() {
		configuration.setModelTypes(List.of("*"));
		Mockito.when(modelHeaderRepository.findAllIdsAndTypes()).thenReturn(List.of(CONTRACT, CONTRACT_TO_PARTNER, SALUTATION));

		businessModelInitializer.importBusinessModels();

		assertEqualsNoOrder(capturedDeletedModelIds(3), new String[] { CONTRACT.id(), CONTRACT_TO_PARTNER.id(), SALUTATION.id() });
	}

	@Test(description = "Only models of the configured model types are deleted")
	public void shouldDeleteOnlyModelsOfConfiguredTypesWhenModelTypesAreListed() {
		configuration.setModelTypes(List.of(DOCUMENT_MODEL_TYPE, ENUMERATION_MODEL_TYPE));
		Mockito.when(modelHeaderRepository.findAllIdsAndTypes())
			.thenReturn(List.of(CONTRACT, CONTRACT_TO_PARTNER, BUSINESS_PARTNER, SALUTATION));

		businessModelInitializer.importBusinessModels();

		assertEqualsNoOrder(capturedDeletedModelIds(3), new String[] { CONTRACT.id(), BUSINESS_PARTNER.id(), SALUTATION.id() });
	}

	@Test(description = "Model headers are never read when no model type is configured", dataProvider = "emptyModelTypes")
	public void shouldNotReadModelHeadersWhenNoModelTypeIsConfigured(List<String> modelTypes) {
		configuration.setModelTypes(modelTypes);

		businessModelInitializer.importBusinessModels();

		Mockito.verifyNoInteractions(modelHeaderRepository, modelService);
	}

	@DataProvider(name = "emptyModelTypes")
	public Object[][] emptyModelTypes() {
		return new Object[][] { { null }, { List.of() } };
	}

	@Test(description = "Cleanup reads the id and type projection once and no model header entity")
	public void shouldReadOnlyIdAndTypeProjectionWhenCleaningUpPersistedModels() {
		configuration.setModelTypes(List.of(DOCUMENT_MODEL_TYPE));
		Mockito.when(modelHeaderRepository.findAllIdsAndTypes()).thenReturn(List.of(CONTRACT));

		businessModelInitializer.importBusinessModels();

		Mockito.verify(modelHeaderRepository, Mockito.times(1)).findAllIdsAndTypes();
		Mockito.verify(modelHeaderRepository, Mockito.never()).findAll();
		Mockito.verify(modelHeaderRepository, Mockito.never()).findAllByModelTypeIn(Mockito.anyList());
	}

	private String[] capturedDeletedModelIds(int expectedDeletions) {
		ArgumentCaptor<String> deletedModelIdCaptor = ArgumentCaptor.captor();
		Mockito.verify(modelService, Mockito.times(expectedDeletions)).delete(deletedModelIdCaptor.capture());
		return deletedModelIdCaptor.getAllValues().toArray(new String[0]);
	}

}
