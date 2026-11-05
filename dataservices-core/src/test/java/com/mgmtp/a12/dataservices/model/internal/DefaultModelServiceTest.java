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
package com.mgmtp.a12.dataservices.model.internal;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import org.apache.commons.lang3.RandomStringUtils;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.Spy;
import org.springframework.security.access.AccessDeniedException;
import org.testng.Assert;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.AbstractDataServicesCoreTest;
import com.mgmtp.a12.dataservices.TestHeader;
import com.mgmtp.a12.dataservices.authorization.AuthConstants;
import com.mgmtp.a12.dataservices.authorization.ModelPermissionEvaluator;
import com.mgmtp.a12.dataservices.common.exception.InvalidInputException;
import com.mgmtp.a12.dataservices.common.exception.NotFoundException;
import com.mgmtp.a12.dataservices.query.indexing.internal.persistence.DocumentModelFieldsIndexer;
import com.mgmtp.a12.dataservices.exception.ExceptionKeys;
import com.mgmtp.a12.dataservices.exception.ModelSerializationException;
import com.mgmtp.a12.dataservices.model.GenericModel;
import com.mgmtp.a12.dataservices.model.events.ModelAfterCreateEvent;
import com.mgmtp.a12.dataservices.model.events.ModelAfterDeleteEvent;
import com.mgmtp.a12.dataservices.model.events.ModelAfterLoadEvent;
import com.mgmtp.a12.dataservices.model.events.ModelAfterUpdateEvent;
import com.mgmtp.a12.dataservices.model.events.ModelBeforeCreateEvent;
import com.mgmtp.a12.dataservices.model.events.ModelBeforeDeleteEvent;
import com.mgmtp.a12.dataservices.model.events.ModelBeforeUpdateEvent;
import com.mgmtp.a12.dataservices.model.events.ModelsAfterLoadEvent;
import com.mgmtp.a12.dataservices.model.persistence.GenericModelReadRepository;
import com.mgmtp.a12.dataservices.model.persistence.IModelRepository;
import com.mgmtp.a12.dataservices.model.persistence.internal.ModelExistenceVerifier;
import com.mgmtp.a12.dataservices.model.persistence.internal.jpa.entity.ModelHeaderEntity;
import com.mgmtp.a12.dataservices.model.persistence.internal.jpa.repository.ModelHeaderJpaRepository;
import com.mgmtp.a12.model.Model;
import com.mgmtp.a12.model.header.Header;
import com.mgmtp.a12.model.header.HeaderParseException;
import com.mgmtp.a12.model.header.HeaderParser;

import static com.mgmtp.a12.dataservices.model.ModelConstants.DOCUMENT_MODEL_TYPE;
import static com.mgmtp.a12.dataservices.relationship.model.RelationshipModel.SUB_TYPES_ANNOTATION_KEY;
import static com.mgmtp.a12.dataservices.relationship.model.RelationshipModel.SUPER_TYPES_ANNOTATION_KEY;

public class DefaultModelServiceTest extends AbstractDataServicesCoreTest {

	@Mock private HeaderParser headerParser;
	@Mock private IModelRepository modelRepository;
	@Spy private List<IModelRepository> modelRepositories;
	@Mock private ModelHeaderJpaRepository modelHeaderJpaRepository;
	@Mock private GenericModelReadRepository genericModelReadRepository;
	@Mock private ModelIdsCache modelIdsCache;
	@Mock private ModelExistenceVerifier modelExistenceVerifier;
	@Mock private ModelPermissionEvaluator<GenericModel> modelPermissionEvaluator;
	@Mock private DocumentModelFieldsIndexer documentModelFieldsIndexer;
	@Mock private UniqueConstraintModelValidator uniqueConstraintModelValidator;

	@InjectMocks private DefaultModelService defaultModelService;

	@BeforeMethod
	public void clearAndSetup() {
		Mockito.reset(eventPublisher, modelHeaderJpaRepository, modelRepository, modelPermissionEvaluator, uniqueConstraintModelValidator);
		Mockito.lenient().when(modelRepositories.stream()).thenAnswer(a -> Stream.of(modelRepository));
	}

	@Test
	public void testCreateModel_createSuccessfully() throws HeaderParseException {
		String modelContent = RandomStringUtils.randomAlphabetic(20);
		Header header = makeTestModelHeader();
		GenericModel mockedModel = new GenericModel();
		mockedModel.setHeader(header);

		Mockito.when(headerParser.parseJson(modelContent)).thenReturn(header);
		Mockito.when(modelRepository.supports(header)).thenReturn(true);
		Mockito.when(modelRepository.save(ArgumentMatchers.eq(header), ArgumentMatchers.any())).thenReturn(mockedModel);

		GenericModel result = defaultModelService.create(modelContent);

		ArgumentCaptor<ModelBeforeCreateEvent> beforeCreateEventArgumentCaptor = ArgumentCaptor.forClass(ModelBeforeCreateEvent.class);
		Mockito.verify(eventPublisher, Mockito.times(1)).publishEvent(beforeCreateEventArgumentCaptor.capture());
		Assert.assertEquals(beforeCreateEventArgumentCaptor.getValue().getModel().getHeader(), header);

		ArgumentCaptor<ModelAfterCreateEvent> afterCreateEventArgumentCaptor = ArgumentCaptor.forClass(ModelAfterCreateEvent.class);
		Mockito.verify(eventPublisher, Mockito.times(1)).publishEvent(afterCreateEventArgumentCaptor.capture());
		Assert.assertEquals(afterCreateEventArgumentCaptor.getValue().getModel(), mockedModel);
		Assert.assertEquals(afterCreateEventArgumentCaptor.getValue().getModel().getHeader(), header);

		Mockito.verify(modelHeaderJpaRepository, Mockito.times(1)).save(Mockito.argThat(param -> {
			Assert.assertEquals(param.getId(), header.getId());
			Assert.assertEquals(param.getModelType(), header.getModelType());
			return true;
		}));

		Mockito.verify(modelPermissionEvaluator, Mockito.times(1)).checkModelCreatePermission(ArgumentMatchers.any(Header.class));

		Assert.assertEquals(result.getHeader(), header);
	}

