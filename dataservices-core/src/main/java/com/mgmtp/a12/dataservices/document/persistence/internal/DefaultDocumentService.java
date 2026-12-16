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
package com.mgmtp.a12.dataservices.document.persistence.internal;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.collections4.ListUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.time.StopWatch;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.mgmtp.a12.dataservices.authorization.DocumentPermissionEvaluator;
import com.mgmtp.a12.dataservices.authorization.ModelPermissionEvaluator;
import com.mgmtp.a12.dataservices.authorization.internal.UaaConnector;
import com.mgmtp.a12.dataservices.common.exception.InvalidInputException;
import com.mgmtp.a12.dataservices.common.exception.NotFoundException;
import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;
import com.mgmtp.a12.dataservices.document.DataServicesDocument;
import com.mgmtp.a12.dataservices.document.DeleteByModelsResult;
import com.mgmtp.a12.dataservices.document.DocumentPart;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.DocumentReport;
import com.mgmtp.a12.dataservices.document.DocumentService;
import com.mgmtp.a12.dataservices.document.DocumentValidationResult;
import com.mgmtp.a12.dataservices.document.events.DocumentAfterCreateEvent;
import com.mgmtp.a12.dataservices.document.events.DocumentAfterDeleteEvent;
import com.mgmtp.a12.dataservices.document.events.DocumentAfterLoadEvent;
import com.mgmtp.a12.dataservices.document.events.DocumentAfterUpdateEvent;
import com.mgmtp.a12.dataservices.document.events.DocumentBeforeCreateEvent;
import com.mgmtp.a12.dataservices.document.events.DocumentBeforeDeleteEvent;
import com.mgmtp.a12.dataservices.document.events.DocumentBeforeIndexEvent;
import com.mgmtp.a12.dataservices.document.events.DocumentBeforeUpdateEvent;
import com.mgmtp.a12.dataservices.document.events.DocumentsAfterDeleteEvent;
import com.mgmtp.a12.dataservices.document.events.DocumentsBeforeDeleteEvent;
import com.mgmtp.a12.dataservices.document.events.internal.DocumentAfterRepositoryCreateEvent;
import com.mgmtp.a12.dataservices.document.events.internal.DocumentAfterRepositoryDeleteEvent;
import com.mgmtp.a12.dataservices.document.events.internal.DocumentAfterRepositoryUpdateEvent;
import com.mgmtp.a12.dataservices.document.exception.DocumentValidationException;
import com.mgmtp.a12.dataservices.document.internal.DefaultDataServicesDocumentFactory;
import com.mgmtp.a12.dataservices.document.internal.DocumentValidationResultMapper;
import com.mgmtp.a12.dataservices.document.internal.MetadataUtils;
import com.mgmtp.a12.dataservices.document.internal.attachment.AttachmentSupport;
import com.mgmtp.a12.dataservices.document.internal.kernel.KernelDocumentService;
import com.mgmtp.a12.dataservices.document.persistence.DocumentComputationStrategy;
import com.mgmtp.a12.dataservices.document.persistence.DocumentValidationStrategy;
import com.mgmtp.a12.dataservices.document.persistence.IDocumentRepository;
import com.mgmtp.a12.dataservices.document.uniqueconstraint.internal.UniquenessCriteriaServiceDispatcher;
import com.mgmtp.a12.dataservices.exception.ExceptionCodes;
import com.mgmtp.a12.dataservices.exception.ExceptionKeys;
import com.mgmtp.a12.dataservices.internal.DocumentationDiagram;
import com.mgmtp.a12.dataservices.model.ModelConstants;
import com.mgmtp.a12.dataservices.model.internal.ModelFieldIdCache;
import com.mgmtp.a12.dataservices.model.metadata.DocumentMetadataConstants;
import com.mgmtp.a12.dataservices.model.persistence.IModelLoader;
import com.mgmtp.a12.dataservices.model.persistence.internal.jpa.repository.ModelHeaderJpaRepository;
import com.mgmtp.a12.dataservices.query.DocumentTreeResult;
import com.mgmtp.a12.dataservices.query.QueryPage;
import com.mgmtp.a12.dataservices.query.QueryService;
import com.mgmtp.a12.dataservices.query.indexing.internal.DocumentSearchIndexBehaviour;
import com.mgmtp.a12.dataservices.query.indexing.internal.persistence.repository.jsonb.DocumentSearchJpaRepository;
import com.mgmtp.a12.dataservices.query.indexing.internal.persistence.repository.searchtable.DocumentFieldsJpaRepository;
import com.mgmtp.a12.dataservices.utils.internal.DocumentModelUtils;
import com.mgmtp.a12.dataservices.utils.internal.DocumentUtils;
import com.mgmtp.a12.dataservices.utils.internal.GenericUtils;
import com.mgmtp.a12.dataservices.utils.internal.GroupValueConverter;
import com.mgmtp.a12.dataservices.utils.internal.KernelUtils;
import com.mgmtp.a12.kernel.md.document.apiV2.DocumentPointer;
import com.mgmtp.a12.kernel.md.document.apiV2.immutable.DocumentV2;
import com.mgmtp.a12.kernel.md.document.apiV2.immutable.GroupInstanceV2;
import com.mgmtp.a12.kernel.md.document.apiV2.services.IDocumentV2Serializer;
import com.mgmtp.a12.kernel.md.facade.DocumentModelServiceFactory;
import com.mgmtp.a12.kernel.md.model.api.IDocumentModel;
import com.mgmtp.a12.kernel.md.model.api.IGroup;
import com.mgmtp.a12.kernel.md.model.api.services.IDocumentModelResolver;
import com.mgmtp.a12.kernel.md.model.api.services.IDocumentModelSearchService;
import com.mgmtp.a12.kernel.md.rt.api.IDocumentValidationResult;
import com.mgmtp.a12.model.header.Header;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import static com.mgmtp.a12.dataservices.exception.ExceptionKeys.DOCUMENT_ABSTRACT_MODEL_ERROR_KEY;
import static com.mgmtp.a12.dataservices.exception.ExceptionKeys.DOCUMENT_NOT_FOUND_ERROR_KEY;

