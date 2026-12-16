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
package com.mgmtp.a12.dataservices.relationship.persistence;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.LongFunction;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import com.mgmtp.a12.dataservices.common.exception.NotFoundException;
import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.relationship.RelationshipLink;
import com.mgmtp.a12.dataservices.relationship.RelationshipRole;

import lombok.NonNull;

/**
 * Public repository interface for managing persistence operations on relationship links.
 *
 * This interface is the primary extension point for custom relationship link persistence.
 * It provides a complete set of CRUD operations and query methods for relationship links.
 *
 * Data Services registers a default implementation as a Spring bean. External components
 * (such as relational-persistence) should depend on this public interface rather than on
 * the internal implementation class.
 *
 * @see RelationshipLink
 * @see DocumentReference
 */
public interface RelationshipLinkRepository {

	/**
	 * Creates a new relationship link in the data store.
	 *
	 * @param relationshipLink the relationship link to be created; must not be `null`
	 * @return the created relationship link
	 */
	RelationshipLink create(@NonNull RelationshipLink relationshipLink);

	/**
	 * Updates an existing relationship link with the specified ID in the data store.
	 *
	 * @param id               the ID of the relationship link to be updated; must not be `null`
	 * @param relationshipLink the updated relationship link; must not be `null`
	 * @return the updated relationship link
	 * @throws NotFoundException if no relationship link with the specified ID exists
	 */
	RelationshipLink update(@NonNull String id, @NonNull RelationshipLink relationshipLink) throws NotFoundException;

	/**
	 * Deletes the relationship link with the specified ID from the data store.
	 *
	 * @param id the ID of the relationship link to be deleted; must not be `null`
	 */
	void delete(@NonNull String id);

	/**
	 * Deletes multiple relationship links identified by the provided set of IDs from the data store.
	 *
	 * @param ids the set of IDs of the relationship links to be deleted; must not be `null`
	 */
	void deleteAllByIds(@NonNull Set<String> ids);

	/**
	 * Retrieves the relationship link with the specified ID from the data store, if it exists.
	 *
	 * @param id the ID of the relationship link to be retrieved; must not be `null`
	 * @return an `Optional` containing the retrieved relationship link, or empty if no
	 *         relationship link with the specified ID exists
	 */
	Optional<? extends RelationshipLink> findById(@NonNull String id);

	/**
	 * Retrieves relationship links from the data store based on the specified relationship model name,
	 * paginated according to the provided pageable settings.
	 *
	 * @param modelName the name of the relationship model; must not be `null`
	 * @param pageable  pagination information
	 * @return the paginated relationship links matching the specified relationship model name
	 */
	Page<? extends RelationshipLink> findByRelationshipModelName(@NonNull String modelName, Pageable pageable);

	/**
	 * Retrieves relationship links from the data store based on the specified relationship model name
	 * and source entity details, paginated according to the provided pageable.
	 *
	 * @param relationshipModelName the name of the relationship model; must not be `null`
	 * @param sourceRole            the name of the source role; must not be `null`
	 * @param sourceDocRef          the document reference of the source entity; must not be `null`
	 * @param pageable              pagination information; returns all if no pagination provided
	 * @return the paginated relationship links matching the specified criteria
	 */
	Page<? extends RelationshipLink> findByRelationshipModelNameAndSource(
		@NonNull String relationshipModelName,
		@NonNull String sourceRole,
		@NonNull DocumentReference sourceDocRef,
		Pageable pageable
	);

	/**
	 * Retrieves relationship links from the data store based on the specified relationship model name,
	 * source entity details, and target entity details, paginated according to the provided pageable.
	 *
	 * @param relationshipModelName the name of the relationship model; must not be `null`
	 * @param role1                 the name of the first role (source role); must not be `null`
	 * @param docRef1               the document reference of the first entity (source entity); must not be `null`
	 * @param role2                 the name of the second role (target role); must not be `null`
	 * @param docRef2               the document reference of the second entity (target entity); must not be `null`
	 * @param pageable              pagination information; returns all if no pagination provided
	 * @return the paginated relationship links matching the specified criteria
	 */
	Page<? extends RelationshipLink> findByRelationshipModelNameAndSourceAndTarget(
		@NonNull String relationshipModelName,
		@NonNull String role1,
		@NonNull DocumentReference docRef1,
		@NonNull String role2,
		@NonNull DocumentReference docRef2,
		Pageable pageable
	);

