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
package com.mgmtp.a12.dataservices.attachment.internal.jpa.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.util.MimeTypeUtils;
import org.testng.Assert;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.AbstractSpringContextIT;
import com.mgmtp.a12.dataservices.InitialITConfiguration;
import com.mgmtp.a12.dataservices.attachment.AttachmentReferenceType;
import com.mgmtp.a12.dataservices.attachment.TypeOfTheContent;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.entity.AttachmentHeaderEntity;
import com.mgmtp.a12.dataservices.attachment.internal.jpa.entity.AttachmentReferenceEntity;

import jakarta.persistence.EntityManagerFactory;

/**
 * Verifies the SQL access pattern of the batched reference query: the join fetch must resolve the
 * attachment headers within the same statement instead of issuing one secondary select per row.
 */
@SpringBootTest(classes = { InitialITConfiguration.class },
	properties = { "spring.datasources.dataservices.jpa.properties.hibernate.generate_statistics=true" })
public class AttachmentReferenceJpaRepositoryIT extends AbstractSpringContextIT {

	@Autowired private AttachmentReferenceJpaRepository attachmentReferenceJpaRepository;
	@Autowired private AttachmentHeaderJpaRepository attachmentHeaderJpaRepository;
	@Autowired @Qualifier("dsEntityManagerFactory") private EntityManagerFactory dsEntityManagerFactory;

	private String documentReference1;
	private String documentReference2;
	private String documentReference3;

	@BeforeMethod
	public void setup() {
		documentReference1 = "BusinessPartner/" + UUID.randomUUID();
		documentReference2 = "BusinessPartner/" + UUID.randomUUID();
		documentReference3 = "BusinessPartner/" + UUID.randomUUID();
	}

	@Test(description = "Should fetch attachment headers in a single statement when batching references for several documents")
	public void shouldFetchHeadersInSingleStatementWhenQueryingReferencesInBatch() {
		AttachmentHeaderEntity header1 = createAttachmentHeader(UUID.randomUUID().toString());
		AttachmentHeaderEntity header2 = createAttachmentHeader(UUID.randomUUID().toString());
		AttachmentHeaderEntity header3 = createAttachmentHeader(UUID.randomUUID().toString());
		createAttachmentReference(documentReference1, header1);
		createAttachmentReference(documentReference2, header2);
		createAttachmentReference(documentReference3, header3);
		long statementCountBeforeCall = hibernateStatistics().getPrepareStatementCount();

		List<AttachmentReferenceEntity> references = attachmentReferenceJpaRepository.findAllByTypeAndReferenceInFetchHeader(
			AttachmentReferenceType.DOCUMENT, List.of(documentReference1, documentReference2, documentReference3));

		Assert.assertEquals(hibernateStatistics().getPrepareStatementCount(), statementCountBeforeCall + 1,
			"The join-fetched query must load the references and their headers with exactly one SQL statement");
		Assert.assertEquals(references.size(), 3);
		references.forEach(reference -> Assert.assertNotNull(reference.getAttachmentHeader().getFileName()));
	}

	@Test(description = "Should return an empty list without an exception when no reference matches the given values")
	public void shouldReturnEmptyListWhenNoReferenceMatches() {
		List<AttachmentReferenceEntity> references = attachmentReferenceJpaRepository.findAllByTypeAndReferenceInFetchHeader(
			AttachmentReferenceType.DOCUMENT, List.of("BusinessPartner/" + UUID.randomUUID()));

		Assert.assertTrue(references.isEmpty());
	}

	private void createAttachmentReference(String reference, AttachmentHeaderEntity attachmentHeaderEntity) {
		attachmentReferenceJpaRepository.save(AttachmentReferenceEntity.builder()
			.attachmentHeader(attachmentHeaderEntity)
			.reference(reference)
			.type(AttachmentReferenceType.DOCUMENT)
			.build());
	}

	private AttachmentHeaderEntity createAttachmentHeader(String attachmentId) {
		return attachmentHeaderJpaRepository.save(AttachmentHeaderEntity.builder()
			.id(attachmentId)
			.fileName("fileName")
			.createdBy("test")
			.createdAt(Instant.now())
			.mimeType(MimeTypeUtils.IMAGE_PNG_VALUE)
			.typeOfTheContent(TypeOfTheContent.ATTACHMENT_SECURED.toString())
			.build());
	}

	private Statistics hibernateStatistics() {
		return dsEntityManagerFactory.unwrap(SessionFactory.class).getStatistics();
	}
}
