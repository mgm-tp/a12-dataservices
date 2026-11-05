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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;

import org.apache.commons.io.FileUtils;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.common.exception.InvalidInputException;
import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;
import com.mgmtp.a12.dataservices.constants.SmeWorkspaceConstants;
import com.mgmtp.a12.dataservices.utils.ResourceFileService;
import com.mgmtp.a12.dataservices.wcf.domain.FileTuple;
import com.mgmtp.a12.dataservices.wcf.domain.Workspace;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;
import static org.testng.Assert.fail;

/**
 * Unit tests for the resource import performed by {@link DataServicesSmeWorkspaceConverter}.
 */
public class DataServicesSmeWorkspaceConverterTest {

	private Path extractedWorkspaceRoot;
	private Path targetRoot;
	private Path fontsTargetDirectory;
	private Path staticImagesTargetDirectory;
	private DataServicesCoreProperties dataServicesCoreProperties;
	private DataServicesSmeWorkspaceConverter converter;

	@BeforeMethod
	public void setUp() throws IOException {
		extractedWorkspaceRoot = Files.createTempDirectory("sme-workspace-converter-test-archive");
		targetRoot = Files.createTempDirectory("sme-workspace-converter-test-target");
		fontsTargetDirectory = targetRoot.resolve("fonts");
		staticImagesTargetDirectory = targetRoot.resolve("static-images");

		dataServicesCoreProperties = new DataServicesCoreProperties();
		dataServicesCoreProperties.getResources().getFonts().setPath(fontsTargetDirectory.toString());
		dataServicesCoreProperties.getResources().getStaticImages().setPath(staticImagesTargetDirectory.toString());

		converter = new DataServicesSmeWorkspaceConverter(new ResourceFileService(dataServicesCoreProperties));
	}

	@AfterMethod
	public void tearDown() throws IOException {
		FileUtils.deleteDirectory(extractedWorkspaceRoot.toFile());
		FileUtils.deleteDirectory(targetRoot.toFile());
	}

	/**
	 * Verifies that every archived font file is copied into the configured, initially empty fonts directory.
	 */
	@Test(description = "Should copy every archived font file into the configured, initially empty fonts directory")
	public void shouldCopyFontsIntoEmptyTargetDirectoryWhenArchiveContainsFonts() throws IOException {
		byte[] content = "font-bytes".getBytes(StandardCharsets.UTF_8);
		writeArchiveResource(SmeWorkspaceConstants.FONTS_DIR, "Arial.ttf", content);

		converter.convert(workspaceWithInputDir(extractedWorkspaceRoot));

		Path copiedFile = fontsTargetDirectory.resolve("Arial.ttf");
		assertTrue(Files.exists(copiedFile));
		assertEquals(Files.readAllBytes(copiedFile), content);
	}

	/**
	 * Verifies that every archived static image file is copied into the configured, initially empty static images
	 * directory.
	 */
	@Test(description = "Should copy every archived static image file into the configured, initially empty static images directory")
	public void shouldCopyStaticImagesIntoEmptyTargetDirectoryWhenArchiveContainsImages() throws IOException {
		byte[] content = "image-bytes".getBytes(StandardCharsets.UTF_8);
		writeArchiveResource(SmeWorkspaceConstants.STATIC_IMAGES_DIR, "header.png", content);

		converter.convert(workspaceWithInputDir(extractedWorkspaceRoot));

		Path copiedFile = staticImagesTargetDirectory.resolve("header.png");
		assertTrue(Files.exists(copiedFile));
		assertEquals(Files.readAllBytes(copiedFile), content);
	}

	/**
	 * Verifies that a pre-existing target file is overwritten when the archive contains a file with the same relative
	 * name.
	 */
	@Test(description = "Should overwrite an existing target file when the archive contains the same relative name")
	public void shouldOverwriteExistingFileWhenArchiveContainsSameRelativeName() throws IOException {
		writeExistingTargetFile(fontsTargetDirectory, "Arial.ttf", "old-bytes".getBytes(StandardCharsets.UTF_8));
		byte[] newContent = "new-bytes".getBytes(StandardCharsets.UTF_8);
		writeArchiveResource(SmeWorkspaceConstants.FONTS_DIR, "Arial.ttf", newContent);

		converter.convert(workspaceWithInputDir(extractedWorkspaceRoot));

		assertEquals(Files.readAllBytes(fontsTargetDirectory.resolve("Arial.ttf")), newContent);
	}

	/**
	 * Verifies that the configured target directory is created on demand when it does not yet exist.
	 */
	@Test(description = "Should create the configured target directory when it does not exist")
	public void shouldCreateTargetDirectoryWhenItDoesNotExist() throws IOException {
		assertFalse(Files.exists(fontsTargetDirectory));
		writeArchiveResource(SmeWorkspaceConstants.FONTS_DIR, "Arial.ttf", "font-bytes".getBytes(StandardCharsets.UTF_8));

		converter.convert(workspaceWithInputDir(extractedWorkspaceRoot));

		assertTrue(Files.isDirectory(fontsTargetDirectory));
	}