	/**
	 * Retrieves relationship links associated with the specified link document reference,
	 * paginated according to the provided pageable.
	 *
	 * @param docRef   the document reference of the link document; must not be `null`
	 * @param pageable pagination information; returns all if no pagination provided
	 * @return the paginated relationship links associated with the link document
	 */
	Page<? extends RelationshipLink> findByLinkDocument(
		@NonNull DocumentReference docRef,
		Pageable pageable
	);

	/**
	 * Retrieves terminating relationship links based on the specified relationship model name
	 * and terminating role name, paginated according to the provided pageable.
	 *
	 * @param relationshipModelName the name of the relationship model; must not be `null`
	 * @param terminatingRoleName   the name of the terminating role; must not be `null`
	 * @param pageable              pagination information
	 * @return the paginated terminating relationship links matching the specified criteria
	 */
	Page<? extends RelationshipLink> findTerminatingNodes(
		@NonNull String relationshipModelName,
		@NonNull String terminatingRoleName,
		Pageable pageable
	);

	/**
	 * Counts the number of relationship links associated with the specified relationship model name
	 * and roles.
	 *
	 * @param relationshipModelName the name of the relationship model; must not be `null`
	 * @param sourceRole            the source relationship role; must not be `null`
	 * @param targetRole            the target relationship role; must not be `null`
	 * @return the number of relationship links associated with the specified roles
	 */
	long countByRoles(
		@NonNull String relationshipModelName,
		@NonNull RelationshipRole sourceRole,
		@NonNull RelationshipRole targetRole
	);

	/**
	 * Counts the number of relationship links for a given role and document reference.
	 *
	 * @param relationshipModelName the name of the relationship model; must not be `null`
	 * @param role                  the name of the role; must not be `null`
	 * @param docRef                the document reference for the role; must not be `null`
	 * @return the number of relationship links matching the specified role and document reference
	 */
	long countByRole(
		@NonNull String relationshipModelName,
		@NonNull String role,
		@NonNull DocumentReference docRef
	);

	/**
	 * Counts the total number of relationship links for the given relationship model.
	 *
	 * @param relationshipModelName the name of the relationship model; must not be `null`
	 * @return the total number of relationship links for the specified model
	 */
	long countByRelationshipModel(@NonNull String relationshipModelName);

	/**
	 * Retrieves all relationship links that contain any of the specified document references
	 * in their roles, paginated according to the provided pageable.
	 *
	 * This method returns `Page<? extends RelationshipLink>` to avoid leaking internal entity
	 * types to callers.
	 *
	 * @param documentReferences the collection of document references to match against role
	 *                           document references; must not be `null`
	 * @param pageable           pagination information
	 * @return the paginated relationship links whose roles contain any of the specified document references
	 */
	Page<? extends RelationshipLink> findAllByRoleDocRef(@NonNull Collection<DocumentReference> documentReferences, Pageable pageable);

	/**
	 * Counts the number of relationship links where the link document's document reference
	 * is among the specified collection.
	 *
	 * @param documentReferences the collection of document references; must not be `null`
	 * @return the number of matching relationship links
	 */
	long countByLinkInDocumentDocRefs(@NonNull Collection<DocumentReference> documentReferences);

