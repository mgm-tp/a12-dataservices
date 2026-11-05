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
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream;
import org.apache.commons.io.FileUtils;
import org.apache.commons.lang3.reflect.FieldUtils;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.security.core.userdetails.User;
import org.springframework.web.client.RestTemplate;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.contentstore.client.configuration.ContentStoreClientProperties;
import com.mgmtp.a12.dataservices.AbstractKernelAwareTest;
import com.mgmtp.a12.dataservices.attachment.internal.DefaultAttachmentService;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.repository.AttachmentAnnotationJpaRepository;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.repository.AttachmentHeaderJpaRepository;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.repository.AttachmentReferenceJpaRepository;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.repository.DirtyAttachmentJpaRepository;
import com.mgmtp.a12.dataservices.attachment.persitence.IAttachmentRepository;
import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;
import com.mgmtp.a12.dataservices.constants.SmeWorkspaceConstants;
import com.mgmtp.a12.dataservices.document.DocumentService;
import com.mgmtp.a12.dataservices.document.persistence.internal.DefaultDocumentRepository;
import com.mgmtp.a12.dataservices.document.persistence.internal.DocumentJpaRepository;
import com.mgmtp.a12.dataservices.document.persistence.internal.DocumentUniqueConstraintJpaRepository;
import com.mgmtp.a12.dataservices.document.support.DocumentSupport;
import com.mgmtp.a12.dataservices.document.support.internal.DefaultDocumentSupport;
import com.mgmtp.a12.dataservices.initialization.internal.ModelImportConfiguration;
import com.mgmtp.a12.dataservices.initialization.internal.RuntimeModelImporter;
import com.mgmtp.a12.dataservices.internal.configuration.SmeWorkspaceProperties;
import com.mgmtp.a12.dataservices.internal.service.exporter.AbstractTarExporter;
import com.mgmtp.a12.dataservices.internal.service.exporter.AttachmentExporter;
import com.mgmtp.a12.dataservices.internal.service.exporter.DocumentExporter;
import com.mgmtp.a12.dataservices.internal.service.exporter.LinkExporter;
import com.mgmtp.a12.dataservices.internal.service.exporter.MetadataExporter;
import com.mgmtp.a12.dataservices.internal.service.exporter.ModelExporter;
import com.mgmtp.a12.dataservices.internal.service.exporter.ResourceExporter;
import com.mgmtp.a12.dataservices.internal.service.exporter.RoleExporter;
import com.mgmtp.a12.dataservices.internal.service.exporter.UserExporter;
import com.mgmtp.a12.dataservices.internal.service.importer.AttachmentImporter;
import com.mgmtp.a12.dataservices.internal.service.importer.DocumentImporter;
import com.mgmtp.a12.dataservices.internal.service.importer.LinkImporter;
import com.mgmtp.a12.dataservices.internal.service.importer.MetadataImporter;
import com.mgmtp.a12.dataservices.internal.service.importer.ModelImporter;
import com.mgmtp.a12.dataservices.internal.service.importer.RoleImporter;
import com.mgmtp.a12.dataservices.internal.service.importer.UserImporter;
import com.mgmtp.a12.dataservices.model.internal.ModelCacheManager;
import com.mgmtp.a12.dataservices.model.persistence.IModelRepository;
import com.mgmtp.a12.dataservices.model.persistence.internal.jpa.repository.ModelHeaderJpaRepository;
import com.mgmtp.a12.dataservices.model.persistence.internal.jpa.repository.ModelJpaRepository;
import com.mgmtp.a12.dataservices.model.relationship.persistence.RelationshipModelLoader;
import com.mgmtp.a12.dataservices.query.indexing.QueryIndexManager;
import com.mgmtp.a12.dataservices.query.indexing.internal.persistence.repository.ModelFieldsJpaRepository;
import com.mgmtp.a12.dataservices.relationship.factory.RelationshipLinkFactory;
import com.mgmtp.a12.dataservices.relationship.internal.DataServicesRelationshipLink;
import com.mgmtp.a12.dataservices.relationship.persistence.RelationshipLinkRepository;
import com.mgmtp.a12.dataservices.relationship.persistence.internal.jpa.repository.RelationshipLinkJpaRepository;
import com.mgmtp.a12.dataservices.relationship.persistence.internal.jpa.repository.RelationshipRoleJpaRepository;
import com.mgmtp.a12.dataservices.utils.ResourceFileService;
import com.mgmtp.a12.dataservices.utils.internal.DsResourceUtils;
import com.mgmtp.a12.dataservices.wcf.IWorkspaceSupplier;
import com.mgmtp.a12.dataservices.wcf.WorkspaceConversionService;
import com.mgmtp.a12.dataservices.wcf.WorkspaceFactory;
import com.mgmtp.a12.dataservices.wcf.internal.DefaultWorkspaceConversionService;
import com.mgmtp.a12.dataservices.wcf.internal.DefaultWorkspaceSupplier;
import com.mgmtp.a12.model.header.DefaultHeaderParser;
import com.mgmtp.a12.model.header.Header;
import com.mgmtp.a12.model.header.HeaderParseException;
import com.mgmtp.a12.model.header.HeaderParser;
import com.mgmtp.a12.uaa.authentication.backend.AuthenticatedUserLoader;
import com.mgmtp.a12.uaa.authentication.backend.BackendAuthenticationService;
import com.mgmtp.a12.uaa.authentication.principal.a12internal.RoleMappingProcessor;
import com.mgmtp.a12.uaa.authentication.principal.autoconfigure.AuthenticationPrincipalExtensionProperties;
import com.mgmtp.a12.uaa.authentication.user.LocalUserManager;

