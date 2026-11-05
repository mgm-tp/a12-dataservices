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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.apache.commons.io.FileUtils;
import org.apache.commons.io.IOUtils;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.common.exception.InvalidInputException;
import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;
import com.mgmtp.a12.dataservices.utils.ResourceFileService;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;
import static org.testng.Assert.fail;

/**
 * Unit tests for {@link ResourceExporter}.
 */
public class ResourceExporterTest {

	private Path resourcesRoot;
	private Path fontsDirectory;
	private Path staticImagesDirectory;
	private DataServicesCoreProperties dataServicesCoreProperties;
	private ResourceExporter resourceExporter;

	@BeforeMethod
	public void setUp() throws IOException {
		resourcesRoot = Files.createTempDirectory("resource-exporter-test");
		fontsDirectory = resourcesRoot.resolve("fonts");
		staticImagesDirectory = resourcesRoot.resolve("static-images");

		dataServicesCoreProperties = new DataServicesCoreProperties();
		dataServicesCoreProperties.getResources().getFonts().setPath(fontsDirectory.toString());
		dataServicesCoreProperties.getResources().getStaticImages().setPath(staticImagesDirectory.toString());

		resourceExporter = new ResourceExporter(new ResourceFileService(dataServicesCoreProperties));
	}

	@AfterMethod
	public void tearDown() throws IOException {
		FileUtils.deleteDirectory(resourcesRoot.toFile());
	}

	/**
	 * Verifies that a font file is written as a tar entry under `resources/fonts`.
	 */
	@Test(description = "Should write a font entry under resources/fonts when the fonts directory contains a file")
	public void shouldWriteFontEntryUnderResourcesFontsWhenDirectoryContainsFile() throws IOException {
		writeResourceFile(fontsDirectory, "Arial.ttf", "font-bytes".getBytes(StandardCharsets.UTF_8));

		List<TarArchiveEntry> entries = exportAndReadEntries();

		assertEquals(entries.size(), 1);
		assertEquals(entries.get(0).getName(), "resources/fonts/Arial.ttf");
	}

	/**
	 * Verifies that a static image file is written as a tar entry under `resources/static-images`.
	 */
	@Test(description = "Should write a static image entry under resources/static-images when the static images directory contains a file")
	public void shouldWriteStaticImageEntryUnderResourcesStaticImagesWhenDirectoryContainsFile() throws IOException {
		writeResourceFile(staticImagesDirectory, "header.png", "image-bytes".getBytes(StandardCharsets.UTF_8));

		List<TarArchiveEntry> entries = exportAndReadEntries();

		assertEquals(entries.size(), 1);
		assertEquals(entries.get(0).getName(), "resources/static-images/header.png");
	}

	/**
	 * Verifies that the relative sub-path of a nested resource file is preserved in the tar entry name.
	 */
	@Test(description = "Should preserve the relative sub-path in the tar entry name when the file is nested")
	public void shouldPreserveRelativeSubPathInTarEntryNameWhenFileIsNested() throws IOException {
		writeResourceFile(staticImagesDirectory, "logo/header.png", "image-bytes".getBytes(StandardCharsets.UTF_8));

		List<TarArchiveEntry> entries = exportAndReadEntries();

		assertEquals(entries.get(0).getName(), "resources/static-images/logo/header.png");
	}

	/**
	 * Verifies that every regular file of both configured directories is enumerated for export.
	 */
	@Test(description = "Should write an entry for every regular file of both configured directories")
	public void shouldWriteEntryForEveryRegularFileOfBothDirectories() throws IOException {
		writeResourceFile(fontsDirectory, "Arial.ttf", "font-bytes".getBytes(StandardCharsets.UTF_8));
		writeResourceFile(fontsDirectory, "Roboto.ttf", "font-bytes".getBytes(StandardCharsets.UTF_8));
		writeResourceFile(staticImagesDirectory, "header.png", "image-bytes".getBytes(StandardCharsets.UTF_8));

		List<String> entryNames = exportAndReadEntries().stream().map(TarArchiveEntry::getName).toList();

		assertEquals(entryNames.size(), 3);
		assertTrue(entryNames.contains("resources/fonts/Arial.ttf"));
		assertTrue(entryNames.contains("resources/fonts/Roboto.ttf"));
		assertTrue(entryNames.contains("resources/static-images/header.png"));
	}