	/**
	 * Returns the single boundary link (topmost or bottommost) for the given relationship model,
	 * source role, and document reference, determined by `sort`. Returns empty if no matching
	 * link exists.
	 *
	 * The default implementation delegates to
	 * {@link #findByRelationshipModelNameAndSource(String, String, DocumentReference, Pageable)}
	 * requesting a single sorted element. Override it for a more efficient query.
	 *
	 * @param relationshipModelName the name of the relationship model; must not be `null`
	 * @param sourceRole            the name of the source role; must not be `null`
	 * @param sourceDocRef          the document reference of the source entity; must not be `null`
	 * @param sort                  the sort order used to determine which end of the ordering is
	 *                              the boundary
	 * @return an `Optional` containing the boundary relationship link, or empty if no matching
	 *         link exists
	 */
	default Optional<? extends RelationshipLink> findFirstByRelationshipModelNameAndSource(
		@NonNull String relationshipModelName,
		@NonNull String sourceRole,
		@NonNull DocumentReference sourceDocRef,
		Sort sort
	) {
		Pageable pageable = sort == null ? PageRequest.of(0, 1) : PageRequest.of(0, 1, sort);
		return findByRelationshipModelNameAndSource(relationshipModelName, sourceRole, sourceDocRef, pageable)
			.stream()
			.findFirst();
	}

	/**
	 * Returns the next value from the rank sequence used to assign a globally unique,
	 * monotonically increasing rank to relationship links.
	 *
	 * The default implementation throws `UnsupportedOperationException`; implementations that
	 * support rank-ordered relationship links must override it with a data-store specific
	 * sequence.
	 *
	 * @return the next rank sequence value
	 * @throws UnsupportedOperationException if the implementation does not provide a rank sequence
	 */
	default long nextRankSequenceValue() {
		throw new UnsupportedOperationException(
			"nextRankSequenceValue is not supported by " + getClass().getName()
		);
	}

	/**
	 * Reorders the roles with the given name and document reference within the specified
	 * relationship model, applying `reorderFunction` to compute the new order values.
	 *
	 * The default implementation throws `UnsupportedOperationException`; implementations that
	 * support ordered relationship links must override it.
	 *
	 * @param relationshipModelName the name of the relationship model; must not be `null`
	 * @param role                  the name of the role to reorder; must not be `null`
	 * @param roleDocRef            the document reference of the role to reorder; must not be `null`
	 * @param reorderFunction       a function that, given the number of roles to reorder, returns
	 *                              the list of new order values to assign, in the existing order;
	 *                              must not be `null`
	 * @return the number of roles that were reordered
	 * @throws UnsupportedOperationException if the implementation does not support reordering
	 */
	default int reorder(
		@NonNull String relationshipModelName,
		@NonNull String role,
		@NonNull DocumentReference roleDocRef,
		@NonNull LongFunction<List<String>> reorderFunction
	) {
		throw new UnsupportedOperationException(
			"reorder is not supported by " + getClass().getName()
		);
	}

	/**
	 * Returns the order value of the boundary role complementary to the given target role, for the
	 * specified relationship model and document reference. Returns empty if no complementary role
	 * exists.
	 *
	 * The default implementation throws `UnsupportedOperationException`; implementations that
	 * support ordered relationship links must override it.
	 *
	 * @param relationshipModelName the name of the relationship model; must not be `null`
	 * @param targetRole            the name of the target role; must not be `null`
	 * @param targetRoleDocRef      the document reference of the target role; must not be `null`
	 * @return an `Optional` containing the complementary boundary order value, or empty if none exists
	 * @throws UnsupportedOperationException if the implementation does not support role ordering
	 */
	default Optional<String> findComplementaryBoundaryOrder(
		@NonNull String relationshipModelName,
		@NonNull String targetRole,
		@NonNull DocumentReference targetRoleDocRef
	) {
		throw new UnsupportedOperationException(
			"findComplementaryBoundaryOrder is not supported by " + getClass().getName()
		);
	}