	@Test public void testCreateModel_hasNoReadPermission() throws HeaderParseException {
		String modelContent = RandomStringUtils.randomAlphabetic(20);
		Header header = makeTestModelHeader();
		GenericModel mockedModel = new GenericModel();
		mockedModel.setHeader(header);

		Mockito.when(headerParser.parseJson(modelContent)).thenReturn(header);
		Mockito.doThrow(new AccessDeniedException(AuthConstants.ACCESS_DENIED)).when(modelPermissionEvaluator)
			.checkModelCreatePermission(ArgumentMatchers.any(Header.class));

		AccessDeniedException e = Assert.expectThrows(AccessDeniedException.class, () -> defaultModelService.create(modelContent));

		Mockito.verify(modelPermissionEvaluator, Mockito.times(1)).checkModelCreatePermission(header);
		Mockito.verifyNoInteractions(eventPublisher, modelRepository, modelHeaderJpaRepository);
		Assert.assertEquals(e.getMessage(), AuthConstants.ACCESS_DENIED);
	}

	@Test public void testCreateModel_shouldCheckPermissionBeforeValidation() throws HeaderParseException {
		// Header mock returns null for getId() by default, which would fail validateHeader with InvalidInputException.
		// If permission is checked first and throws AccessDeniedException, validation is never reached.
		// If ordering were reversed, InvalidInputException would be thrown and the expectThrows below would fail.
		String modelContent = RandomStringUtils.randomAlphabetic(20);
		Header invalidHeader = Mockito.mock(Header.class);

		Mockito.when(headerParser.parseJson(modelContent)).thenReturn(invalidHeader);
		Mockito.doThrow(new AccessDeniedException(AuthConstants.ACCESS_DENIED)).when(modelPermissionEvaluator)
			.checkModelCreatePermission(ArgumentMatchers.any(Header.class));

		AccessDeniedException e = Assert.expectThrows(AccessDeniedException.class, () -> defaultModelService.create(modelContent));

		Mockito.verify(modelPermissionEvaluator, Mockito.times(1)).checkModelCreatePermission(invalidHeader);
		Mockito.verifyNoInteractions(eventPublisher, modelRepository, modelHeaderJpaRepository);
		Assert.assertEquals(e.getMessage(), AuthConstants.ACCESS_DENIED);
	}

	@Test void testUpdateModel_shouldUpdateSuccessfully() throws HeaderParseException {
		String updatedModelContent = RandomStringUtils.randomAlphabetic(20);
		Header header = makeTestModelHeader();
		ModelHeaderEntity oldHeader = new ModelHeaderEntity();
		oldHeader.setModelType(header.getModelType());
		oldHeader.setId(header.getId());

		GenericModel oldModel = new GenericModel();
		oldModel.setHeader(oldHeader);

		GenericModel updatedModel = new GenericModel();
		updatedModel.setHeader(header);

		Mockito.when(genericModelReadRepository.readModel(header.getId())).thenReturn(oldModel);
		Mockito.when(headerParser.parseJson(updatedModelContent)).thenReturn(header);
		Mockito.when(modelRepository.supports(header)).thenReturn(true);
		Mockito.when(modelRepository.load(header)).thenReturn(Optional.of(oldModel));
		Mockito.when(modelRepository.update(header, updatedModelContent)).thenReturn(updatedModel);

		GenericModel result = defaultModelService.update(updatedModelContent);

		ArgumentCaptor<ModelBeforeUpdateEvent> beforeUpdateEventArgumentCaptor = ArgumentCaptor.forClass(ModelBeforeUpdateEvent.class);
		Mockito.verify(eventPublisher, Mockito.times(1)).publishEvent(beforeUpdateEventArgumentCaptor.capture());
		Assert.assertEquals(beforeUpdateEventArgumentCaptor.getValue().getOldModel(), oldModel);
		Assert.assertEquals(beforeUpdateEventArgumentCaptor.getValue().getModel().getHeader(), header);

		ArgumentCaptor<ModelAfterUpdateEvent> afterUpdateEventArgumentCaptor = ArgumentCaptor.forClass(ModelAfterUpdateEvent.class);
		Mockito.verify(eventPublisher, Mockito.times(1)).publishEvent(afterUpdateEventArgumentCaptor.capture());
		Assert.assertEquals(afterUpdateEventArgumentCaptor.getValue().getOldModel(), oldModel);
		Assert.assertEquals(afterUpdateEventArgumentCaptor.getValue().getModel(), updatedModel);

		Mockito.verify(modelPermissionEvaluator, Mockito.times(1)).checkModelUpdatePermission(oldHeader);
		Mockito.verify(modelHeaderJpaRepository, Mockito.times(1)).save(Mockito.argThat(modelHeaderEntity -> {
			Assert.assertEquals(modelHeaderEntity.getModelType(), header.getModelType());
			Assert.assertEquals(modelHeaderEntity.getId(), header.getId());
			Assert.assertEquals(modelHeaderEntity.getAnnotations().size(), header.getAnnotations().size());
			Assert.assertEquals(modelHeaderEntity.getAnnotations().getFirst().getName(), header.getAnnotations().getFirst().getName());
			Assert.assertEquals(modelHeaderEntity.getAnnotations().getFirst().getValue(), header.getAnnotations().getFirst().getValue());
			return true;
		}));

		Assert.assertEquals(result.getHeader().getId(), header.getId());
		Assert.assertEquals(result.getHeader().getModelType(), header.getModelType());
	}