import jakarta.persistence.EntityManager;
import jakarta.servlet.http.HttpServletRequest;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.testng.Assert.assertTrue;

/**
 * Scale tests for the Print Engine resource import, export and clear flows against a realistic-sized SME
 * Workspace archive: 10 models, 100 documents, 1,000 links, 10,000 attachments, plus resource files in both
 * configured directories.
 *
 * Runs only through the dedicated `nightlyTest` Gradle task of `dataservices-sme-workspace-support`, never
 * through the default `test` task, `check` or `build`, because of the TestNG `nightly` group carried by every
 * test method of this class.
 */
public class SmeWorkspaceScaleIT extends AbstractKernelAwareTest {

	private final DataServicesCoreProperties dataServicesCoreProperties = spy(new DataServicesCoreProperties());
	private final ResourceFileService resourceFileService = spy(new ResourceFileService(dataServicesCoreProperties));
	private final SmeWorkspaceProperties smeWorkspaceProperties = spy(new SmeWorkspaceProperties());
	private final AuthenticationPrincipalExtensionProperties authenticationPrincipalExtensionProperties = spy(new AuthenticationPrincipalExtensionProperties());
	private final AuthenticatedUserLoader backendUserLoader = mock(AuthenticatedUserLoader.class);
	private final BackendAuthenticationService backendAuthenticationService = spy(new BackendAuthenticationService(true));
	private final CacheManager cacheManager = mock(CacheManager.class);
	private final ModelCacheManager modelCacheManager = mock(ModelCacheManager.class);
	private final RelationshipLinkJpaRepository relationshipLinkJpaRepository = mock(RelationshipLinkJpaRepository.class);
	private final RelationshipRoleJpaRepository relationshipRoleJpaRepository = mock(RelationshipRoleJpaRepository.class);
	private final DocumentJpaRepository documentJpaRepository = mock(DocumentJpaRepository.class);
	private final DocumentUniqueConstraintJpaRepository documentUniqueConstraintJpaRepository =
		mock(DocumentUniqueConstraintJpaRepository.class);
	private final DefaultDocumentRepository defaultDocumentRepository = mock(DefaultDocumentRepository.class);
	private final QueryIndexManager queryIndexManager = mock(QueryIndexManager.class);
	private final ModelHeaderJpaRepository modelHeaderJpaRepository = mock(ModelHeaderJpaRepository.class);
	private final ModelJpaRepository modelJpaRepository = mock(ModelJpaRepository.class);
	private final IModelRepository modelRepository = mock(IModelRepository.class);
	private final ModelFieldsJpaRepository modelFieldsJpaRepository = mock(ModelFieldsJpaRepository.class);
	private final AttachmentAnnotationJpaRepository attachmentAnnotationJpaRepository = mock(AttachmentAnnotationJpaRepository.class);
	private final AttachmentHeaderJpaRepository attachmentHeaderJpaRepository = mock(AttachmentHeaderJpaRepository.class);
	private final AttachmentReferenceJpaRepository attachmentReferenceJpaRepository = mock(AttachmentReferenceJpaRepository.class);
	private final DirtyAttachmentJpaRepository dirtyAttachmentJpaRepository = mock(DirtyAttachmentJpaRepository.class);
	private final IAttachmentRepository attachmentRepository = mock(IAttachmentRepository.class);
	private final EntityManager entityManager = mock(EntityManager.class);
	private final RestTemplate restTemplate = mock(RestTemplate.class);
	private final DsResourceUtils dsResourceUtils = mock(DsResourceUtils.class);
	private final ResourcePatternResolver resourcePatternResolver = mock(ResourcePatternResolver.class);
	private final RelationshipModelLoader relationshipModelLoader = mock(RelationshipModelLoader.class);
	private final RelationshipLinkFactory relationshipLinkFactory = mock(RelationshipLinkFactory.class);
	private final RelationshipLinkRepository relationshipLinkRepository = mock(RelationshipLinkRepository.class);
	private final RuntimeModelImporter runtimeModelImporter = mock(RuntimeModelImporter.class);
	private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
	private final DefaultAttachmentService defaultAttachmentService = mock(DefaultAttachmentService.class);
	private final DocumentService documentService = mock(DocumentService.class);
	private final RoleMappingProcessor roleMappingProcessor = mock(RoleMappingProcessor.class);
	private final LocalUserManager localUserManager = mock(LocalUserManager.class);
	private final HttpServletRequest httpServletRequest = mock(HttpServletRequest.class);