	/**
	 * Verifies that directory entries are not written to the archive.
	 */
	@Test(description = "Should write no entry for a sub-directory when exporting resources")
	public void shouldWriteNoEntryForSubDirectoryWhenExportingResources() throws IOException {
		Files.createDirectories(fontsDirectory.resolve("subfolder"));
		writeResourceFile(fontsDirectory, "Arial.ttf", "font-bytes".getBytes(StandardCharsets.UTF_8));

		List<TarArchiveEntry> entries = exportAndReadEntries();

		assertEquals(entries.size(), 1);
		assertEquals(entries.get(0).getName(), "resources/fonts/Arial.ttf");
	}

	/**
	 * Verifies that the exported tar entry content is byte-identical to the source resource file.
	 */
	@Test(description = "Should write byte-identical content when exporting a resource file")
	public void shouldWriteByteIdenticalContentWhenExportingResourceFile() throws IOException {
		byte[] content = "font-bytes".getBytes(StandardCharsets.UTF_8);
		writeResourceFile(fontsDirectory, "Arial.ttf", content);

		byte[] readBack = exportAndReadSingleEntryContent();

		assertEquals(readBack, content);
	}

	/**
	 * Verifies that no tar entry is written when both configured resource directories are empty.
	 */
	@Test(description = "Should write no entries when both directories are empty")
	public void shouldWriteNoEntriesWhenBothDirectoriesAreEmpty() throws IOException {
		Files.createDirectories(fontsDirectory);
		Files.createDirectories(staticImagesDirectory);

		List<TarArchiveEntry> entries = exportAndReadEntries();

		assertTrue(entries.isEmpty());
	}

	/**
	 * Verifies that no tar entry is written and no exception is thrown when a configured resource directory is
	 * missing.
	 */
	@Test(description = "Should write no entries and not throw when a directory is missing")
	public void shouldWriteNoEntriesAndNotThrowWhenDirectoryIsMissing() throws IOException {
		List<TarArchiveEntry> entries = exportAndReadEntries();

		assertTrue(entries.isEmpty());
	}

	/**
	 * Verifies that a configured resource directory path escaping after normalization is rejected.
	 */
	@Test(description = "Should throw InvalidInputException when the configured path escapes after normalization")
	public void shouldThrowInvalidInputExceptionWhenConfiguredPathEscapesAfterNormalization() throws IOException {
		dataServicesCoreProperties.getResources().getFonts().setPath(fontsDirectory.resolve("..").resolve("..").toString());

		try {
			exportAndReadEntries();
			fail("Expected InvalidInputException for a configured path escaping after normalization");
		} catch (InvalidInputException e) {
			// Expected.
		}
	}

	private void writeResourceFile(Path directory, String relativeName, byte[] content) throws IOException {
		Path file = directory.resolve(relativeName);
		Files.createDirectories(file.getParent());
		Files.write(file, content);
	}

	private List<TarArchiveEntry> exportAndReadEntries() throws IOException {
		ByteArrayOutputStream byteStream = export();

		List<TarArchiveEntry> entries = new ArrayList<>();
		try (TarArchiveInputStream tarInput = new TarArchiveInputStream(new ByteArrayInputStream(byteStream.toByteArray()))) {
			TarArchiveEntry entry;
			while ((entry = tarInput.getNextEntry()) != null) {
				entries.add(entry);
			}
		}
		return entries;
	}

	private byte[] exportAndReadSingleEntryContent() throws IOException {
		ByteArrayOutputStream byteStream = export();

		try (TarArchiveInputStream tarInput = new TarArchiveInputStream(new ByteArrayInputStream(byteStream.toByteArray()))) {
			tarInput.getNextEntry();
			return IOUtils.toByteArray(tarInput);
		}
	}

	private ByteArrayOutputStream export() throws IOException {
		ByteArrayOutputStream byteStream = new ByteArrayOutputStream();
		try (TarArchiveOutputStream tarStream = new TarArchiveOutputStream(byteStream)) {
			resourceExporter.doExport(tarStream);
			tarStream.finish();
		}
		return byteStream;
	}
}