	@Test void testUpdateModel_whenHasNoPermission() throws HeaderParseException {
		String updatedModelContent = RandomStringUtils.randomAlphabetic(20);
		Header header = makeTestModelHeader();
		ModelHeaderEntity oldHeader = new ModelHeaderEntity();
		oldHeader.setModelType(header.getModelType());
		oldHeader.setId(header.getId());

		GenericModel oldModel = new GenericModel();
		oldModel.setHeader(oldHeader);

		GenericModel updatedModel = new GenericModel();
		updatedModel.setHeader(header);

		Mockito.when(genericModelReadRepository.readModel(header.getId())).thenReturn(oldModel);
		Mockito.when(headerParser.parseJson(updatedModelContent)).thenReturn(header);
		Mockito.doThrow(new AccessDeniedException(AuthConstants.ACCESS_DENIED))
			.when(modelPermissionEvaluator).checkModelUpdatePermission(ArgumentMatchers.any(Header.class));

		AccessDeniedException e = Assert.expectThrows(AccessDeniedException.class, () -> defaultModelService.update(updatedModelContent));

		Mockito.verify(modelPermissionEvaluator, Mockito.times(1)).checkModelUpdatePermission(oldHeader);
		Mockito.verifyNoInteractions(eventPublisher, modelRepository, modelHeaderJpaRepository);
		Assert.assertEquals(e.getMessage(), AuthConstants.ACCESS_DENIED);
	}

	@Test(description = "Should invoke validateModel during create")
	public void shouldInvokeValidateModelOnCreate() throws HeaderParseException {
		String modelContent = RandomStringUtils.randomAlphabetic(20);
		Header header = makeTestModelHeader();
		GenericModel mockedModel = new GenericModel();
		mockedModel.setHeader(header);

		Mockito.when(headerParser.parseJson(modelContent)).thenReturn(header);
		Mockito.when(modelRepository.supports(header)).thenReturn(true);
		Mockito.when(modelRepository.save(ArgumentMatchers.eq(header), ArgumentMatchers.any())).thenReturn(mockedModel);

		defaultModelService.create(modelContent);

		Mockito.verify(uniqueConstraintModelValidator, Mockito.times(1))
			.validateModel(ArgumentMatchers.argThat(m -> m.getHeader().equals(header)));
	}

	@Test(description = "Should propagate ModelSerializationException when validateModel fails during create")
	public void shouldPropagateModelSerializationExceptionWhenValidateModelFailsOnCreate() throws HeaderParseException {
		String modelContent = RandomStringUtils.randomAlphabetic(20);
		Header header = makeTestModelHeader();

		Mockito.when(headerParser.parseJson(modelContent)).thenReturn(header);
		Mockito.doThrow(new ModelSerializationException("invalid unique constraint"))
			.when(uniqueConstraintModelValidator).validateModel(ArgumentMatchers.any(GenericModel.class));

		Assert.expectThrows(ModelSerializationException.class, () -> defaultModelService.create(modelContent));

		Mockito.verify(uniqueConstraintModelValidator, Mockito.times(1)).validateModel(ArgumentMatchers.any(GenericModel.class));
		Mockito.verify(modelRepository, Mockito.times(0)).save(ArgumentMatchers.any(), ArgumentMatchers.any());
	}

	@Test(description = "Should invoke validateModel during update")
	public void shouldInvokeValidateModelOnUpdate() throws HeaderParseException {
		String updatedModelContent = RandomStringUtils.randomAlphabetic(20);
		Header header = makeTestModelHeader();
		ModelHeaderEntity oldHeader = new ModelHeaderEntity();
		oldHeader.setModelType(header.getModelType());
		oldHeader.setId(header.getId());
		GenericModel oldModel = new GenericModel();
		oldModel.setHeader(oldHeader);
		GenericModel updatedModel = new GenericModel();
		updatedModel.setHeader(header);

		Mockito.when(genericModelReadRepository.readModel(header.getId())).thenReturn(oldModel);
		Mockito.when(headerParser.parseJson(updatedModelContent)).thenReturn(header);
		Mockito.when(modelRepository.supports(header)).thenReturn(true);
		Mockito.when(modelRepository.load(header)).thenReturn(Optional.of(oldModel));
		Mockito.when(modelRepository.update(header, updatedModelContent)).thenReturn(updatedModel);

		defaultModelService.update(updatedModelContent);

		Mockito.verify(uniqueConstraintModelValidator, Mockito.times(1))
			.validateModel(ArgumentMatchers.argThat(m -> m.getHeader().equals(header)));
	}