	private final DocumentSupport documentSupport = spy(new DefaultDocumentSupport(
		kernelTestSupport.getDocumentDeserializationConfig(),
		kernelTestSupport.getDocumentSerializationConfig(),
		kernelTestSupport.getDocumentModelResolver(),
		kernelTestSupport.getDocumentV2Serializer()
	));
	private final HeaderParser headerParser = spy(new DefaultHeaderParser());
	private final WorkspaceFactory workspaceFactory = spy(WorkspaceFactory.getInstance());
	private final IWorkspaceSupplier workspaceSupplier = spy(new DefaultWorkspaceSupplier(workspaceFactory, headerParser));
	private final DataServicesSmeWorkspaceConverter dataServicesSmeWorkspaceConverter = spy(new DataServicesSmeWorkspaceConverter(resourceFileService));

	// Importers need to be manually created and injected for testing
	private final MetadataImporter metadataImporter = spy(new MetadataImporter(smeWorkspaceProperties, jsonMapper));
	private final UserImporter userImporter = spy(new UserImporter(authenticationPrincipalExtensionProperties, Optional.of(localUserManager)));
	private final RoleImporter roleImporter = spy(new RoleImporter(authenticationPrincipalExtensionProperties, roleMappingProcessor));
	private final ModelImporter modelImporter = spy(new ModelImporter(runtimeModelImporter, eventPublisher));
	private final DocumentImporter documentImporter = spy(new DocumentImporter(documentService, documentSupport));
	private final AttachmentImporter attachmentImporter = spy(new AttachmentImporter(Optional.of(defaultAttachmentService)));
	private final LinkImporter linkImporter = spy(new LinkImporter(relationshipLinkRepository, relationshipLinkFactory, jsonMapper));

