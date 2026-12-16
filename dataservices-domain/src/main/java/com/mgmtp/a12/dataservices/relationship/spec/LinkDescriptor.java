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

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.apache.commons.collections4.CollectionUtils;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.mgmtp.a12.dataservices.document.DocumentReference;

import lombok.AccessLevel;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.Setter;

/**
 * Link Descriptor class. Complete representation of a link to be created between entities.
 *
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = false, exclude = "entities")
public class LinkDescriptor implements Serializable {

	@Serial private static final long serialVersionUID = 1L;

	/** A link connects a source entity with a target entity, thus exactly two entities at most. */
	private static final int MAX_ENTITIES = 2;

	private String relationshipModel;

	@Getter(AccessLevel.NONE)
	@Setter(AccessLevel.NONE)
	private List<RelationshipRoleSpec> entities = new ArrayList<>();

	@JsonInclude(JsonInclude.Include.NON_NULL)
	private DocumentReference linkDocumentDocRef;

	/**
	 * The role specification for the source entity.
	 */
	@Getter(AccessLevel.NONE)
	@Setter(AccessLevel.NONE)
	private RelationshipRoleSpec sourceRole;

	/**
	 * The role specification for the target entity.
	 */
	@Getter(AccessLevel.NONE)
	@Setter(AccessLevel.NONE)
	private RelationshipRoleSpec targetRole;

	/**
	 * The predecessor link reference. If null and the relationship is ordered, the link is placed first.
	 * If null and the relationship is not ordered, this field is ignored.
	 *
	 * @see #targetPosition
	 */
	private String targetPredecessorLinkRef;

	/**
	 * Indicates whether the link should be at the TOP or the BOTTOM in the order of the relationship.
	 * Ignored when {@link #targetPredecessorLinkRef} is set.
	 */
	private LinkPosition targetPosition = LinkPosition.TOP;

	/**
	 * Creates a link descriptor using all fields. Provided for backward source compatibility
	 * with the former `@AllArgsConstructor`-generated constructor.
	 *
	 * @param relationshipModel Identifier of the relationship model; must not be null.
	 * @param entities List of role specifications for the source and target entities; must contain exactly two elements (first for source, second for target).
	 * @param linkDocumentDocRef Reference of the link document; may be null if not applicable.
	 * @param predecessorLinkRef The predecessor link reference; may be null if not set.
	 * @param position Desired positioning in an ordered relationship.
	 */
	public LinkDescriptor(String relationshipModel, List<RelationshipRoleSpec> entities,
		DocumentReference linkDocumentDocRef, String predecessorLinkRef, LinkPosition position) {
		this.relationshipModel = relationshipModel;
		setEntities(entities);
		this.linkDocumentDocRef = linkDocumentDocRef;
		this.targetPredecessorLinkRef = predecessorLinkRef;
		this.targetPosition = position != null ? position : LinkPosition.TOP;
	}

	/**
	 * Creates a link descriptor with explicit link document and position.
	 *
	 * @param relationshipModel Identifier of the relationship model; must not be null.
	 * @param entities List of role specifications for the source and target entities; must contain exactly two elements (first for source, second for target).
	 * @param linkDocumentDocRef Reference of the link document; may be null if not applicable.
	 * @param position Desired positioning in an ordered relationship.
	 */
	public LinkDescriptor(String relationshipModel, List<RelationshipRoleSpec> entities,
		DocumentReference linkDocumentDocRef, LinkPosition position) {
		this(relationshipModel, entities, linkDocumentDocRef, null, position);
	}

	/**
	 * Creates a link descriptor without link document reference.
	 *
	 * @param relationshipModel Identifier of the relationship model; must not be null.
	 * @param entities List of role specifications for the source and target entities; must contain exactly two elements (first for source, second for target).
	 * @param position Desired positioning in an ordered relationship.
	 */
	public LinkDescriptor(String relationshipModel, List<RelationshipRoleSpec> entities, LinkPosition position) {
		this(relationshipModel, entities, null, null, position);
	}

	/**
	 * Creates a link descriptor with default position {@link LinkPosition#TOP}.
	 *
	 * @param relationshipModel Identifier of the relationship model; must not be null.
	 * @param entities List of role specifications for the source and target entities; must contain exactly two elements (first for source, second for target).
	 */
	public LinkDescriptor(String relationshipModel, List<RelationshipRoleSpec> entities) {
		this(relationshipModel, entities, null, null, LinkPosition.TOP);
	}

	/**
	 * Creates a link descriptor with source and target roles and default position {@link LinkPosition#TOP}.
	 *
	 * @param relationshipModel Identifier of the relationship model; must not be null.
	 * @param sourceRole Role specification for the source entity.
	 * @param targetRole Role specification for the target entity.
	 */
	public LinkDescriptor(String relationshipModel, RelationshipRoleSpec sourceRole, RelationshipRoleSpec targetRole) {
		this.relationshipModel = relationshipModel;
		setSourceRole(sourceRole);
		setTargetRole(targetRole);
	}

	/**
	 * Creates a link descriptor with source and target roles and an explicit position.
	 *
	 * @param relationshipModel Identifier of the relationship model; must not be null.
	 * @param sourceRole Role specification for the source entity.
	 * @param targetRole Role specification for the target entity.
	 * @param targetPosition Desired positioning in an ordered relationship.
	 */
	public LinkDescriptor(String relationshipModel, RelationshipRoleSpec sourceRole, RelationshipRoleSpec targetRole,
		LinkPosition targetPosition) {
		this(relationshipModel, sourceRole, targetRole);
		this.targetPosition = targetPosition;
	}

	/**
	 * Creates a link descriptor with source and target roles, link document reference, and explicit position.
	 *
	 * @param relationshipModel Identifier of the relationship model; must not be null.
	 * @param sourceRole Role specification for the source entity.
	 * @param targetRole Role specification for the target entity.
	 * @param linkDocumentDocRef Reference of the link document; may be null if not applicable.
	 * @param targetPosition Desired positioning in an ordered relationship.
	 */
	public LinkDescriptor(String relationshipModel, RelationshipRoleSpec sourceRole, RelationshipRoleSpec targetRole,
		DocumentReference linkDocumentDocRef, LinkPosition targetPosition) {
		this(relationshipModel, sourceRole, targetRole, targetPosition);
		this.linkDocumentDocRef = linkDocumentDocRef;
	}

	/**
	 * Returns the source role specification.
	 *
	 * Falls back to the first element of the legacy `entities` list as long as no source role
	 * has been set explicitly. The fallback keeps callers of the legacy list-based API working
	 * even when they modify the list returned by {@link #getEntities()} in place.
	 *
	 * @return The source role specification, or null if neither the source role nor the entities list is set.
	 */
	public RelationshipRoleSpec getSourceRole() {
		if (sourceRole == null && CollectionUtils.isNotEmpty(entities)) {
			return entities.get(0);
		}
		return sourceRole;
	}

	/**
	 * Sets the source role and rebuilds the legacy entities list.
	 *
	 * @param sourceRole The source role specification.
	 */
	public void setSourceRole(RelationshipRoleSpec sourceRole) {
		this.sourceRole = sourceRole;
		rebuildEntities();
	}

	/**
	 * Returns the target role specification.
	 *
	 * Falls back to the second element of the legacy `entities` list as long as no target role
	 * has been set explicitly. The fallback keeps callers of the legacy list-based API working
	 * even when they modify the list returned by {@link #getEntities()} in place.
	 *
	 * @return The target role specification, or null if neither the target role nor a second entity is set.
	 */
	public RelationshipRoleSpec getTargetRole() {
		if (targetRole == null && CollectionUtils.size(entities) > 1) {
			return entities.get(1);
		}
		return targetRole;
	}

	/**
	 * Sets the target role and rebuilds the legacy entities list.
	 *
	 * @param targetRole The target role specification.
	 */
	public void setTargetRole(RelationshipRoleSpec targetRole) {
		this.targetRole = targetRole;
		rebuildEntities();
	}

	private void rebuildEntities() {
		entities = new ArrayList<>();
		if (sourceRole != null) {
			entities.add(sourceRole);
		}
		if (targetRole != null) {
			entities.add(targetRole);
		}
	}

	/**
	 * Returns the entities list for backward compatibility.
	 *
	 * @return The list of entities, where the first element is the source role and the second element is the target role.
	 */
	@JsonProperty("entities")
	public List<RelationshipRoleSpec> getEntities() {
		return entities;
	}

	/**
	 * Sets the entities list and synchronizes sourceRole and targetRole.
	 *
	 * A link always connects exactly two entities, so at most two elements are accepted. Roles that
	 * are not covered by the given list are reset to null, so that no value of a previous state
	 * remains in place.
	 *
	 * @param entities The list of entities, where the first element is the source role and the second element is the target role.
	 * @throws IllegalArgumentException if more than two entities are given.
	 */
	@JsonProperty("entities")
	public void setEntities(List<RelationshipRoleSpec> entities) {
		List<RelationshipRoleSpec> newEntities = entities != null ? new ArrayList<>(entities) : new ArrayList<>();
		if (newEntities.size() > MAX_ENTITIES) {
			throw new IllegalArgumentException(
				"A link descriptor accepts at most %d entities, but %d were given.".formatted(MAX_ENTITIES, newEntities.size()));
		}
		this.entities = newEntities;
		sourceRole = !newEntities.isEmpty() ? newEntities.get(0) : null;
		targetRole = newEntities.size() > 1 ? newEntities.get(1) : null;
	}

	/**
	 * Returns the predecessor link reference.
	 *
	 * @return The predecessor link reference, or null if not set.
	 */
	@JsonProperty("predecessorLinkRef")
	public String getPredecessorLinkRef() {
		return targetPredecessorLinkRef;
	}

	/**
	 * Sets the predecessor link reference.
	 *
	 * @param predecessorLinkRef The predecessor link reference to set.
	 */
	@JsonProperty("predecessorLinkRef")
	public void setPredecessorLinkRef(String predecessorLinkRef) {
		setTargetPredecessorLinkRef(predecessorLinkRef);
	}

	/**
	 * Returns the link position.
	 *
	 * @return The link position, or null if not set.
	 */
	@JsonProperty("position")
	public LinkPosition getPosition() {
		return targetPosition;
	}

	/**
	 * Sets the link position.
	 *
	 * @param position The link position to set.
	 */
	@JsonProperty("position")
	public void setPosition(LinkPosition position) {
		setTargetPosition(position);
	}

	/**
	 * Returns a new {@link Builder} for assembling a `LinkDescriptor` with named parameters.
	 *
	 * The builder exposes only the current (named-role) fields, making the meaning of each
	 * value explicit at the call site. `relationshipModel`, `sourceRole` and `targetRole` are
	 * required; `linkDocumentDocRef`, `targetPredecessorLinkRef` and `targetPosition` are optional.
	 *
	 * @return a fresh builder instance.
	 */
	public static Builder builder() {
		return new Builder();
	}

	/**
	 * Fluent builder for {@link LinkDescriptor}.
	 *
	 * Exposes only the named-role fields. Required values (`relationshipModel`, `sourceRole`,
	 * `targetRole`) must be provided before calling {@link #build()}, otherwise a
	 * {@link NullPointerException} is thrown.
	 */
	public static final class Builder {
		private String relationshipModel;
		private RelationshipRoleSpec sourceRole;
		private RelationshipRoleSpec targetRole;
		private DocumentReference linkDocumentDocRef;
		private String targetPredecessorLinkRef;
		private LinkPosition targetPosition = LinkPosition.TOP;

		private Builder() {
		}

		/**
		 * Sets the identifier of the relationship model the link belongs to.
		 *
		 * @param relationshipModel identifier of the relationship model; required.
		 * @return this builder.
		 */
		public Builder relationshipModel(@NonNull String relationshipModel) {
			this.relationshipModel = relationshipModel;
			return this;
		}

		/**
		 * Sets the role specification for the source entity of the link.
		 *
		 * @param sourceRole role specification for the source entity; required.
		 * @return this builder.
		 */
		public Builder sourceRole(@NonNull RelationshipRoleSpec sourceRole) {
			this.sourceRole = sourceRole;
			return this;
		}

		/**
		 * Sets the role specification for the target entity of the link.
		 *
		 * @param targetRole role specification for the target entity; required.
		 * @return this builder.
		 */
		public Builder targetRole(@NonNull RelationshipRoleSpec targetRole) {
			this.targetRole = targetRole;
			return this;
		}

		/**
		 * Sets the document reference of the link document associated with the link.
		 *
		 * @param linkDocumentDocRef reference of the link document; may be null when the
		 *                           relationship has no link document model.
		 * @return this builder.
		 */
		public Builder linkDocumentDocRef(DocumentReference linkDocumentDocRef) {
			this.linkDocumentDocRef = linkDocumentDocRef;
			return this;
		}

		/**
		 * Sets the predecessor link reference used to position the new link in an ordered
		 * relationship. When null and the relationship is ordered, the link is placed at
		 * the position determined by {@link #targetPosition(LinkPosition)}.
		 *
		 * @param targetPredecessorLinkRef reference of the predecessor link; may be null.
		 * @return this builder.
		 */
		public Builder targetPredecessorLinkRef(String targetPredecessorLinkRef) {
			this.targetPredecessorLinkRef = targetPredecessorLinkRef;
			return this;
		}

		/**
		 * Sets where the new link should be placed (TOP or BOTTOM) in an ordered relationship.
		 * Ignored when {@link #targetPredecessorLinkRef(String)} is set. Defaults to
		 * {@link LinkPosition#TOP}.
		 *
		 * @param targetPosition desired positioning; must not be null.
		 * @return this builder.
		 */
		public Builder targetPosition(@NonNull LinkPosition targetPosition) {
			this.targetPosition = targetPosition;
			return this;
		}

		/**
		 * Builds a new {@link LinkDescriptor} from the configured values.
		 *
		 * @return a fully initialized {@link LinkDescriptor}.
		 * @throws NullPointerException if `relationshipModel`, `sourceRole` or `targetRole`
		 *                              has not been set.
		 */
		public LinkDescriptor build() {
			Objects.requireNonNull(relationshipModel, "relationshipModel must not be null");
			Objects.requireNonNull(sourceRole, "sourceRole must not be null");
			Objects.requireNonNull(targetRole, "targetRole must not be null");
			LinkDescriptor descriptor =
				new LinkDescriptor(relationshipModel, sourceRole, targetRole, linkDocumentDocRef, targetPosition);
			descriptor.setTargetPredecessorLinkRef(targetPredecessorLinkRef);
			return descriptor;
		}
	}
}
