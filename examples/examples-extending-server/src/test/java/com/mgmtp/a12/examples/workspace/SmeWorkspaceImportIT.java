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
package com.mgmtp.a12.examples.workspace;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.DefaultResourceLoader;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.persistence.internal.DefaultDocumentRepository;
import com.mgmtp.a12.dataservices.exception.ExceptionCodes;
import com.mgmtp.a12.dataservices.exception.ExceptionMessages;
import com.mgmtp.a12.dataservices.exception.IntegrityException;
import com.mgmtp.a12.dataservices.internal.service.DataServicesSmeWorkspaceConverter;
import com.mgmtp.a12.dataservices.internal.service.SmeWorkspaceImportService;
import com.mgmtp.a12.dataservices.wcf.WorkspaceFactory;
import com.mgmtp.a12.dataservices.wcf.domain.FileTuple;
import com.mgmtp.a12.dataservices.wcf.domain.Workspace;
import com.mgmtp.a12.examples.AbstractITBase;

import static com.mgmtp.a12.dataservices.constants.SmeWorkspaceConstants.ATTACHMENTS_DIR;
import static com.mgmtp.a12.dataservices.constants.SmeWorkspaceConstants.DATA_DIR;
import static com.mgmtp.a12.dataservices.constants.SmeWorkspaceConstants.DOCUMENTS_DIR;
import static com.mgmtp.a12.dataservices.constants.SmeWorkspaceConstants.JSON_EXTENSION;
import static com.mgmtp.a12.dataservices.constants.SmeWorkspaceConstants.LINKS_DIR;
import static com.mgmtp.a12.dataservices.constants.SmeWorkspaceConstants.META_DIR;
import static com.mgmtp.a12.dataservices.constants.SmeWorkspaceConstants.MODELS_DIR;
import static com.mgmtp.a12.dataservices.constants.SmeWorkspaceConstants.ROLES_FILE;
import static com.mgmtp.a12.dataservices.constants.SmeWorkspaceConstants.USER_DIR;
import static com.mgmtp.a12.dataservices.constants.SmeWorkspaceConstants.USERS_FILE;
import static com.mgmtp.a12.dataservices.constants.SmeWorkspaceConstants.WORKSPACEDATA_ITEMS_FILE;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNotNull;
import static org.testng.Assert.assertNull;
import static org.testng.Assert.expectThrows;

/**
 * Integration tests for the SME Workspace import pipeline.
 *
 * The pipeline processes a workspace tar through converters in a fixed order:
 *
 * - Order 0: `DataServicesSmeWorkspaceConverter` — stamps `outputPath` on DS-owned paths
 * - Order 10: `ExclusionsConverter` — handles exclusion settings
 * - Order 50: `KernelModelsConverter` — expands CDM model includes
 * - Order 60: `MetadataConverter` — processes model metadata
 * - Order 999: `WorkspaceStructureConverter` — transforms SME envelope documents to DS paths
 *
 * `ExampleExtendingServerApplication` excludes the order-50, order-60, and order-999
 * converters from component scanning, so this example application never runs kernel model
 * expansion or SME envelope restructuring. As a result, inputs that would otherwise fail
 * validation at those stages — a CDM including a model with more than one root group, or a
 * document already in DS export format instead of SME envelope format — are imported as-is
 * instead of being rejected.
 */
public class SmeWorkspaceImportIT extends AbstractITBase {

	// DS-owned paths used to verify the converter stamps outputPath
	private static final String DOC_PATH = DATA_DIR + "/" + DOCUMENTS_DIR + "/" + BUSINESS_PARTNER_DOCUMENT_MODEL_NAME + "/abc-uuid.json";
	private static final String LINK_PATH = DATA_DIR + "/" + LINKS_DIR + "/CoInsurer/xyz-uuid.json";
	private static final String META_PATH = DATA_DIR + "/" + META_DIR + "/" + WORKSPACEDATA_ITEMS_FILE;
	private static final String USER_PATH = DATA_DIR + "/" + USER_DIR + "/" + USERS_FILE;
	private static final String ROLE_PATH = DATA_DIR + "/" + USER_DIR + "/" + ROLES_FILE;
	private static final String ATTACHMENT_PATH = DATA_DIR + "/" + ATTACHMENTS_DIR + "/att-uuid.jpg";
	private static final String EXTERNAL_PATH = "settings.json";

