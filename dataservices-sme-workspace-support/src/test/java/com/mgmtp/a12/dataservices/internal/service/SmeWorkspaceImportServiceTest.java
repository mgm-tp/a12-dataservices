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
import java.io.OutputStream;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.apache.commons.compress.archivers.ArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream;
import org.apache.commons.io.FileUtils;
import org.apache.commons.io.IOUtils;
import org.apache.commons.lang3.RandomStringUtils;
import org.apache.commons.lang3.reflect.FieldUtils;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.FileUrlResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.userdetails.User;
import org.springframework.web.client.RestTemplate;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import com.mgmtp.a12.contentstore.client.configuration.ContentStoreClientProperties;
import com.mgmtp.a12.dataservices.AbstractKernelAwareTest;
import com.mgmtp.a12.dataservices.TestResourceRelationshipModelLoader;
import com.mgmtp.a12.dataservices.attachment.AttachmentUrl;
import com.mgmtp.a12.dataservices.attachment.TypeOfTheContent;
import com.mgmtp.a12.dataservices.attachment.internal.DefaultAttachmentService;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.entity.AttachmentAnnotationEntity;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.entity.AttachmentHeaderEntity;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.repository.AttachmentAnnotationJpaRepository;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.repository.AttachmentHeaderJpaRepository;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.repository.AttachmentReferenceJpaRepository;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.repository.DirtyAttachmentJpaRepository;
import com.mgmtp.a12.dataservices.attachment.persitence.IAttachmentRepository;
import com.mgmtp.a12.dataservices.common.exception.InvalidInputException;
import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;
import com.mgmtp.a12.dataservices.constants.DocumentModelConstants;
import com.mgmtp.a12.dataservices.constants.RelationshipModelConstants;
import com.mgmtp.a12.dataservices.document.DataServicesDocument;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.DocumentService;
import com.mgmtp.a12.dataservices.document.persistence.internal.DefaultDocumentRepository;
import com.mgmtp.a12.dataservices.document.persistence.internal.DocumentJpaRepository;
import com.mgmtp.a12.dataservices.document.persistence.internal.DocumentUniqueConstraintJpaRepository;
import com.mgmtp.a12.dataservices.document.support.DocumentSupport;
import com.mgmtp.a12.dataservices.document.support.internal.DefaultDocumentSupport;
import com.mgmtp.a12.dataservices.experimental.ListIProblemReporter;
import com.mgmtp.a12.dataservices.initialization.internal.ModelImportConfiguration;
import com.mgmtp.a12.dataservices.initialization.internal.RuntimeModelImporter;
import com.mgmtp.a12.dataservices.internal.configuration.SmeWorkspaceProperties;
import com.mgmtp.a12.dataservices.internal.model.LocalUserHolder;
import com.mgmtp.a12.dataservices.internal.model.SmeWorkspaceMetadata;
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
import com.mgmtp.a12.dataservices.model.GenericModel;
import com.mgmtp.a12.dataservices.model.GenericModelContent;
import com.mgmtp.a12.dataservices.model.internal.ModelCacheManager;
import com.mgmtp.a12.dataservices.model.persistence.IModelRepository;
import com.mgmtp.a12.dataservices.model.persistence.internal.jpa.entity.ModelHeaderEntity;
import com.mgmtp.a12.dataservices.model.persistence.internal.jpa.repository.ModelHeaderJpaRepository;
import com.mgmtp.a12.dataservices.model.persistence.internal.jpa.repository.ModelJpaRepository;
import com.mgmtp.a12.dataservices.model.relationship.persistence.RelationshipModelLoader;
import com.mgmtp.a12.dataservices.query.indexing.QueryIndexManager;
import com.mgmtp.a12.dataservices.query.indexing.internal.persistence.repository.ModelFieldsJpaRepository;
import com.mgmtp.a12.dataservices.relationship.factory.RelationshipLinkFactory;
import com.mgmtp.a12.dataservices.relationship.internal.DataServicesRelationshipLink;
import com.mgmtp.a12.dataservices.relationship.model.RelationshipModel;
import com.mgmtp.a12.dataservices.relationship.model.internal.DefaultRelationshipModelSerializer;
import com.mgmtp.a12.dataservices.relationship.persistence.RelationshipLinkRepository;
import com.mgmtp.a12.dataservices.relationship.persistence.internal.jpa.entity.RelationshipLinkEntity;
import com.mgmtp.a12.dataservices.relationship.persistence.internal.jpa.entity.RelationshipRoleEntity;
import com.mgmtp.a12.dataservices.relationship.persistence.internal.jpa.repository.RelationshipLinkJpaRepository;
import com.mgmtp.a12.dataservices.relationship.persistence.internal.jpa.repository.RelationshipRoleJpaRepository;
import com.mgmtp.a12.dataservices.utils.ResourceFileService;
import com.mgmtp.a12.dataservices.utils.internal.DsResourceUtils;
import com.mgmtp.a12.dataservices.wcf.IWorkspaceSupplier;
import com.mgmtp.a12.dataservices.wcf.WorkspaceConversionService;
import com.mgmtp.a12.dataservices.wcf.WorkspaceFactory;
import com.mgmtp.a12.dataservices.wcf.internal.DefaultWorkspaceConversionService;
import com.mgmtp.a12.dataservices.wcf.internal.DefaultWorkspaceSupplier;
import com.mgmtp.a12.kernel.md.document.apiV2.immutable.DocumentV2;
import com.mgmtp.a12.model.header.DefaultHeaderParser;
import com.mgmtp.a12.model.header.Header;
import com.mgmtp.a12.model.header.HeaderParseException;
import com.mgmtp.a12.model.header.HeaderParser;
import com.mgmtp.a12.uaa.authentication.backend.AuthenticatedUserLoader;
import com.mgmtp.a12.uaa.authentication.backend.BackendAuthenticationService;
import com.mgmtp.a12.uaa.authentication.principal.RoleMappingDataHolder;
import com.mgmtp.a12.uaa.authentication.principal.a12internal.RoleMappingProcessor;
import com.mgmtp.a12.uaa.authentication.principal.autoconfigure.AuthenticationPrincipalExtensionProperties;
import com.mgmtp.a12.uaa.authentication.user.LocalUser;
import com.mgmtp.a12.uaa.authentication.user.LocalUserManager;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
import jakarta.servlet.http.HttpServletRequest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.dataformat.yaml.YAMLMapper;
import tools.jackson.dataformat.yaml.YAMLWriteFeature;

import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNotEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;
import static org.testng.Assert.fail;

public class SmeWorkspaceImportServiceTest extends AbstractKernelAwareTest {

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
	private final RuntimeModelImporter runtimeModelImporter =
		mock(RuntimeModelImporter.class);
	private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
	private final DefaultAttachmentService defaultAttachmentService = mock(DefaultAttachmentService.class);
	private final DocumentService documentService = mock(DocumentService.class);
	private final RoleMappingProcessor roleMappingProcessor = mock(RoleMappingProcessor.class);
	private final LocalUserManager localUserManager = mock(LocalUserManager.class);
	private final HttpServletRequest httpServletRequest = mock(HttpServletRequest.class);

	private DataServicesRelationshipLink dataServicesRelationshipLink;

	private final DefaultRelationshipModelSerializer relationshipModelSerializer =
		spy(new DefaultRelationshipModelSerializer(kernelTestSupport.getJsonMapper()));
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

	// Wire DataServicesWorkspaceConsumer as the IWorkspaceConsumer (replaces DefaultWorkspaceConsumer)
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
	protected final ObjectMapper yamlObjectMapper = YAMLMapper.builder()
		.disable(YAMLWriteFeature.WRITE_DOC_START_MARKER)
		.build();
	private final String attachmentId = "5b7f156d-a7b9-48a7-92d6-023c787b3e79";
	private final String documentId = "5b7f156d-a7b9-48a7-92d6-023c787b3e79";
	private final String linkId = "5c041644-96ce-4d1a-b72c-297a2d1be26e";

