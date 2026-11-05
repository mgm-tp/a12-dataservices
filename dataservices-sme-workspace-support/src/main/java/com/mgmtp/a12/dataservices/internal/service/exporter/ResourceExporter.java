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
package com.mgmtp.a12.dataservices.internal.service.exporter;

import java.nio.file.Path;
import java.util.List;

import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.springframework.stereotype.Component;

import com.mgmtp.a12.dataservices.common.exception.InvalidInputException;
import com.mgmtp.a12.dataservices.constants.SmeWorkspaceConstants;
import com.mgmtp.a12.dataservices.utils.ResourceFileService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Exports the static resource files, fonts and static images, to the TAR archive.
 *
 * Each regular file of the configured resource directories is written under `resources/fonts` or
 * `resources/static-images`, preserving relative sub-paths. A configured directory that does not exist, or
 * exists but is empty, contributes no entries and is not treated as an error.
 */
@RequiredArgsConstructor @Slf4j
@Component public class ResourceExporter extends AbstractTarExporter<Void> {

	private final ResourceFileService resourceFileService;

	@Override protected void exportLogic(TarArchiveOutputStream tarStream, Void unused) {
		exportResourceKind(tarStream, SmeWorkspaceConstants.FONTS_DIR, resourceFileService.fontsRoot(),
			resourceFileService.loadAllFonts(), SmeWorkspaceConstants.FULL_FONTS_PATH);
		exportResourceKind(tarStream, SmeWorkspaceConstants.STATIC_IMAGES_DIR, resourceFileService.staticImagesRoot(),
			resourceFileService.loadAllStaticImages(), SmeWorkspaceConstants.FULL_STATIC_IMAGES_PATH);
	}

	/**
	 * Writes every regular file of a single configured resource directory to the TAR archive.
	 *
	 * @param tarStream The TAR archive output stream
	 * @param resourceDirectoryName The name of the resource kind, used for logging
	 * @param sourceDirectory The validated, configured source directory on disk
	 * @param sourceFiles The files found below the source directory
	 * @param tarBasePath The base path of this resource kind within the TAR archive
	 * @throws InvalidInputException if the configured path is blank, is the filesystem root, or escapes after
	 *      normalization
	 */
	private void exportResourceKind(TarArchiveOutputStream tarStream, String resourceDirectoryName, Path sourceDirectory, List<Path> sourceFiles,
		Path tarBasePath) {
		if (sourceFiles.isEmpty()) {
			log.info("Resource directory {} does not exist or is empty, exporting no {} files", sourceDirectory, resourceDirectoryName);
			return;
		}

		sourceFiles.forEach(sourceFile -> writeFileToTar(tarStream, sourceFile, tarBasePath.resolve(sourceDirectory.relativize(sourceFile))));
	}
}