	/**
	 * Returns the `ROLE_ORDER` value for the named role in the link identified by `linkId`, scoped
	 * to the given relationship model and document reference. Returns empty if no matching role is
	 * found.
	 *
	 * The default implementation loads the link via {@link #findById(String)} and reads the order
	 * from its roles. Override it for a more efficient projection query.
	 *
	 * @param linkId   the ID of the relationship link; must not be `null`
	 * @param model    the name of the relationship model; must not be `null`
	 * @param roleName the name of the role; must not be `null`
	 * @param docRef   the document reference of the role; must not be `null`
	 * @return an `Optional` containing the role's order value, or empty if no matching role is found
	 */
	default Optional<String> findRoleOrder(
		@NonNull String linkId,
		@NonNull String model,
		@NonNull String roleName,
		@NonNull DocumentReference docRef
	) {
		return findById(linkId)
			.filter(link -> model.equals(link.getRelationshipModel()))
			.<RelationshipRole>map(link -> link.getRoles().get(roleName))
			.filter(role -> docRef.equals(role.getDocRef()))
			.map(RelationshipRole::getOrder);
	}

	/**
	 * Returns the smallest `ROLE_ORDER` value strictly greater than `orderValue` for the given
	 * relationship model, role name, and document reference. Returns empty if `orderValue` is
	 * already the last rank (that is, the predecessor is the final link in the role).
	 *
	 * The default implementation throws `UnsupportedOperationException`; implementations that
	 * support ordered relationship links must override it.
	 *
	 * @param model      the name of the relationship model; must not be `null`
	 * @param roleName   the name of the role; must not be `null`
	 * @param docRef     the document reference of the role; must not be `null`
	 * @param orderValue the order value to search after; must not be `null`
	 * @return an `Optional` containing the next order value after `orderValue`, or empty if
	 *         `orderValue` is already the last rank
	 * @throws UnsupportedOperationException if the implementation does not support role ordering
	 */
	default Optional<String> findRoleOrderAfter(
		@NonNull String model,
		@NonNull String roleName,
		@NonNull DocumentReference docRef,
		@NonNull String orderValue
	) {
		throw new UnsupportedOperationException(
			"findRoleOrderAfter is not supported by " + getClass().getName()
		);
	}

	/**
	 * Flushes pending changes to the data store immediately.
	 *
	 * This is a correctness requirement of a chunked, repeated-offset delete loop, not a
	 * performance optimisation. Such a loop re-queries at offset `0` on every iteration because
	 * the previous chunk's deletions shift what the offset would otherwise skip; the next query,
	 * and any re-entered counting guard, must therefore already see the previous chunk's deletes
	 * as applied. Relying on an automatic flush mode is not sufficient: an embedding project can
	 * configure a deferred flush mode that only flushes on commit, and an automatic flush would
	 * not apply at all if the chunk query were ever turned into a native query.
	 *
	 * The default implementation does nothing, so that a store needing no explicit flush - and any
	 * existing implementation of this interface - keeps working unchanged. An implementation whose
	 * writes are not visible to its own subsequent queries until flushed **must** override this:
	 * without it the delete cascade stops making progress and fails with
	 * `com.mgmtp.a12.dataservices.exception.IntegrityException`, rolling back the enclosing
	 * transaction, so the document that triggered the cascade is not deleted either.
	 */
	default void flush() {
		// No-op: the backing store makes prior writes visible to subsequent queries on its own.
	}

	/**
	 * Returns the ids of links that the store itself considers candidates for orphan repair: links
	 * referencing a document the store has no record of, either through one of their roles or
	 * through their own link document.
	 *
	 * The result is a *candidate* set, not a verdict. A store can only speak for the documents it
	 * knows about, while a document model may be served by a different
	 * {@link com.mgmtp.a12.dataservices.document.persistence.IDocumentRepository}. Callers must
	 * therefore re-check every returned id against all document repositories before deleting
	 * anything.
	 *
	 * The default implementation returns an empty list, which opts the store out of orphan repair
	 * entirely - the safe default, because a store that cannot identify its own orphans must not
	 * have rows deleted on its behalf.
	 *
	 * @param offset the number of candidates to skip; must not be negative
	 * @param limit  the maximum number of candidate ids to return; must be greater than zero
	 * @return the ids of the candidate links, in a stable order across calls; empty if there are none
	 */
	default List<String> findOrphanedLinkIdCandidates(int offset, int limit) {
		return List.of();
	}
}
