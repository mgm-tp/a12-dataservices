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

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.time.StopWatch;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mgmtp.a12.dataservices.authorization.ModelPermissionEvaluator;
import com.mgmtp.a12.dataservices.common.exception.BaseException;
import com.mgmtp.a12.dataservices.common.exception.NotFoundException;
import com.mgmtp.a12.dataservices.common.exception.UnexpectedException;
import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;
import com.mgmtp.a12.dataservices.exception.ExceptionKeys;
import com.mgmtp.a12.dataservices.exception.IntegrityException;
import com.mgmtp.a12.dataservices.internal.DocumentationDiagram;
import com.mgmtp.a12.dataservices.model.GenericModel;
import com.mgmtp.a12.dataservices.model.ModelService;
import com.mgmtp.a12.dataservices.model.events.ModelAfterCreateEvent;
import com.mgmtp.a12.dataservices.model.events.ModelAfterDeleteEvent;
import com.mgmtp.a12.dataservices.model.events.ModelAfterLoadEvent;
import com.mgmtp.a12.dataservices.model.events.ModelAfterUpdateEvent;
import com.mgmtp.a12.dataservices.model.events.ModelBeforeCreateEvent;
import com.mgmtp.a12.dataservices.model.events.ModelBeforeDeleteEvent;
import com.mgmtp.a12.dataservices.model.events.ModelBeforeUpdateEvent;
import com.mgmtp.a12.dataservices.model.events.ModelsAfterLoadEvent;
import com.mgmtp.a12.dataservices.model.exception.SerializationException;
import com.mgmtp.a12.dataservices.model.persistence.GenericModelReadRepository;
import com.mgmtp.a12.dataservices.model.persistence.IModelRepository;
import com.mgmtp.a12.dataservices.model.persistence.internal.ModelExistenceVerifier;
import com.mgmtp.a12.dataservices.model.persistence.internal.jpa.entity.ModelHeaderEntity;
import com.mgmtp.a12.dataservices.model.persistence.internal.jpa.repository.ModelHeaderJpaRepository;
import com.mgmtp.a12.dataservices.query.indexing.internal.persistence.DocumentModelFieldsIndexer;
import com.mgmtp.a12.dataservices.utils.internal.ModelUtils;
import com.mgmtp.a12.model.header.Annotation;
import com.mgmtp.a12.model.header.Header;
import com.mgmtp.a12.model.header.HeaderParseException;
import com.mgmtp.a12.model.header.HeaderParser;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import static com.mgmtp.a12.dataservices.model.ModelConstants.DOCUMENT_MODEL_TYPE;
import static java.util.stream.Collectors.toList;

@DocumentationDiagram
@Slf4j
@RequiredArgsConstructor
@Service public class DefaultModelService implements ModelService {

	private final HeaderParser headerParser;
	private final ApplicationEventPublisher eventPublisher;
	private final List<IModelRepository> modelRepositories;
	private final ModelHeaderJpaRepository modelHeaderJpaRepository;
	private final GenericModelReadRepository genericModelReadRepository;
	private final ModelIdsCache modelIdsCache;
	private final ModelExistenceVerifier modelExistenceVerifier;
	private final ModelPermissionEvaluator<GenericModel> modelPermissionEvaluator;
	private final DataServicesCoreProperties dataServicesCoreProperties;
	private final DocumentModelFieldsIndexer documentModelFieldsIndexer;
	private final UniqueConstraintModelValidator uniqueConstraintModelValidator;