	@Test(description = "Should propagate ModelSerializationException when validateModel fails during update")
	public void shouldPropagateModelSerializationExceptionWhenValidateModelFailsOnUpdate() throws HeaderParseException {
		String updatedModelContent = RandomStringUtils.randomAlphabetic(20);
		Header header = makeTestModelHeader();
		ModelHeaderEntity oldHeader = new ModelHeaderEntity();
		oldHeader.setModelType(header.getModelType());
		oldHeader.setId(header.getId());
		GenericModel oldModel = new GenericModel();
		oldModel.setHeader(oldHeader);

		Mockito.when(genericModelReadRepository.readModel(header.getId())).thenReturn(oldModel);
		Mockito.when(headerParser.parseJson(updatedModelContent)).thenReturn(header);
		Mockito.when(modelRepository.supports(header)).thenReturn(true);
		Mockito.when(modelRepository.load(header)).thenReturn(Optional.of(oldModel));
		Mockito.doThrow(new ModelSerializationException("invalid unique constraint"))
			.when(uniqueConstraintModelValidator).validateModel(ArgumentMatchers.any(GenericModel.class));

		Assert.expectThrows(ModelSerializationException.class, () -> defaultModelService.update(updatedModelContent));

		Mockito.verify(uniqueConstraintModelValidator, Mockito.times(1)).validateModel(ArgumentMatchers.any(GenericModel.class));
		Mockito.verify(modelRepository, Mockito.times(0)).update(ArgumentMatchers.any(), ArgumentMatchers.any());
	}

	@Test void testDeleteModel_shouldDeleteSuccessfully() {
		String modelId = RandomStringUtils.randomAlphabetic(10);
		ModelHeaderEntity modelHeaderEntity = new ModelHeaderEntity();
		modelHeaderEntity.setId(modelId);
		GenericModel genericModel = new GenericModel();
		genericModel.setHeader(modelHeaderEntity);
		Mockito.when(genericModelReadRepository.readModel(modelId)).thenReturn(genericModel);
		Mockito.when(modelRepository.supports(modelHeaderEntity)).thenReturn(true);
		Mockito.when(modelRepository.load(modelHeaderEntity)).thenReturn(Optional.of(genericModel));
		Mockito.when(modelRepository.delete(modelHeaderEntity)).thenReturn(true);

		boolean result = defaultModelService.delete(modelId);

		Mockito.verify(modelPermissionEvaluator, Mockito.times(1)).checkModelDeletePermission(modelHeaderEntity);
		Mockito.verify(modelHeaderJpaRepository, Mockito.times(1)).deleteById(modelId);
		Mockito.verify(modelRepository, Mockito.times(1)).delete(modelHeaderEntity);

		ArgumentCaptor<ModelBeforeDeleteEvent> beforeDeleteEventArgumentCaptor = ArgumentCaptor.forClass(ModelBeforeDeleteEvent.class);
		Mockito.verify(eventPublisher, Mockito.times(1)).publishEvent(beforeDeleteEventArgumentCaptor.capture());
		Assert.assertEquals(beforeDeleteEventArgumentCaptor.getValue().getModel(), genericModel);
		Assert.assertEquals(beforeDeleteEventArgumentCaptor.getValue().getModel().getHeader(), genericModel.getHeader());

		ArgumentCaptor<ModelAfterDeleteEvent> afterDeleteEventArgumentCaptor = ArgumentCaptor.forClass(ModelAfterDeleteEvent.class);
		Mockito.verify(eventPublisher, Mockito.times(1)).publishEvent(afterDeleteEventArgumentCaptor.capture());
		Assert.assertEquals(afterDeleteEventArgumentCaptor.getValue().getModel(), genericModel);
		Assert.assertEquals(afterDeleteEventArgumentCaptor.getValue().getModel().getHeader(), genericModel.getHeader());

		Assert.assertTrue(result);
	}

	@Test void testDeleteModel_whenHasNoPermission() {
		String modelId = RandomStringUtils.randomAlphabetic(10);
		ModelHeaderEntity modelHeaderEntity = new ModelHeaderEntity();
		modelHeaderEntity.setId(modelId);
		GenericModel genericModel = new GenericModel();
		genericModel.setHeader(modelHeaderEntity);
		Mockito.when(genericModelReadRepository.readModel(modelId)).thenReturn(genericModel);
		Mockito.when(modelRepository.supports(modelHeaderEntity)).thenReturn(true);
		Mockito.when(modelRepository.load(modelHeaderEntity)).thenReturn(Optional.of(genericModel));
		Mockito.doThrow(new AccessDeniedException(AuthConstants.ACCESS_DENIED))
			.when(modelPermissionEvaluator).checkModelDeletePermission(ArgumentMatchers.any(Header.class));

		AccessDeniedException e = Assert.expectThrows(AccessDeniedException.class, () -> defaultModelService.delete(modelId));

		Mockito.verify(modelPermissionEvaluator, Mockito.times(1)).checkModelDeletePermission(modelHeaderEntity);

		Mockito.verifyNoInteractions(eventPublisher, modelHeaderJpaRepository);
		Mockito.verify(modelRepository, Mockito.times(1)).supports(modelHeaderEntity);
		Assert.assertEquals(e.getMessage(), AuthConstants.ACCESS_DENIED);
	}

	@Test void testLoadModel_shouldLoadSuccessfully() {
		GenericModel model = mockModel();
		String modelId = model.getHeader().getId();

		Mockito.when(genericModelReadRepository.readModel(modelId)).thenReturn(model);

		GenericModel result = defaultModelService.load(modelId);

		Mockito.verify(modelPermissionEvaluator, Mockito.times(1)).checkModelReadPermission(model);
		Mockito.verify(genericModelReadRepository, Mockito.times(1)).readModel(modelId);

		ArgumentCaptor<ModelAfterLoadEvent> afterLoadEventArgumentCaptor = ArgumentCaptor.forClass(ModelAfterLoadEvent.class);
		Mockito.verify(eventPublisher, Mockito.times(1)).publishEvent(afterLoadEventArgumentCaptor.capture());

		assertModel(afterLoadEventArgumentCaptor.getValue().getModel(), model);
		assertModel(result, model);
	}