	@DataProvider public static Object[][] smeWorkspaceImportProvider() {
		return new Object[][] {
			new Object[] {
				"Import with models", true
			}, new Object[] {
			"Import without models", false
		},
		};
	}

	// ========================================
	// Test fixture builders
	// ========================================

	private AttachmentHeaderEntity createTestAttachmentHeader() {
		AttachmentHeaderEntity attachmentHeader = new AttachmentHeaderEntity();
		attachmentHeader.setId(UUID.randomUUID().toString());
		attachmentHeader.setFileName(RandomStringUtils.secure().nextAlphabetic(10));
		attachmentHeader.setMimeType("application/json");
		attachmentHeader.setTypeOfTheContent(TypeOfTheContent.ATTACHMENT_SECURED.toString());
		attachmentHeader.setAnnotations(List.of(
			AttachmentAnnotationEntity.builder()
				.id(1L)
				.name("foo")
				.annotationValue("bar")
				.build()
		));
		return attachmentHeader;
	}

	private void setupCommonMocksForImport(Path metadataFile, Path roleFile, Path adminFile) throws IOException, HeaderParseException {
		doReturn(mock(Header.class))
			.when(runtimeModelImporter).importRuntimeModel(anyString(), any(ModelImportConfiguration.class));
		dataServicesRelationshipLink = Mockito.mock(DataServicesRelationshipLink.class);
		doReturn(dataServicesRelationshipLink).when(relationshipLinkFactory).createLink(any(), any(), any());

		authenticationPrincipalExtensionProperties.setAccessRightsResource(new FileUrlResource(roleFile.toFile().getAbsolutePath()));
		authenticationPrincipalExtensionProperties.getLocalConfig()
			.setUserResources(new Resource[] { new FileUrlResource(adminFile.toFile().getAbsolutePath()) });

		smeWorkspaceProperties.getMetaData().setPath(metadataFile.toString());
	}

	private void setupCommonMocksForExport(AttachmentHeaderEntity attachmentHeader, String mockedAttachmentContent, AttachmentUrl attachmentUrl) {
		when(attachmentHeaderJpaRepository.findAll()).thenReturn(List.of(attachmentHeader));
		when(dsResourceUtils.getResource(smeWorkspaceProperties.getMetaData().getPath())).thenReturn(
			defaultResourceLoader.getResource("/meta/workspacedata_items.json")
		);
		when(attachmentRepository.findUrl(attachmentHeader.getId(), attachmentHeader.getFileName(),
			TypeOfTheContent.valueOf(attachmentHeader.getTypeOfTheContent())))
			.thenReturn(Optional.of(attachmentUrl));
		when(restTemplate.exchange(attachmentUrl.getLocation(), HttpMethod.GET, null, byte[].class)).thenReturn(
			ResponseEntity.ok(mockedAttachmentContent.getBytes())
		);
	}

	// ========================================
	// Verification helpers
	// ========================================

	private void verifyImportedMetadata(Path metadataFile) throws IOException {
		assertEquals(Files.readAllBytes(metadataFile),
			defaultResourceLoader.getResource("classpath:import/data/meta/workspacedata_items.json").getContentAsByteArray());
	}

	private void verifyAttachmentCreation() {
		verify(defaultAttachmentService, times(1)).createSecuredAttachment(
			eq(attachmentId),
			any(),
			eq("PassportScan_TBajus.jpg"),
			argThat(this::verifyAttachmentAnnotations)
		);
	}

	private boolean verifyAttachmentAnnotations(List<?> annotations) {
		assertEquals(annotations.size(), 1);
		com.mgmtp.a12.dataservices.attachment.AttachmentAnnotation annotation =
			(com.mgmtp.a12.dataservices.attachment.AttachmentAnnotation) annotations.getFirst();
		assertEquals(annotation.getName(), "foo");
		assertEquals(annotation.getValue(), "bar");
		return true;
	}

	private void verifyRelationshipLinkCreation() {
		verify(relationshipLinkFactory, times(1)).createLink(
			argThat(this::verifyLinkDescriptor),
			eq(new DocumentReference("CoInsuredAdditionalFields/94b3200f-80f7-4f52-99de-03807344534f")),
			argThat(this::verifyComputedRank)
		);
	}

	private boolean verifyLinkDescriptor(Object linkDes) {
		var descriptor = (com.mgmtp.a12.dataservices.relationship.spec.LinkDescriptor) linkDes;
		assertEquals(descriptor.getRelationshipModel(), RelationshipModelConstants.CONTRACT_COINSURED_BUSINESS_PARTNER_MODEL);
		assertEquals(descriptor.getEntities().get(0).getRole(), RelationshipModelConstants.RoleConstants.PARTNER_ROLE);
		assertEquals(descriptor.getEntities().get(0).getModelName(), DocumentModelConstants.BUSINESS_PARTNER_DOCUMENT_MODEL);
		assertEquals(descriptor.getEntities().get(0).getDocRef().toString(), "BusinessPartner/e9c11dd1-32c3-42d3-a850-6431b79cfb07");
		assertEquals(descriptor.getEntities().get(1).getRole(), RelationshipModelConstants.RoleConstants.CONTRACT_ROLE);
		assertEquals(descriptor.getEntities().get(1).getModelName(), DocumentModelConstants.CONTRACT_DOCUMENT_MODEL);
		assertEquals(descriptor.getEntities().get(1).getDocRef().toString(), "Contract/5b7f156d-a7b9-48a7-92d6-023c787b3e79");
		return true;
	}

	private boolean verifyComputedRank(Object computedRank) {
		var rank = (com.mgmtp.a12.dataservices.relationship.rank.ComputedRank) computedRank;
		return rank.orderRank().equals("sssssssssssssssssssssssssssssssssssssssssssssssssssssssssssssssssssssssssssssssl")
			&& rank.complementaryOrderRank().equals("ssssssssssssssssssssssssssssssssssssssssssssssssssssssssssssssssssssssssssssssst");
	}

	private void verifyImportedRolesAndUsers(Path adminFile) throws IOException {
		verify(roleMappingProcessor, times(1)).updateMappingData(
			defaultResourceLoader.getResource("classpath:import/data/user/roles.yaml").getContentAsString(StandardCharsets.UTF_8)
		);

		assertTrue(authenticationPrincipalExtensionProperties.getAccessRightsResource() instanceof FileUrlResource);
		assertEquals(authenticationPrincipalExtensionProperties.getAccessRightsResource().getContentAsString(StandardCharsets.UTF_8),
			defaultResourceLoader.getResource("classpath:import/data/user/roles.yaml").getContentAsString(StandardCharsets.UTF_8));

		LocalUser admin = yamlObjectMapper.readValue(adminFile.toFile(), LocalUser.class);
		assertEquals(admin.getEmail(), "admin@mgm-tp.com");
		assertEquals(admin.getFirstname(), "updateFirstName");
	}

	// ========================================
	// Export verification helpers
	// ========================================

	private static class ExportVerificationContext {
		boolean hadCheckMetadata = false;
		boolean hadCheckDocument = false;
		boolean hadCheckAttachment = false;
		boolean hadCheckLinks = false;
		boolean hadCheckRoles = false;
		boolean hadCheckUsers = false;
		boolean hadCheckModels = false;

		void assertAllChecked() {
			assertTrue(hadCheckMetadata || hadCheckDocument || hadCheckAttachment || hadCheckLinks || hadCheckRoles || hadCheckUsers || hadCheckModels);
		}
	}