	@Transactional
	@Override public GenericModel create(@NonNull String modelContent) {
		StopWatch stopWatch = StopWatch.createStarted();
		Header header = parseHeader(modelContent);
		modelPermissionEvaluator.checkModelCreatePermission(header);
		ModelUtils.validateHeader(header, dataServicesCoreProperties.getAuthorization().getRoleBased().isEnabled());
		// We need to allow client projects to change model content and header structure with synchronous events
		GenericModel modelFromEvent = publishBeforeCreateEvent(GenericModel.of(header, modelContent));
		uniqueConstraintModelValidator.validateModel(modelFromEvent);
		Header headerFromEvent = modelFromEvent.getHeader();
		checkDataIntegrity(headerFromEvent);
		documentModelFieldsIndexer.indexDocumentModelFieldsOnCreate(modelFromEvent);
		GenericModel savedModel = getSupportingRepository(headerFromEvent)
			.save(headerFromEvent, modelFromEvent.getContent().getRawContent());
		checkAndSaveHeader(headerFromEvent, x -> true);
		eventPublisher.publishEvent(new ModelAfterCreateEvent(savedModel));
		log.debug("Model [{}] has been created in [{}] ms", header.getId(), stopWatch.getTime());
		return savedModel;
	}

	@Transactional
	@Override public GenericModel update(@NonNull String modelContent) {
		StopWatch stopWatch = StopWatch.createStarted();
		Header newHeader = parseHeader(modelContent);
		ModelUtils.validateHeader(newHeader, dataServicesCoreProperties.getAuthorization().getRoleBased().isEnabled());
		Header oldHeader = readHeaderStrict(newHeader.getId())
			.orElseThrow(() -> new NotFoundException(ExceptionKeys.MODEL_NOT_FOUND_ERROR_KEY,
			"Model header [%s] not found in the persistent store".formatted(newHeader.getId())));
		modelPermissionEvaluator.checkModelUpdatePermission(oldHeader);
		checkModelTypeIntegrity(newHeader, oldHeader);
		GenericModel oldModel = getSupportingRepository(newHeader)
			.load(newHeader)
			.orElseThrow(() -> {
				log.warn("Model [%s] cannot be updated because it does not exist".formatted(oldHeader.getId()));
				return new NotFoundException(ExceptionKeys.MODEL_NOT_FOUND_ERROR_KEY,
					"Model [%s] could not be loaded".formatted(oldHeader.getId()));
			});
		GenericModel model = publishBeforeUpdateEvent(modelContent, newHeader, oldModel);
		uniqueConstraintModelValidator.validateModel(model);
		Header headerFromEvent = model.getHeader();
		documentModelFieldsIndexer.indexDocumentModelFieldsOnUpdate(model);
		GenericModel updatedModel = getSupportingRepository(headerFromEvent)
			.update(headerFromEvent, model.getContent().getRawContent());
		checkAndSaveHeader(headerFromEvent, h -> !StringUtils.equals(oldHeader.getId(), h.getId()));
		eventPublisher.publishEvent(new ModelAfterUpdateEvent(oldModel, updatedModel));
		log.debug("Model [{}] has been updated in [{}] ms", newHeader.getId(), stopWatch.getTime());
		return updatedModel;
	}

	@Transactional
	@Override public boolean delete(@NonNull String modelId) {
		StopWatch stopWatch = StopWatch.createStarted();
		boolean result = readHeaderStrict(modelId)
			.flatMap(header -> getSupportingRepository(header).load(header))
			.map(model -> {
				modelPermissionEvaluator.checkModelDeletePermission(model.getHeader());
				return model;
			})
			.map(this::publishBeforeDeleteEvent)
			.map(this::deleteModelInternal)
			.orElse(true);
		log.debug("Model [{}] has been deleted in [{}] ms", modelId, stopWatch.getTime());
		return result;
	}

	private boolean deleteModelInternal(GenericModel model) {
		Header headerFromEvent = model.getHeader();
		documentModelFieldsIndexer.indexDocumentModelFieldsOnDelete(model);
		boolean result = getSupportingRepository(headerFromEvent)
			.delete(headerFromEvent);
		if (result) {
			modelHeaderJpaRepository.deleteById(headerFromEvent.getId());
			eventPublisher.publishEvent(new ModelAfterDeleteEvent(model));
		}
		return result;
	}

	@Transactional(readOnly = true)
	@Override public GenericModel load(@NonNull String modelId) {
		StopWatch stopWatch = StopWatch.createStarted();
		GenericModel model = genericModelReadRepository.readModel(modelId);
		modelPermissionEvaluator.checkModelReadPermission(model);
		log.debug("Model [{}] has been loaded in [{}] ms", modelId, stopWatch.getTime());
		eventPublisher.publishEvent(new ModelAfterLoadEvent<>(model));
		return model;
	}