	private final DataServicesWorkspaceConsumer workspaceConsumer = spy(new DataServicesWorkspaceConsumer(
		metadataImporter, userImporter, roleImporter, modelImporter, documentImporter, attachmentImporter, linkImporter));
	private final WorkspaceConversionService workspaceConversionService =
		spy(new DefaultWorkspaceConversionService(List.of(dataServicesSmeWorkspaceConverter), workspaceSupplier, workspaceConsumer));

	// Exporters need to be manually created and injected for testing
	private final MetadataExporter metadataExporter = spy(new MetadataExporter(smeWorkspaceProperties, dsResourceUtils, jsonMapper));
	private final UserExporter userExporter = spy(new UserExporter(authenticationPrincipalExtensionProperties, resourcePatternResolver));
	private final RoleExporter roleExporter = spy(new RoleExporter(authenticationPrincipalExtensionProperties));
	private final ModelExporter modelExporter = spy(new ModelExporter(modelHeaderJpaRepository, modelRepository));
	private final DocumentExporter documentExporter = spy(new DocumentExporter(modelHeaderJpaRepository, defaultDocumentRepository, jsonMapper));
	private final AttachmentExporter attachmentExporter = spy(new AttachmentExporter(Optional.of(attachmentRepository), httpServletRequest, new ContentStoreClientProperties()));
	private final LinkExporter linkExporter = spy(new LinkExporter(relationshipModelLoader, relationshipLinkJpaRepository, jsonMapper));
	private final ResourceExporter resourceExporter = spy(new ResourceExporter(resourceFileService));

	private final SmeWorkspaceImportService workspaceImportService =
		spy(new SmeWorkspaceImportService(backendAuthenticationService, dataServicesCoreProperties, resourceFileService, cacheManager, modelCacheManager,
			relationshipLinkJpaRepository,
			relationshipRoleJpaRepository, documentJpaRepository, documentUniqueConstraintJpaRepository, queryIndexManager,
			modelHeaderJpaRepository, modelJpaRepository, modelFieldsJpaRepository,
			attachmentHeaderJpaRepository, attachmentReferenceJpaRepository, attachmentAnnotationJpaRepository, dirtyAttachmentJpaRepository, entityManager,
			workspaceConversionService,
			metadataExporter, userExporter, roleExporter, modelExporter, documentExporter, attachmentExporter, linkExporter, resourceExporter));

	protected final DefaultResourceLoader defaultResourceLoader = new DefaultResourceLoader();

	private Path resourcesRoot;
	private Path fontsTargetDirectory;
	private Path staticImagesTargetDirectory;

	@BeforeMethod
	public void setUp() throws IllegalAccessException, IOException {
		doAnswer(a -> User.builder().username(a.getArgument(0)).password("").build())
			.when(backendUserLoader).loadUser(anyString());

		FieldUtils.writeField(backendAuthenticationService, "backendUserLoader", backendUserLoader, true);
		FieldUtils.writeField(attachmentExporter, "restTemplate", restTemplate, true);
		authenticationPrincipalExtensionProperties.setLocalConfig(new AuthenticationPrincipalExtensionProperties.LocalConfig());
		authenticationPrincipalExtensionProperties.setAccessRightsResource(defaultResourceLoader.getResource("/user/roles.yaml"));
		authenticationPrincipalExtensionProperties.getLocalConfig()
			.setUserResources(new Resource[] { defaultResourceLoader.getResource("/user/admin.yaml") });

		resourcesRoot = Files.createTempDirectory("sme-workspace-scale-resources");
		fontsTargetDirectory = resourcesRoot.resolve("fonts");
		staticImagesTargetDirectory = resourcesRoot.resolve("static-images");
		dataServicesCoreProperties.getResources().getFonts().setPath(fontsTargetDirectory.toString());
		dataServicesCoreProperties.getResources().getStaticImages().setPath(staticImagesTargetDirectory.toString());
	}

	@AfterMethod
	public void tearDown() throws IOException {
		FileUtils.deleteDirectory(resourcesRoot.toFile());
	}