	private static final String CONTRACT_CDM_MODEL_NAME = "ContractCDM";
	private static final String IMPORTED_DOCUMENT_ID = "imported-document-id";

	@Autowired private SmeWorkspaceImportService smeWorkspaceImportService;
	@Autowired private DefaultDocumentRepository defaultDocumentRepository;
	@Autowired private DataServicesSmeWorkspaceConverter dataServicesSmeWorkspaceConverter;

	/**
	 * Verifies the converter output directly: `DataServicesSmeWorkspaceConverter` must stamp
	 * `outputPath = key` on every DS-owned path (documents, links, meta, users, roles,
	 * attachments) and must leave non-DS paths (e.g. `settings.json`) untouched.
	 *
	 * This checks the intermediate converter state — what the workspace looks like after
	 * order-0 conversion, before any subsequent converter runs.
	 */
	@Test(description = "DataServicesSmeWorkspaceConverter should stamp outputPath on DS-owned paths only, leaving content unchanged")
	public void shouldStampOutputPathOnDsOwnedPathsOnly() {
		byte[] sampleContent = "{}".getBytes();
		WorkspaceFactory factory = WorkspaceFactory.getInstance();
		Workspace workspace = factory.createWorkspace();

		Map<String, FileTuple> files = workspace.getFiles();
		files.put(DOC_PATH, factory.createFileTuple(sampleContent));
		files.put(LINK_PATH, factory.createFileTuple(sampleContent));
		files.put(META_PATH, factory.createFileTuple(sampleContent));
		files.put(USER_PATH, factory.createFileTuple(sampleContent));
		files.put(ROLE_PATH, factory.createFileTuple(sampleContent));
		files.put(ATTACHMENT_PATH, factory.createFileTuple(sampleContent));
		files.put(EXTERNAL_PATH, factory.createFileTuple(sampleContent));

		Workspace converted = dataServicesSmeWorkspaceConverter.convert(workspace);

		assertEquals(converted.getFiles().get(DOC_PATH).getOutputPath(), DOC_PATH,
			"documents path must get outputPath stamped");
		assertEquals(converted.getFiles().get(LINK_PATH).getOutputPath(), LINK_PATH,
			"links path must get outputPath stamped");
		assertEquals(converted.getFiles().get(META_PATH).getOutputPath(), META_PATH,
			"meta path must get outputPath stamped");
		assertEquals(converted.getFiles().get(USER_PATH).getOutputPath(), USER_PATH,
			"users path must get outputPath stamped");
		assertEquals(converted.getFiles().get(ROLE_PATH).getOutputPath(), ROLE_PATH,
			"roles path must get outputPath stamped");
		assertEquals(converted.getFiles().get(ATTACHMENT_PATH).getOutputPath(), ATTACHMENT_PATH,
			"attachments path must get outputPath stamped");
		assertNull(converted.getFiles().get(EXTERNAL_PATH).getOutputPath(),
			"non-DS path must not get outputPath stamped");
		for (Map.Entry<String, FileTuple> entry : converted.getFiles().entrySet()) {
			assertEquals(entry.getValue().getContent(), sampleContent,
				"converter must not modify file content for: " + entry.getKey());
		}
	}

