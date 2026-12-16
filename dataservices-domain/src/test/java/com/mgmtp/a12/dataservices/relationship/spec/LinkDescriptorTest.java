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
package com.mgmtp.a12.dataservices.relationship.spec;

import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.AbstractSerializationTest;
import com.mgmtp.a12.dataservices.document.DocumentReference;

import lombok.SneakyThrows;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNull;
import static org.testng.Assert.assertThrows;
import static org.testng.Assert.assertTrue;

public class LinkDescriptorTest extends AbstractSerializationTest {

	private RelationshipRoleSpec createRoleSpec(String role, String modelName, String docId) {
		return new RelationshipRoleSpec(role, new DocumentReference(modelName, docId));
	}

	@Test(description = "Should populate sourceRole and targetRole when entities is set")
	public void shouldPopulateSourceAndTargetRoleWhenEntitiesIsSet() {
		RelationshipRoleSpec sourceRole = createRoleSpec("source", "ModelA", "docA");
		RelationshipRoleSpec targetRole = createRoleSpec("target", "ModelB", "docB");
		LinkDescriptor descriptor = new LinkDescriptor();
		descriptor.setEntities(java.util.List.of(sourceRole, targetRole));

		assertEquals(descriptor.getSourceRole(), sourceRole);
		assertEquals(descriptor.getTargetRole(), targetRole);
	}

	@Test(description = "Should reset both roles when entities is set to an empty list")
	public void shouldResetBothRolesWhenEntitiesIsSetToEmptyList() {
		LinkDescriptor descriptor = new LinkDescriptor("myRelModel",
			createRoleSpec("source", "ModelA", "docA"), createRoleSpec("target", "ModelB", "docB"));

		descriptor.setEntities(java.util.List.of());

		assertNull(descriptor.getSourceRole());
		assertNull(descriptor.getTargetRole());
		assertTrue(descriptor.getEntities().isEmpty());
	}

	@Test(description = "Should reset both roles when entities is set to null")
	public void shouldResetBothRolesWhenEntitiesIsSetToNull() {
		LinkDescriptor descriptor = new LinkDescriptor("myRelModel",
			createRoleSpec("source", "ModelA", "docA"), createRoleSpec("target", "ModelB", "docB"));

		descriptor.setEntities(null);

		assertNull(descriptor.getSourceRole());
		assertNull(descriptor.getTargetRole());
		assertTrue(descriptor.getEntities().isEmpty());
	}

	@Test(description = "Should reset target role when entities contains a single element")
	public void shouldResetTargetRoleWhenEntitiesContainsSingleElement() {
		RelationshipRoleSpec newSourceRole = createRoleSpec("newSource", "ModelC", "docC");
		LinkDescriptor descriptor = new LinkDescriptor("myRelModel",
			createRoleSpec("source", "ModelA", "docA"), createRoleSpec("target", "ModelB", "docB"));

		descriptor.setEntities(java.util.List.of(newSourceRole));

		assertEquals(descriptor.getSourceRole(), newSourceRole);
		assertNull(descriptor.getTargetRole());
		assertEquals(descriptor.getEntities().size(), 1);
	}

	@Test(description = "Should throw IllegalArgumentException when entities contains more than two elements")
	public void shouldThrowWhenEntitiesContainsMoreThanTwoElements() {
		LinkDescriptor descriptor = new LinkDescriptor();
		java.util.List<RelationshipRoleSpec> threeEntities = java.util.List.of(
			createRoleSpec("source", "ModelA", "docA"),
			createRoleSpec("target", "ModelB", "docB"),
			createRoleSpec("third", "ModelC", "docC"));

		assertThrows(IllegalArgumentException.class, () -> descriptor.setEntities(threeEntities));
	}

	@Test(description = "Should fall back to entities when roles are added to the list returned by the legacy getter")
	public void shouldFallBackToEntitiesWhenRolesAreAddedToReturnedList() {
		RelationshipRoleSpec sourceRole = createRoleSpec("source", "ModelA", "docA");
		RelationshipRoleSpec targetRole = createRoleSpec("target", "ModelB", "docB");
		LinkDescriptor descriptor = new LinkDescriptor();

		descriptor.getEntities().add(sourceRole);
		descriptor.getEntities().add(targetRole);

		assertEquals(descriptor.getSourceRole(), sourceRole);
		assertEquals(descriptor.getTargetRole(), targetRole);
	}