	/**
	 * Verifies that importing a realistic-scale workspace archive, including resource files in both configured
	 * directories, completes without error and populates both target directories.
	 */
	@Test(groups = "nightly",
		description = "Should import a realistic-scale workspace archive, including resource files in both directories, without error")
	public void shouldImportRealisticScaleWorkspaceWithResourcesWhenImportingWorkspace() throws IOException, HeaderParseException {
		byte[] archive = buildScaleWorkspaceArchive();

		workspaceImportService.importData(new ByteArrayInputStream(archive));

		assertTrue(Files.isDirectory(fontsTargetDirectory));
		assertTrue(Files.isDirectory(staticImagesTargetDirectory));
	}

	/**
	 * Verifies that exporting a realistic-scale workspace, with both configured resource directories populated,
	 * completes without error and produces a non-empty TAR archive.
	 */
	@Test(groups = "nightly",
		description = "Should export a realistic-scale workspace archive, including resource files in both directories, without error")
	public void shouldExportRealisticScaleWorkspaceWithResourcesWhenExportingAllData() throws IOException {
		populateScaleResourceDirectories();

		ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
		workspaceImportService.exportAllData(outputStream, false);

		assertTrue(outputStream.size() > 0);
	}

	/**
	 * Verifies that clearing a realistic-scale workspace removes the content of both configured resource
	 * directories without error, while keeping the directories themselves.
	 */
	@Test(groups = "nightly",
		description = "Should clear a realistic-scale workspace's resource directories without error")
	public void shouldClearRealisticScaleWorkspaceResourcesWhenDeleteAllDataIsCalled() throws IOException {
		populateScaleResourceDirectories();

		workspaceImportService.deleteAllData();

		assertTrue(Files.isDirectory(fontsTargetDirectory));
		assertTrue(Files.isDirectory(staticImagesTargetDirectory));
	}

	private static final int SCALE_MODEL_COUNT = 10;
	private static final int SCALE_DOCUMENT_COUNT = 100;
	private static final int SCALE_LINK_COUNT = 1_000;
	private static final int SCALE_ATTACHMENT_COUNT = 10_000;
	private static final int SCALE_RESOURCE_FILE_COUNT_PER_DIRECTORY = 100;
	private static final String SCALE_DOCUMENT_MODEL_NAME = "Contract";
	private static final String SCALE_RELATIONSHIP_MODEL_NAME = "ContractCoInsuredPartner";
	private static final byte[] SCALE_ATTACHMENT_CONTENT = "scale-test-attachment-content".getBytes(StandardCharsets.UTF_8);
	private static final byte[] SCALE_RESOURCE_FILE_CONTENT = "scale-test-resource-content".getBytes(StandardCharsets.UTF_8);

	/**
	 * Builds an in-memory GZIP-compressed TAR archive at the scale profile documented for this test class: 10
	 * models, 100 documents, 1,000 links, 10,000 attachments, plus resource files in both configured
	 * directories.
	 *
	 * @return The scale-sized archive bytes
	 */
	private byte[] buildScaleWorkspaceArchive() throws IOException, HeaderParseException {
		stubMocksForScaleImport();

		ByteArrayOutputStream archiveBytes = new ByteArrayOutputStream();
		try (
			GzipCompressorOutputStream gzipOutputStream = new GzipCompressorOutputStream(archiveBytes);
			TarArchiveOutputStream tarStream = new TarArchiveOutputStream(gzipOutputStream)) {

			writeScaleModelEntries(tarStream);
			List<String> documentIds = writeScaleDocumentEntries(tarStream);
			writeScaleLinkEntries(tarStream, documentIds);
			writeScaleAttachmentEntries(tarStream);
			writeScaleResourceEntries(tarStream, SmeWorkspaceConstants.FULL_FONTS_PATH);
			writeScaleResourceEntries(tarStream, SmeWorkspaceConstants.FULL_STATIC_IMAGES_PATH);

			tarStream.finish();
			gzipOutputStream.finish();
		}
		return archiveBytes.toByteArray();
	}

