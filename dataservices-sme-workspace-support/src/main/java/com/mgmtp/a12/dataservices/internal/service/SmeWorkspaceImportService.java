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
package com.mgmtp.a12.dataservices.internal.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream;
import org.apache.commons.io.FileUtils;
import org.apache.commons.lang3.time.StopWatch;
import org.jetbrains.annotations.Nullable;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mgmtp.a12.dataservices.attachment.internal.jpa.entity.AttachmentHeaderEntity;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.repository.AttachmentAnnotationJpaRepository;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.repository.AttachmentHeaderJpaRepository;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.repository.AttachmentReferenceJpaRepository;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.repository.DirtyAttachmentJpaRepository;
import com.mgmtp.a12.dataservices.common.exception.InvalidInputException;
import com.mgmtp.a12.dataservices.common.exception.UnexpectedException;
import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;
import com.mgmtp.a12.dataservices.document.persistence.internal.DocumentJpaRepository;
import com.mgmtp.a12.dataservices.document.persistence.internal.DocumentUniqueConstraintJpaRepository;
import com.mgmtp.a12.dataservices.exception.ExceptionKeys;
import com.mgmtp.a12.dataservices.internal.service.exporter.AttachmentExporter;
import com.mgmtp.a12.dataservices.internal.service.exporter.DocumentExporter;
import com.mgmtp.a12.dataservices.internal.service.exporter.LinkExporter;
import com.mgmtp.a12.dataservices.internal.service.exporter.MetadataExporter;
import com.mgmtp.a12.dataservices.internal.service.exporter.ModelExporter;
import com.mgmtp.a12.dataservices.internal.service.exporter.ResourceExporter;
import com.mgmtp.a12.dataservices.internal.service.exporter.RoleExporter;
import com.mgmtp.a12.dataservices.internal.service.exporter.UserExporter;
import com.mgmtp.a12.dataservices.model.internal.ModelCacheManager;
import com.mgmtp.a12.dataservices.model.persistence.internal.jpa.repository.ModelHeaderJpaRepository;
import com.mgmtp.a12.dataservices.model.persistence.internal.jpa.repository.ModelJpaRepository;
import com.mgmtp.a12.dataservices.query.indexing.QueryIndexManager;
import com.mgmtp.a12.dataservices.query.indexing.internal.persistence.repository.ModelFieldsJpaRepository;
import com.mgmtp.a12.dataservices.relationship.persistence.internal.jpa.repository.RelationshipLinkJpaRepository;
import com.mgmtp.a12.dataservices.relationship.persistence.internal.jpa.repository.RelationshipRoleJpaRepository;
import com.mgmtp.a12.dataservices.utils.ResourceFileService;
import com.mgmtp.a12.dataservices.wcf.WorkspaceConversionService;
import com.mgmtp.a12.uaa.authentication.backend.BackendAuthenticationService;

import jakarta.persistence.PersistenceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@RequiredArgsConstructor @Slf4j
@Service public class SmeWorkspaceImportService {

	private final BackendAuthenticationService backendAuthenticationService;
	private final DataServicesCoreProperties dataServicesCoreProperties;
	private final ResourceFileService resourceFileService;
	private final CacheManager cacheManager;
	private final ModelCacheManager modelCacheManager;
	private final RelationshipLinkJpaRepository relationshipLinkJpaRepository;
	private final RelationshipRoleJpaRepository relationshipRoleJpaRepository;
	private final DocumentJpaRepository documentJpaRepository;
	private final DocumentUniqueConstraintJpaRepository documentUniqueConstraintJpaRepository;
	private final QueryIndexManager queryIndexManager;
	private final ModelHeaderJpaRepository modelHeaderJpaRepository;
	private final ModelJpaRepository modelJpaRepository;
	private final ModelFieldsJpaRepository modelFieldsJpaRepository;
	private final AttachmentHeaderJpaRepository attachmentHeaderJpaRepository;
	private final AttachmentReferenceJpaRepository attachmentReferenceJpaRepository;
	private final AttachmentAnnotationJpaRepository attachmentAnnotationJpaRepository;
	private final DirtyAttachmentJpaRepository dirtyAttachmentJpaRepository;
	private final jakarta.persistence.EntityManager entityManager;
	private final WorkspaceConversionService workspaceConversionService;

