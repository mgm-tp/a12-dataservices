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
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.apache.commons.lang3.StringUtils;

import com.mgmtp.a12.dataservices.common.exception.InvalidInputException;
import com.mgmtp.a12.dataservices.common.exception.UnexpectedException;
import com.mgmtp.a12.dataservices.constants.SmeWorkspaceConstants;
import com.mgmtp.a12.dataservices.exception.ExceptionKeys;
import com.mgmtp.a12.dataservices.utils.ResourceFileService;
import com.mgmtp.a12.dataservices.wcf.WorkspaceConverter;
import com.mgmtp.a12.dataservices.wcf.annotations.WcfConverter;
import com.mgmtp.a12.dataservices.wcf.domain.FileTuple;
import com.mgmtp.a12.dataservices.wcf.domain.Workspace;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import static com.mgmtp.a12.dataservices.constants.SmeWorkspaceConstants.FULL_ATTACHMENT_PATH;
import static com.mgmtp.a12.dataservices.constants.SmeWorkspaceConstants.FULL_DOCUMENT_PATH;
import static com.mgmtp.a12.dataservices.constants.SmeWorkspaceConstants.FULL_LINK_PATH;
import static com.mgmtp.a12.dataservices.constants.SmeWorkspaceConstants.FULL_META_PATH;
import static com.mgmtp.a12.dataservices.constants.SmeWorkspaceConstants.FULL_ROLE_PATH;
import static com.mgmtp.a12.dataservices.constants.SmeWorkspaceConstants.FULL_USER_PATH;

/**
 * Marks the workspace files owned by Data Services for import and writes the esource files,
 * fonts and static images, of the same archive to the configured resource directories.
 *
 * The resource files do not travel through the workspace consumer because they are not database content: they
 * are copied from the extracted archive directly to the filesystem. This write is not transactional. If a later
 * step of the same import fails, the copied files are not removed.
 */
@RequiredArgsConstructor @Slf4j
@WcfConverter(order = 0) public class DataServicesSmeWorkspaceConverter implements WorkspaceConverter {

	private final ResourceFileService resourceFileService;

	@Override public Workspace convert(Workspace workspace) {
		workspace.getFiles().entrySet().stream()
			.filter(f -> f.getValue().getOutputPath() == null)
			.filter(DataServicesSmeWorkspaceConverter::belongsToDataServices)
			.forEach(f -> f.getValue().setOutputPath(f.getKey()));

		String inputDir = workspace.getInputDir();
		if (StringUtils.isBlank(inputDir)) {
			log.debug("Workspace has no input directory, no resource file is imported");
			return workspace;
		}

		importResources(Path.of(inputDir));
		return workspace;
	}

	private static boolean belongsToDataServices(Map.Entry<String, FileTuple> f) {
		Path filename = Path.of(f.getKey());
		return Stream.of(FULL_USER_PATH, FULL_ROLE_PATH, FULL_META_PATH, FULL_LINK_PATH, FULL_DOCUMENT_PATH, FULL_ATTACHMENT_PATH)
			.anyMatch(filename::startsWith);
	}

	/**
	 * Copies every regular file found below `resources/fonts` and `resources/static-images` of the extracted
	 * workspace archive into the configured target directories, preserving relative sub-paths.
	 *
	 * A missing or empty source directory in the extracted archive is tolerated and produces no filesystem
	 * change. Any pre-existing target file that shares the relative name of an archived file is overwritten, and
	 * every other pre-existing target file is left untouched. The configured target directory is created on
	 * demand if it does not yet exist.
	 *
	 * Every resolved copy target is validated against the configured target directory before the first byte is
	 * written, so an archive entry cannot write outside the configured directory. A symbolic link found below a
	 * source resource directory is rejected outright, as a defense-in-depth guard against reading or writing
	 * outside the extracted archive tree.
	 *
	 * @param extractedWorkspaceRoot The root directory of the extracted SME Workspace archive
	 * @throws InvalidInputException if a configured target path is blank, is the filesystem root, escapes after
	 *      normalization, or if a resolved copy target escapes the configured target directory
	 */
	private void importResources(Path extractedWorkspaceRoot) {
		importResourceKind(extractedWorkspaceRoot, SmeWorkspaceConstants.FONTS_DIR, resourceFileService.fontsRoot());
		importResourceKind(extractedWorkspaceRoot, SmeWorkspaceConstants.STATIC_IMAGES_DIR, resourceFileService.staticImagesRoot());
	}

	private void importResourceKind(Path extractedWorkspaceRoot, String resourceDirectoryName, Path configuredRoot) {
		Path sourceDirectory = extractedWorkspaceRoot.resolve(SmeWorkspaceConstants.RESOURCES_DIR).resolve(resourceDirectoryName);
		if (!Files.isDirectory(sourceDirectory)) {
			log.debug("No {} resource directory found in the extracted workspace archive, nothing to import", resourceDirectoryName);
			return;
		}

		List<Path> sourceEntries;
		try (Stream<Path> paths = Files.walk(sourceDirectory)) {
			sourceEntries = paths.filter(path -> !path.equals(sourceDirectory)).toList();
		} catch (IOException e) {
			throw new UnexpectedException("Error walking resource directory " + resourceDirectoryName, e);
		}

		if (sourceEntries.isEmpty()) {
			log.debug("Resource directory {} in the extracted workspace archive is empty, nothing to import", resourceDirectoryName);
			return;
		}

		for (Path sourceEntry : sourceEntries) {
			importResourceEntry(sourceDirectory, sourceEntry, configuredRoot);
		}
	}

	private void importResourceEntry(Path sourceDirectory, Path sourceEntry, Path configuredRoot) {
		if (Files.isSymbolicLink(sourceEntry)) {
			log.warn("Rejected symbolic link found below a resource directory: {}", sourceEntry);
			throw new InvalidInputException(ExceptionKeys.SME_WORKSPACE_IMPORT_ERROR_KEY,
				"Symbolic link is not permitted below a resource directory: " + sourceEntry);
		}
		if (!Files.isRegularFile(sourceEntry)) {
			return;
		}

		Path relativePath = sourceDirectory.relativize(sourceEntry);
		Path resolvedTarget = configuredRoot.resolve(relativePath).normalize();
		if (!resolvedTarget.startsWith(configuredRoot)) {
			log.warn("Rejected resource import target escaping the configured directory: {}", resolvedTarget);
			throw new InvalidInputException(ExceptionKeys.SME_WORKSPACE_IMPORT_ERROR_KEY,
				"Resolved import target escapes the configured resource directory: " + resolvedTarget);
		}

		try {
			Files.createDirectories(resolvedTarget.getParent());
			Files.copy(sourceEntry, resolvedTarget, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			throw new UnexpectedException("Error importing resource file " + sourceEntry, e);
		}
	}
}
