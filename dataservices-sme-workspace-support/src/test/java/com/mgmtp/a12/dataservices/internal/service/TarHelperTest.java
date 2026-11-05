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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream;
import org.apache.commons.io.FileUtils;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.common.exception.InvalidInputException;
import com.mgmtp.a12.dataservices.exception.ExceptionKeys;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;
import static org.testng.Assert.fail;

/**
 * Unit tests for {@link TarHelper#extract(java.io.InputStream, Path)}.
 */
public class TarHelperTest {

	private Path targetDirectory;

	@BeforeMethod
	public void setUp() throws IOException {
		targetDirectory = Files.createTempDirectory("tar-helper-test");
	}

	@AfterMethod
	public void tearDown() throws IOException {
		FileUtils.deleteDirectory(targetDirectory.toFile());
	}

	/**
	 * Verifies that every regular archive entry is extracted into the target directory.
	 */
	@Test(description = "Should extract every regular archive entry into the target directory")
	public void shouldExtractAllRegularEntriesWhenArchiveIsValid() throws IOException {
		byte[] modelContent = "{\"model\":true}".getBytes(StandardCharsets.UTF_8);
		byte[] archive = createTarGz(List.of(
			ArchiveEntrySpec.file("data/models/Contract.json", modelContent),
			ArchiveEntrySpec.file("resources/fonts/Arial.ttf", "font-bytes".getBytes(StandardCharsets.UTF_8))));

		TarHelper.extract(new ByteArrayInputStream(archive), targetDirectory);

		assertTrue(Files.exists(targetDirectory.resolve("data/models/Contract.json")));
		assertTrue(Files.exists(targetDirectory.resolve("resources/fonts/Arial.ttf")));
		assertEquals(Files.readAllBytes(targetDirectory.resolve("data/models/Contract.json")), modelContent);
	}

	/**
	 * Verifies that nested relative sub-paths are preserved when extracting an archive entry.
	 */
	@Test(description = "Should preserve nested relative sub-paths when extracting")
	public void shouldPreserveNestedRelativePathsWhenExtracting() throws IOException {
		byte[] content = "image-bytes".getBytes(StandardCharsets.UTF_8);
		byte[] archive = createTarGz(List.of(ArchiveEntrySpec.file("resources/static-images/logo/header.png", content)));

		TarHelper.extract(new ByteArrayInputStream(archive), targetDirectory);

		Path extractedFile = targetDirectory.resolve("resources/static-images/logo/header.png");
		assertTrue(Files.exists(extractedFile));
		assertEquals(Files.readAllBytes(extractedFile), content);
	}

	/**
	 * Verifies that directory entries are skipped and do not cause extraction of a matching regular file.
	 */
	@Test(description = "Should skip directory entries when extracting")
	public void shouldSkipDirectoryEntriesWhenExtracting() throws IOException {
		byte[] archive = createTarGz(List.of(
			ArchiveEntrySpec.directory("resources/fonts"),
			ArchiveEntrySpec.file("resources/fonts/Arial.ttf", "font-bytes".getBytes(StandardCharsets.UTF_8))));

		TarHelper.extract(new ByteArrayInputStream(archive), targetDirectory);

		assertTrue(Files.isDirectory(targetDirectory.resolve("resources/fonts")));
		assertTrue(Files.isRegularFile(targetDirectory.resolve("resources/fonts/Arial.ttf")));
	}

	/**
	 * Verifies that an archive entry whose name contains parent-directory segments escaping the target directory is
	 * rejected.
	 */
	@Test(description = "Should reject an archive entry whose name escapes the target directory with parent segments")
	public void shouldRejectEntryWhenNameEscapesTargetDirectoryWithParentSegments() throws IOException {
		byte[] archive = createTarGz(List.of(ArchiveEntrySpec.file("../escape.ttf", "malicious-bytes".getBytes(StandardCharsets.UTF_8))));

		try {
			TarHelper.extract(new ByteArrayInputStream(archive), targetDirectory);
			fail("Expected InvalidInputException for a traversal entry");
		} catch (InvalidInputException e) {
			// Expected.
		}
	}