	// Exporters
	private final MetadataExporter metadataExporter;
	private final UserExporter userExporter;
	private final RoleExporter roleExporter;
	private final ModelExporter modelExporter;
	private final DocumentExporter documentExporter;
	private final AttachmentExporter attachmentExporter;
	private final LinkExporter linkExporter;
	private final ResourceExporter resourceExporter;

	/**
	 * Imports data from the provided InputStream, which is expected to be a GZIP-compressed TAR archive. This operation is performed with backend authentication.
	 *
	 * The archive may contain a complete workspace or only a subset of it. Models contained in the archive are always
	 * created or fully overwritten, independently of any configuration; models that are absent from the archive are
	 * left untouched, which makes a model-only archive a partial model sync.
	 *
	 * The target database must be empty before importing documents, links or attachments. Importing those into a
	 * non-empty database produces undefined results because link rank values from the archive are restored as-is and
	 * may conflict with existing rank values in the database. A model-only archive is not subject to this restriction.
	 *
	 * If a Document Id from the archive is already in use, the import fails with an {@link InvalidInputException}. Then the transaction rolls back.
	 *
	 * Besides the database import, every regular file found below `resources/fonts` and `resources/static-images` in the archive is copied into the
	 * correspondingly configured resource directory by {@link DataServicesSmeWorkspaceConverter}, preserving relative sub-paths. This filesystem
	 * write is not transactional and is not rolled back if a later step of the same import fails.
	 *
	 * @param inputStream The InputStream containing the GZIP-compressed TAR archive.
	 * @throws IOException If an I/O error occurs during the import process.
	 */
	@Transactional
	public void importData(InputStream inputStream) throws IOException {
		StopWatch sw = StopWatch.createStarted();
		Path tempDirectory = Files.createTempDirectory("ds_upload_workspace_");
		try {
			backendAuthenticationService.executeWithBackendAuthentication(
				dataServicesCoreProperties.getAuthorization().getBackendJob().getPrincipal().getUsername(),
				() -> {
					processImport(inputStream, tempDirectory);
					entityManager.flush();
					log.debug("SME Workspace imported in {}", sw.formatTime());
					return true;
				});
		} catch (DataIntegrityViolationException | PersistenceException e) {
			// entityManager.flush() is a raw JPA call, not a Spring Data repository method, so Spring's
			// exception translation doesn't apply here: Hibernate wraps constraint violations as
			// PersistenceException rather than the Spring-translated DataIntegrityViolationException.
			log.debug("SME Workspace import failed due to database constraint violation: {}", e.getMessage(), e);
			throw new InvalidInputException(ExceptionKeys.SME_WORKSPACE_IMPORT_ERROR_KEY, "Cannot import workspace data. The target database must be empty before importing.");
		} finally {
			FileUtils.deleteDirectory(tempDirectory.toFile());
		}
	}

	private void processImport(InputStream inputStream, Path tempDirectory) {

		Path inputPath = tempDirectory.resolve("in");
		Path outputPath = tempDirectory.resolve("out");

		TarHelper.extract(inputStream, inputPath);

		workspaceConversionService.process(inputPath, outputPath);

		try {
			FileUtils.deleteDirectory(inputPath.toFile());
		} catch (IOException ignored) {
			log.warn("could not delete directory {}", inputPath);
		}
	}

	/**
	 * Exports all data, including metadata, documents, attachments, links, and users,
	 * to the provided TAR archive output stream.
	 *
	 * The export also includes every regular file of the configured resource directories, fonts and static images, under `resources/fonts` and
	 * `resources/static-images` in the archive, preserving relative sub-paths. A configured directory that does not exist or is empty contributes no entries.
	 * This step only reads from the configured directories - it performs no filesystem write or delete, so there is no rollback concern for export itself.
	 *
	 * @param outputStream The OutputStream to which the TAR archive will be written.
	 * @param includeModels `true` if the exported data should include model definitions; `false` otherwise.
	 */
	@Transactional(readOnly = true)
	public void exportAllData(OutputStream outputStream, boolean includeModels) {
		handleResult(backendAuthenticationService.executeWithBackendAuthentication(
			dataServicesCoreProperties.getAuthorization().getBackendJob().getPrincipal().getUsername(),
			() -> exportAllDataInternal(outputStream, includeModels)));
	}

