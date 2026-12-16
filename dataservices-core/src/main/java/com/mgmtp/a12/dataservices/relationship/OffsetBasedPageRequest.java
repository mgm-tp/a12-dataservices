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
package com.mgmtp.a12.dataservices.relationship;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import lombok.NonNull;

/**
 * `PageRequest` that accepts result `offset` as construction parameter.
 * The `pageNumber` is calculated from `offset` via `offset` / `pageSize`.
 */
public class OffsetBasedPageRequest extends PageRequest {

	private static final long NO_OFFSET = 0;

	public static final int DEFAULT_MAX_RESULTS = 100;

	private final long offset;

	protected OffsetBasedPageRequest(long offset, int size, Sort sort) {
		super((int) (offset / size), size, sort);
		if (offset < 0) {
			throw new IllegalArgumentException("Offset index must not be less than zero!");
		}
		this.offset = offset;
	}

	/**
	 * Creates a page request from a zero-based result offset.
	 *
	 * @param offset Zero-based offset into the result set; must be >= 0.
	 * @param limit Page size (maximum number of items per page); must be > 0.
	 * @param sort Sort definition to apply; use {@link Sort#unsorted()} for none.
	 * @return A new {@link OffsetBasedPageRequest} covering the given range.
	 */
	public static OffsetBasedPageRequest ofOffset(int offset, int limit, Sort sort) {
		return new OffsetBasedPageRequest(offset, limit, sort);
	}

	/**
	 * Creates a page request for the first page of results, with an explicit page size and no offset.
	 *
	 * @param limit Page size (maximum number of items per page); must be > 0.
	 * @param sort Sort definition to apply; use {@link Sort#unsorted()} for none.
	 * @return An {@link OffsetBasedPageRequest} with offset 0 and page size `limit`.
	 * @throws IllegalArgumentException if `limit` is not greater than zero.
	 */
	public static OffsetBasedPageRequest firstPage(int limit, Sort sort) {
		if (limit <= 0) {
			throw new IllegalArgumentException("Limit must be greater than zero!");
		}
		return new OffsetBasedPageRequest(NO_OFFSET, limit, sort);
	}

	/**
	 * Creates a page request that returns every matching result, with the given sorting.
	 *
	 * @param sort Sort definition to apply; must not be null.
	 * @return An {@link OffsetBasedPageRequest} with offset 0, page size `Integer.MAX_VALUE` and the given sort.
	 */
	public static OffsetBasedPageRequest withMaxPageSize(Sort sort) {
		return firstPage(Integer.MAX_VALUE, sort);
	}

	/**
	 * Creates an unsorted page request that returns every matching result.
	 *
	 * @return An {@link OffsetBasedPageRequest} with offset 0, page size `Integer.MAX_VALUE` and no sorting.
	 */
	public static OffsetBasedPageRequest withMaxPageSize() {
		return withMaxPageSize(Sort.unsorted());
	}

	@Override public int getPageNumber() {
		return (int) (offset / getPageSize());
	}

	@Override public long getOffset() {
		return offset;
	}

	@Override public boolean hasPrevious() {
		return offset > NO_OFFSET;
	}

	@Override public @NonNull OffsetBasedPageRequest next() {
		return new OffsetBasedPageRequest(offset + getPageSize(), getPageSize(), getSort());
	}

	@Override public @NonNull OffsetBasedPageRequest previous() {
		return hasPrevious() ? new OffsetBasedPageRequest(Math.max(NO_OFFSET, offset - getPageSize()), getPageSize(), getSort()) : this;
	}

	@Override public @NonNull OffsetBasedPageRequest first() {
		return new OffsetBasedPageRequest(0, getPageSize(), getSort());
	}

	@Override public @NonNull OffsetBasedPageRequest withPage(int pageNumber) {
		return new OffsetBasedPageRequest((long) pageNumber * getPageSize(), getPageSize(), getSort());
	}

	@Override public @NonNull OffsetBasedPageRequest withSort(@NonNull Sort sort) {
		return new OffsetBasedPageRequest(getOffset(), getPageSize(), sort);
	}

	@Override public @NonNull OffsetBasedPageRequest withSort(@NonNull Sort.Direction direction, String @NonNull ... properties) {
		return new OffsetBasedPageRequest(getOffset(), getPageSize(), Sort.by(direction, properties));
	}

	/**
	 * Creates a page request with no sorting, capped at `DEFAULT_MAX_RESULTS` (100) results.
	 *
	 * Despite the name, this does not return an unbounded result set - it still caps the page size
	 * at `DEFAULT_MAX_RESULTS`.
	 *
	 * @return An {@link OffsetBasedPageRequest} with offset 0 and page size `DEFAULT_MAX_RESULTS`.
	 * @deprecated Misleading name - this caps the page size at `DEFAULT_MAX_RESULTS` (100) rather than
	 * returning every result. Use {@link #firstPage(int, Sort)} with `DEFAULT_MAX_RESULTS` (e.g.
	 * `firstPage(100, Sort.unsorted())`) to keep this exact behaviour, or {@link #withMaxPageSize()} if
	 * "all rows" was the actual intent.
	 */
	@Deprecated(since = "39.2.0")
	public static OffsetBasedPageRequest unpaged() {
		return firstPage(DEFAULT_MAX_RESULTS, Sort.unsorted());
	}

	/**
	 * Creates a page request with the given sorting, capped at `DEFAULT_MAX_RESULTS` (100) results.
	 *
	 * Despite the name, this does not return an unbounded result set - it still caps the page size
	 * at `DEFAULT_MAX_RESULTS`.
	 *
	 * @param sort Sort definition to apply; must not be null.
	 * @return An {@link OffsetBasedPageRequest} with offset 0, page size `DEFAULT_MAX_RESULTS` and the given sort.
	 * @deprecated Misleading name - this caps the page size at `DEFAULT_MAX_RESULTS` (100) rather than
	 * returning every result. Use {@link #firstPage(int, Sort)} with `DEFAULT_MAX_RESULTS` (e.g.
	 * `firstPage(100, sort)`) to keep this exact behaviour, or {@link #withMaxPageSize(Sort)} if "all rows"
	 * was the actual intent.
	 */
	@Deprecated(since = "39.2.0")
	public static OffsetBasedPageRequest unpaged(Sort sort) {
		return firstPage(DEFAULT_MAX_RESULTS, sort);
	}
}