	@Test(description = "Should populate entities list when sourceRole is set")
	public void shouldPopulateEntitiesWhenSourceRoleIsSet() {
		RelationshipRoleSpec sourceRole = createRoleSpec("source", "ModelA", "docA");
		LinkDescriptor descriptor = new LinkDescriptor();
		descriptor.setSourceRole(sourceRole);

		assertEquals(descriptor.getSourceRole(), sourceRole);
		assertTrue(descriptor.getEntities().contains(sourceRole));
	}

	@Test(description = "Should populate entities list when targetRole is set")
	public void shouldPopulateEntitiesWhenTargetRoleIsSet() {
		RelationshipRoleSpec targetRole = createRoleSpec("target", "ModelB", "docB");
		LinkDescriptor descriptor = new LinkDescriptor();
		descriptor.setTargetRole(targetRole);

		assertEquals(descriptor.getTargetRole(), targetRole);
		assertTrue(descriptor.getEntities().contains(targetRole));
	}

	@Test(description = "Should build consistent state when both sourceRole and targetRole are set independently")
	public void shouldBuildConsistentStateWhenBothRolesAreSetIndependently() {
		RelationshipRoleSpec sourceRole = createRoleSpec("source", "ModelA", "docA");
		RelationshipRoleSpec targetRole = createRoleSpec("target", "ModelB", "docB");
		LinkDescriptor descriptor = new LinkDescriptor();
		descriptor.setSourceRole(sourceRole);
		descriptor.setTargetRole(targetRole);

		assertEquals(descriptor.getSourceRole(), sourceRole);
		assertEquals(descriptor.getTargetRole(), targetRole);
		assertEquals(descriptor.getEntities().size(), 2);
		assertEquals(descriptor.getEntities().get(0), sourceRole);
		assertEquals(descriptor.getEntities().get(1), targetRole);
	}

	@Test(description = "Should construct descriptor using new sourceRole and targetRole constructor")
	public void shouldConstructWithSourceRoleAndTargetRoleConstructor() {
		RelationshipRoleSpec sourceRole = createRoleSpec("source", "ModelA", "docA");
		RelationshipRoleSpec targetRole = createRoleSpec("target", "ModelB", "docB");
		LinkDescriptor descriptor = new LinkDescriptor("myRelModel", sourceRole, targetRole);

		assertEquals(descriptor.getRelationshipModel(), "myRelModel");
		assertEquals(descriptor.getSourceRole(), sourceRole);
		assertEquals(descriptor.getTargetRole(), targetRole);
		assertEquals(descriptor.getEntities().size(), 2);
	}

	@SneakyThrows
	@Test(description = "Should deserialize from JSON with legacy entities field")
	public void shouldDeserializeFromJsonWithEntitiesField() {
		String json = "{\"relationshipModel\":\"myModel\",\"entities\":[{\"role\":\"source\",\"docRef\":\"ModelA/docA\"},{\"role\":\"target\",\"docRef\":\"ModelB/docB\"}]}";
		LinkDescriptor descriptor = objectMapper.readValue(json, LinkDescriptor.class);

		assertEquals(descriptor.getRelationshipModel(), "myModel");
		assertEquals(descriptor.getSourceRole().getRole(), "source");
		assertEquals(descriptor.getTargetRole().getRole(), "target");
	}

	@SneakyThrows
	@Test(description = "Should deserialize from JSON with new sourceRole and targetRole fields")
	public void shouldDeserializeFromJsonWithSourceAndTargetRoleFields() {
		String json = "{\"relationshipModel\":\"myModel\",\"sourceRole\":{\"role\":\"source\",\"docRef\":\"ModelA/docA\"},\"targetRole\":{\"role\":\"target\",\"docRef\":\"ModelB/docB\"}}";
		LinkDescriptor descriptor = objectMapper.readValue(json, LinkDescriptor.class);

		assertEquals(descriptor.getRelationshipModel(), "myModel");
		assertEquals(descriptor.getSourceRole().getRole(), "source");
		assertEquals(descriptor.getTargetRole().getRole(), "target");
	}