/**
 * Default implementation for all documents
 */
@DocumentationDiagram
@Slf4j
@RequiredArgsConstructor
@Component public class DefaultDocumentService implements DocumentService {

	private final ApplicationEventPublisher eventPublisher;
	private final Optional<AttachmentHandler> attachmentHandler;
	private final Optional<AttachmentSupport> attachmentSupport;
	private final List<IDocumentRepository> documentRepositories;
	private final DocumentFieldsJpaRepository documentFieldsJpaRepository;
	private final ModelHeaderJpaRepository modelHeaderJpaRepository;
	private final DocumentPermissionEvaluator documentPermissionEvaluator;
	private final ModelPermissionEvaluator<IDocumentModel> modelPermissionEvaluator;
	private final DocumentModelUtils documentModelUtils;
	private final KernelDocumentService kernelDocumentService;
	private final DocumentUtils documentUtils;
	private final DataServicesCoreProperties dataServicesCoreProperties;
	private final MetadataUtils metadataUtils;
	private final DefaultDataServicesDocumentFactory dataServicesDocumentFactory;
	private final DocumentModelServiceFactory documentModelServiceFactory;
	private final IModelLoader<IDocumentModel> documentModelLoader;
	private final Optional<DocumentSearchIndexBehaviour> indexBehavior;
	private final ModelFieldIdCache modelFieldIdCache;
	private final DocumentSearchJpaRepository documentSearchJpaRepository;
	private final QueryService queryService;
	private final IDocumentV2Serializer documentV2Serializer;
	private final IDocumentModelResolver documentModelResolver;
	private final UniquenessCriteriaServiceDispatcher uniquenessCriteriaServiceDispatcher;

	/** Used by the save paths that do not expose the reports of a save to the caller. */
	private static final Consumer<DocumentReport> DISCARD_REPORTS = report -> { };

	private static final String REPOSITORY_NOT_FOUND = "No Document Repository found for model [%s]";

	/** Maximum quantity of document references that one delete statement binds. PostgreSQL permits 65535 parameters per statement. */
	private static final int DELETE_STATEMENT_BATCH_SIZE = 1000;

	/**
	 * @event {@link DocumentBeforeCreateEvent}
	 * @event {@link DocumentAfterCreateEvent}
	 */
	@Override
	@Transactional
	public DataServicesDocument create(@NonNull DocumentV2 document, Locale locale) {
		return create(document, locale, DocumentValidationStrategy.DEFAULT_CONFIGURATION, DocumentComputationStrategy.DEFAULT_CONFIGURATION);
	}

	/**
	 * @event {@link DocumentBeforeCreateEvent}
	 * @event {@link DocumentAfterCreateEvent}
	 */
	@Override
	@Transactional
	public DataServicesDocument create(@NonNull DocumentV2 document, Locale locale,
		@NonNull Consumer<DocumentReport> reportConsumer) {
		return createInternal(document, locale, DocumentValidationStrategy.DEFAULT_CONFIGURATION,
			DocumentComputationStrategy.DEFAULT_CONFIGURATION, reportConsumer);
	}

	/**
	 * @event {@link DocumentBeforeCreateEvent}
	 * @event {@link DocumentAfterCreateEvent}
	 */
	@Override
	@Transactional
	public DataServicesDocument create(@NonNull DocumentV2 document, Locale locale,
		@NonNull DocumentValidationStrategy validationStrategy, @NonNull DocumentComputationStrategy computationStrategy) {
		return createInternal(document, locale, validationStrategy, computationStrategy, DISCARD_REPORTS);
	}

	private DataServicesDocument createInternal(DocumentV2 document, Locale locale,
		DocumentValidationStrategy validationStrategy, DocumentComputationStrategy computationStrategy,
		Consumer<DocumentReport> reportConsumer) {
		documentPermissionEvaluator.checkDocumentCreatePermission(document);

		StopWatch stopWatch = StopWatch.createStarted();
		IDocumentRepository documentRepository = getDocumentRepository(document);

		DocumentReference documentReference = documentUtils.generateDocRef(document);
		document = metadataUtils.createDocumentMetadata(document, documentReference, UaaConnector.getCurrentUserName(), Instant.now(), null);
		DataServicesDocument documentToCreate = documentBeforeCreate(document);

		DocumentV2 computedDocument =
			computeAndValidateDocument(documentToCreate.getKernelDocument(), locale, validationStrategy, computationStrategy, reportConsumer);
		DataServicesDocument updatedDataServiceDocument = dataServicesDocumentFactory.newDataServicesDocument(computedDocument);
		uniquenessCriteriaServiceDispatcher.insert(computedDocument, updatedDataServiceDocument.getMetadata().getDocRef(), locale);
		documentRepository.create(updatedDataServiceDocument);
		indexFields(updatedDataServiceDocument);
		eventPublisher.publishEvent(new DocumentAfterRepositoryCreateEvent(updatedDataServiceDocument));
		syncAttachments(null, updatedDataServiceDocument);

		eventPublisher.publishEvent(new DocumentAfterCreateEvent(updatedDataServiceDocument));
		log.debug("Document [{}] has been created in [{}] ms", updatedDataServiceDocument.getMetadata().getDocRef(), stopWatch.getDuration());
		return updatedDataServiceDocument;
	}