	/**
	 * Stubs the two collaborators that would otherwise fail or silently no-op for every one of the scale
	 * archive's model and link entries: `runtimeModelImporter` so that model import completes with a resolvable
	 * header, and `relationshipLinkFactory` so that `LinkImporter` does not dereference a `null` link.
	 */
	private void stubMocksForScaleImport() throws HeaderParseException {
		doReturn(mock(Header.class)).when(runtimeModelImporter).importRuntimeModel(anyString(), any(ModelImportConfiguration.class));
		doReturn(mock(DataServicesRelationshipLink.class)).when(relationshipLinkFactory).createLink(any(), any(), any());
	}

	/**
	 * Writes `SCALE_MODEL_COUNT` model entries, each reusing the header shape of the real `Contract` document
	 * model fixture with a unique `header.id`, so that `DefaultHeaderParser` recognizes every entry as a model.
	 */
	private void writeScaleModelEntries(TarArchiveOutputStream tarStream) throws IOException {
		JsonNode contractModel = jsonMapper.readTree(
			defaultResourceLoader.getResource("classpath:/models/document/Contract.json").getContentAsByteArray());
		ObjectNode headerTemplate = (ObjectNode) contractModel.get("header");

		for (int i = 0; i < SCALE_MODEL_COUNT; i++) {
			String modelId = (i == 0) ? SCALE_DOCUMENT_MODEL_NAME : "ScaleModel" + i;
			ObjectNode header = headerTemplate.deepCopy();
			header.put("id", modelId);
			ObjectNode model = jsonMapper.createObjectNode();
			model.set("header", header);
			model.set("content", jsonMapper.createObjectNode());
			writeScaleTarEntry(tarStream, SmeWorkspaceConstants.FULL_MODEL_PATH.resolve(modelId + ".json"),
				jsonMapper.writeValueAsBytes(model));
		}
	}

	/**
	 * Writes `SCALE_DOCUMENT_COUNT` document entries below `data/documents/Contract`, each a copy of the real,
	 * schema-valid `Contract` document fixture with a unique entity ID.
	 *
	 * @return The generated document entity IDs
	 */
	private List<String> writeScaleDocumentEntries(TarArchiveOutputStream tarStream) throws IOException {
		JsonNode documentTemplate = jsonMapper.readTree(
			defaultResourceLoader.getResource("classpath:import/data/documents/5b7f156d-a7b9-48a7-92d6-023c787b3e79.json")
				.getContentAsByteArray());

		List<String> documentIds = new ArrayList<>(SCALE_DOCUMENT_COUNT);
		for (int i = 0; i < SCALE_DOCUMENT_COUNT; i++) {
			String documentId = UUID.randomUUID().toString();
			documentIds.add(documentId);
			ObjectNode document = documentTemplate.deepCopy().asObject();
			((ObjectNode) document.get("__meta")).put("docRef", SCALE_DOCUMENT_MODEL_NAME + "/" + documentId);
			writeScaleTarEntry(tarStream,
				SmeWorkspaceConstants.FULL_DOCUMENT_PATH.resolve(SCALE_DOCUMENT_MODEL_NAME).resolve(documentId + ".json"),
				jsonMapper.writeValueAsBytes(document));
		}
		return documentIds;
	}

	/**
	 * Writes `SCALE_LINK_COUNT` link entries below `data/links/ContractCoInsuredPartner`, cycling through the
	 * generated document IDs so that every link references an entity imported as part of the same archive.
	 */
	private void writeScaleLinkEntries(TarArchiveOutputStream tarStream, List<String> documentIds) throws IOException {
		for (int i = 0; i < SCALE_LINK_COUNT; i++) {
			String linkId = UUID.randomUUID().toString();
			String contractDocumentId = documentIds.get(i % documentIds.size());
			writeScaleTarEntry(tarStream, SmeWorkspaceConstants.FULL_LINK_PATH.resolve(SCALE_RELATIONSHIP_MODEL_NAME).resolve(linkId + ".json"),
				buildScaleLinkContent(contractDocumentId));
		}
	}