	@SneakyThrows
	@Test(description = "Should serialize to JSON including both sourceRole/targetRole and legacy entities")
	public void shouldSerializeToJsonIncludingSourceAndTargetRoleFields() {
		RelationshipRoleSpec sourceRole = createRoleSpec("source", "ModelA", "docA");
		RelationshipRoleSpec targetRole = createRoleSpec("target", "ModelB", "docB");
		LinkDescriptor descriptor = new LinkDescriptor("myModel", sourceRole, targetRole);
		String json = objectMapper.writeValueAsString(descriptor);

		assertTrue(json.contains("\"entities\""), "JSON should contain legacy 'entities' field");
		assertTrue(json.contains("\"sourceRole\""), "JSON should contain new 'sourceRole' field");
		assertTrue(json.contains("\"targetRole\""), "JSON should contain new 'targetRole' field");
	}

	@Test(description = "Should populate targetPredecessorLinkRef when legacy setPredecessorLinkRef is called")
	public void shouldSyncPredecessorLinkRefToTargetPredecessorLinkRefWhenSet() {
		LinkDescriptor descriptor = new LinkDescriptor();
		descriptor.setPredecessorLinkRef("pred-link-ref");

		assertEquals(descriptor.getTargetPredecessorLinkRef(), "pred-link-ref");
	}

	@Test(description = "Should return value via legacy getPredecessorLinkRef after setTargetPredecessorLinkRef is called")
	public void shouldReturnValueViaLegacyGetterAfterSettingTargetPredecessorLinkRef() {
		LinkDescriptor descriptor = new LinkDescriptor();
		descriptor.setTargetPredecessorLinkRef("pred-link-ref");

		assertEquals(descriptor.getPredecessorLinkRef(), "pred-link-ref");
	}

	@SneakyThrows
	@Test(description = "Should deserialize from JSON with legacy predecessorLinkRef field")
	public void shouldDeserializeFromJsonWithLegacyPredecessorLinkRefField() {
		String json = "{\"relationshipModel\":\"myModel\",\"entities\":[{\"role\":\"source\",\"docRef\":\"ModelA/docA\"},{\"role\":\"target\",\"docRef\":\"ModelB/docB\"}],\"predecessorLinkRef\":\"pred-123\"}";
		LinkDescriptor descriptor = objectMapper.readValue(json, LinkDescriptor.class);

		assertEquals(descriptor.getTargetPredecessorLinkRef(), "pred-123");
	}

	@Test(description = "Should populate targetPosition when legacy setPosition is called")
	public void shouldSyncPositionToTargetPositionWhenSet() {
		LinkDescriptor descriptor = new LinkDescriptor();
		descriptor.setPosition(LinkPosition.BOTTOM);

		assertEquals(descriptor.getTargetPosition(), LinkPosition.BOTTOM);
	}

	@Test(description = "Should return value via legacy getPosition after setTargetPosition is called")
	public void shouldReturnValueViaLegacyGetPositionAfterSettingTargetPosition() {
		LinkDescriptor descriptor = new LinkDescriptor();
		descriptor.setTargetPosition(LinkPosition.BOTTOM);

		assertEquals(descriptor.getPosition(), LinkPosition.BOTTOM);
	}

	@SneakyThrows
	@Test(description = "Should deserialize from JSON with legacy position field")
	public void shouldDeserializeFromJsonWithLegacyPositionField() {
		String json = "{\"relationshipModel\":\"myModel\",\"entities\":[{\"role\":\"source\",\"docRef\":\"ModelA/docA\"},{\"role\":\"target\",\"docRef\":\"ModelB/docB\"}],\"position\":\"BOTTOM\"}";
		LinkDescriptor descriptor = objectMapper.readValue(json, LinkDescriptor.class);

		assertEquals(descriptor.getTargetPosition(), LinkPosition.BOTTOM);
	}