	/**
	 * Verifies that an archive entry whose name is an absolute path is rejected.
	 */
	@Test(description = "Should reject an archive entry whose name is an absolute path")
	public void shouldRejectEntryWhenNameIsAbsolutePath() throws IOException {
		byte[] archive = createTarGz(List.of(ArchiveEntrySpec.file("/etc/malicious.ttf", "malicious-bytes".getBytes(StandardCharsets.UTF_8))));

		try {
			TarHelper.extract(new ByteArrayInputStream(archive), targetDirectory);
			fail("Expected InvalidInputException for an absolute path entry");
		} catch (InvalidInputException e) {
			// Expected.
		}
	}

	/**
	 * Verifies that a rejected traversal entry produces an {@link InvalidInputException} carrying the SME Workspace
	 * import error key.
	 */
	@Test(
		description = "Should throw InvalidInputException with the SME Workspace import error key when a traversal entry is rejected")
	public void shouldThrowInvalidInputExceptionWithImportErrorKeyWhenTraversalIsRejected() throws IOException {
		byte[] archive = createTarGz(List.of(ArchiveEntrySpec.file("../escape.ttf", "malicious-bytes".getBytes(StandardCharsets.UTF_8))));

		try {
			TarHelper.extract(new ByteArrayInputStream(archive), targetDirectory);
			fail("Expected InvalidInputException for a traversal entry");
		} catch (InvalidInputException e) {
			assertEquals(e.getShortMessage().getKey(), ExceptionKeys.SME_WORKSPACE_IMPORT_ERROR_KEY);
		}
	}

	/**
	 * Verifies that no file is written outside the target directory when a traversal entry is rejected.
	 */
	@Test(description = "Should not write any file outside the target directory when a traversal entry is rejected")
	public void shouldNotWriteAnyFileOutsideTargetWhenTraversalEntryIsRejected() throws IOException {
		Path outsideMarker = targetDirectory.resolveSibling("escape.ttf");
		Files.deleteIfExists(outsideMarker);
		byte[] archive = createTarGz(List.of(
			ArchiveEntrySpec.file("data/models/Contract.json", "{\"model\":true}".getBytes(StandardCharsets.UTF_8)),
			ArchiveEntrySpec.file("../escape.ttf", "malicious-bytes".getBytes(StandardCharsets.UTF_8))));

		try {
			TarHelper.extract(new ByteArrayInputStream(archive), targetDirectory);
			fail("Expected InvalidInputException for a traversal entry");
		} catch (InvalidInputException e) {
			// Expected.
		}

		assertFalse(Files.exists(outsideMarker), "No file must be written outside the target directory");
	}

	private byte[] createTarGz(List<ArchiveEntrySpec> entries) throws IOException {
		ByteArrayOutputStream byteStream = new ByteArrayOutputStream();
		try (
			GzipCompressorOutputStream gzipStream = new GzipCompressorOutputStream(byteStream);
			TarArchiveOutputStream tarStream = new TarArchiveOutputStream(gzipStream)) {
			for (ArchiveEntrySpec entry : entries) {
				TarArchiveEntry tarEntry = new TarArchiveEntry(entry.name(), true);
				if (!entry.directory()) {
					tarEntry.setSize(entry.content().length);
				}
				tarStream.putArchiveEntry(tarEntry);
				if (!entry.directory()) {
					tarStream.write(entry.content());
				}
				tarStream.closeArchiveEntry();
			}
			tarStream.finish();
			gzipStream.finish();
		}
		return byteStream.toByteArray();
	}

	/**
	 * A single fixture entry used to build an in-memory tar.gz archive for a test.
	 *
	 * @param name The raw archive entry name, exactly as it would appear in a crafted or malicious archive
	 * @param content The entry content; ignored for directory entries
	 * @param directory Whether this entry represents a directory rather than a regular file
	 */
	private record ArchiveEntrySpec(String name, byte[] content, boolean directory) {
		static ArchiveEntrySpec file(String name, byte[] content) {
			return new ArchiveEntrySpec(name, content, false);
		}

		static ArchiveEntrySpec directory(String name) {
			return new ArchiveEntrySpec(name.endsWith("/") ? name : name + "/", new byte[0], true);
		}
	}
}