	@Test(expectedExceptions = AccessDeniedException.class, expectedExceptionsMessageRegExp = "Access Denied")
	void testLoadModel_whenHasNoPermission() {
		GenericModel model = mockModel();
		String modelId = model.getHeader().getId();

		Mockito.when(genericModelReadRepository.readModel(modelId)).thenReturn(model);
		Mockito.doThrow(new AccessDeniedException(AuthConstants.ACCESS_DENIED))
			.when(modelPermissionEvaluator).checkModelReadPermission(model);

		defaultModelService.load(modelId);

		Mockito.verify(modelPermissionEvaluator, Mockito.times(1)).checkModelReadPermission(model);
		Mockito.verifyNoInteractions(eventPublisher);
	}

	@Test void testLoadModeList_shouldLoadSuccessfully() {
		GenericModel model1 = mockModel();
		GenericModel model2 = mockModel();
		String modelId1 = model1.getHeader().getId();
		String modelId2 = model2.getHeader().getId();

		Mockito.when(modelExistenceVerifier.existsVerified(modelId1)).thenReturn(true);
		Mockito.when(modelExistenceVerifier.existsVerified(modelId2)).thenReturn(true);
		Mockito.when(genericModelReadRepository.readModel(modelId1)).thenReturn(model1);
		Mockito.when(genericModelReadRepository.readModel(modelId2)).thenReturn(model2);
		Mockito.when(modelPermissionEvaluator.hasModelReadPermission(model1)).thenReturn(true);
		Mockito.when(modelPermissionEvaluator.hasModelReadPermission(model2)).thenReturn(true);

		List<GenericModel> result = defaultModelService.load(List.of(modelId1, modelId2))
			.stream()
			.toList();

		Mockito.verify(modelPermissionEvaluator, Mockito.times(2)).hasModelReadPermission(ArgumentMatchers.any(GenericModel.class));
		Mockito.verify(genericModelReadRepository, Mockito.times(2)).readModel(ArgumentMatchers.any());
		Mockito.verify(modelExistenceVerifier, Mockito.times(2)).existsVerified(ArgumentMatchers.any());

		ArgumentCaptor<ModelsAfterLoadEvent> afterLoadEventArgumentCaptor = ArgumentCaptor.forClass(ModelsAfterLoadEvent.class);
		Mockito.verify(eventPublisher, Mockito.times(1)).publishEvent(afterLoadEventArgumentCaptor.capture());
		List models = afterLoadEventArgumentCaptor.getValue().getModels().stream().toList();
		Assert.assertEquals(models.size(), 2);
		assertModel((Model) models.getFirst(), model1);
		assertModel((Model) models.get(1), model2);
		assertModel(result.getFirst(), model1);
		assertModel(result.get(1), model2);
	}

	@Test void testLoadModeList_hasNoPermission() {
		GenericModel model1 = mockModel();
		GenericModel model2 = mockModel();
		String modelId1 = model1.getHeader().getId();
		String modelId2 = model2.getHeader().getId();

		Mockito.when(modelExistenceVerifier.existsVerified(modelId1)).thenReturn(true);
		Mockito.when(genericModelReadRepository.readModel(modelId1)).thenReturn(model1);
		Mockito.when(modelPermissionEvaluator.hasModelReadPermission(model1)).thenThrow(
			new AccessDeniedException(AuthConstants.ACCESS_DENIED)
		);
		AccessDeniedException e = Assert.expectThrows(AccessDeniedException.class, () -> defaultModelService.load(List.of(modelId1, modelId2)));

		Mockito.verify(modelPermissionEvaluator, Mockito.times(1)).hasModelReadPermission(ArgumentMatchers.any(GenericModel.class));
		Mockito.verify(genericModelReadRepository, Mockito.times(1)).readModel(ArgumentMatchers.any());
		Mockito.verify(modelExistenceVerifier, Mockito.times(1)).existsVerified(ArgumentMatchers.any());
		Mockito.verifyNoInteractions(eventPublisher);
		Assert.assertEquals(e.getMessage(), AuthConstants.ACCESS_DENIED);
	}

	@Test(description = "Zero header-repository findById calls when updating a model")
	public void shouldNotReadHeaderFromRepositoryWhenUpdatingModel() throws HeaderParseException {
		String updatedModelContent = RandomStringUtils.randomAlphabetic(20);
		Header newHeader = makeTestModelHeader();
		GenericModel oldModel = new GenericModel();
		oldModel.setHeader(makeTestModelHeader(newHeader.getModelType()));

		GenericModel updatedModel = new GenericModel();
		updatedModel.setHeader(newHeader);

		Mockito.when(headerParser.parseJson(updatedModelContent)).thenReturn(newHeader);
		Mockito.when(genericModelReadRepository.readModel(newHeader.getId())).thenReturn(oldModel);
		Mockito.when(modelRepository.supports(newHeader)).thenReturn(true);
		Mockito.when(modelRepository.load(newHeader)).thenReturn(Optional.of(oldModel));
		Mockito.when(modelRepository.update(newHeader, updatedModelContent)).thenReturn(updatedModel);

		defaultModelService.update(updatedModelContent);

		Mockito.verify(modelHeaderJpaRepository, Mockito.never()).findById(ArgumentMatchers.anyString());
	}