	@Test(description = "Should build descriptor with required fields via builder and default targetPosition to TOP")
	public void shouldBuildDescriptorWithRequiredFieldsViaBuilder() {
		RelationshipRoleSpec sourceRole = createRoleSpec("source", "ModelA", "docA");
		RelationshipRoleSpec targetRole = createRoleSpec("target", "ModelB", "docB");

		LinkDescriptor descriptor = LinkDescriptor.builder()
			.relationshipModel("myRelModel")
			.sourceRole(sourceRole)
			.targetRole(targetRole)
			.build();

		assertEquals(descriptor.getRelationshipModel(), "myRelModel");
		assertEquals(descriptor.getSourceRole(), sourceRole);
		assertEquals(descriptor.getTargetRole(), targetRole);
		assertEquals(descriptor.getTargetPosition(), LinkPosition.TOP);
		assertNull(descriptor.getLinkDocumentDocRef());
		assertNull(descriptor.getTargetPredecessorLinkRef());
		assertEquals(descriptor.getEntities().size(), 2);
		assertEquals(descriptor.getEntities().get(0), sourceRole);
		assertEquals(descriptor.getEntities().get(1), targetRole);
	}

	@Test(description = "Should build descriptor with all optional fields via builder")
	public void shouldBuildDescriptorWithAllOptionalFieldsViaBuilder() {
		RelationshipRoleSpec sourceRole = createRoleSpec("source", "ModelA", "docA");
		RelationshipRoleSpec targetRole = createRoleSpec("target", "ModelB", "docB");
		DocumentReference linkDocRef = new DocumentReference("LinkDoc", "linkDoc1");

		LinkDescriptor descriptor = LinkDescriptor.builder()
			.relationshipModel("myRelModel")
			.sourceRole(sourceRole)
			.targetRole(targetRole)
			.linkDocumentDocRef(linkDocRef)
			.targetPredecessorLinkRef("pred-42")
			.targetPosition(LinkPosition.BOTTOM)
			.build();

		assertEquals(descriptor.getRelationshipModel(), "myRelModel");
		assertEquals(descriptor.getSourceRole(), sourceRole);
		assertEquals(descriptor.getTargetRole(), targetRole);
		assertEquals(descriptor.getLinkDocumentDocRef(), linkDocRef);
		assertEquals(descriptor.getTargetPredecessorLinkRef(), "pred-42");
		assertEquals(descriptor.getTargetPosition(), LinkPosition.BOTTOM);
	}

	@Test(description = "Should throw NullPointerException when building without relationshipModel")
	public void shouldThrowWhenBuildingWithoutRelationshipModel() {
		RelationshipRoleSpec sourceRole = createRoleSpec("source", "ModelA", "docA");
		RelationshipRoleSpec targetRole = createRoleSpec("target", "ModelB", "docB");

		assertThrows(NullPointerException.class,
			() -> LinkDescriptor.builder().sourceRole(sourceRole).targetRole(targetRole).build());
	}

	@Test(description = "Should throw NullPointerException when building without sourceRole")
	public void shouldThrowWhenBuildingWithoutSourceRole() {
		RelationshipRoleSpec targetRole = createRoleSpec("target", "ModelB", "docB");

		assertThrows(NullPointerException.class,
			() -> LinkDescriptor.builder().relationshipModel("myRelModel").targetRole(targetRole).build());
	}

	@Test(description = "Should throw NullPointerException when building without targetRole")
	public void shouldThrowWhenBuildingWithoutTargetRole() {
		RelationshipRoleSpec sourceRole = createRoleSpec("source", "ModelA", "docA");

		assertThrows(NullPointerException.class,
			() -> LinkDescriptor.builder().relationshipModel("myRelModel").sourceRole(sourceRole).build());
	}

	@Test(description = "Should reject null values for required builder setters")
	public void shouldRejectNullValuesForRequiredBuilderSetters() {
		LinkDescriptor.Builder builder = LinkDescriptor.builder();

		assertThrows(NullPointerException.class, () -> builder.relationshipModel(null));
		assertThrows(NullPointerException.class, () -> builder.sourceRole(null));
		assertThrows(NullPointerException.class, () -> builder.targetRole(null));
		assertThrows(NullPointerException.class, () -> builder.targetPosition(null));
	}
}
