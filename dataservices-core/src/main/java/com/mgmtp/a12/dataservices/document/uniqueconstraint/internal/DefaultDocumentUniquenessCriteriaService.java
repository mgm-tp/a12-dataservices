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
package com.mgmtp.a12.dataservices.document.uniqueconstraint.internal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SequencedCollection;
import java.util.stream.Collectors;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.mgmtp.a12.dataservices.document.DocumentReference;
import com.mgmtp.a12.dataservices.document.internal.entity.DocumentUniqueConstraintEntity;
import com.mgmtp.a12.dataservices.document.persistence.internal.DocumentUniqueConstraintJpaRepository;
import com.mgmtp.a12.dataservices.document.uniqueconstraint.DocumentUniquenessCriteriaService;
import com.mgmtp.a12.dataservices.document.uniqueconstraint.ResolvedUniqueConstraint;
import com.mgmtp.a12.dataservices.exception.UniqueConstraintViolationException;
import com.mgmtp.a12.dataservices.uniqueconstraint.CheckUniquenessResult;
import com.mgmtp.a12.kernel.md.document.apiV2.immutable.DocumentV2;

import jakarta.annotation.Nullable;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Manages the lifecycle of unique constraint tracking entries for documents.
 *
 * Handles validation, insertion, update, and deletion of rows in the
 * `DOCUMENT_UNIQUE_CONSTRAINT` table. The database unique index on
 * `(model_name, constraint_name, field_values_hash)` provides atomic
 * race-condition-safe enforcement.
 *
 * Acts as the built-in, lowest-precedence {@link DocumentUniquenessCriteriaService}: it claims every Document
 * Model, so it remains the fallback for every model that no other implementation claims.
 */
@Slf4j
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
@RequiredArgsConstructor
public class DefaultDocumentUniquenessCriteriaService implements DocumentUniquenessCriteriaService {

	private static final String SHA_256 = "SHA-256";

	private final DocumentUniqueConstraintJpaRepository documentUniqueConstraintJpaRepository;
	private final UniqueConstraintResolver uniqueConstraintResolver;

	/**
	 * Inserts unique constraint tracking entries for the given document.
	 *
	 * Resolves the Document Unique Constraints of the document's model itself before delegating.
	 *
	 * @param document the document to insert tracking entries for.
	 * @param docRef the document reference, obtained from `DataServicesDocument`.
	 * @param locale the locale used to resolve the constraint's localized error message.
	 * @throws UniqueConstraintViolationException if a concurrent insert causes a duplicate.
	 * @deprecated since 39.2.0, replaced by {@link #insert(DocumentV2, DocumentReference, List, Locale)}.
	 */
	@Deprecated(since = "39.2.0")
	public void insert(DocumentV2 document, DocumentReference docRef, Locale locale) {
		insert(document, docRef, uniqueConstraintResolver.resolve(document.getDocumentModelId()), locale);
	}

	/**
	 * Updates unique constraint tracking entries for a modified document.
	 *
	 * Resolves the Document Unique Constraints of the document's model itself before delegating.
	 *
	 * @param document the updated document.
	 * @param docRef the document reference, obtained from `DataServicesDocument`.
	 * @param locale the locale used to resolve the constraint's localized error message.
	 * @throws UniqueConstraintViolationException if any new field value combination already exists.
	 * @deprecated since 39.2.0, replaced by {@link #update(DocumentV2, DocumentReference, List, Locale)}.
	 */
	@Deprecated(since = "39.2.0")
	public void update(DocumentV2 document, DocumentReference docRef, Locale locale) {
		update(document, docRef, uniqueConstraintResolver.resolve(document.getDocumentModelId()), locale);
	}

	/**
	 * Always returns `true`: the built-in fallback claims every Document Model.
	 *
	 * @param documentModelName the name of the Document Model.
	 * @return always `true`.
	 */
	@Override
	public boolean supports(@NonNull String documentModelName) {
		return true;
	}

	/**
	 * Inserts unique constraint tracking entries for the given document, using already-resolved constraints.
	 *
	 * Must be called within an active transaction after document persistence.
	 * Relies on the database unique index for atomic race-condition-safe enforcement.
	 * Does nothing if `constraints` is empty.
	 *
	 * @param document the document that is being created.
	 * @param docRef the Document Reference of that document.
	 * @param constraints the resolved Document Unique Constraints of the document's model, in declaration order.
	 * @param locale the locale used to resolve the localized error message of a violated constraint; may be `null`.
	 */
	@Override
	public void insert(@NonNull DocumentV2 document, @NonNull DocumentReference docRef,
		@NonNull List<ResolvedUniqueConstraint> constraints, @Nullable Locale locale) {
		if (constraints.isEmpty()) {
			return;
		}
		for (ResolvedUniqueConstraint constraint : constraints) {
			String hash = computeHash(document, constraint.fieldFullNames());
			try {
				documentUniqueConstraintJpaRepository.saveAndFlush(new DocumentUniqueConstraintEntity(
					null, constraint.topmostModelName(), constraint.constraintName(), hash, docRef));
			} catch (DataIntegrityViolationException e) {
				throwViolation(constraint, locale);
			}
		}
	}