	/**
	 * @event {@link DocumentBeforeUpdateEvent}
	 * @event {@link DocumentAfterUpdateEvent}
	 */
	@Override
	@Transactional
	public DataServicesDocument update(@NonNull DocumentReference documentReference, @NonNull DocumentV2 document, Locale locale) {
		return update(documentReference, document, locale, DocumentValidationStrategy.DEFAULT_CONFIGURATION, DocumentComputationStrategy.DEFAULT_CONFIGURATION);
	}

	/**
	 * @event {@link DocumentBeforeUpdateEvent}
	 * @event {@link DocumentAfterUpdateEvent}
	 */
	@Override
	@Transactional
	public DataServicesDocument update(@NonNull DocumentReference documentReference, @NonNull DocumentV2 newDocument, Locale locale,
		@NonNull Consumer<DocumentReport> reportConsumer) {
		return updateInternal(documentReference, newDocument, locale, DocumentValidationStrategy.DEFAULT_CONFIGURATION,
			DocumentComputationStrategy.DEFAULT_CONFIGURATION, reportConsumer);
	}

	/**
	 * @event {@link DocumentBeforeUpdateEvent}
	 * @event {@link DocumentAfterUpdateEvent}
	 */
	@Override
	@Transactional
	public DataServicesDocument update(@NonNull DocumentReference documentReference, @NonNull DocumentV2 newDocument, Locale locale,
		@NonNull DocumentValidationStrategy validationStrategy, @NonNull DocumentComputationStrategy computationStrategy) {
		return updateInternal(documentReference, newDocument, locale, validationStrategy, computationStrategy, DISCARD_REPORTS);
	}

	private DataServicesDocument updateInternal(DocumentReference documentReference, DocumentV2 newDocument, Locale locale,
		DocumentValidationStrategy validationStrategy, DocumentComputationStrategy computationStrategy,
		Consumer<DocumentReport> reportConsumer) {
		IDocumentRepository documentRepository = getDocumentRepository(newDocument);
		DataServicesDocument oldDocument = documentRepository.findByDocumentReference(documentReference)
			.orElseThrow(() -> {
				log.warn("Document [{}] not found", documentReference);
				return new NotFoundException(DOCUMENT_NOT_FOUND_ERROR_KEY, "Document [%s] not found".formatted(documentReference));
			});

		documentPermissionEvaluator.checkDocumentUpdatePermission(oldDocument.getKernelDocument(), newDocument, documentReference);
		return update(oldDocument, newDocument, documentRepository, locale, validationStrategy, computationStrategy, reportConsumer);
	}

	/**
	 * @event {@link DocumentBeforeUpdateEvent}
	 * @event {@link DocumentAfterUpdateEvent}
	 */
	@Override
	@Transactional
	public DataServicesDocument update(@NonNull DocumentReference documentReference, @NonNull List<DocumentPart> documentParts, Locale locale) {
		return update(documentReference, documentParts, locale, DocumentValidationStrategy.DEFAULT_CONFIGURATION,
			DocumentComputationStrategy.DEFAULT_CONFIGURATION);
	}

	/**
	 * @event {@link DocumentBeforeUpdateEvent}
	 * @event {@link DocumentAfterUpdateEvent}
	 */
	@Override
	@Transactional
	public DataServicesDocument update(@NonNull DocumentReference documentReference, @NonNull List<DocumentPart> documentParts, Locale locale,
		@NonNull Consumer<DocumentReport> reportConsumer) {
		return updateInternal(documentReference, documentParts, locale, DocumentValidationStrategy.DEFAULT_CONFIGURATION,
			DocumentComputationStrategy.DEFAULT_CONFIGURATION, reportConsumer);
	}

	/**
	 * @event {@link DocumentBeforeUpdateEvent}
	 * @event {@link DocumentAfterUpdateEvent}
	 */
	@Override
	@Transactional
	public DataServicesDocument update(@NonNull DocumentReference documentReference, @NonNull List<DocumentPart> documentParts, Locale locale,
		@NonNull DocumentValidationStrategy validationStrategy, @NonNull DocumentComputationStrategy computationStrategy) {
		return updateInternal(documentReference, documentParts, locale, validationStrategy, computationStrategy, DISCARD_REPORTS);
	}

	private DataServicesDocument updateInternal(DocumentReference documentReference, List<DocumentPart> documentParts, Locale locale,
		DocumentValidationStrategy validationStrategy, DocumentComputationStrategy computationStrategy,
		Consumer<DocumentReport> reportConsumer) {
		DataServicesDocument oldDocument = findByDocumentReference(documentReference)
			.orElseThrow(() -> new NotFoundException("Partial modify document failed, document not found for [docRef = %s]".formatted(documentReference)));
		DocumentV2 kernelDocument = oldDocument.getKernelDocument();
		DocumentV2 updatedDocV2 = kernelDocument.withGroup(
			DocumentMetadataConstants.DOCUMENT_METADATA_GROUP_PATH, kernelDocument.group(DocumentMetadataConstants.DOCUMENT_METADATA_GROUP_PATH)
		);

		IDocumentModel documentModel = documentModelLoader.loadModel(kernelDocument.getDocumentModelId());
		IDocumentModelSearchService modelSearchService = documentModelServiceFactory.createDocumentModelSearchService(documentModel);

		Map<String, Boolean> isGroupPathMap = new HashMap<>();
		for (DocumentPart documentPart : documentParts) {
			if (isGroupPath(isGroupPathMap, modelSearchService, documentPart.getPath())) {
				validateForGroup(documentPart);
				updatedDocV2 = modifyDocumentWithGroup(updatedDocV2, documentPart, documentModel, modelSearchService);
			} else {
				validateForField(documentPart);
				updatedDocV2 = modifyDocumentWithField(updatedDocV2, documentPart);
			}
		}
		documentPermissionEvaluator.checkDocumentPartialUpdatePermission(oldDocument.getKernelDocument(), updatedDocV2, documentReference);
		return update(oldDocument, updatedDocV2, getDocumentRepository(kernelDocument), locale, validationStrategy, computationStrategy,
			reportConsumer);
	}