	@Test(description = "Zero header-repository findById calls when deleting a model")
	public void shouldNotReadHeaderFromRepositoryWhenDeletingModel() {
		GenericModel model = mockModel();
		Header header = model.getHeader();
		String modelId = header.getId();

		Mockito.when(genericModelReadRepository.readModel(modelId)).thenReturn(model);
		Mockito.when(modelRepository.supports(header)).thenReturn(true);
		Mockito.when(modelRepository.load(header)).thenReturn(Optional.of(model));
		Mockito.when(modelRepository.delete(header)).thenReturn(true);

		defaultModelService.delete(modelId);

		Mockito.verify(modelHeaderJpaRepository, Mockito.never()).findById(ArgumentMatchers.anyString());
	}

	@Test(description = "Updating an unknown model throws NotFoundException with the model-not-found error key")
	public void shouldThrowModelNotFoundWhenUpdatingUnknownModel() throws HeaderParseException {
		String updatedModelContent = RandomStringUtils.randomAlphabetic(20);
		Header newHeader = makeTestModelHeader();

		Mockito.when(headerParser.parseJson(updatedModelContent)).thenReturn(newHeader);
		Mockito.when(genericModelReadRepository.readModel(newHeader.getId()))
			.thenThrow(new NotFoundException(ExceptionKeys.MODEL_NOT_FOUND_ERROR_KEY, "Model header not found"));

		Assert.expectThrows(NotFoundException.class, () -> defaultModelService.update(updatedModelContent));
	}

	@Test(description = "Updating a model whose content row is missing propagates the failure instead of reporting a misleading not-found error")
	public void shouldPropagateReadFailureWhenUpdatingModelWithMissingContent() throws HeaderParseException {
		String updatedModelContent = RandomStringUtils.randomAlphabetic(20);
		Header newHeader = makeTestModelHeader();

		Mockito.when(headerParser.parseJson(updatedModelContent)).thenReturn(newHeader);
		Mockito.when(genericModelReadRepository.readModel(newHeader.getId()))
			.thenThrow(new IllegalStateException("Model not found for existing header %s".formatted(newHeader.getId())));

		Assert.expectThrows(IllegalStateException.class, () -> defaultModelService.update(updatedModelContent));

		Mockito.verifyNoInteractions(eventPublisher, modelHeaderJpaRepository, modelRepository);
	}

	@Test(description = "Deleting an already-missing model still returns true")
	public void shouldReturnTrueWhenDeletingAlreadyMissingModel() {
		String modelId = RandomStringUtils.randomAlphabetic(10);
		Mockito.when(genericModelReadRepository.readModel(modelId))
			.thenThrow(new NotFoundException(ExceptionKeys.MODEL_NOT_FOUND_ERROR_KEY, "Model header not found"));

		boolean result = defaultModelService.delete(modelId);

		Assert.assertTrue(result);
	}

	@Test(description = "Deleting a model whose content row is missing propagates the failure instead of silently reporting success")
	public void shouldNotReturnTrueWhenDeletingModelWithMissingContent() {
		String modelId = RandomStringUtils.randomAlphabetic(10);
		Mockito.when(genericModelReadRepository.readModel(modelId))
			.thenThrow(new IllegalStateException("Model not found for existing header %s".formatted(modelId)));

		Assert.expectThrows(IllegalStateException.class, () -> defaultModelService.delete(modelId));

		Mockito.verifyNoInteractions(eventPublisher, modelHeaderJpaRepository, modelRepository);
	}

	@Test(description = "The write path does not mutate a header instance shared with the model read cache")
	public void shouldNotMutateCachedHeaderInstanceWhenUpdatingModel() throws HeaderParseException {
		String updatedModelContent = RandomStringUtils.randomAlphabetic(20);
		Header newHeader = makeTestModelHeader();
		GenericModel oldModel = new GenericModel();
		oldModel.setHeader(makeTestModelHeader(newHeader.getModelType()));
		Header cachedHeader = oldModel.getHeader();
		List<String> annotationsBeforeUpdate = cachedHeader.getAnnotations().stream().map(Object::toString).toList();

		GenericModel updatedModel = new GenericModel();
		updatedModel.setHeader(newHeader);

		Mockito.when(headerParser.parseJson(updatedModelContent)).thenReturn(newHeader);
		Mockito.when(genericModelReadRepository.readModel(newHeader.getId())).thenReturn(oldModel);
		Mockito.when(modelRepository.supports(newHeader)).thenReturn(true);
		Mockito.when(modelRepository.load(newHeader)).thenReturn(Optional.of(oldModel));
		Mockito.when(modelRepository.update(newHeader, updatedModelContent)).thenReturn(updatedModel);

		defaultModelService.update(updatedModelContent);

		List<String> annotationsAfterUpdate = cachedHeader.getAnnotations().stream().map(Object::toString).toList();
		Assert.assertEquals(annotationsAfterUpdate, annotationsBeforeUpdate);
	}

	@Test(description = "A model id that is not verified to exist is silently omitted from the result")
	public void shouldOmitModelWhenNegativeExistenceIsConfirmed() {
		String modelId = RandomStringUtils.randomAlphabetic(10);

		Mockito.when(modelExistenceVerifier.existsVerified(modelId)).thenReturn(false);

		Collection<GenericModel> result = defaultModelService.load(List.of(modelId));

		Assert.assertTrue(result.isEmpty());
		Mockito.verify(genericModelReadRepository, Mockito.never()).readModel(ArgumentMatchers.anyString());
	}