	/**
	 * Updates unique constraint tracking entries for a modified document, using already-resolved constraints.
	 *
	 * Compares new field value hashes against existing tracking entries for the given `docRef`.
	 * If all hashes are unchanged the method is a no-op. If any hash differs, existing entries
	 * are deleted and new ones are inserted.
	 * Does nothing if `constraints` is empty.
	 *
	 * @param document the updated document.
	 * @param docRef the Document Reference of that document.
	 * @param constraints the resolved Document Unique Constraints of the document's model, in declaration order.
	 * @param locale the locale used to resolve the localized error message of a violated constraint; may be `null`.
	 */
	@Override
	public void update(@NonNull DocumentV2 document, @NonNull DocumentReference docRef,
		@NonNull List<ResolvedUniqueConstraint> constraints, @Nullable Locale locale) {
		if (constraints.isEmpty()) {
			return;
		}

		Map<String, String> existingHashes = documentUniqueConstraintJpaRepository.findByDocumentReference(docRef).stream()
			.collect(Collectors.toMap(
				DocumentUniqueConstraintEntity::getConstraintName,
				DocumentUniqueConstraintEntity::getFieldValuesHash));

		Map<String, String> newHashes = new LinkedHashMap<>(constraints.size());
		for (ResolvedUniqueConstraint constraint : constraints) {
			newHashes.put(constraint.constraintName(), computeHash(document, constraint.fieldFullNames()));
		}

		if (existingHashes.equals(newHashes)) {
			return;
		}

		documentUniqueConstraintJpaRepository.deleteByDocumentReference(docRef);
		documentUniqueConstraintJpaRepository.flush();
		insert(document, docRef, constraints, locale);
	}

	/**
	 * Reports every constraint the given document would violate, using already-resolved constraints, without
	 * changing any state.
	 *
	 * @param document the document whose field values are checked.
	 * @param docRef the Document Reference of the document being updated; `null` for a new document.
	 * @param constraints the resolved Document Unique Constraints of the document's model, in declaration order.
	 * @return the Uniqueness Violations; empty when every constraint is satisfied.
	 */
	@Override
	public @NonNull List<CheckUniquenessResult> checkAllConstraints(@NonNull DocumentV2 document,
		@Nullable DocumentReference docRef, @NonNull List<ResolvedUniqueConstraint> constraints) {
		if (constraints.isEmpty()) {
			return List.of();
		}

		Map<String, String> hashes = new LinkedHashMap<>(constraints.size());
		for (ResolvedUniqueConstraint constraint : constraints) {
			hashes.put(constraint.constraintName(), computeHash(document, constraint.fieldFullNames()));
		}
		Map<ConstraintKey, DocumentReference> conflicts = findConflicts(constraints, hashes, docRef);

		List<CheckUniquenessResult> violations = new ArrayList<>();
		for (ResolvedUniqueConstraint constraint : constraints) {
			DocumentReference conflicting = conflicts.get(
				new ConstraintKey(constraint.topmostModelName(), constraint.constraintName(), hashes.get(constraint.constraintName())));
			if (conflicting != null) {
				violations.add(constraint.toViolation(conflicting));
			}
		}
		return Collections.unmodifiableList(violations);
	}

	/**
	 * Removes all unique constraint tracking entries for the given document reference.
	 *
	 * @param docRef the document reference whose entries should be removed.
	 */
	@Override
	public void deleteByDocRef(@NonNull DocumentReference docRef) {
		documentUniqueConstraintJpaRepository.deleteByDocumentReference(docRef);
	}

	/**
	 * Deletes the rows that have `topmostModelName` in `model_name` from the `DOCUMENT_UNIQUE_CONSTRAINT` table.
	 *
	 * @param topmostModelName the name of the topmost Document Model of the constraints.
	 */
	@Override
	@Transactional
	public void deleteByModel(@NonNull String topmostModelName) {
		int deleted = documentUniqueConstraintJpaRepository.deleteByModelName(topmostModelName);
		log.info("Deleted [{}] unique constraint tracking entries for model [{}]", deleted, topmostModelName);
	}