	private DataServicesDocument update(DataServicesDocument oldDocument, DocumentV2 newDocument, IDocumentRepository documentRepository,
		Locale locale, DocumentValidationStrategy validationStrategy, DocumentComputationStrategy computationStrategy,
		Consumer<DocumentReport> reportConsumer) {
		StopWatch stopWatch = StopWatch.createStarted();
		DocumentV2 updatedKernelDocument = metadataUtils.updateDocumentMetadata(
			oldDocument.getKernelDocument(),
			newDocument,
			UaaConnector.getCurrentUserName(),
			Instant.now()
		);
		DocumentV2 computedDocument = computeAndValidateDocument(
			documentBeforeUpdate(oldDocument, updatedKernelDocument).getKernelDocument(),
			locale,
			validationStrategy,
			computationStrategy,
			reportConsumer
		);
		DataServicesDocument updatedDocument = dataServicesDocumentFactory.newDataServicesDocument(computedDocument);
		uniquenessCriteriaServiceDispatcher.update(computedDocument, updatedDocument.getMetadata().getDocRef(), locale);
		indexBehavior.ifPresent(behavior -> behavior.dropDocumentFields(oldDocument));
		documentRepository.update(updatedDocument);
		indexFields(updatedDocument);
		eventPublisher.publishEvent(new DocumentAfterRepositoryUpdateEvent(oldDocument, updatedDocument));
		syncAttachments(oldDocument, updatedDocument);

		eventPublisher.publishEvent(new DocumentAfterUpdateEvent(oldDocument.getMetadata().getDocRef(), oldDocument, updatedDocument));
		log.debug("Document [{}] has been updated in [{}] ms", oldDocument.getMetadata().getDocRef(), stopWatch.getDuration());
		return updatedDocument;
	}

	/**
	 * @event {@link DocumentBeforeDeleteEvent}
	 * @event {@link DocumentAfterDeleteEvent}
	 */
	@Override
	@Transactional
	public void delete(@NonNull DocumentReference documentReference) {
		StopWatch stopWatch = StopWatch.createStarted();
		modelPermissionEvaluator.checkModelReadPermission(documentReference.getDocumentModelName());
		Optional<DataServicesDocument> dataServicesDocumentOpt = findByDocumentReference(documentReference);

		dataServicesDocumentOpt.ifPresent(dataServicesDocument -> {
			documentPermissionEvaluator.checkDocumentDeletePermission(dataServicesDocument);
			documentBeforeDelete(dataServicesDocument);
			indexBehavior.ifPresent(behavior -> {
				behavior.dropDocumentSearch(dataServicesDocument);
				behavior.dropDocumentFields(dataServicesDocument);
			});
			getDocumentRepository(dataServicesDocument.getKernelDocument()).delete(documentReference);
			uniquenessCriteriaServiceDispatcher.deleteByDocRef(documentReference);

			eventPublisher.publishEvent(new DocumentAfterRepositoryDeleteEvent(dataServicesDocument));
			attachmentHandler.ifPresent(handler -> handler.deleteAttachmentsForDocument(dataServicesDocument.getKernelDocument(), documentReference));

			eventPublisher.publishEvent(new DocumentAfterDeleteEvent(dataServicesDocument));
			log.debug("Document [{}] has been deleted in [{}] ms", documentReference, stopWatch.getTime());
		});
	}

	/**
	 * @event {@link DocumentsBeforeDeleteEvent}
	 * @event {@link DocumentsAfterDeleteEvent}
	 */
	@Override
	@Transactional
	public void deleteAll(@NonNull Collection<DocumentReference> documentReferences) {
		StopWatch stopWatch = StopWatch.createStarted();
		checkModelReadAndDocumentMultiDeletePermission(documentReferences);

		// Modifiable copy so that listeners can add or remove document references regardless of the caller's collection.
		DocumentsBeforeDeleteEvent beforeDeleteEvent = new DocumentsBeforeDeleteEvent(new ArrayList<>(documentReferences));
		eventPublisher.publishEvent(beforeDeleteEvent);

		// Listeners may have added or removed document references; the resulting collection is deleted as is.
		Collection<DocumentReference> documentReferencesToDelete = beforeDeleteEvent.getDocumentReferences();

		// Each statement binds one parameter per document reference, so each model list is divided to stay below the database limit.
		Map<String, List<List<DocumentReference>>> docRefBatchesByModel = documentReferencesToDelete.stream()
			.collect(Collectors.groupingBy(DocumentReference::getDocumentModelName, LinkedHashMap::new,
				Collectors.collectingAndThen(Collectors.toList(), modelDocRefs -> ListUtils.partition(modelDocRefs, DELETE_STATEMENT_BATCH_SIZE))));

		// The index data, the documents and the attachments do not depend on each other, so one batch deletes all three.
		docRefBatchesByModel
			.forEach((modelName, docRefBatches) -> docRefBatches
				.forEach(docRefBatch -> {
					if (indexBehavior.isPresent()) {
						List<String> docRefStringBatch = docRefBatch.stream().map(DocumentReference::toString).toList();
						documentFieldsJpaRepository.deleteDocumentFieldEntitiesByDocRefIn(docRefStringBatch);
						documentSearchJpaRepository.deleteDocumentSearchEntitiesByDocRefIn(docRefStringBatch);
					}
					getDocumentRepository(modelName).deleteAll(modelName, docRefBatch);
					uniquenessCriteriaServiceDispatcher.deleteByDocRefs(modelName, docRefBatch);
					attachmentHandler.ifPresent(ah -> ah.deleteAttachmentsForDocuments(docRefBatch));
				}));

		eventPublisher.publishEvent(new DocumentsAfterDeleteEvent(documentReferencesToDelete));

		if (log.isDebugEnabled()) {
			log.debug("Documents [{}] have been deleted in [{}] ms",
				documentReferencesToDelete.stream().map(DocumentReference::toString).toList(),
				stopWatch.getTime(TimeUnit.MILLISECONDS));
		}
	}

