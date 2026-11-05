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

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.apache.commons.io.FileUtils;
import org.apache.commons.io.IOUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.common.exception.UnexpectedException;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.fail;

/**
 * Unit tests for the streaming {@link AbstractTarExporter#writeFileToTar(TarArchiveOutputStream, Path, Path)} overload.
 */
public class AbstractTarExporterTest {

	private Path tempDirectory;
	private TestExporter exporter;

	@BeforeMethod
	public void setUp() throws IOException {
		tempDirectory = Files.createTempDirectory("abstract-tar-exporter-test");
		exporter = new TestExporter();
	}

	@AfterMethod
	public void tearDown() throws IOException {
		FileUtils.deleteDirectory(tempDirectory.toFile());
	}

	/**
	 * Verifies that the written tar entry size equals the source file size.
	 */
	@Test(description = "Should write an entry whose size equals the source file size when streaming from a path")
	public void shouldWriteEntryWithFileSizeWhenStreamingFromPath() throws IOException {
		byte[] content = "font content".getBytes(StandardCharsets.UTF_8);
		Path sourceFile = tempDirectory.resolve("font.ttf");
		Files.write(sourceFile, content);

		TarArchiveEntry entry = writeSingleEntryAndReadBack(sourceFile, Path.of("resources", "fonts", "font.ttf")).getLeft();

		assertEquals(entry.getSize(), content.length);
	}

	/**
	 * Verifies that the streamed tar entry content is byte-identical to the source file.
	 */
	@Test(description = "Should write byte-identical content when streaming from a path")
	public void shouldWriteExactFileContentWhenStreamingFromPath() throws IOException {
		byte[] content = "static image content".getBytes(StandardCharsets.UTF_8);
		Path sourceFile = tempDirectory.resolve("logo.png");
		Files.write(sourceFile, content);

		byte[] readBack = writeSingleEntryAndReadBack(sourceFile, Path.of("resources", "static-images", "logo.png")).getRight();

		assertEquals(readBack, content);
	}

	/**
	 * Verifies that the tar entry name is built through {@link AbstractTarExporter#getTarEntryName(Path)}, so path
	 * separators are slash-normalized regardless of the platform.
	 */
	@Test(description = "Should build the tar entry name through getTarEntryName so path separators are slash-normalized")
	public void shouldUseSlashSeparatedEntryNameWhenStreamingFromPath() throws IOException {
		Path sourceFile = tempDirectory.resolve("header.png");
		Files.write(sourceFile, "content".getBytes(StandardCharsets.UTF_8));
		Path tarPath = Path.of("resources", "static-images", "logo", "header.png");

		TarArchiveEntry entry = writeSingleEntryAndReadBack(sourceFile, tarPath).getLeft();

		assertEquals(entry.getName(), AbstractTarExporter.getTarEntryName(tarPath));
	}

	/**
	 * Verifies that an empty source file produces a zero-length tar entry.
	 */
	@Test(description = "Should write a zero-length entry when the source file is empty")
	public void shouldWriteZeroLengthEntryWhenSourceFileIsEmpty() throws IOException {
		Path sourceFile = tempDirectory.resolve("empty.ttf");
		Files.write(sourceFile, new byte[0]);

		TarArchiveEntry entry = writeSingleEntryAndReadBack(sourceFile, Path.of("resources", "fonts", "empty.ttf")).getLeft();

		assertEquals(entry.getSize(), 0L);
	}

	/**
	 * Verifies that a missing source file causes the underlying {@link IOException} to be wrapped in an
	 * {@link UnexpectedException}.
	 */
	@Test(description = "Should wrap the IOException in UnexpectedException when the source file is missing")
	public void shouldThrowUnexpectedExceptionWhenSourceFileIsMissing() throws IOException {
		Path missingSourceFile = tempDirectory.resolve("missing.ttf");

		try (
			ByteArrayOutputStream byteStream = new ByteArrayOutputStream();
			TarArchiveOutputStream tarStream = new TarArchiveOutputStream(byteStream)) {
			exporter.writeFileToTar(tarStream, missingSourceFile, Path.of("resources", "fonts", "missing.ttf"));
			fail("Expected UnexpectedException for a missing source file");
		} catch (UnexpectedException e) {
			// Expected.
		}
	}

	private Pair<TarArchiveEntry, byte[]> writeSingleEntryAndReadBack(Path sourceFile, Path tarPath) throws IOException {
		ByteArrayOutputStream byteStream = new ByteArrayOutputStream();
		try (TarArchiveOutputStream tarStream = new TarArchiveOutputStream(byteStream)) {
			exporter.writeFileToTar(tarStream, sourceFile, tarPath);
			tarStream.finish();
		}

		try (TarArchiveInputStream tarInput = new TarArchiveInputStream(new ByteArrayInputStream(byteStream.toByteArray()))) {
			TarArchiveEntry entry = tarInput.getNextEntry();
			byte[] content = IOUtils.toByteArray(tarInput);
			return Pair.of(entry, content);
		}
	}

	/**
	 * Minimal concrete subclass used to exercise the protected streaming overload from the test.
	 */
	private static final class TestExporter extends AbstractTarExporter<Void> {
		@Override protected void exportLogic(TarArchiveOutputStream tarStream, Void exportParameter) {
			// Not used by these tests.
		}
	}
}