	@Test(description = "All headers are resolved through the model cache rather than a repository scan")
	public void shouldResolveHeadersFromModelCacheWhenFindingAllHeaders() {
		Header header1 = makeTestModelHeader();
		Header header2 = makeTestModelHeader();
		GenericModel model1 = mockModelWithHeader(header1);
		GenericModel model2 = mockModelWithHeader(header2);

		Mockito.when(modelIdsCache.allIds()).thenReturn(Set.of(header1.getId(), header2.getId()));
		Mockito.when(genericModelReadRepository.readModel(header1.getId())).thenReturn(model1);
		Mockito.when(genericModelReadRepository.readModel(header2.getId())).thenReturn(model2);
		Mockito.when(modelPermissionEvaluator.hasModelReadPermission(header1)).thenReturn(true);
		Mockito.when(modelPermissionEvaluator.hasModelReadPermission(header2)).thenReturn(true);

		Collection<Header> result = defaultModelService.findAllHeaders();

		Assert.assertEquals(Set.copyOf(result), Set.of(header1, header2));
		Mockito.verifyNoInteractions(modelHeaderJpaRepository);
	}

	@Test(description = "Headers for one model type are resolved through the model cache rather than a repository scan")
	public void shouldResolveHeadersFromModelCacheWhenFindingAllHeadersByType() {
		String modelType = RandomStringUtils.randomAlphabetic(10);
		Header header1 = makeTestModelHeader(modelType);
		Header header2 = makeTestModelHeader(modelType);
		GenericModel model1 = mockModelWithHeader(header1);
		GenericModel model2 = mockModelWithHeader(header2);

		Mockito.when(modelIdsCache.idsByType(modelType)).thenReturn(Set.of(header1.getId(), header2.getId()));
		Mockito.when(genericModelReadRepository.readModel(header1.getId())).thenReturn(model1);
		Mockito.when(genericModelReadRepository.readModel(header2.getId())).thenReturn(model2);
		Mockito.when(modelPermissionEvaluator.hasModelReadPermission(header1)).thenReturn(true);
		Mockito.when(modelPermissionEvaluator.hasModelReadPermission(header2)).thenReturn(true);

		List<Header> result = defaultModelService.findAllHeadersByType(modelType);

		Assert.assertEquals(Set.copyOf(result), Set.of(header1, header2));
		Mockito.verifyNoInteractions(modelHeaderJpaRepository);
	}

	@Test(description = "Headers without read permission are filtered out of the header listing")
	public void shouldFilterHeadersWithoutReadPermissionWhenFindingAllHeaders() {
		Header readableHeader = makeTestModelHeader();
		Header unreadableHeader = makeTestModelHeader();
		GenericModel readableModel = mockModelWithHeader(readableHeader);
		GenericModel unreadableModel = mockModelWithHeader(unreadableHeader);

		Mockito.when(modelIdsCache.allIds()).thenReturn(Set.of(readableHeader.getId(), unreadableHeader.getId()));
		Mockito.when(genericModelReadRepository.readModel(readableHeader.getId())).thenReturn(readableModel);
		Mockito.when(genericModelReadRepository.readModel(unreadableHeader.getId())).thenReturn(unreadableModel);
		Mockito.when(modelPermissionEvaluator.hasModelReadPermission(readableHeader)).thenReturn(true);
		Mockito.when(modelPermissionEvaluator.hasModelReadPermission(unreadableHeader)).thenReturn(false);

		Collection<Header> result = defaultModelService.findAllHeaders();

		Assert.assertEquals(result, List.of(readableHeader));
	}

	@Test(description = "An id that disappears during the header fan-out is skipped rather than failing the whole listing")
	public void shouldSkipIdWhenModelDisappearedDuringFanOut() {
		Header remainingHeader = makeTestModelHeader();
		GenericModel remainingModel = mockModelWithHeader(remainingHeader);
		String disappearedId = RandomStringUtils.randomAlphabetic(10);

		Mockito.when(modelIdsCache.allIds()).thenReturn(Set.of(remainingHeader.getId(), disappearedId));
		Mockito.when(genericModelReadRepository.readModel(remainingHeader.getId())).thenReturn(remainingModel);
		Mockito.when(genericModelReadRepository.readModel(disappearedId)).thenThrow(new NotFoundException(ExceptionKeys.MODEL_NOT_FOUND_ERROR_KEY, "gone"));
		Mockito.when(modelPermissionEvaluator.hasModelReadPermission(remainingHeader)).thenReturn(true);

		Collection<Header> result = defaultModelService.findAllHeaders();

		Assert.assertEquals(result, List.of(remainingHeader));
	}

	@Test(description = "A model that fails to read for a reason other than not-found is skipped rather than failing the whole listing")
	public void shouldSkipIdWhenModelFailsToReadDuringFanOut() {
		Header remainingHeader = makeTestModelHeader();
		GenericModel remainingModel = mockModelWithHeader(remainingHeader);
		String corruptedId = RandomStringUtils.randomAlphabetic(10);

		Mockito.when(modelIdsCache.allIds()).thenReturn(Set.of(remainingHeader.getId(), corruptedId));
		Mockito.when(genericModelReadRepository.readModel(remainingHeader.getId())).thenReturn(remainingModel);
		Mockito.when(genericModelReadRepository.readModel(corruptedId)).thenThrow(new IllegalStateException("Model not found for existing header"));
		Mockito.when(modelPermissionEvaluator.hasModelReadPermission(remainingHeader)).thenReturn(true);

		Collection<Header> result = defaultModelService.findAllHeaders();

		Assert.assertEquals(result, List.of(remainingHeader));
	}