	/**
	 * Deletes every document of the given document models, together with the data that depends on each document.
	 * The method resolves no model hierarchy. A document model that the caller does not name keeps its documents.
	 *
	 * @param documentModelNames the names of the document models to clear; must not be null and must not be empty.
	 * @return the deleted document references for each named document model; never null.
	 * @event {@link DocumentsBeforeDeleteEvent}
	 * @event {@link DocumentsAfterDeleteEvent}
	 */
	@Transactional
	@Override public DeleteByModelsResult deleteAllByModels(@NonNull Collection<String> documentModelNames) {
		StopWatch stopWatch = StopWatch.createStarted();
		List<String> modelNames = documentModelNames.stream().distinct().toList();
		validateDeleteByModelsInput(modelNames);

		List<Header> modelHeaders = modelHeaderJpaRepository.findAllByIdIn(modelNames);
		validateDocumentModelsExist(modelNames, modelHeaders);

		// The checks run before the first query, so that a named model without a document is also covered.
		modelHeaders.forEach(modelPermissionEvaluator::checkModelReadPermission);
		documentPermissionEvaluator.checkDocumentMultiDeletePermission(modelHeaders);

		Map<String, List<DocumentReference>> docRefsByModel = modelNames.stream()
			.collect(Collectors.toMap(Function.identity(), this::findAllDocRefsForModel, (first, second) -> first, LinkedHashMap::new));

		deleteAll(docRefsByModel.values().stream().flatMap(List::stream).toList());

		log.debug("Documents of models [{}] have been deleted in [{}] ms", String.join(",", modelNames),
			stopWatch.getTime(TimeUnit.MILLISECONDS));
		return new DeleteByModelsResult(docRefsByModel);
	}

	private List<DocumentReference> findAllDocRefsForModel(String modelName) {
		return documentRepositories.stream()
			.flatMap(repository -> repository.findAllDocRefsForModel(modelName).stream())
			.toList();
	}

	private void validateDeleteByModelsInput(List<String> modelNames) {
		if (modelNames.isEmpty() || modelNames.stream().anyMatch(StringUtils::isBlank)) {
			throw new InvalidInputException(ExceptionCodes.RPC_ERROR_EXCEPTION_CODE, ExceptionKeys.INVALID_INPUT_ERROR_KEY,
				"The list of document model names must contain at least one name, and no name must be blank");
		}

		List<String> modelsWithDisabledCascade = dataServicesCoreProperties.getDocuments().getDelete().getCascadeLinks().getDisabledForModels();
		if (modelsWithDisabledCascade != null) {
			List<String> refusedModelNames = modelNames.stream()
				.filter(modelName -> GenericUtils.matchOrAll(modelName, modelsWithDisabledCascade))
				.toList();
			if (!refusedModelNames.isEmpty()) {
				throw new InvalidInputException(ExceptionCodes.RPC_ERROR_EXCEPTION_CODE, ExceptionKeys.INVALID_INPUT_ERROR_KEY,
					"Documents of the models [%s] cannot be deleted because cascade delete of links is disabled for them".formatted(
						String.join(", ", refusedModelNames)));
			}
		}
	}

	/**
	 * Verifies that each requested model name belongs to a model of type `document`.
	 *
	 * @param inputModelNames the requested model names
	 * @param foundModelHeaders the headers of the models that the model repository returned
	 * @throws NotFoundException if at least one requested name has no document model
	 */
	private void validateDocumentModelsExist(List<String> inputModelNames, List<Header> foundModelHeaders) {
		Set<String> fondDocumentModelIds = foundModelHeaders.stream()
			.filter(header -> ModelConstants.DOCUMENT_MODEL_TYPE.equals(header.getModelType()))
			.map(Header::getId)
			.collect(Collectors.toSet());

		Collection<String> unknownModelNames = CollectionUtils.removeAll(inputModelNames, fondDocumentModelIds);
		if (!unknownModelNames.isEmpty()) {
			throw new NotFoundException(ExceptionKeys.MODEL_NOT_FOUND_ERROR_KEY,
				"No document model found for [%s]".formatted(String.join(", ", unknownModelNames)));
		}
	}