	/**
	 * Verifies that nested relative sub-paths are preserved when importing resource files.
	 */
	@Test(description = "Should preserve nested sub-paths when importing resources")
	public void shouldPreserveNestedSubPathsWhenImportingResources() throws IOException {
		byte[] content = "logo-bytes".getBytes(StandardCharsets.UTF_8);
		writeArchiveResource(SmeWorkspaceConstants.STATIC_IMAGES_DIR, "logo/header.png", content);

		converter.convert(workspaceWithInputDir(extractedWorkspaceRoot));

		Path copiedFile = staticImagesTargetDirectory.resolve("logo").resolve("header.png");
		assertTrue(Files.exists(copiedFile));
		assertEquals(Files.readAllBytes(copiedFile), content);
	}

	/**
	 * Verifies that a pre-existing target file absent from the archive is left untouched by the import.
	 */
	@Test(description = "Should leave unrelated existing files untouched when importing")
	public void shouldLeaveUnrelatedExistingFilesUntouchedWhenImporting() throws IOException {
		byte[] legacyContent = "legacy-bytes".getBytes(StandardCharsets.UTF_8);
		writeExistingTargetFile(fontsTargetDirectory, "Legacy.ttf", legacyContent);
		writeArchiveResource(SmeWorkspaceConstants.FONTS_DIR, "Arial.ttf", "font-bytes".getBytes(StandardCharsets.UTF_8));

		converter.convert(workspaceWithInputDir(extractedWorkspaceRoot));

		assertTrue(Files.exists(fontsTargetDirectory.resolve("Legacy.ttf")));
		assertEquals(Files.readAllBytes(fontsTargetDirectory.resolve("Legacy.ttf")), legacyContent);
	}

	/**
	 * Verifies that every regular file below a resource directory is imported regardless of its file extension.
	 */
	@Test(description = "Should import every regular file regardless of extension")
	public void shouldImportEveryRegularFileRegardlessOfExtension() throws IOException {
		writeArchiveResource(SmeWorkspaceConstants.FONTS_DIR, "README.txt", "not-a-font".getBytes(StandardCharsets.UTF_8));

		converter.convert(workspaceWithInputDir(extractedWorkspaceRoot));

		assertTrue(Files.exists(fontsTargetDirectory.resolve("README.txt")));
	}

	/**
	 * Verifies that importing completes without error and writes no file when the extracted tree has no resources
	 * directory at all.
	 */
	@Test(description = "Should do nothing when the extracted tree has no resources directory")
	public void shouldDoNothingWhenExtractedTreeHasNoResourcesDirectory() {
		converter.convert(workspaceWithInputDir(extractedWorkspaceRoot));

		assertFalse(Files.exists(fontsTargetDirectory));
		assertFalse(Files.exists(staticImagesTargetDirectory));
	}

	/**
	 * Verifies that importing completes without error when a resource directory is present in the archive but empty.
	 */
	@Test(description = "Should do nothing when the resource directory in the archive is empty")
	public void shouldDoNothingWhenResourceDirectoryInArchiveIsEmpty() throws IOException {
		Files.createDirectories(extractedWorkspaceRoot.resolve(SmeWorkspaceConstants.FULL_FONTS_PATH));

		converter.convert(workspaceWithInputDir(extractedWorkspaceRoot));

		assertFalse(Files.exists(fontsTargetDirectory));
	}

	/**
	 * Verifies that no resource file is imported when the workspace carries no input directory, as is the case when a
	 * workspace is converted without an extracted archive on disk.
	 */
	@Test(description = "Should import no resource file when the workspace has no input directory")
	public void shouldImportNoResourceFileWhenWorkspaceHasNoInputDirectory() throws IOException {
		writeArchiveResource(SmeWorkspaceConstants.FONTS_DIR, "Arial.ttf", "font-bytes".getBytes(StandardCharsets.UTF_8));

		converter.convert(workspaceWithInputDir(null));

		assertFalse(Files.exists(fontsTargetDirectory));
	}

	/**
	 * Verifies that an import target resolving outside the configured root directory, through a symbolic link inside
	 * the extracted archive tree, is rejected.
	 */
	@Test(description = "Should throw InvalidInputException when the resolved target escapes the configured root")
	public void shouldThrowInvalidInputExceptionWhenResolvedTargetEscapesConfiguredRoot() throws IOException {
		Path outsideDirectory = Files.createTempDirectory("sme-workspace-converter-test-outside");
		try {
			Path fontsArchiveDirectory = extractedWorkspaceRoot.resolve(SmeWorkspaceConstants.FULL_FONTS_PATH);
			Files.createDirectories(fontsArchiveDirectory);
			Files.createSymbolicLink(fontsArchiveDirectory.resolve("escape"), outsideDirectory);
			Files.write(outsideDirectory.resolve("malicious.ttf"), "malicious-bytes".getBytes(StandardCharsets.UTF_8));

			try {
				converter.convert(workspaceWithInputDir(extractedWorkspaceRoot));
				fail("Expected InvalidInputException for a resolved target escaping the configured root");
			} catch (InvalidInputException e) {
				// Expected.
			}
		} finally {
			FileUtils.deleteDirectory(outsideDirectory.toFile());
		}
	}