	private void verifyExportedTarContent(ByteArrayOutputStream outputStream, AttachmentHeaderEntity attachmentHeader,
		DocumentV2 document, RelationshipLinkEntity relationshipLinkEntity, String mockedAttachmentContent,
		GenericModel genericModel) throws IOException {

		ExportVerificationContext context = new ExportVerificationContext();

		try (GzipCompressorInputStream gzipIn = new GzipCompressorInputStream(new ByteArrayInputStream(outputStream.toByteArray()));
			TarArchiveInputStream tar = new TarArchiveInputStream(gzipIn)) {

			ArchiveEntry entry;
			while ((entry = tar.getNextEntry()) != null) {
				byte[] content = new byte[(int) entry.getSize()];
				IOUtils.read(tar, content);
				String entryName = entry.getName();

				if (entryName.equals("data/meta/workspacedata_items.json")) {
					verifyMetadataEntry(content, attachmentHeader);
					context.hadCheckMetadata = true;
				} else if (document != null && entryName.equals("data/documents/BusinessPartner/" + document.getId().get() + ".json")) {
					verifyDocumentEntry(content);
					context.hadCheckDocument = true;
				} else if (attachmentHeader != null && entryName.startsWith("data/attachments/" + attachmentHeader.getId() + ".json")) {
					assertEquals(mockedAttachmentContent.getBytes(), content);
					context.hadCheckAttachment = true;
				} else if (relationshipLinkEntity != null && entryName.equals(
					"data/links/" + RelationshipModelConstants.CONTRACT_BUSINESS_PARTNER_MODEL + "/" + relationshipLinkEntity.getId() + ".json")) {
					verifyLinkEntry(content, relationshipLinkEntity);
					context.hadCheckLinks = true;
				} else if (entryName.equals("data/user/roles.yaml")) {
					verifyRolesEntry(content);
					context.hadCheckRoles = true;
				} else if (entryName.equals("data/user/users.yaml")) {
					verifyUsersEntry(content);
					context.hadCheckUsers = true;
				} else if (genericModel != null && entryName.equals("data/models/Address.json")) {
					assertEquals(content, genericModel.getContent().getRawContent().getBytes());
					context.hadCheckModels = true;
				}
			}
		}

		context.assertAllChecked();
	}

	private void verifyMetadataEntry(byte[] content, AttachmentHeaderEntity attachmentHeader) {
		SmeWorkspaceMetadata metadata = jsonMapper.readValue(content, SmeWorkspaceMetadata.class);
		assertEquals(metadata.getDocuments().size(), 3);
		assertEquals(metadata.getAttachments().size(), 1);
		assertEquals(metadata.getAttachments().get(attachmentHeader.getId()).getFileName(), attachmentHeader.getFileName());
		assertEquals(metadata.getAttachments().get(attachmentHeader.getId()).getAnnotations().getFirst().getName(), "foo");
		assertEquals(metadata.getAttachments().get(attachmentHeader.getId()).getAnnotations().getFirst().getValue(), "bar");
	}

	private void verifyDocumentEntry(byte[] content) {
		JsonNode jsonDoc = jsonMapper.readValue(content, JsonNode.class);
		assertEquals(jsonDoc.at("/BusinessPartnerRoot/Name").asText(), "Malcolm");
		assertEquals(jsonDoc.at("/BusinessPartnerRoot/PersonOrEntity").asText(), "Natural Person");
	}

	private void verifyLinkEntry(byte[] content, RelationshipLinkEntity relationshipLinkEntity) {
		JsonNode jsonLink = jsonMapper.readValue(content, JsonNode.class);
		assertEquals(jsonLink.at("/relationshipModel").asText(), RelationshipModelConstants.CONTRACT_BUSINESS_PARTNER_MODEL);
		JsonNode entities = jsonLink.get("entities");
		assertTrue(entities.isArray());
		assertEquals(entities.get(0).at("/role").asText(), RelationshipModelConstants.RoleConstants.CONTRACT_ROLE);
		assertEquals(entities.get(0).at("/modelName").asText(), DocumentModelConstants.CONTRACT_DOCUMENT_MODEL);
		assertEquals(entities.get(0).at("/docRef").asText(), relationshipLinkEntity.getRoles().get("Contract").getDocRef().toString());
		assertEquals(entities.get(0).at("/roleOrder").asText(), relationshipLinkEntity.getRoles().get("Contract").getOrder());
		assertEquals(entities.get(1).at("/role").asText(), RelationshipModelConstants.RoleConstants.PARTNER_ROLE);
		assertEquals(entities.get(1).at("/modelName").asText(), DocumentModelConstants.BUSINESS_PARTNER_DOCUMENT_MODEL);
		assertEquals(entities.get(1).at("/docRef").asText(), relationshipLinkEntity.getRoles().get("Partner").getDocRef().toString());
		assertEquals(entities.get(1).at("/roleOrder").asText(), relationshipLinkEntity.getRoles().get("Partner").getOrder());
	}

	private void verifyRolesEntry(byte[] content) {
		RoleMappingDataHolder roleMappingDataHolder = yamlObjectMapper.readValue(content, RoleMappingDataHolder.class);
		assertEquals(roleMappingDataHolder.getRoles().size(), 3);
		assertEquals(roleMappingDataHolder.getRoles().get(0).getName(), "admin");
		assertEquals(roleMappingDataHolder.getRoles().get(1).getName(), "systemAdmin");
		assertEquals(roleMappingDataHolder.getRoles().get(2).getName(), "guest");
	}

	private void verifyUsersEntry(byte[] content) {
		LocalUserHolder localUserHolder = yamlObjectMapper.readValue(content, LocalUserHolder.class);
		if (localUserHolder.users().size() == 1) {
			assertEquals(localUserHolder.users().getFirst().getUsername(), "admin");
			assertEquals(localUserHolder.users().getFirst().getEmail(), "test.admin@a12.dev.mgm-tp.com");
		} else {
			assertEquals(localUserHolder.users().size(), 3);
			localUserHolder.users().sort(Comparator.comparing(LocalUser::getUsername));
			assertEquals(localUserHolder.users().getFirst().getUsername(), "actuator");
			assertEquals(localUserHolder.users().getFirst().getEmail(), "Actuator@localhost");
			assertEquals(localUserHolder.users().getLast().getUsername(), "tester");
			assertEquals(localUserHolder.users().getLast().getEmail(), "tester@localhost");
		}
	}

	@BeforeMethod void beforeMethod() throws IllegalAccessException {
		doAnswer(a -> User.builder().username(a.getArgument(0)).password("").build())
			.when(backendUserLoader).loadUser(anyString());

		FieldUtils.writeField(backendAuthenticationService, "backendUserLoader", backendUserLoader, true);
		FieldUtils.writeField(attachmentExporter, "restTemplate", restTemplate, true);
		authenticationPrincipalExtensionProperties.setLocalConfig(new AuthenticationPrincipalExtensionProperties.LocalConfig());
	}

	@Test void testDeleteAll_success() {

		Mockito.reset(backendAuthenticationService, relationshipRoleJpaRepository, relationshipLinkJpaRepository,
			documentUniqueConstraintJpaRepository, queryIndexManager, documentJpaRepository, attachmentReferenceJpaRepository,
			attachmentHeaderJpaRepository, attachmentAnnotationJpaRepository, dirtyAttachmentJpaRepository,
			modelFieldsJpaRepository, modelHeaderJpaRepository, modelJpaRepository, cacheManager, entityManager,
			modelCacheManager);

		workspaceImportService.deleteAllData();

		verify(backendAuthenticationService, times(1)).executeWithBackendAuthentication(eq("superUser"), any());
		verify(relationshipRoleJpaRepository, times(1)).deleteAllInBatch();
		verify(relationshipLinkJpaRepository, times(1)).deleteAllInBatch();
		verify(documentUniqueConstraintJpaRepository, times(1)).deleteAllInBatch();
		verify(queryIndexManager, times(1)).cleanIndex();
		verify(documentJpaRepository, times(1)).deleteAllInBatch();
		verify(attachmentReferenceJpaRepository, times(1)).deleteAllInBatch();
		verify(attachmentHeaderJpaRepository, times(1)).deleteAllInBatch();
		verify(attachmentAnnotationJpaRepository, times(1)).deleteAllInBatch();
		verify(dirtyAttachmentJpaRepository, times(1)).deleteAllInBatch();
		verify(modelFieldsJpaRepository, times(1)).deleteAllInBatch();
		verify(modelHeaderJpaRepository, times(1)).deleteAllInBatch();
		verify(modelJpaRepository, times(1)).deleteAllInBatch();
		verify(cacheManager, times(1)).getCacheNames();
		verify(entityManager, times(1)).flush();
		verify(modelCacheManager, times(1)).invalidateDocumentModelSearchServiceCache();
	}