	/**
	 * Verifies that a CDM model referencing another model with more than one root group no
	 * longer fails, because `KernelModelsConverter` (order 50) is excluded from component
	 * scanning in `ExampleExtendingServerApplication` and therefore never runs.
	 *
	 * The `ContractCDM` from `dataservices-test-resources` uses `includeConfig` to reference
	 * the `Contract` model. `Contract` is a DS-exported model that carries `__meta` as a
	 * second root group alongside `ContractRoot`. With the kernel expansion converter
	 * disabled, the root-group count is never checked and `includeConfig` is never expanded,
	 * so the raw `ContractCDM` model is persisted as-is.
	 */
	@Test(description = "Should succeed when CDM includes a model with more than one root group because KernelModelsConverter is disabled")
	public void shouldSucceedWhenCdmIncludesModelWithMultipleRootGroups() throws IOException {
		DefaultResourceLoader loader = new DefaultResourceLoader();
		ByteArrayOutputStream buffer = new ByteArrayOutputStream();

		try (GzipCompressorOutputStream gzOut = new GzipCompressorOutputStream(buffer);
			TarArchiveOutputStream tar = new TarArchiveOutputStream(gzOut)) {

			// ContractCDM has includeConfig pointing to Contract.
			// Contract carries two root groups (ContractRoot + __meta) because it is a DS-exported
			// model. With KernelModelsConverter disabled, this is never validated or expanded.
			writeTarEntry(tar, DATA_DIR + "/" + MODELS_DIR + "/ContractCDM" + JSON_EXTENSION,
				loader.getResource("classpath:models/cdm/ContractCDM.json").getContentAsByteArray());
			writeTarEntry(tar, DATA_DIR + "/" + MODELS_DIR + "/Contract" + JSON_EXTENSION,
				loader.getResource("classpath:models/document/Contract.json").getContentAsByteArray());

			tar.finish();
			gzOut.finish();
		}

		smeWorkspaceImportService.importData(new ByteArrayInputStream(buffer.toByteArray()));

		assertNotNull(modelService.load(CONTRACT_CDM_MODEL_NAME),
			"ContractCDM must be persisted even though Contract has multiple root groups, because KernelModelsConverter is disabled");
	}

	/**
	 * Verifies that a document in DS export format (`\{"businessPartner":\{...\}\}`, no
	 * `documentModelName`/`document` envelope) no longer fails, because
	 * `WorkspaceStructureConverter` (order 999) is excluded from component scanning in
	 * `ExampleExtendingServerApplication` and therefore never runs.
	 *
	 * Without this converter, the raw DS export format content is imported as-is instead of
	 * being unwrapped from an SME envelope, so the import succeeds. The content is keyed by
	 * `businessPartner`, the actual root group name of the `BusinessPartner-document` model
	 * (`PARTNER_DOCUMENT_FILE` is not reusable here: it is shaped for the unrelated
	 * `BusinessPartner` model, whose root group is named `BusinessPartnerRoot`).
	 */
	@Test(description = "Should succeed when document is in DS export format because WorkspaceStructureConverter is disabled")
	public void shouldSucceedWhenDocumentIsInDsExportFormat() throws IOException {
		DefaultResourceLoader loader = new DefaultResourceLoader();
		ByteArrayOutputStream buffer = new ByteArrayOutputStream();

		try (GzipCompressorOutputStream gzOut = new GzipCompressorOutputStream(buffer);
			TarArchiveOutputStream tar = new TarArchiveOutputStream(gzOut)) {

			writeTarEntry(tar, DATA_DIR + "/" + MODELS_DIR + "/" + BUSINESS_PARTNER_DOCUMENT_MODEL_NAME + JSON_EXTENSION,
				loader.getResource("classpath:" + MODEL_PATH + "document/" + BUSINESS_PARTNER_DOCUMENT_MODEL_NAME + JSON_EXTENSION).getContentAsByteArray());
			// DS export format: {"businessPartner":{...}} — no "documentModelName" field.
			// With WorkspaceStructureConverter disabled, this is imported as-is.
			writeTarEntry(tar, DATA_DIR + "/" + DOCUMENTS_DIR + "/" + BUSINESS_PARTNER_DOCUMENT_MODEL_NAME + "/ds-export-format.json",
				("{\"" + BUSINESS_PARTNER_ROLE + "\":{\"id\":\"Tester\",\"name\":\"Tester\"}}").getBytes());
			writeTarEntry(tar, "auth/" + USERS_FILE,
				loader.getResource("classpath:workspace/auth/users.yaml").getContentAsByteArray());
			writeTarEntry(tar, "auth/" + ROLES_FILE,
				loader.getResource("classpath:workspace/auth/roles.yaml").getContentAsByteArray());

			tar.finish();
			gzOut.finish();
		}

		smeWorkspaceImportService.importData(new ByteArrayInputStream(buffer.toByteArray()));

		List<DocumentReference> refs = defaultDocumentRepository.findAllDocRefsForModel(BUSINESS_PARTNER_DOCUMENT_MODEL_NAME);
		assertEquals(refs.size(), 1, "Exactly one BusinessPartner document must be imported even in DS export format, because WorkspaceStructureConverter is disabled");
	}