	/**
	 * @event {@link DocumentAfterLoadEvent}
	 */
	@Override
	public Optional<DataServicesDocument> load(@NonNull DocumentReference documentReference) {
		StopWatch stopWatch = StopWatch.createStarted();

		// The query only proves existence and access, the content is read from the repository.
		QueryPage<DocumentTreeResult> result = queryService.query(DocumentUtils.buildQueryLoadDocRefOnly(documentReference), null);
		if (result.getContent().isEmpty()) {
			return Optional.empty();
		}

		Optional<DataServicesDocument> dataServicesDocument = findByDocumentReference(documentReference);

		dataServicesDocument.ifPresent(d -> {
			eventPublisher.publishEvent(new DocumentAfterLoadEvent(documentReference, d.getKernelDocument()));
			log.debug("Document [{}] has been loaded in {} ms", documentReference, stopWatch.getTime());
		});
		return dataServicesDocument;
	}

	/**
	 * Method returns a paged list of associated document references for the input document model.
	 * Please note that this method is unsecure.
	 *
	 * @param modelId identifier of the model
	 * @param pageable the page to be retrieved
	 * @return list of document references
	 */
	public List<DocumentReference> loadForModel(String modelId, Pageable pageable) {
		StopWatch stopWatch = StopWatch.createStarted();
		List<DocumentReference> documentReferences = documentRepositories.stream()
			.map(dr -> dr.findAllDocRefsForModel(modelId, pageable))
			.flatMap(Collection::stream)
			.toList();
		log.debug("Document for model [{}] loaded in [{}] ms", modelId, stopWatch.getTime());
		return documentReferences;
	}

	/**
	 * Method to get a document by document reference
	 * Please note that method is unsecure.
	 *
	 * @param documentReference document reference
	 * @return optional with the document
	 */
	public Optional<DataServicesDocument> findByDocumentReference(DocumentReference documentReference) {
		StopWatch stopWatch = StopWatch.createStarted();
		Optional<DataServicesDocument> dataServicesDocument = documentRepositories.stream()
			.map(dr -> dr.findByDocumentReference(documentReference))
			.flatMap(Optional::stream)
			.findAny();

		log.debug("Document loaded for reference [{}] in [{}] ms", documentReference, stopWatch.getTime());
		return dataServicesDocument;
	}

	private void indexFields(DataServicesDocument documentToCreate) {
		indexBehavior.ifPresent(behavior -> {
			DataServicesDocument afterPublishedDocument = publishDocumentBeforeIndexEvent(documentToCreate);
			IDocumentModel documentModel = documentModelLoader.loadModel(afterPublishedDocument.getMetadata().getDocumentModelReference());
			IDocumentModelSearchService documentModelSearchService = documentModelServiceFactory.createDocumentModelSearchService(documentModel);
			behavior.saveDocumentFields(afterPublishedDocument, documentModelSearchService, this::getIdOfTheFieldType);
		});
	}

	private DataServicesDocument publishDocumentBeforeIndexEvent(DataServicesDocument toIndex) {
		DocumentBeforeIndexEvent documentsBeforeIndexEvent = new DocumentBeforeIndexEvent(toIndex);
		eventPublisher.publishEvent(documentsBeforeIndexEvent);
		return documentsBeforeIndexEvent.getDataServicesDocument();
	}

	private long getIdOfTheFieldType(String m, String f) {
		return modelFieldIdCache.getFieldIds(m).get(f);
	}

	private boolean isGroupPath(Map<String, Boolean> isGroupPathMap, IDocumentModelSearchService modelSearchService, String path) {
		if (!isGroupPathMap.containsKey(path)) {
			isGroupPathMap.put(path, isGroupPath(modelSearchService, path));
		}
		return isGroupPathMap.get(path);

	}

	/**
	 * Determines whether the given part path addresses a group (rather than a field) in the document model.
	 * Returns `false` when no model search service is available, preserving the field-modification fallback.
	 */
	private static boolean isGroupPath(IDocumentModelSearchService modelSearchService, String path) {
		try {
			return modelSearchService != null
				&& modelSearchService.getByPath(path)
				.filter(IGroup.class::isInstance)
				.isPresent();
		} catch (Exception e) {
			throw new InvalidInputException(
				ExceptionKeys.MODIFY_DOCUMENT_INVALID_DOCUMENT_PART_ERROR_KEY,
				"Invalid documentPart for partial modify document",
				e
			);
		}
	}

	/**
	 * For fields, no wildcards are allowed in `DocumentPart.getRepetitions()`.
	 */
	private void validateForField(DocumentPart part) {
		// No wildcards are allowed for field operations
		if (KernelUtils.hasAnyWildcard(part.getRepetitions())) {
			throw new InvalidInputException(
				ExceptionKeys.MODIFY_DOCUMENT_INVALID_DOCUMENT_PART_ERROR_KEY,
				"Wildcard repetition index is not supported for a field at path: " + part.getPath()
			);
		}
	}

	/**
	 * For groups, in `DocumentPart.getRepetitions()`
	 * - no intermediate wildcard are allowed
	 * - a wildcard at the end is allowed only if `DocumentPart.getValue()` is not equal to `null`.
	 */

	private void validateForGroup(DocumentPart part) {
		int[] repetitions = part.getRepetitions();

		// For groups, wildcard `0` is allowed only at the end of the repetitions array
		if (KernelUtils.hasIntermediateWildcard(repetitions)) {
			throw new InvalidInputException(
				ExceptionKeys.MODIFY_DOCUMENT_INVALID_DOCUMENT_PART_ERROR_KEY,
				"Intermediate wildcard repetition index is not supported"
			);
		}

		if (part.getValue() == null) {
			// Removal by wildcard is not allowed
			if (KernelUtils.isLastRepetitionWildcard(repetitions)) {
				throw new InvalidInputException(
					ExceptionKeys.MODIFY_DOCUMENT_INVALID_DOCUMENT_PART_ERROR_KEY,
					"Cannot append a null value: wildcard repetition requires a non-null group value"
				);
			}
		}

	}