	/**
	 * Tests that the DOCUMENT_UNIQUE_CONSTRAINT table is cleared when all data is deleted.
	 */
	@Test(description = "Should delete all document unique constraint rows when deleteAllData is called")
	public void shouldDeleteDocumentUniqueConstraintsWhenDeleteAllDataIsCalled() {
		Mockito.reset(documentUniqueConstraintJpaRepository);

		workspaceImportService.deleteAllData();

		verify(documentUniqueConstraintJpaRepository, times(1)).deleteAllInBatch();
	}

	@Test void testImportAll_success() throws IOException, HeaderParseException {
		assertImport(true);
	}

	@Test void testImportWithoutModels_success() throws IOException, HeaderParseException {
		assertImport(false);
	}

	private void assertImport(boolean hadModels) throws IOException, HeaderParseException {
		Mockito.reset(runtimeModelImporter, roleMappingProcessor, defaultAttachmentService, documentService, relationshipLinkFactory,
			relationshipLinkRepository,
			roleMappingProcessor);
		ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
		SmeWorkspaceServiceTestHelper.createSmeWorkspaceTar(outputStream, attachmentId, documentId, linkId, hadModels, true, true, true);

		Path path = Files.createTempDirectory("temp");
		Path metadataFile = path.resolve("metadata.json");
		Path roleFile = path.resolve("roles.yaml");
		Path adminFile = path.resolve("admin.yaml");
		Files.copy(defaultResourceLoader.getResource("/user/admin.yaml").getInputStream(), adminFile, REPLACE_EXISTING);

		setupCommonMocksForImport(metadataFile, roleFile, adminFile);

		workspaceImportService.importData(new ByteArrayInputStream(outputStream.toByteArray()));

		if (hadModels) {
			verify(runtimeModelImporter, times(1))
				.importRuntimeModel(anyString(), any(ModelImportConfiguration.class));
		} else {
			Mockito.verifyNoInteractions(runtimeModelImporter);
		}

		verifyImportedMetadata(metadataFile);
		verifyAttachmentCreation();
		verify(documentService, times(1)).create(any(DocumentV2.class), eq(null));
		verifyRelationshipLinkCreation();
		verify(dataServicesRelationshipLink).setId(linkId);
		verify(relationshipLinkRepository, times(1)).create(dataServicesRelationshipLink);
		verifyImportedRolesAndUsers(adminFile);

		FileUtils.deleteDirectory(path.toFile());
	}

	@Test void testImportAll_canOverrideUsesFile() throws IOException {
		ByteArrayOutputStream seedTar = new ByteArrayOutputStream();
		SmeWorkspaceServiceTestHelper.createSmeWorkspaceTar((OutputStream) seedTar, null, null, null, false, true, false, false);

		Path tempBasePath = Files.createTempDirectory("temp");
		Path usersFile = tempBasePath.resolve("users.yaml");

		authenticationPrincipalExtensionProperties.getLocalConfig()
			.setUserResources(new Resource[] { new FileUrlResource(usersFile.toFile().getAbsolutePath()) });

		workspaceImportService.importData(new ByteArrayInputStream(seedTar.toByteArray()));

		assertEquals(
			defaultResourceLoader.getResource("classpath:import/data/user/users.yaml").getContentAsByteArray(),
			Files.readAllBytes(usersFile));

		FileUtils.deleteDirectory(tempBasePath.toFile());
	}

	@Test void testImportAll_mixUsesFile() throws IOException {
		ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
		SmeWorkspaceServiceTestHelper.createSmeWorkspaceTar((OutputStream) outputStream, null, null, null, false, true, false, false);

		Path path = Files.createTempDirectory("temp");
		Path usersFile = path.resolve("users.yaml");
		Path adminFile = path.resolve("admin.yaml");
		Files.copy(defaultResourceLoader.getResource("/user/admin.yaml").getInputStream(), adminFile, REPLACE_EXISTING);
		authenticationPrincipalExtensionProperties.getLocalConfig().setUserResources(
			new Resource[] {
				new FileUrlResource(usersFile.toFile().getAbsolutePath()),
				new FileUrlResource(adminFile.toFile().getAbsolutePath()),
			}
		);

		workspaceImportService.importData(
			new ByteArrayInputStream(outputStream.toByteArray())
		);

		assertEquals(
			defaultResourceLoader.getResource("classpath:import/data/user/users.yaml").getContentAsByteArray(),
			Files.readAllBytes(usersFile)
		);
		// admin file is not changed.
		assertEquals(
			defaultResourceLoader.getResource("/user/admin.yaml").getContentAsByteArray(),
			Files.readAllBytes(adminFile)
		);

		FileUtils.deleteDirectory(path.toFile());
	}

	@Test(description = "Per-model BaseException from importRuntimeModel is caught and logged, import continues")
	void testImportAll_importModelsHasError() throws IOException, HeaderParseException {
		Mockito.reset(runtimeModelImporter, workspaceImportService);
		ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
		SmeWorkspaceServiceTestHelper.createSmeWorkspaceTar(outputStream, null, null, null, true, false, false, false);

		when(runtimeModelImporter.importRuntimeModel(anyString(), any(ModelImportConfiguration.class))).thenThrow(
			new InvalidInputException("import error"));

		workspaceImportService.importData(new ByteArrayInputStream(outputStream.toByteArray()));

		verify(runtimeModelImporter, times(1)).importRuntimeModel(anyString(), any(ModelImportConfiguration.class));
	}

	@Test(description = "Per-model RuntimeException from importRuntimeModel is caught and logged, import continues")
	void testImportAll_importModelsHasIOError() throws IOException, HeaderParseException {
		Mockito.reset(runtimeModelImporter, workspaceImportService);
		ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
		SmeWorkspaceServiceTestHelper.createSmeWorkspaceTar(outputStream, null, null, null, true, false, false, false);

		when(runtimeModelImporter.importRuntimeModel(anyString(), any(ModelImportConfiguration.class))).thenThrow(
			new RuntimeException("unexpected error"));

		workspaceImportService.importData(new ByteArrayInputStream(outputStream.toByteArray()));

		verify(runtimeModelImporter, times(1)).importRuntimeModel(anyString(), any(ModelImportConfiguration.class));
	}

	@Test(description = "Should throw InvalidInputException when import fails with a data integrity violation",
		expectedExceptions = InvalidInputException.class)
	void testImportAll_dataIntegrityViolation() throws IOException {
		Mockito.reset(entityManager);
		try (ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
			doThrow(new DataIntegrityViolationException("duplicate key value violates unique constraint")).when(entityManager).flush();

			SmeWorkspaceServiceTestHelper.createSmeWorkspaceTar((OutputStream) outputStream, null, null, null, false, true, false, false);

			workspaceImportService.importData(new ByteArrayInputStream(outputStream.toByteArray()));
		} finally {
			Mockito.reset(entityManager);
		}
	}

	@Test(description = "Should throw InvalidInputException when import fails with a raw JPA PersistenceException (e.g. a Hibernate constraint violation not translated by Spring)",
		expectedExceptions = InvalidInputException.class)
	void testImportAll_persistenceException() throws IOException {
		Mockito.reset(entityManager);
		try (ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
			doThrow(new PersistenceException("duplicate key value violates unique constraint")).when(entityManager).flush();

			SmeWorkspaceServiceTestHelper.createSmeWorkspaceTar((OutputStream) outputStream, null, null, null, false, true, false, false);

			workspaceImportService.importData(new ByteArrayInputStream(outputStream.toByteArray()));
		} finally {
			Mockito.reset(entityManager);
		}
	}

	// ========================================
	// Partial (model subset) import
	// ========================================

	private static final String CONTRACT_MODEL = "Contract";
	private static final String ADDRESS_MODEL = "Address";
	private static final String UNTOUCHED_MODEL = "Untouched";
	private static final String UNTOUCHED_MODEL_CONTENT = "{\"untouched\": true}";
	private static final String STALE_MODEL_CONTENT = "{\"stale\": true}";

	private final Map<String, String> modelStore = new HashMap<>();

