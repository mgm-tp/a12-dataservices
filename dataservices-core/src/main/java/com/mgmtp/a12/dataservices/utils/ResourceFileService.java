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
package com.mgmtp.a12.dataservices.utils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import com.mgmtp.a12.dataservices.common.exception.InvalidInputException;
import com.mgmtp.a12.dataservices.common.exception.UnexpectedException;
import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;
import com.mgmtp.a12.dataservices.exception.ExceptionKeys;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Resolves the configured static resource directories, fonts and static images, and reads their content as a
 * flat list of files.
 *
 * The resource files live on the server filesystem, they are not managed as documents or attachments. A
 * configured directory that does not exist, or exists but is empty, yields an empty list and is not treated as
 * an error.
 */
@RequiredArgsConstructor @Slf4j
@Component public class ResourceFileService {

	private final DataServicesCoreProperties dataServicesCoreProperties;

	/**
	 * Returns the validated, normalized root directory configured for font files.
	 *
	 * @return The validated, normalized fonts directory
	 * @throws InvalidInputException if the configured path is blank, is the filesystem root, or escapes after
	 *      normalization
	 */
	public Path fontsRoot() {
		return validate(dataServicesCoreProperties.getResources().getFonts().getPath());
	}

	/**
	 * Returns the validated, normalized root directory configured for static image files.
	 *
	 * @return The validated, normalized static images directory
	 * @throws InvalidInputException if the configured path is blank, is the filesystem root, or escapes after
	 *      normalization
	 */
	public Path staticImagesRoot() {
		return validate(dataServicesCoreProperties.getResources().getStaticImages().getPath());
	}

	/**
	 * Reads every regular file below the configured fonts directory, including files in nested sub-directories,
	 * as one flat list.
	 *
	 * @return The font files in stable alphabetical order, empty if the directory does not exist or holds no file
	 * @throws InvalidInputException if the configured path is blank, is the filesystem root, or escapes after
	 *      normalization
	 * @throws UnexpectedException if the configured directory cannot be read
	 */
	public List<Path> loadAllFonts() {
		return loadAll(fontsRoot());
	}

	/**
	 * Reads every regular file below the configured static images directory, including files in nested
	 * sub-directories, as one flat list.
	 *
	 * @return The static image files in stable alphabetical order, empty if the directory does not exist or holds
	 *      no file
	 * @throws InvalidInputException if the configured path is blank, is the filesystem root, or escapes after
	 *      normalization
	 * @throws UnexpectedException if the configured directory cannot be read
	 */
	public List<Path> loadAllStaticImages() {
		return loadAll(staticImagesRoot());
	}

	/**
	 * Collects every regular file below a resource directory as one flat list.
	 *
	 * @param resourceRoot The validated, normalized resource directory
	 * @return The files found below the directory in stable alphabetical order, never `null`
	 * @throws UnexpectedException if the directory cannot be read
	 */
	private List<Path> loadAll(Path resourceRoot) {
		if (!Files.isDirectory(resourceRoot)) {
			log.debug("Resource directory {} does not exist, no file is loaded", resourceRoot);
			return List.of();
		}

		try (Stream<Path> paths = Files.walk(resourceRoot)) {
			return paths.filter(Files::isRegularFile).sorted(Comparator.comparing(Path::toString)).toList();
		} catch (IOException e) {
			throw new UnexpectedException("Error walking resource directory " + resourceRoot, e);
		}
	}

	/**
	 * Validates a configured resource directory path and returns it normalized.
	 *
	 * A blank path, a path resolving to the filesystem root, and a path whose normalized form differs from its
	 * literal form (for example because it contains `..` parent segments) are all rejected.
	 *
	 * @param configuredPath The configured resource directory path to validate
	 * @return The validated, normalized path
	 * @throws InvalidInputException if the configured path is blank, is the filesystem root, or escapes after
	 *      normalization
	 */
	private Path validate(String configuredPath) {
		if (StringUtils.isBlank(configuredPath)) {
			throw new InvalidInputException(ExceptionKeys.MISCONFIGURATION_ERROR_KEY, "Configured resource directory path must not be blank");
		}

		Path configuredRoot = Path.of(configuredPath);
		Path normalizedRoot = configuredRoot.normalize();
		if (normalizedRoot.getNameCount() == 0 || !normalizedRoot.equals(configuredRoot)) {
			log.warn("Rejected configured resource directory path: {}", configuredPath);
			throw new InvalidInputException(ExceptionKeys.MISCONFIGURATION_ERROR_KEY,
				"Configured resource directory path escapes after normalization: " + configuredPath);
		}
		return normalizedRoot;
	}
}