	/**
	 * Deletes all data, including relationships, documents, attachments, and models,
	 * and clears relevant caches. This operation is performed with backend authentication.
	 *
	 * The content of both configured resource directories, fonts and static images, is also deleted, while the configured root directories
	 * themselves are kept. This filesystem deletion is not transactional and is not rolled back if a later step of the same operation fails.
	 */
	@Transactional
	public void deleteAllData() {
		backendAuthenticationService.executeWithBackendAuthentication(
			dataServicesCoreProperties.getAuthorization().getBackendJob().getPrincipal().getUsername(),
			() -> {
				deleteRelationships();
				deleteDocuments();
				deleteAttachments();
				deleteModels();
				clearCaches();
				clearResources();
				entityManager.flush();
				return true;
			});
	}

	private static void handleResult(RuntimeException result) {
		if (result != null) {
			log.error(result.getMessage(), result);
			throw result;
		}
	}

	@Nullable private RuntimeException exportAllDataInternal(OutputStream outputStream, boolean includeModels) {
		try (GzipCompressorOutputStream gzOut = new GzipCompressorOutputStream(outputStream);
			TarArchiveOutputStream tars = new TarArchiveOutputStream(gzOut)) {

			StopWatch sw = StopWatch.createStarted();
			List<AttachmentHeaderEntity> attachmentHeaderEntities = attachmentHeaderJpaRepository.findAll();

			metadataExporter.doExport(tars, attachmentHeaderEntities);
			if (includeModels) {
				modelExporter.doExport(tars);
			}
			documentExporter.doExport(tars);
			attachmentExporter.doExport(tars, attachmentHeaderEntities);
			linkExporter.doExport(tars);
			roleExporter.doExport(tars);
			userExporter.doExport(tars);
			resourceExporter.doExport(tars);

			log.debug("SME Workspace exported in {}", sw.formatTime());

			tars.finish();
			gzOut.finish();

			return null;
		} catch (RuntimeException e) {
			return e;
		} catch (Exception e) {
			return new UnexpectedException(e).withAnonymityMessage("Export data failed.");
		}
	}

	private void clearCaches() {
		cacheManager.getCacheNames().stream()
			.map(cacheManager::getCache)
			.filter(Objects::nonNull)
			.forEach(Cache::clear);
		modelCacheManager.invalidateDocumentModelSearchServiceCache();
	}

	private void deleteModels() {
		modelFieldsJpaRepository.deleteAllInBatch();
		modelHeaderJpaRepository.deleteAllInBatch();
		modelJpaRepository.deleteAllInBatch();
	}

	private void deleteAttachments() {
		attachmentReferenceJpaRepository.deleteAllInBatch();
		attachmentAnnotationJpaRepository.deleteAllInBatch();
		dirtyAttachmentJpaRepository.deleteAllInBatch();
		attachmentHeaderJpaRepository.deleteAllInBatch();
	}

	private void deleteDocuments() {
		documentUniqueConstraintJpaRepository.deleteAllInBatch();
		queryIndexManager.cleanIndex();
		documentJpaRepository.deleteAllInBatch();
	}

	private void deleteRelationships() {
		relationshipRoleJpaRepository.deleteAllInBatch();
		relationshipLinkJpaRepository.deleteAllInBatch();
	}

	/**
	 * Deletes the content of both configured resource directories, keeping the directories themselves.
	 *
	 * The configured root directory of each resource kind is intentionally never deleted or re-created, only its content, so that permissions or
	 * ownership set up on a mounted volume for the root directory survive a clear operation. A configured directory that does not exist is tolerated
	 * and produces no filesystem change.
	 *
	 * @throws InvalidInputException if a configured path is blank, is the filesystem root, or escapes after normalization
	 */
	private void clearResources() {
		clearResourceDirectory(resourceFileService.fontsRoot());
		clearResourceDirectory(resourceFileService.staticImagesRoot());
	}

	private void clearResourceDirectory(Path directory) {
		if (!Files.isDirectory(directory)) {
			log.debug("Resource directory {} does not exist, nothing to clear", directory);
			return;
		}

		try {
			FileUtils.cleanDirectory(directory.toFile());
		} catch (IOException e) {
			throw new UnexpectedException("Error clearing resource directory " + directory, e);
		}
	}
}