	/**
	 * Replaces the mocked `RuntimeModelImporter` with an in-memory model store that reproduces the upsert
	 * semantics of {@link RuntimeModelImporter#importRuntimeModel(String, ModelImportConfiguration)}, so the
	 * effect of an import on the stored models can be asserted.
	 */
	private void installModelStoreBackedImporter() throws HeaderParseException {
		Mockito.reset(runtimeModelImporter);
		modelStore.clear();
		doAnswer(invocation -> {
			String content = invocation.getArgument(0);
			ModelImportConfiguration configuration = invocation.getArgument(1);
			Header header = headerParser.parseJson(content);
			if (modelStore.containsKey(header.getId()) && !configuration.getOverwriteModel(header.getModelType())) {
				return null;
			}
			modelStore.put(header.getId(), content);
			return header;
		}).when(runtimeModelImporter).importRuntimeModel(anyString(), any(ModelImportConfiguration.class));
	}

	private void importModelOnlyArchive(String... modelNames) throws IOException {
		ByteArrayOutputStream archive = new ByteArrayOutputStream();
		SmeWorkspaceServiceTestHelper.createModelOnlySmeWorkspaceTar(archive, modelNames);
		workspaceImportService.importData(new ByteArrayInputStream(archive.toByteArray()));
	}

	@Test(description = "Should create all models when the archive only contains models that do not exist yet")
	void shouldCreateAllModelsWhenArchiveContainsOnlyNewModels() throws IOException, HeaderParseException {
		installModelStoreBackedImporter();

		importModelOnlyArchive(CONTRACT_MODEL, ADDRESS_MODEL);

		assertEquals(modelStore.keySet(), Set.of(CONTRACT_MODEL, ADDRESS_MODEL));
	}

	@Test(description = "Should overwrite all models when the archive only contains models that already exist")
	void shouldOverwriteAllModelsWhenArchiveContainsOnlyExistingModels() throws IOException, HeaderParseException {
		installModelStoreBackedImporter();
		importModelOnlyArchive(CONTRACT_MODEL, ADDRESS_MODEL);
		modelStore.replaceAll((id, content) -> STALE_MODEL_CONTENT);

		importModelOnlyArchive(CONTRACT_MODEL, ADDRESS_MODEL);

		assertEquals(modelStore.keySet(), Set.of(CONTRACT_MODEL, ADDRESS_MODEL));
		modelStore.forEach((id, content) -> assertNotEquals(content, STALE_MODEL_CONTENT, "model " + id + " must have been overwritten"));
	}

	@Test(description = "Should overwrite contained models, create new ones and leave models absent from the archive untouched")
	void shouldPerformPartialUpdateWhenArchiveContainsSubsetOfModels() throws IOException, HeaderParseException {
		installModelStoreBackedImporter();
		importModelOnlyArchive(CONTRACT_MODEL);
		modelStore.put(CONTRACT_MODEL, STALE_MODEL_CONTENT);
		modelStore.put(UNTOUCHED_MODEL, UNTOUCHED_MODEL_CONTENT);

		importModelOnlyArchive(CONTRACT_MODEL, ADDRESS_MODEL);

		assertEquals(modelStore.keySet(), Set.of(CONTRACT_MODEL, ADDRESS_MODEL, UNTOUCHED_MODEL));
		assertNotEquals(modelStore.get(CONTRACT_MODEL), STALE_MODEL_CONTENT, "an existing model contained in the archive must be overwritten");
		assertEquals(modelStore.get(UNTOUCHED_MODEL), UNTOUCHED_MODEL_CONTENT, "a model absent from the archive must stay untouched");
	}

	@Test(description = "Should import models with an overwriting configuration that is independent of the bootstrap model import properties")
	void shouldImportModelsWithOverwritingConfigurationIndependentOfBootstrapProperties() throws IOException, HeaderParseException {
		Mockito.reset(runtimeModelImporter);
		doReturn(mock(Header.class)).when(runtimeModelImporter).importRuntimeModel(anyString(), any(ModelImportConfiguration.class));

		importModelOnlyArchive(CONTRACT_MODEL);

		ArgumentCaptor<ModelImportConfiguration> captor = ArgumentCaptor.forClass(ModelImportConfiguration.class);
		verify(runtimeModelImporter).importRuntimeModel(anyString(), captor.capture());
		ModelImportConfiguration usedConfiguration = captor.getValue();
		assertTrue(usedConfiguration.getOverwriteModelsDefault(), "SME workspace import must overwrite models by default");
		assertTrue(usedConfiguration.getOverwriteDocumentModels(), "SME workspace import must overwrite document models");
	}

	@Test void testExportAll_success() throws IOException {
		ModelHeaderEntity modelHeaderEntity = spy(ModelHeaderEntity.class);
		modelHeaderEntity.setId(DocumentModelConstants.BUSINESS_PARTNER_DOCUMENT_MODEL);
		DocumentV2 document = loadDocument(DocumentModelConstants.BUSINESS_PARTNER_DOCUMENT_MODEL,
			DocumentModelConstants.BUSINESS_PARTNER_DOCUMENT_MODEL + ".json");

		AttachmentHeaderEntity attachmentHeader = createTestAttachmentHeader();
		String mockedAttachmentContent = defaultResourceLoader.getResource("/meta/workspacedata_items.json").getContentAsString(StandardCharsets.UTF_8);
		AttachmentUrl attachmentUrl = new AttachmentUrl("http://localhost:8080/cs/download/7fe7181c-3ba1-42e7-b24e-8d69f16ca9e5");

		RelationshipModel relationshipModel = new TestResourceRelationshipModelLoader(relationshipModelSerializer)
			.loadModel(RelationshipModelConstants.CONTRACT_BUSINESS_PARTNER_MODEL);
		RelationshipLinkEntity relationshipLinkEntity = mockRelationLinkEntity();

		setupMocksForExportTest(modelHeaderEntity, document, attachmentHeader, mockedAttachmentContent, attachmentUrl,
			relationshipModel, relationshipLinkEntity);

		ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
		workspaceImportService.exportAllData(outputStream, false);

		verifyExportedTarContent(outputStream, attachmentHeader, document, relationshipLinkEntity, mockedAttachmentContent, null);
	}

	private void setupMocksForExportTest(ModelHeaderEntity modelHeaderEntity, DocumentV2 document,
		AttachmentHeaderEntity attachmentHeader, String mockedAttachmentContent, AttachmentUrl attachmentUrl,
		RelationshipModel relationshipModel, RelationshipLinkEntity relationshipLinkEntity) {

		when(modelHeaderJpaRepository.findAll()).thenReturn(List.of(modelHeaderEntity));
		when(defaultDocumentRepository.findAllDocRefsForModel(any())).thenReturn(
			List.of(DocumentReference.builder()
				.documentModelName(document.getDocumentModelId())
				.documentId(document.getId().get())
				.build())
		);

		authenticationPrincipalExtensionProperties.setAccessRightsResource(defaultResourceLoader.getResource("/user/roles.yaml"));
		authenticationPrincipalExtensionProperties.getLocalConfig().setUserResources(
			new Resource[] { defaultResourceLoader.getResource("/user/admin.yaml") }
		);

		setupCommonMocksForExport(attachmentHeader, mockedAttachmentContent, attachmentUrl);

		DataServicesDocument dataServicesDocument = dataServicesDocumentFactory.newDataServicesDocument(document);
		when(defaultDocumentRepository.findDocumentsByDocRefs(any())).thenReturn(List.of(dataServicesDocument));

		when(relationshipModelLoader.loadAllRelationshipModels()).thenReturn(Set.of(relationshipModel));
		when(relationshipLinkJpaRepository.findByRelationshipModel(RelationshipModelConstants.CONTRACT_BUSINESS_PARTNER_MODEL, null))
			.thenReturn(new PageImpl<>(List.of(relationshipLinkEntity)));
	}