	@Test(description = "Heterogeneity validation on save uses cached document model ids instead of a repository query")
	public void shouldValidateHeterogeneityFromCachedDocumentModelIdsWhenSavingHeader() throws HeaderParseException {
		String modelContent = RandomStringUtils.randomAlphabetic(20);
		Header header = makeTestModelHeader(DOCUMENT_MODEL_TYPE);
		Header existingDocumentHeader = makeTestModelHeader(DOCUMENT_MODEL_TYPE);
		GenericModel existingDocumentModel = mockModelWithHeader(existingDocumentHeader);
		GenericModel mockedModel = new GenericModel();
		mockedModel.setHeader(header);

		Mockito.when(headerParser.parseJson(modelContent)).thenReturn(header);
		Mockito.when(modelRepository.supports(header)).thenReturn(true);
		Mockito.when(modelRepository.save(ArgumentMatchers.eq(header), ArgumentMatchers.any())).thenReturn(mockedModel);
		Mockito.when(modelIdsCache.idsByType(DOCUMENT_MODEL_TYPE)).thenReturn(Set.of(existingDocumentHeader.getId()));
		Mockito.when(genericModelReadRepository.readModel(existingDocumentHeader.getId())).thenReturn(existingDocumentModel);

		defaultModelService.create(modelContent);

		Mockito.verify(modelIdsCache, Mockito.times(1)).idsByType(DOCUMENT_MODEL_TYPE);
		Mockito.verify(genericModelReadRepository, Mockito.times(1)).readModel(existingDocumentHeader.getId());
		Mockito.verify(modelHeaderJpaRepository, Mockito.times(1)).save(Mockito.any());
		Mockito.verifyNoMoreInteractions(modelHeaderJpaRepository);
	}

	@Test(description = "A heterogeneity loop spanning two models created earlier in the same bulk-import batch is "
		+ "still detected, because validation bypasses the (still stale) model ids cache while BulkModelOperationContext is disabled")
	public void shouldDetectHeterogeneityLoopAcrossBatchWhenBulkImportInProgress() throws HeaderParseException {
		String modelContent = RandomStringUtils.randomAlphabetic(20);
		Header earlierInBatchHeader = makeHeader("model1", List.of(), List.of());
		Header newHeader = makeHeader("model2", List.of("model1"), List.of("model1"));
		GenericModel earlierInBatchModel = mockModelWithHeader(earlierInBatchHeader);
		GenericModel mockedModel = new GenericModel();
		mockedModel.setHeader(newHeader);

		Mockito.when(headerParser.parseJson(modelContent)).thenReturn(newHeader);
		Mockito.when(modelRepository.supports(newHeader)).thenReturn(true);
		Mockito.when(modelRepository.save(ArgumentMatchers.eq(newHeader), ArgumentMatchers.any())).thenReturn(mockedModel);
		// The cache itself is never consulted while the bulk import is in progress -- see the
		// verification below -- so only the uncached accessor needs stubbing.
		Mockito.when(modelIdsCache.idsByTypeUncached(DOCUMENT_MODEL_TYPE)).thenReturn(Set.of(earlierInBatchHeader.getId()));
		Mockito.when(genericModelReadRepository.readModel(earlierInBatchHeader.getId())).thenReturn(earlierInBatchModel);

		BulkModelOperationContext.disable();
		InvalidInputException exception;
		try {
			exception = Assert.expectThrows(InvalidInputException.class, () -> defaultModelService.create(modelContent));
		} finally {
			BulkModelOperationContext.enable();
		}

		Assert.assertTrue(exception.getMessage().contains("Heterogeneity inheritance loop"), exception.getMessage());
		Mockito.verify(modelIdsCache, Mockito.times(1)).idsByTypeUncached(DOCUMENT_MODEL_TYPE);
		Mockito.verify(modelIdsCache, Mockito.never()).idsByType(ArgumentMatchers.any());
	}

	private static Header makeHeader(String id, Collection<String> subtypes, Collection<String> supertypes) {
		TestHeader header = new TestHeader();
		header.setId(id);
		header.setModelType(DOCUMENT_MODEL_TYPE);
		header.setLabels(Collections.emptyList());
		header.setAnnotations(new ArrayList<>(List.of(
			new TestAnnotation("roles", "admin"),
			new TestAnnotation(SUB_TYPES_ANNOTATION_KEY, String.join(",", subtypes)),
			new TestAnnotation(SUPER_TYPES_ANNOTATION_KEY, String.join(",", supertypes)))));
		return header;
	}

	private GenericModel mockModel() {
		Header header = makeTestModelHeader();
		GenericModel model = new GenericModel();
		model.setHeader(header);
		return model;
	}

	private GenericModel mockModelWithHeader(Header header) {
		GenericModel model = new GenericModel();
		model.setHeader(header);
		return model;
	}

	void assertModel(Model model1, Model model2) {
		Assert.assertEquals(model1, model2);
		Assert.assertEquals(model1.getHeader(), model2.getHeader());
		Assert.assertEquals(model1.getHeader().getId(), model2.getHeader().getId());
		Assert.assertEquals(model1.getHeader().getModelType(), model2.getHeader().getModelType());
	}
}
