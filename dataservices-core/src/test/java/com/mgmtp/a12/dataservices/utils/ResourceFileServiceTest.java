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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.apache.commons.io.FileUtils;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.common.exception.InvalidInputException;
import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

/**
 * Unit tests for {@link ResourceFileService}.
 */
public class ResourceFileServiceTest {

	private Path resourcesRoot;
	private Path fontsDirectory;
	private Path staticImagesDirectory;
	private DataServicesCoreProperties dataServicesCoreProperties;
	private ResourceFileService resourceFileService;

	@BeforeMethod
	public void setUp() throws IOException {
		resourcesRoot = Files.createTempDirectory("resource-file-service-test");
		fontsDirectory = resourcesRoot.resolve("fonts");
		staticImagesDirectory = resourcesRoot.resolve("static-images");

		dataServicesCoreProperties = new DataServicesCoreProperties();
		dataServicesCoreProperties.getResources().getFonts().setPath(fontsDirectory.toString());
		dataServicesCoreProperties.getResources().getStaticImages().setPath(staticImagesDirectory.toString());

		resourceFileService = new ResourceFileService(dataServicesCoreProperties);
	}

	@AfterMethod
	public void tearDown() throws IOException {
		FileUtils.deleteDirectory(resourcesRoot.toFile());
	}

	/**
	 * Verifies that the configured directory is returned normalized.
	 */
	@Test(description = "Should return the configured directory when the fonts root is resolved")
	public void shouldReturnConfiguredDirectoryWhenFontsRootIsResolved() {
		assertEquals(resourceFileService.fontsRoot(), fontsDirectory);
		assertEquals(resourceFileService.staticImagesRoot(), staticImagesDirectory);
	}

	/**
	 * Verifies that every font file, including files in nested sub-directories, is returned as one flat list.
	 */
	@Test(description = "Should return all font files as a flat list when the fonts directory contains nested directories")
	public void shouldReturnAllFontFilesAsFlatListWhenFontsDirectoryContainsNestedDirectories() throws IOException {
		writeFile(fontsDirectory.resolve("regular.ttf"));
		writeFile(fontsDirectory.resolve("bold").resolve("bold.ttf"));

		List<Path> fonts = resourceFileService.loadAllFonts();

		assertEquals(fonts, List.of(fontsDirectory.resolve("bold").resolve("bold.ttf"), fontsDirectory.resolve("regular.ttf")));
	}

	/**
	 * Verifies that every static image file is returned as one flat list.
	 */
	@Test(description = "Should return all static image files when the static images directory contains files")
	public void shouldReturnAllStaticImageFilesWhenStaticImagesDirectoryContainsFiles() throws IOException {
		writeFile(staticImagesDirectory.resolve("logo.png"));

		List<Path> staticImages = resourceFileService.loadAllStaticImages();

		assertEquals(staticImages, List.of(staticImagesDirectory.resolve("logo.png")));
	}

	/**
	 * Verifies that a configured directory that does not exist yields an empty list instead of an error.
	 */
	@Test(description = "Should return an empty list when the configured directory does not exist")
	public void shouldReturnEmptyListWhenConfiguredDirectoryDoesNotExist() {
		assertTrue(resourceFileService.loadAllFonts().isEmpty());
		assertTrue(resourceFileService.loadAllStaticImages().isEmpty());
	}

	/**
	 * Verifies that an existing but empty configured directory yields an empty list.
	 */
	@Test(description = "Should return an empty list when the configured directory is empty")
	public void shouldReturnEmptyListWhenConfiguredDirectoryIsEmpty() throws IOException {
		Files.createDirectories(fontsDirectory);

		assertTrue(resourceFileService.loadAllFonts().isEmpty());
	}

	/**
	 * Verifies that a blank configured path is rejected.
	 */
	@Test(description = "Should reject the configured path when it is blank",
		expectedExceptions = InvalidInputException.class)
	public void shouldRejectConfiguredPathWhenItIsBlank() {
		dataServicesCoreProperties.getResources().getFonts().setPath("");

		resourceFileService.loadAllFonts();
	}

	/**
	 * Verifies that the filesystem root is rejected as a configured path.
	 */
	@Test(description = "Should reject the configured path when it is the filesystem root",
		expectedExceptions = InvalidInputException.class)
	public void shouldRejectConfiguredPathWhenItIsFilesystemRoot() {
		dataServicesCoreProperties.getResources().getStaticImages().setPath(Path.of("/").toString());

		resourceFileService.loadAllStaticImages();
	}

	/**
	 * Verifies that a configured path containing parent segments is rejected.
	 */
	@Test(description = "Should reject the configured path when it escapes after normalization",
		expectedExceptions = InvalidInputException.class)
	public void shouldRejectConfiguredPathWhenItEscapesAfterNormalization() {
		dataServicesCoreProperties.getResources().getFonts().setPath(fontsDirectory.resolve("..").resolve("..").toString());

		resourceFileService.loadAllFonts();
	}

	private static void writeFile(Path file) throws IOException {
		Files.createDirectories(file.getParent());
		Files.writeString(file, "content", StandardCharsets.UTF_8);
	}
}