	/**
	 * Verifies that no file is written outside the configured root directory when a resolved import target escapes
	 * it.
	 */
	@Test(description = "Should not write any file when the resolved target escapes the configured root")
	public void shouldNotWriteAnyFileWhenResolvedTargetEscapesConfiguredRoot() throws IOException {
		Path outsideDirectory = Files.createTempDirectory("sme-workspace-converter-test-outside");
		try {
			Path fontsArchiveDirectory = extractedWorkspaceRoot.resolve(SmeWorkspaceConstants.FULL_FONTS_PATH);
			Files.createDirectories(fontsArchiveDirectory);
			Files.createSymbolicLink(fontsArchiveDirectory.resolve("escape"), outsideDirectory);

			try {
				converter.convert(workspaceWithInputDir(extractedWorkspaceRoot));
				fail("Expected InvalidInputException for a resolved target escaping the configured root");
			} catch (InvalidInputException e) {
				// Expected.
			}

			assertFalse(Files.exists(outsideDirectory.resolve("malicious.ttf")),
				"No file must be written outside the configured root directory");
		} finally {
			FileUtils.deleteDirectory(outsideDirectory.toFile());
		}
	}

	/**
	 * Verifies that a blank configured fonts path is rejected before any file is copied.
	 */
	@Test(description = "Should throw InvalidInputException when the configured path is blank")
	public void shouldThrowInvalidInputExceptionWhenConfiguredPathIsBlank() throws IOException {
		dataServicesCoreProperties.getResources().getFonts().setPath("");
		writeArchiveResource(SmeWorkspaceConstants.FONTS_DIR, "Arial.ttf", "font-bytes".getBytes(StandardCharsets.UTF_8));

		try {
			converter.convert(workspaceWithInputDir(extractedWorkspaceRoot));
			fail("Expected InvalidInputException for a blank configured path");
		} catch (InvalidInputException e) {
			// Expected.
		}
	}

	/**
	 * Verifies that a configured fonts path equal to the filesystem root is rejected.
	 */
	@Test(description = "Should throw InvalidInputException when the configured path is the filesystem root")
	public void shouldThrowInvalidInputExceptionWhenConfiguredPathIsFilesystemRoot() throws IOException {
		dataServicesCoreProperties.getResources().getFonts().setPath(Path.of("/").toString());
		writeArchiveResource(SmeWorkspaceConstants.FONTS_DIR, "Arial.ttf", "font-bytes".getBytes(StandardCharsets.UTF_8));

		try {
			converter.convert(workspaceWithInputDir(extractedWorkspaceRoot));
			fail("Expected InvalidInputException for a configured path equal to the filesystem root");
		} catch (InvalidInputException e) {
			// Expected.
		}
	}

	/**
	 * Verifies that a configured fonts path escaping its own directory after normalization is rejected.
	 */
	@Test(description = "Should throw InvalidInputException when the configured path escapes after normalization")
	public void shouldThrowInvalidInputExceptionWhenConfiguredPathEscapesAfterNormalization() throws IOException {
		dataServicesCoreProperties.getResources().getFonts().setPath(fontsTargetDirectory.resolve("..").resolve("..").toString());
		writeArchiveResource(SmeWorkspaceConstants.FONTS_DIR, "Arial.ttf", "font-bytes".getBytes(StandardCharsets.UTF_8));

		try {
			converter.convert(workspaceWithInputDir(extractedWorkspaceRoot));
			fail("Expected InvalidInputException for a configured path escaping after normalization");
		} catch (InvalidInputException e) {
			// Expected.
		}
	}

	private static Workspace workspaceWithInputDir(Path inputDir) {
		Workspace workspace = mock(Workspace.class);
		when(workspace.getFiles()).thenReturn(new LinkedHashMap<String, FileTuple>());
		when(workspace.getInputDir()).thenReturn(inputDir == null ? null : inputDir.toString());
		return workspace;
	}

	private Path writeArchiveResource(String kind, String relativeName, byte[] content) throws IOException {
		Path file = extractedWorkspaceRoot.resolve(SmeWorkspaceConstants.RESOURCES_DIR).resolve(kind).resolve(relativeName);
		Files.createDirectories(file.getParent());
		Files.write(file, content);
		return file;
	}

	private Path writeExistingTargetFile(Path targetDirectory, String relativeName, byte[] content) throws IOException {
		Path file = targetDirectory.resolve(relativeName);
		Files.createDirectories(file.getParent());
		Files.write(file, content);
		return file;
	}
}