	@Transactional(readOnly = true)
	@Override public Collection<GenericModel> load(@NonNull Collection<String> modelIds) {
		Collection<GenericModel> models = modelIds.stream()
			.filter(modelExistenceVerifier::existsVerified)
			.map(genericModelReadRepository::readModel)
			.filter(modelPermissionEvaluator::hasModelReadPermission)
			.toList();

		eventPublisher.publishEvent(new ModelsAfterLoadEvent<>(models));
		return models;
	}

	@Transactional(readOnly = true)
	@Override public List<Header> findAllHeadersByType(String type) {
		StopWatch stopWatch = StopWatch.createStarted();
		List<Header> headers = resolveReadableHeaders(modelIdsCache.idsByType(type));
		log.debug("All headers for model type [{}] has been loaded in [{}] ms", type, stopWatch.getTime());
		return headers;
	}

	@Transactional(readOnly = true)
	@Override public List<Header> findAllHeaders() {
		StopWatch stopWatch = StopWatch.createStarted();
		List<Header> headers = resolveReadableHeaders(modelIdsCache.allIds());
		log.debug("All headers has been loaded in [{}] ms", stopWatch.getTime());
		return headers;
	}

	@Transactional(readOnly = true)
	@Override public boolean exists(@NonNull Header header) {
		StopWatch stopWatch = StopWatch.createStarted();
		ModelUtils.validateHeader(header, dataServicesCoreProperties.getAuthorization().getRoleBased().isEnabled());
		boolean result = getSupportingRepository(header).exists(header);
		log.debug("Exists query for model [{}] has been executed in [{}] ms", header.getId(), stopWatch.getTime());
		return result;
	}

	@Override public IModelRepository getSupportingRepository(Header header) {
		return modelRepositories.stream()
			.filter(r -> r.supports(header))
			.findFirst()
			.orElseThrow(() -> new UnexpectedException(ExceptionKeys.NO_MODEL_REPOSITORY_FOUND, "There should be at least one IModelRepository available!"));
	}

	/**
	 * Reads a model's header, treating both a genuine not-found and any other read failure -- for
	 * example a corrupted or partially deleted stored model -- as an absent entry, so that a single
	 * broken model cannot fail a whole listing or heterogeneity check.
	 *
	 * Only used by `resolveReadableHeaders()` and `validateHeterogeneity()`. `update()` and
	 * `delete()` use {@link #readHeaderStrict(String)} instead, because for a write a read failure
	 * other than not-found must not be silently treated as absence.
	 *
	 * @param modelId the model id to read; never `null`.
	 * @return the header if the model was read successfully; empty otherwise.
	 */
	private Optional<Header> readHeaderQuietly(String modelId) {
		try {
			return readHeaderStrict(modelId);
		} catch (RuntimeException ex) {
			log.warn("Model [{}] could not be read and was skipped", modelId, ex);
			return Optional.empty();
		}
	}

	/**
	 * Reads a model's header for a write operation (`update()`/`delete()`), treating only a genuine
	 * not-found as an absent entry. Any other read failure -- for example a corrupted or partially
	 * deleted stored model -- propagates instead of being reported as a no-op success.
	 *
	 * @param modelId the model id to read; never `null`.
	 * @return the header if the model exists; empty if it does not.
	 */
	private Optional<Header> readHeaderStrict(String modelId) {
		try {
			return Optional.of(genericModelReadRepository.readModel(modelId).getHeader());
		} catch (NotFoundException ex) {
			return Optional.empty();
		}
	}

	/**
	 * Resolves the headers of the given model ids, applying the model read permission filter.
	 *
	 * An id that no longer resolves to a model -- for example because it was deleted concurrently
	 * with the fan-out -- is silently skipped rather than failing the whole listing.
	 *
	 * @param ids the model ids to resolve; never `null`.
	 * @return the readable headers for those ids that still exist; never `null`.
	 */
	private List<Header> resolveReadableHeaders(Set<String> ids) {
		return ids.stream()
			.map(this::readHeaderQuietly)
			.flatMap(Optional::stream)
			.filter(modelPermissionEvaluator::hasModelReadPermission)
			.toList();
	}