	/**
	 * Modifies the document when the part path addresses a group: replaces or inserts the group for concrete
	 * repetitions, or appends a new repetition when the trailing repetition index is the wildcard `0`.
	 * A group accepts a wildcard only at the last repetition index.
	 */
	private DocumentV2 modifyDocumentWithGroup(DocumentV2 document, DocumentPart part, IDocumentModel documentModel,
		IDocumentModelSearchService modelSearchService) {
		try {
			if (part.getValue() == null) {
				// Remove the group from the document
				return removeGroupFromDocument(document, part);
			}
			int[] repetitions = part.getRepetitions();
			GroupValueConverter groupValueConverter = new GroupValueConverter(documentV2Serializer, documentModelLoader);
			if (KernelUtils.isLastRepetitionWildcard(repetitions)) {
				// We want to append to a repeatable group
				boolean repeatable = modelSearchService.getByPath(part.getPath())
					.filter(IGroup.class::isInstance)
					.map(IGroup.class::cast)
					.map(g -> g.getRepeatability() > 1)
					.orElse(false);
				if (!repeatable) {
					throw new InvalidInputException(
						ExceptionKeys.MODIFY_DOCUMENT_INVALID_DOCUMENT_PART_ERROR_KEY,
						"Cannot append to a non-repeatable group at path: " + part.getPath()
					);
				}
				// Append the group at the end of a repeatable group list
				GroupInstanceV2 groupInstance = groupValueConverter.toGroupInstance(documentModel, part.getPath(), part.getValue());
				DocumentPointer pointer = KernelUtils.pointerPreservingWildcard(part.getPath(), repetitions);
				return document.withGroupRepetitionAppended(pointer, groupInstance);
			} else {
				// Update an existing group or add a new one if it does not exist
				GroupInstanceV2 groupInstance = groupValueConverter.toGroupInstance(documentModel, part.getPath(), part.getValue());
				DocumentPointer pointer = KernelUtils.fromPathAndRepetitions(part.getPath(),repetitions != null ? repetitions : new int[0]);
				return document.withGroup(pointer, groupInstance);
			}
		} catch (InvalidInputException e) {
			throw e;
		} catch (Exception e) {
			throw new InvalidInputException(
				ExceptionKeys.MODIFY_DOCUMENT_INVALID_DOCUMENT_PART_ERROR_KEY,
				"Invalid documentPart for partial modify document",
				e
			);
		}
	}

	/**
	 * Modifies the document when the part path addresses a field: sets the field value, or removes it when the
	 * value is null. A field does not accept any wildcard repetition index.
	 */
	private DocumentV2 modifyDocumentWithField(DocumentV2 document, DocumentPart part) {
		try {
			if (part.getValue() == null) {
				// value null means deletion
				return removeFieldFromDocument(document, part);
			} else {
				// update the field value or add the field if it does not exist
				return document.withFieldValue(
					KernelUtils.fromPathAndRepetitions(part.getPath(), part.getRepetitions()),
					documentUtils.transformToV2Value(document.getDocumentModelId(), part.getPath(), part.getValue())
				);
			}
		} catch (InvalidInputException e) {
			throw e;
		} catch (Exception e) {
			throw new InvalidInputException(
				ExceptionKeys.MODIFY_DOCUMENT_INVALID_DOCUMENT_PART_ERROR_KEY,
				"Invalid documentPart for partial modify document",
				e
			);
		}
	}

	/**
	 * Removes the group addressed by the part from the document, returning the document unchanged when no group
	 * is present at that pointer.
	 */
	private static DocumentV2 removeGroupFromDocument(DocumentV2 document, DocumentPart part) {
		DocumentPointer pointer = KernelUtils.fromPathAndRepetitions(part.getPath(), part.getRepetitions());
		if (document.group(pointer) != null) {
			return document.withGroupRemoved(pointer);
		}
		return document;
	}

	/**
	 * Removes the field addressed by the part from the document by setting its value to null, returning the
	 * document unchanged when no field is present at that pointer.
	 */
	private static DocumentV2 removeFieldFromDocument(DocumentV2 document, DocumentPart part) {
		DocumentPointer pointer = KernelUtils.fromPathAndRepetitions(part.getPath(), part.getRepetitions());
		if (document.field(pointer) != null) {
			return document.withFieldValue(pointer, null);
		}
		return document;
	}

	private void documentBeforeDelete(DataServicesDocument deletedDocument) {
		DocumentReference documentReference = deletedDocument.getMetadata().getDocRef();
		eventPublisher.publishEvent(new DocumentBeforeDeleteEvent(documentReference, deletedDocument.getKernelDocument()));
	}

	private DataServicesDocument documentBeforeCreate(DocumentV2 document) {
		DocumentBeforeCreateEvent documentBeforeCreateEvent = new DocumentBeforeCreateEvent(document);
		eventPublisher.publishEvent(documentBeforeCreateEvent);
		return dataServicesDocumentFactory.newDataServicesDocument(documentBeforeCreateEvent.getCreatedDocument());
	}