	@Test void testExportWithRelativeAndUsersAndModels_success() throws IOException {
		ModelHeaderEntity modelHeaderEntity = spy(ModelHeaderEntity.class);
		modelHeaderEntity.setId(DocumentModelConstants.ADDRESS_DOCUMENT_MODEL);

		AttachmentHeaderEntity attachmentHeader = createTestAttachmentHeader();
		GenericModel genericModel = new GenericModel();
		genericModel.setContent(new GenericModelContent(
			defaultResourceLoader.getResource("classpath:/models/document/Address.json").getContentAsString(StandardCharsets.UTF_8))
		);

		String mockedAttachmentContent = defaultResourceLoader.getResource("/meta/workspacedata_items.json").getContentAsString(StandardCharsets.UTF_8);
		AttachmentUrl attachmentUrl = new AttachmentUrl("/cs/download/7fe7181c-3ba1-42e7-b24e-8d69f16ca9e5");

		setupMocksForExportWithModelsTest(modelHeaderEntity, attachmentHeader, mockedAttachmentContent, attachmentUrl, genericModel);

		ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
		workspaceImportService.exportAllData(outputStream, true);

		verifyExportedTarContent(outputStream, attachmentHeader, null, null, mockedAttachmentContent, genericModel);
	}

	private void setupMocksForExportWithModelsTest(ModelHeaderEntity modelHeaderEntity, AttachmentHeaderEntity attachmentHeader,
		String mockedAttachmentContent, AttachmentUrl attachmentUrl, GenericModel genericModel) {

		authenticationPrincipalExtensionProperties.setAccessRightsResource(defaultResourceLoader.getResource("/user/roles.yaml"));
		authenticationPrincipalExtensionProperties.getLocalConfig().setUserResources(
			new Resource[] {
				defaultResourceLoader.getResource("/user/admin.yaml"),
				defaultResourceLoader.getResource("/user/users.yaml")
			}
		);

		when(httpServletRequest.getRequestURL()).thenReturn(new StringBuffer("http://localhost:9090/api/sme/workspace"));
		when(modelHeaderJpaRepository.findAll()).thenReturn(List.of(modelHeaderEntity));
		when(modelRepository.load(modelHeaderEntity)).thenReturn(Optional.of(genericModel));

		setupCommonMocksForExport(attachmentHeader, mockedAttachmentContent, attachmentUrl);
		when(restTemplate.exchange("http://localhost:9090/cs/download/7fe7181c-3ba1-42e7-b24e-8d69f16ca9e5", HttpMethod.GET, null, byte[].class))
			.thenReturn(ResponseEntity.ok(mockedAttachmentContent.getBytes()));
	}