	private void checkAndSaveHeader(Header headerFromEvent, Predicate<Header> headerFilter) {
		fixAbstractness(headerFromEvent);
		validateHeterogeneity(headerFromEvent, headerFilter);
		modelHeaderJpaRepository.save(new ModelHeaderEntity(headerFromEvent));
	}

	private static void checkModelTypeIntegrity(Header newHeader, Header oldHeader) {
		if (!Objects.equals(oldHeader.getModelType(), newHeader.getModelType())) {
			throw new IntegrityException(ExceptionKeys.MODEL_MISMATCH_ERROR_KEY,
				"Changing of model type is not permitted for [%s]".formatted(oldHeader.getId()));
		}
	}

	private void checkDataIntegrity(Header headerFromEvent) {
		if (exists(headerFromEvent)) {
			log.warn("Model [{}] cannot be created because it already exists", headerFromEvent.getId());
			throw new IntegrityException(ExceptionKeys.MODEL_UNIQUENESS_ERROR_KEY,
				"Model entity with ID [%s] already exists.".formatted(headerFromEvent.getId()));
		}
	}

	private Header parseHeader(String modelContent) {
		try {
			return headerParser.parseJson(modelContent);
		} catch (HeaderParseException ex) {
			log.error("Model header deserialization failed");
			throw new SerializationException(ExceptionKeys.MODEL_DESERIALIZATION_ERROR_KEY,
					"Model validation failed. Model is not acceptable:%n:%s".formatted(modelContent), BaseException.MessagePriority.HIGH, ex)
				.withAnonymityMessage("Model is not acceptable.");
		}
	}

	private GenericModel publishBeforeCreateEvent(GenericModel modelToCreate) {
		ModelBeforeCreateEvent beforeEvent = new ModelBeforeCreateEvent(modelToCreate);
		eventPublisher.publishEvent(beforeEvent);
		return beforeEvent.getModel();
	}

	private GenericModel publishBeforeUpdateEvent(String modelContent, Header newHeader, GenericModel oldModel) {
		ModelBeforeUpdateEvent beforeEvent = new ModelBeforeUpdateEvent(oldModel, GenericModel.of(newHeader, modelContent));
		eventPublisher.publishEvent(beforeEvent);
		return beforeEvent.getModel();
	}

	private GenericModel publishBeforeDeleteEvent(GenericModel model) {
		ModelBeforeDeleteEvent beforeEvent = new ModelBeforeDeleteEvent(model);
		eventPublisher.publishEvent(beforeEvent);
		return beforeEvent.getModel();
	}

	private void fixAbstractness(Header header) {
		// TODO A12S-1770: Remove this tweak as soon as A12 ticket A12-12542 is resolved
		List<Annotation> annotations = header.getAnnotations();
		if (CollectionUtils.isEmpty(annotations)) {
			return;
		}
		annotations.replaceAll(a -> ("abstract".equals(a.getName()) && StringUtils.isBlank(a.getValue()))
			? new Annotation() {
			@Override
			public String getName() {
				return "abstract";
			}

			@Override
			public String getValue() {
				return "true";
			}
		}
			: a);
	}

	private void validateHeterogeneity(Header headerFromEvent, Predicate<Header> headerFilter) {
		Set<String> documentModelIds = BulkModelOperationContext.isCacheInvalidationEnabled()
			? modelIdsCache.idsByType(DOCUMENT_MODEL_TYPE)
			: modelIdsCache.idsByTypeUncached(DOCUMENT_MODEL_TYPE);
		List<Header> documentModelHeaders = documentModelIds.stream()
			.flatMap(id -> readHeaderQuietly(id).stream())
			.filter(headerFilter)
			.collect(toList());
		documentModelHeaders.add(headerFromEvent);
		ModelUtils.validateHeterogeneity(documentModelHeaders);
	}
}