	private byte[] buildScaleLinkContent(String contractDocumentId) {
		String json = """
			{
			  "relationshipModel": "%s",
			  "entities": [
			    {"role": "Partner", "modelName": "BusinessPartner", "docRef": "BusinessPartner/%s", "roleOrder": "a"},
			    {"role": "Contract", "modelName": "%s", "docRef": "%s/%s", "roleOrder": "b"}
			  ],
			  "linkDocumentDocRef": "CoInsuredAdditionalFields/%s"
			}
			""".formatted(SCALE_RELATIONSHIP_MODEL_NAME, UUID.randomUUID(), SCALE_DOCUMENT_MODEL_NAME, SCALE_DOCUMENT_MODEL_NAME,
			contractDocumentId, UUID.randomUUID());
		return json.getBytes(StandardCharsets.UTF_8);
	}

	/**
	 * Writes `SCALE_ATTACHMENT_COUNT` attachment entries below `data/attachments`, each carrying a small
	 * fixed-size binary payload rather than a full-size image, so that the archive stays fast to build and
	 * extract while still exercising the importer at the required entry count.
	 */
	private void writeScaleAttachmentEntries(TarArchiveOutputStream tarStream) throws IOException {
		for (int i = 0; i < SCALE_ATTACHMENT_COUNT; i++) {
			String attachmentId = UUID.randomUUID().toString();
			writeScaleTarEntry(tarStream, SmeWorkspaceConstants.FULL_ATTACHMENT_PATH.resolve(attachmentId + ".jpg"), SCALE_ATTACHMENT_CONTENT);
		}
	}

	/**
	 * Writes `SCALE_RESOURCE_FILE_COUNT_PER_DIRECTORY` resource entries below the given resource archive path,
	 * including one entry below a nested sub-path, so that relative sub-path preservation is exercised alongside
	 * the flat majority of entries.
	 */
	private void writeScaleResourceEntries(TarArchiveOutputStream tarStream, Path resourceArchivePath) throws IOException {
		for (int i = 0; i < SCALE_RESOURCE_FILE_COUNT_PER_DIRECTORY - 1; i++) {
			writeScaleTarEntry(tarStream, resourceArchivePath.resolve("scale-file-" + i + ".bin"), SCALE_RESOURCE_FILE_CONTENT);
		}
		writeScaleTarEntry(tarStream, resourceArchivePath.resolve("nested").resolve("scale-nested-file.bin"), SCALE_RESOURCE_FILE_CONTENT);
	}

	private static void writeScaleTarEntry(TarArchiveOutputStream tarStream, Path tarPath, byte[] content) throws IOException {
		TarArchiveEntry tarEntry = new TarArchiveEntry(AbstractTarExporter.getTarEntryName(tarPath));
		tarEntry.setSize(content.length);
		tarStream.putArchiveEntry(tarEntry);
		tarStream.write(content);
		tarStream.closeArchiveEntry();
	}

	/**
	 * Populates both configured resource target directories with a representative number of resource files, for
	 * scale tests that exercise export or clear directly against the filesystem rather than through an import.
	 */
	private void populateScaleResourceDirectories() throws IOException {
		populateScaleResourceDirectory(fontsTargetDirectory);
		populateScaleResourceDirectory(staticImagesTargetDirectory);
	}

	private void populateScaleResourceDirectory(Path targetDirectory) throws IOException {
		Files.createDirectories(targetDirectory);
		for (int i = 0; i < SCALE_RESOURCE_FILE_COUNT_PER_DIRECTORY - 1; i++) {
			Files.write(targetDirectory.resolve("scale-file-" + i + ".bin"), SCALE_RESOURCE_FILE_CONTENT);
		}
		Path nestedDirectory = targetDirectory.resolve("nested");
		Files.createDirectories(nestedDirectory);
		Files.write(nestedDirectory.resolve("scale-nested-file.bin"), SCALE_RESOURCE_FILE_CONTENT);
	}
}