	private DocumentV2 loadDocument(String documentModelName, String documentName) {
		try (Reader r = new StringReader(defaultResourceLoader.getResource("/document/" + documentName).getContentAsString(StandardCharsets.UTF_8))) {
			ListIProblemReporter pr = new ListIProblemReporter();
			DocumentReference documentReference = DocumentReference.builder()
				.documentModelName(documentModelName)
				.documentId(UUID.randomUUID().toString())
				.build();

			return metadataUtils.createDocumentMetadata(
				kernelTestSupport.getDocumentV2Serializer().deserializeV2(r, documentModelName, kernelTestSupport.getDocumentDeserializationConfig(), pr),
				documentReference,
				"admin",
				Instant.now(),
				null
			).withId(documentReference.getDocumentId());
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
	}

	private RelationshipLinkEntity mockRelationLinkEntity() {
		String linkId = UUID.randomUUID().toString();
		RelationshipLinkEntity relationshipLinkEntity = new RelationshipLinkEntity();
		relationshipLinkEntity.setId(linkId);
		relationshipLinkEntity.setRelationshipModel(RelationshipModelConstants.CONTRACT_BUSINESS_PARTNER_MODEL);

		RelationshipRoleEntity sourceRoleEntity = new RelationshipRoleEntity();
		sourceRoleEntity.setRelationship(relationshipLinkEntity);
		sourceRoleEntity.setId(UUID.randomUUID().toString());
		sourceRoleEntity.setName(RelationshipModelConstants.RoleConstants.CONTRACT_ROLE);
		sourceRoleEntity.setDocRef(DocumentReference.builder()
			.documentModelName(DocumentModelConstants.CONTRACT_DOCUMENT_MODEL).documentId(UUID.randomUUID().toString())
			.build());
		sourceRoleEntity.setOrder("123445677");

		RelationshipRoleEntity targetRoleEntity = new RelationshipRoleEntity();
		targetRoleEntity.setRelationship(relationshipLinkEntity);
		targetRoleEntity.setId(UUID.randomUUID().toString());
		targetRoleEntity.setDocRef(DocumentReference.builder()
			.documentModelName(DocumentModelConstants.BUSINESS_PARTNER_DOCUMENT_MODEL).documentId(UUID.randomUUID().toString())
			.build());
		targetRoleEntity.setName(RelationshipModelConstants.RoleConstants.PARTNER_ROLE);
		targetRoleEntity.setOrder("123445678");

		relationshipLinkEntity.getRoles().put(
			RelationshipModelConstants.RoleConstants.CONTRACT_ROLE, sourceRoleEntity
		);
		relationshipLinkEntity.getRoles().put(
			RelationshipModelConstants.RoleConstants.PARTNER_ROLE, targetRoleEntity
		);

		return relationshipLinkEntity;
	}

	// ========================================
	// Print Engine resource import, export and clear
	// ========================================

	/**
	 * Verifies that font files present in the archive are written to the configured fonts directory when
	 * importing a workspace.
	 */
	@Test(description = "Should write archive fonts to the configured fonts directory when importing a workspace")
	public void shouldWriteArchiveFontsToConfiguredDirectoryWhenImportingWorkspace() throws IOException {
		Path resourcesRoot = Files.createTempDirectory("sme-workspace-import-fonts");
		Path fontsDirectory = resourcesRoot.resolve("fonts");
		dataServicesCoreProperties.getResources().getFonts().setPath(fontsDirectory.toString());
		dataServicesCoreProperties.getResources().getStaticImages().setPath(resourcesRoot.resolve("static-images").toString());

		byte[] fontContent = defaultResourceLoader.getResource("classpath:import/resources/fonts/Arial.ttf").getContentAsByteArray();
		ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
		SmeWorkspaceServiceTestHelper.createSmeWorkspaceTar(outputStream, null, null, null, false, false, false, false,
			Map.of("resources/fonts/Arial.ttf", fontContent));

		workspaceImportService.importData(new ByteArrayInputStream(outputStream.toByteArray()));

		Path copiedFile = fontsDirectory.resolve("Arial.ttf");
		assertTrue(Files.exists(copiedFile));
		assertEquals(Files.readAllBytes(copiedFile), fontContent);

		FileUtils.deleteDirectory(resourcesRoot.toFile());
	}

	/**
	 * Verifies that static image files present in the archive are written to the configured static images
	 * directory when importing a workspace.
	 */
	@Test(description = "Should write archive static images to the configured static images directory when importing a workspace")
	public void shouldWriteArchiveStaticImagesToConfiguredDirectoryWhenImportingWorkspace() throws IOException {
		Path resourcesRoot = Files.createTempDirectory("sme-workspace-import-static-images");
		Path staticImagesDirectory = resourcesRoot.resolve("static-images");
		dataServicesCoreProperties.getResources().getFonts().setPath(resourcesRoot.resolve("fonts").toString());
		dataServicesCoreProperties.getResources().getStaticImages().setPath(staticImagesDirectory.toString());

		byte[] imageContent = defaultResourceLoader.getResource("classpath:import/resources/static-images/header.png").getContentAsByteArray();
		ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
		SmeWorkspaceServiceTestHelper.createSmeWorkspaceTar(outputStream, null, null, null, false, false, false, false,
			Map.of("resources/static-images/header.png", imageContent));

		workspaceImportService.importData(new ByteArrayInputStream(outputStream.toByteArray()));

		Path copiedFile = staticImagesDirectory.resolve("header.png");
		assertTrue(Files.exists(copiedFile));
		assertEquals(Files.readAllBytes(copiedFile), imageContent);

		FileUtils.deleteDirectory(resourcesRoot.toFile());
	}

	/**
	 * Verifies that a pre-existing resource file is overwritten when the archive contains a resource file with
	 * the same relative name.
	 */
	@Test(description = "Should overwrite an existing resource file when the archive contains the same relative name")
	public void shouldOverwriteExistingResourceFileWhenArchiveContainsSameName() throws IOException {
		Path resourcesRoot = Files.createTempDirectory("sme-workspace-import-overwrite");
		Path fontsDirectory = resourcesRoot.resolve("fonts");
		Files.createDirectories(fontsDirectory);
		Files.write(fontsDirectory.resolve("Arial.ttf"), "old-bytes".getBytes(StandardCharsets.UTF_8));
		dataServicesCoreProperties.getResources().getFonts().setPath(fontsDirectory.toString());
		dataServicesCoreProperties.getResources().getStaticImages().setPath(resourcesRoot.resolve("static-images").toString());

		byte[] newContent = "new-bytes".getBytes(StandardCharsets.UTF_8);
		ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
		SmeWorkspaceServiceTestHelper.createSmeWorkspaceTar(outputStream, null, null, null, false, false, false, false,
			Map.of("resources/fonts/Arial.ttf", newContent));

		workspaceImportService.importData(new ByteArrayInputStream(outputStream.toByteArray()));

		assertEquals(Files.readAllBytes(fontsDirectory.resolve("Arial.ttf")), newContent);

		FileUtils.deleteDirectory(resourcesRoot.toFile());
	}

	/**
	 * Verifies that a nested relative sub-path of an archived static image is preserved when importing a
	 * workspace.
	 */
	@Test(description = "Should preserve nested resource sub-paths when importing a workspace")
	public void shouldPreserveResourceSubPathsWhenImportingWorkspace() throws IOException {
		Path resourcesRoot = Files.createTempDirectory("sme-workspace-import-subpaths");
		Path staticImagesDirectory = resourcesRoot.resolve("static-images");
		dataServicesCoreProperties.getResources().getFonts().setPath(resourcesRoot.resolve("fonts").toString());
		dataServicesCoreProperties.getResources().getStaticImages().setPath(staticImagesDirectory.toString());

		byte[] imageContent = defaultResourceLoader.getResource("classpath:import/resources/static-images/logo/header.png").getContentAsByteArray();
		ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
		SmeWorkspaceServiceTestHelper.createSmeWorkspaceTar(outputStream, null, null, null, false, false, false, false,
			Map.of("resources/static-images/logo/header.png", imageContent));

		workspaceImportService.importData(new ByteArrayInputStream(outputStream.toByteArray()));

		Path copiedFile = staticImagesDirectory.resolve("logo").resolve("header.png");
		assertTrue(Files.exists(copiedFile));
		assertEquals(Files.readAllBytes(copiedFile), imageContent);

		FileUtils.deleteDirectory(resourcesRoot.toFile());
	}

	/**
	 * Verifies that a pre-existing resource file absent from the archive is left untouched when importing a
	 * workspace that adds an unrelated resource file.
	 */
	@Test(description = "Should keep pre-existing resource files absent from the archive when importing a workspace")
	public void shouldKeepPreexistingResourceFilesAbsentFromArchiveWhenImportingWorkspace() throws IOException {
		Path resourcesRoot = Files.createTempDirectory("sme-workspace-import-keep-existing");
		Path fontsDirectory = resourcesRoot.resolve("fonts");
		Files.createDirectories(fontsDirectory);
		byte[] legacyContent = "legacy-bytes".getBytes(StandardCharsets.UTF_8);
		Files.write(fontsDirectory.resolve("Legacy.ttf"), legacyContent);
		dataServicesCoreProperties.getResources().getFonts().setPath(fontsDirectory.toString());
		dataServicesCoreProperties.getResources().getStaticImages().setPath(resourcesRoot.resolve("static-images").toString());

		ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
		SmeWorkspaceServiceTestHelper.createSmeWorkspaceTar(outputStream, null, null, null, false, false, false, false,
			Map.of("resources/fonts/Arial.ttf", "font-bytes".getBytes(StandardCharsets.UTF_8)));

		workspaceImportService.importData(new ByteArrayInputStream(outputStream.toByteArray()));

		assertTrue(Files.exists(fontsDirectory.resolve("Legacy.ttf")));
		assertEquals(Files.readAllBytes(fontsDirectory.resolve("Legacy.ttf")), legacyContent);

		FileUtils.deleteDirectory(resourcesRoot.toFile());
	}

		/**
	 * Verifies that both configured resource directories, `resources/fonts` and `resources/static-images`, are
	 * included in the exported TAR archive.
	 */
	@Test(description = "Should include resources/fonts and resources/static-images entries when exporting all data")
	public void shouldIncludeResourceEntriesInTarWhenExportingAllData() throws IOException {
		authenticationPrincipalExtensionProperties.setAccessRightsResource(defaultResourceLoader.getResource("/user/roles.yaml"));
		authenticationPrincipalExtensionProperties.getLocalConfig()
			.setUserResources(new Resource[] { defaultResourceLoader.getResource("/user/admin.yaml") });

		Path resourcesRoot = Files.createTempDirectory("sme-workspace-export-resources");
		Path fontsDirectory = resourcesRoot.resolve("fonts");
		Files.createDirectories(fontsDirectory);
		byte[] fontContent = defaultResourceLoader.getResource("classpath:import/resources/fonts/Arial.ttf").getContentAsByteArray();
		Files.write(fontsDirectory.resolve("Arial.ttf"), fontContent);
		dataServicesCoreProperties.getResources().getFonts().setPath(fontsDirectory.toString());
		dataServicesCoreProperties.getResources().getStaticImages().setPath(resourcesRoot.resolve("static-images").toString());

		ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
		workspaceImportService.exportAllData(outputStream, false);

		assertTarEntryContent(outputStream, "resources/fonts/Arial.ttf", fontContent);

		FileUtils.deleteDirectory(resourcesRoot.toFile());
	}

	/**
	 * Verifies that a nested resource file survives an export followed by an import into fresh target
	 * directories byte-identically, exercising the full export/import round trip.
	 */
	@Test(description = "Should round-trip resource files byte-identically when exporting and then importing a workspace")
	public void shouldRoundTripResourceFilesByteIdenticallyWhenExportingAndImporting() throws IOException, HeaderParseException {
		authenticationPrincipalExtensionProperties.setAccessRightsResource(defaultResourceLoader.getResource("/user/roles.yaml"));
		authenticationPrincipalExtensionProperties.getLocalConfig()
			.setUserResources(new Resource[] { defaultResourceLoader.getResource("/user/admin.yaml") });

		Path exportResourcesRoot = Files.createTempDirectory("sme-workspace-roundtrip-export");
		Path exportStaticImagesDirectory = exportResourcesRoot.resolve("static-images");
		Files.createDirectories(exportStaticImagesDirectory.resolve("logo"));
		byte[] imageContent = defaultResourceLoader.getResource("classpath:import/resources/static-images/logo/header.png").getContentAsByteArray();
		Files.write(exportStaticImagesDirectory.resolve("logo").resolve("header.png"), imageContent);
		dataServicesCoreProperties.getResources().getFonts().setPath(exportResourcesRoot.resolve("fonts").toString());
		dataServicesCoreProperties.getResources().getStaticImages().setPath(exportStaticImagesDirectory.toString());

		ByteArrayOutputStream exportedTar = new ByteArrayOutputStream();
		workspaceImportService.exportAllData(exportedTar, false);

		Path importResourcesRoot = Files.createTempDirectory("sme-workspace-roundtrip-import");
		Path importStaticImagesDirectory = importResourcesRoot.resolve("static-images");
		dataServicesCoreProperties.getResources().getFonts().setPath(importResourcesRoot.resolve("fonts").toString());
		dataServicesCoreProperties.getResources().getStaticImages().setPath(importStaticImagesDirectory.toString());

		Path path = Files.createTempDirectory("temp");
		Path metadataFile = path.resolve("metadata.json");
		Path roleFile = path.resolve("roles.yaml");
		Path adminFile = path.resolve("admin.yaml");
		Files.copy(defaultResourceLoader.getResource("/user/admin.yaml").getInputStream(), adminFile, REPLACE_EXISTING);
		setupCommonMocksForImport(metadataFile, roleFile, adminFile);

		workspaceImportService.importData(new ByteArrayInputStream(exportedTar.toByteArray()));

		Path importedFile = importStaticImagesDirectory.resolve("logo").resolve("header.png");
		assertTrue(Files.exists(importedFile));
		assertEquals(Files.readAllBytes(importedFile), imageContent);

		FileUtils.deleteDirectory(exportResourcesRoot.toFile());
		FileUtils.deleteDirectory(importResourcesRoot.toFile());
		FileUtils.deleteDirectory(path.toFile());
	}

	/**
	 * Verifies that `deleteAllData` clears the content of both configured resource directories.
	 */
	@Test(description = "Should clear both configured resource directories when deleteAllData is called")
	public void shouldClearBothResourceDirectoriesWhenDeleteAllDataIsCalled() throws IOException {
		resetDeleteAllDataMocks();

		Path resourcesRoot = Files.createTempDirectory("sme-workspace-clear-resources");
		Path fontsDirectory = resourcesRoot.resolve("fonts");
		Path staticImagesDirectory = resourcesRoot.resolve("static-images");
		Files.createDirectories(fontsDirectory);
		Files.createDirectories(staticImagesDirectory);
		Files.write(fontsDirectory.resolve("Arial.ttf"), "font-bytes".getBytes(StandardCharsets.UTF_8));
		Files.write(staticImagesDirectory.resolve("header.png"), "image-bytes".getBytes(StandardCharsets.UTF_8));
		dataServicesCoreProperties.getResources().getFonts().setPath(fontsDirectory.toString());
		dataServicesCoreProperties.getResources().getStaticImages().setPath(staticImagesDirectory.toString());

		workspaceImportService.deleteAllData();

		assertFalse(Files.exists(fontsDirectory.resolve("Arial.ttf")));
		assertFalse(Files.exists(staticImagesDirectory.resolve("header.png")));

		FileUtils.deleteDirectory(resourcesRoot.toFile());
	}

	/**
	 * Verifies that `deleteAllData` deletes nested sub-directories of a configured resource directory while keeping
	 * the configured root directory itself.
	 */
	@Test(description = "Should delete nested resource sub-directories but keep the configured root when deleteAllData is called")
	public void shouldDeleteNestedResourceSubDirectoriesButKeepRootWhenDeleteAllDataIsCalled() throws IOException {
		resetDeleteAllDataMocks();

		Path resourcesRoot = Files.createTempDirectory("sme-workspace-clear-nested");
		Path fontsDirectory = resourcesRoot.resolve("fonts");
		Path staticImagesDirectory = resourcesRoot.resolve("static-images");
		Files.createDirectories(staticImagesDirectory.resolve("logo"));
		Files.write(staticImagesDirectory.resolve("logo").resolve("header.png"), "image-bytes".getBytes(StandardCharsets.UTF_8));
		dataServicesCoreProperties.getResources().getFonts().setPath(fontsDirectory.toString());
		dataServicesCoreProperties.getResources().getStaticImages().setPath(staticImagesDirectory.toString());

		workspaceImportService.deleteAllData();

		assertFalse(Files.exists(staticImagesDirectory.resolve("logo")));
		assertTrue(Files.isDirectory(staticImagesDirectory));

		FileUtils.deleteDirectory(resourcesRoot.toFile());
	}

	/**
	 * Verifies that `deleteAllData` tolerates a configured resource directory that does not exist.
	 */
	@Test(description = "Should not fail when a configured resource directory is missing and deleteAllData is called")
	public void shouldNotFailWhenConfiguredResourceDirectoryIsMissingAndDeleteAllDataIsCalled() throws IOException {
		resetDeleteAllDataMocks();

		Path resourcesRoot = Files.createTempDirectory("sme-workspace-clear-missing");
		Path fontsDirectory = resourcesRoot.resolve("fonts");
		Path staticImagesDirectory = resourcesRoot.resolve("static-images");
		dataServicesCoreProperties.getResources().getFonts().setPath(fontsDirectory.toString());
		dataServicesCoreProperties.getResources().getStaticImages().setPath(staticImagesDirectory.toString());

		workspaceImportService.deleteAllData();

		assertFalse(Files.exists(fontsDirectory));
		assertFalse(Files.exists(staticImagesDirectory));

		FileUtils.deleteDirectory(resourcesRoot.toFile());
	}

	/**
	 * Verifies that `deleteAllData` rejects a configured resource directory path that escapes after normalization.
	 */
	@Test(expectedExceptions = InvalidInputException.class,
		description = "Should throw InvalidInputException when a configured resource path escapes after normalization and deleteAllData is called")
	public void shouldThrowInvalidInputExceptionWhenConfiguredResourcePathEscapesAndDeleteAllDataIsCalled() throws IOException {
		resetDeleteAllDataMocks();

		Path resourcesRoot = Files.createTempDirectory("sme-workspace-clear-escaping");
		try {
			dataServicesCoreProperties.getResources().getFonts().setPath(resourcesRoot.resolve("fonts").resolve("..").toString());
			dataServicesCoreProperties.getResources().getStaticImages().setPath(resourcesRoot.resolve("static-images").toString());

			workspaceImportService.deleteAllData();
		} finally {
			FileUtils.deleteDirectory(resourcesRoot.toFile());
		}
	}

	private void resetDeleteAllDataMocks() {
		Mockito.reset(backendAuthenticationService, relationshipRoleJpaRepository, relationshipLinkJpaRepository,
			documentUniqueConstraintJpaRepository, queryIndexManager, documentJpaRepository, attachmentReferenceJpaRepository,
			attachmentHeaderJpaRepository, attachmentAnnotationJpaRepository, dirtyAttachmentJpaRepository,
			modelFieldsJpaRepository, modelHeaderJpaRepository, modelJpaRepository, cacheManager, entityManager,
			modelCacheManager);
	}

	/**
	 * Verifies that importing an archive containing a resource entry with a path traversal name fails with
	 * {@link InvalidInputException} and writes no file into the configured resource directory.
	 */
	@Test(expectedExceptions = InvalidInputException.class,
		description = "Should fail import without writing any resource file when the archive contains a path traversal entry")
	public void shouldFailImportWithoutWritingResourcesWhenArchiveContainsTraversalEntry() throws IOException {
		Path resourcesRoot = Files.createTempDirectory("sme-workspace-import-traversal");
		Path fontsDirectory = resourcesRoot.resolve("fonts");
		dataServicesCoreProperties.getResources().getFonts().setPath(fontsDirectory.toString());
		dataServicesCoreProperties.getResources().getStaticImages().setPath(resourcesRoot.resolve("static-images").toString());

		ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
		SmeWorkspaceServiceTestHelper.createSmeWorkspaceTar(outputStream, null, null, null, false, false, false, false,
			Map.of("resources/fonts/../../../etc/malicious.ttf", "malicious-bytes".getBytes(StandardCharsets.UTF_8)));

		try {
			workspaceImportService.importData(new ByteArrayInputStream(outputStream.toByteArray()));
		} finally {
			assertFalse(Files.exists(fontsDirectory.resolve("malicious.ttf")));
			FileUtils.deleteDirectory(resourcesRoot.toFile());
		}
	}

	private void assertTarEntryContent(ByteArrayOutputStream outputStream, String entryName, byte[] expectedContent) throws IOException {
		try (GzipCompressorInputStream gzipIn = new GzipCompressorInputStream(new ByteArrayInputStream(outputStream.toByteArray()));
			TarArchiveInputStream tar = new TarArchiveInputStream(gzipIn)) {

			ArchiveEntry entry;
			while ((entry = tar.getNextEntry()) != null) {
				if (entry.getName().equals(entryName)) {
					byte[] content = new byte[(int) entry.getSize()];
					IOUtils.read(tar, content);
					assertEquals(content, expectedContent);
					return;
				}
			}
		}
		fail("Expected tar entry not found: " + entryName);
	}
}