	private DataServicesDocument documentBeforeUpdate(DataServicesDocument existingDocument, DocumentV2 updatedDocument) {

		DocumentBeforeUpdateEvent documentBeforeUpdateEvent =
			new DocumentBeforeUpdateEvent(existingDocument.getMetadata().getDocRef(), updatedDocument, existingDocument.getKernelDocument());
		eventPublisher.publishEvent(documentBeforeUpdateEvent);

		return dataServicesDocumentFactory.newDataServicesDocument(documentBeforeUpdateEvent.getUpdatedDocument());
	}

	/**
	 * Computes and validates the given document, handing every validation result that did not prevent the save to the
	 * report consumer.
	 *
	 * @param document the document to compute and validate; must not be null.
	 * @param locale the locale used for computation and validation; may be null.
	 * @param validationStrategy the validation strategy to apply; must not be null.
	 * @param computationStrategy the computation strategy to apply; must not be null.
	 * @param reportConsumer receives the warning and info validation results; must not be null.
	 * @return the computed document; never null.
	 * @throws DocumentValidationException if validation produced at least one error.
	 */
	private DocumentV2 computeAndValidateDocument(DocumentV2 document, Locale locale, DocumentValidationStrategy validationStrategy,
		DocumentComputationStrategy computationStrategy, Consumer<DocumentReport> reportConsumer) {
		String modelName = document.getDocumentModelId();
		Header header = documentModelLoader.loadModel(modelName).getHeader();
		modelPermissionEvaluator.checkModelReadPermission(header);

		if (documentModelUtils.isAbstract(header)) {
			log.warn("Document creation failed as associated document model [{}] is defined as abstract", header);
			throw new InvalidInputException(DOCUMENT_ABSTRACT_MODEL_ERROR_KEY, "Document model [%s] is defined as Abstract".formatted(header.getId()));
		}

		document = switch (computationStrategy) {
			case FULL_COMPUTATION -> kernelDocumentService.compute(document, locale);
			case NO_COMPUTATION -> document;
			case DEFAULT_CONFIGURATION -> kernelDocumentService.computeDocument(document, locale);
		};

		Optional<IDocumentValidationResult> documentValidationResult = switch (validationStrategy) {
			case FULL_VALIDATION -> Optional.ofNullable(kernelDocumentService.validateFull(document, locale));
			case PARTIAL_VALIDATION -> Optional.ofNullable(kernelDocumentService.validatePartially(document, locale));
			case NO_VALIDATION -> Optional.empty();
			case DEFAULT_CONFIGURATION -> kernelDocumentService.validateDocument(document, locale);
		};
		documentValidationResult.ifPresent(validationResult -> {
			List<DocumentValidationResult> mappedResults = DocumentValidationResultMapper.toDocumentValidationResults(validationResult, modelName);
			if (!validationResult.noErrorOccurred()) {
				throw new DocumentValidationException(mappedResults,
					"Document is not valid:%n%s".formatted(validationResult.getMessages())).withAnonymityMessage("Validation of document failed.");
			}
			mappedResults.forEach(reportConsumer);
		});
		return document;
	}

	private void syncAttachments(DataServicesDocument oldDocument, DataServicesDocument dataServicesDocument) {
		if (attachmentHandler.isEmpty()) {
			return;
		}
		// Resolve the (potentially cached) model search service once and reuse it when collecting attachment ids from both documents.
		Optional<IDocumentModelSearchService> documentModelSearchService =
			documentModelResolver.getDocumentModelSearchService(dataServicesDocument.getKernelDocument().getDocumentModelId());
		attachmentHandler.get().synchronizeAttachments(
			collectAttachmentIds(dataServicesDocument, documentModelSearchService),
			collectAttachmentIds(oldDocument, documentModelSearchService),
			dataServicesDocument.getMetadata().getDocRef());
	}

	private Set<String> collectAttachmentIds(DataServicesDocument document, Optional<IDocumentModelSearchService> documentModelSearchService) {
		if (document == null || attachmentSupport.isEmpty() || documentModelSearchService.isEmpty()) {
			return Collections.emptySet();
		}
		return new HashSet<>(attachmentSupport.get().collectAttachmentIDs(document.getKernelDocument(), documentModelSearchService.get()));
	}

	private void checkModelReadAndDocumentMultiDeletePermission(Collection<DocumentReference> documentReferences) {
		Collection<String> modelNames = documentReferences.stream().map(DocumentReference::getDocumentModelName).collect(Collectors.toSet());
		List<Header> modelHeaders = modelHeaderJpaRepository.findAllByIdIn(modelNames);
		modelHeaders.forEach(modelPermissionEvaluator::checkModelReadPermission);

		documentPermissionEvaluator.checkDocumentMultiDeletePermission(modelHeaders);
	}

	private IDocumentRepository getDocumentRepository(DocumentV2 document) {
		return documentRepositories.stream()
			.filter(repository -> repository.supports(document))
			.findFirst()
		.orElseThrow(() -> {
			log.error(REPOSITORY_NOT_FOUND.formatted(document.getDocumentModelId()));
			return new NotFoundException(ExceptionKeys.NO_MODEL_REPOSITORY_FOUND, REPOSITORY_NOT_FOUND.formatted(document.getDocumentModelId()));
		});
	}

	private IDocumentRepository getDocumentRepository(String modelId) {
		return documentRepositories.stream()
			.filter(repository -> repository.supports(modelId, Optional.empty()))
			.findFirst()
		.orElseThrow(() -> {
			log.error(REPOSITORY_NOT_FOUND.formatted(modelId));
			return new NotFoundException(ExceptionKeys.NO_MODEL_REPOSITORY_FOUND, REPOSITORY_NOT_FOUND.formatted(modelId));
		});
	}
}