	/**
	 * Deletes the rows that have `topmostModelName` in `model_name` and one of `constraintNames` in
	 * `constraint_name` from the `DOCUMENT_UNIQUE_CONSTRAINT` table.
	 *
	 * @param topmostModelName the name of the topmost Document Model of the constraints.
	 * @param constraintNames the names of the constraints.
	 */
	@Override
	@Transactional
	public void deleteByModelAndConstraintNames(@NonNull String topmostModelName, @NonNull List<String> constraintNames) {
		if (constraintNames.isEmpty()) {
			return;
		}
		int deleted = documentUniqueConstraintJpaRepository.deleteByModelNameAndConstraintNameIn(topmostModelName, constraintNames);
		log.info("Deleted [{}] unique constraint tracking entries for constraints {} of model [{}]",
			deleted, constraintNames, topmostModelName);
	}

	/**
	 * Checks all uniqueness constraints defined in the model against the field values extracted
	 * from the given document.
	 *
	 * Resolves the Document Unique Constraints of the model itself before delegating.
	 *
	 * @param modelName  the Document Model name.
	 * @param document   the document whose field values will be checked.
	 * @param docRef     the document reference of the document being updated; `null` for new
	 *                   documents.
	 * @return list of violated constraints; empty when all constraints are satisfied.
	 * @deprecated since 39.2.0, replaced by {@link #checkAllConstraints(DocumentV2, DocumentReference, List)}.
	 */
	@Deprecated(since = "39.2.0")
	public List<CheckUniquenessResult> checkAllConstraints(String modelName, DocumentV2 document,
		@Nullable DocumentReference docRef) {
		return checkAllConstraints(document, docRef, uniqueConstraintResolver.resolve(modelName));
	}

	/**
	 * Looks up conflicting entries for all constraints in a single query.
	 *
	 * The `IN` lists over-match across constraints, so results are re-keyed by the exact
	 * `(modelName, constraintName, hash)` triple. Entries belonging to `docRef` are excluded.
	 */
	private Map<ConstraintKey, DocumentReference> findConflicts(List<ResolvedUniqueConstraint> constraints,
		Map<String, String> hashes, @Nullable DocumentReference docRef) {
		LinkedHashSet<String> topmostModelNames = constraints.stream()
			.map(ResolvedUniqueConstraint::topmostModelName)
			.collect(Collectors.toCollection(LinkedHashSet::new));
		return documentUniqueConstraintJpaRepository
			.findByModelNameInAndConstraintNameInAndFieldValuesHashIn(
				topmostModelNames, hashes.keySet(), new LinkedHashSet<>(hashes.values()))
			.stream()
			.filter(entity -> !entity.getDocumentReference().equals(docRef))
			.collect(Collectors.toMap(
				entity -> new ConstraintKey(entity.getModelName(), entity.getConstraintName(), entity.getFieldValuesHash()),
				DocumentUniqueConstraintEntity::getDocumentReference,
				(first, second) -> first));
	}

	private record ConstraintKey(String modelName, String constraintName, String fieldValuesHash) {
	}

	public String computeHash(DocumentV2 document, SequencedCollection<String> fieldPaths) {
		String concatenated = fieldPaths.stream()
			.map(path -> encodeValue(extractFieldValue(document, path)))
			.collect(Collectors.joining());
		return sha256hex(concatenated);
	}

	/**
	 * Encodes a single field value using length-prefix encoding to prevent hash collisions
	 * when field values contain the separator character.
	 *
	 * Null is encoded as `"N:"`; non-null values as `"{len`:{value}"` where
	 * `len` is {@link String#length()}. This makes field boundaries unambiguous:
	 * `["a|b", "c"]` and `["a", "b|c"]` produce distinct encoded strings.
	 */
	private String encodeValue(String value) {
		if (value == null) {
			return "N:";
		}
		return value.length() + ":" + value;
	}

	private String extractFieldValue(DocumentV2 document, String fieldPath) {
		Object value = document.fieldValue(fieldPath);
		return value != null ? value.toString() : null;
	}

	private String sha256hex(String input) {
		MessageDigest digest = DIGEST_LOCAL.get();
		digest.reset();
		byte[] hashBytes = digest.digest(input.getBytes(StandardCharsets.UTF_8));
		return HexFormat.of().formatHex(hashBytes);
	}

	private static final ThreadLocal<MessageDigest> DIGEST_LOCAL =
		ThreadLocal.withInitial(() -> {
			try {
				return MessageDigest.getInstance(SHA_256);
			}
			catch (NoSuchAlgorithmException e) {
				throw new IllegalStateException(SHA_256 + " algorithm not available", e);
			}
		});

	private void throwViolation(ResolvedUniqueConstraint constraint, @Nullable Locale locale) {
		String localizedMessage = constraint.localizedErrorMessage(locale,
			"Unique constraint '%s' violated for model '%s'".formatted(constraint.constraintName(), constraint.topmostModelName()));
		log.warn("Unique constraint '{}' violated for model '{}' on fields {}",
			constraint.constraintName(), constraint.topmostModelName(), constraint.fieldFullNames());
		throw new UniqueConstraintViolationException(constraint.constraintName(), constraint.topmostModelName(), localizedMessage);
	}
}