	/**
	 * Verifies that a second import of the same archive fails, because the Document Id from the archive is already in use.
	 *
	 * The Document from the first import stays the only stored Document.
	 */
	@Test(description = "Should fail the import with the Document Id message when a Document Id from the archive is in use")
	public void shouldFailImportWhenDocumentIdFromArchiveIsInUse() throws IOException {
		testEnvironmentCleaner.cleanUpTestEnvironment(dataSource, cacheManager);
		try {
			// Given
			List<DocumentReference> importedDocRefs = List.of(new DocumentReference(BUSINESS_PARTNER_DOCUMENT_MODEL_NAME, IMPORTED_DOCUMENT_ID));
			byte[] archive = createBusinessPartnerArchive();
			smeWorkspaceImportService.importData(new ByteArrayInputStream(archive));
			assertEquals(defaultDocumentRepository.findAllDocRefsForModel(BUSINESS_PARTNER_DOCUMENT_MODEL_NAME), importedDocRefs);

			// When
			IntegrityException exception = expectThrows(IntegrityException.class,
				() -> smeWorkspaceImportService.importData(new ByteArrayInputStream(archive)));

			// Then
			assertEquals(exception.getCode(), ExceptionCodes.INTEGRITY_EXCEPTION_CODE);
			assertEquals(exception.getMessage(), ExceptionMessages.DOCUMENT_ID_IN_USE_MESSAGE.formatted(IMPORTED_DOCUMENT_ID));
			assertEquals(defaultDocumentRepository.findAllDocRefsForModel(BUSINESS_PARTNER_DOCUMENT_MODEL_NAME), importedDocRefs);
		} finally {
			testEnvironmentCleaner.cleanUpTestEnvironment(dataSource, cacheManager);
		}
	}

	private byte[] createBusinessPartnerArchive() throws IOException {
		DefaultResourceLoader loader = new DefaultResourceLoader();
		ByteArrayOutputStream buffer = new ByteArrayOutputStream();

		try (GzipCompressorOutputStream gzOut = new GzipCompressorOutputStream(buffer);
			TarArchiveOutputStream tar = new TarArchiveOutputStream(gzOut)) {

			writeTarEntry(tar, DATA_DIR + "/" + MODELS_DIR + "/" + BUSINESS_PARTNER_DOCUMENT_MODEL_NAME + JSON_EXTENSION,
				loader.getResource("classpath:" + MODEL_PATH + "document/" + BUSINESS_PARTNER_DOCUMENT_MODEL_NAME + JSON_EXTENSION).getContentAsByteArray());
			writeTarEntry(tar, DATA_DIR + "/" + DOCUMENTS_DIR + "/" + BUSINESS_PARTNER_DOCUMENT_MODEL_NAME + "/" + IMPORTED_DOCUMENT_ID + JSON_EXTENSION,
				("{\"" + BUSINESS_PARTNER_ROLE + "\":{\"id\":\"Tester\",\"name\":\"Tester\"}}").getBytes());
			writeTarEntry(tar, "auth/" + USERS_FILE,
				loader.getResource("classpath:workspace/auth/users.yaml").getContentAsByteArray());
			writeTarEntry(tar, "auth/" + ROLES_FILE,
				loader.getResource("classpath:workspace/auth/roles.yaml").getContentAsByteArray());

			tar.finish();
			gzOut.finish();
		}
		return buffer.toByteArray();
	}

	private static void writeTarEntry(TarArchiveOutputStream tar, String entryName, byte[] content) throws IOException {
		TarArchiveEntry entry = new TarArchiveEntry(entryName);
		entry.setSize(content.length);
		tar.putArchiveEntry(entry);
		tar.write(content);
		tar.closeArchiveEntry();
	}
}
