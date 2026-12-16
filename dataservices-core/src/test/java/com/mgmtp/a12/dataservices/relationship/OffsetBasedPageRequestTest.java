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

import org.springframework.data.domain.Sort;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/**
 * Verifies the `OffsetBasedPageRequest` factory methods, in particular that the deprecated
 * `unpaged()` / `unpaged(Sort)` methods keep their historic 100-row cap and that `firstPage(int, Sort)`
 * is a behaviour-identical replacement for them.
 */
public class OffsetBasedPageRequestTest {

	private static final int PAGE_SIZE = 10;

	private static final Sort SORT = Sort.by(Sort.Direction.ASC, "id");

	/**
	 * Verifies that `firstPage(limit, sort)` produces a page request with the given limit as page
	 * size, offset zero and the given sort preserved.
	 */
	@Test(description = "Should set page size to the given limit, offset to zero and preserve the sort when creating a first page")
	public void shouldHonourLimitWhenCreatingFirstPage() {
		// Given
		Sort sort = Sort.by("someProperty");

		// When
		OffsetBasedPageRequest pageRequest = OffsetBasedPageRequest.firstPage(42, sort);

		// Then
		Assert.assertEquals(pageRequest.getPageSize(), 42);
		Assert.assertEquals(pageRequest.getOffset(), 0L);
		Assert.assertEquals(pageRequest.getSort(), sort);
	}

	/**
	 * Verifies that both `withMaxPageSize()` and `withMaxPageSize(Sort)` request `Integer.MAX_VALUE`
	 * results at offset zero.
	 */
	@Test(description = "Should request Integer.MAX_VALUE results at offset zero for both withMaxPageSize variants")
	public void shouldNotCapResultsWhenRequestIsUnlimited() {
		// Given
		Sort sort = Sort.by("someProperty");

		// When
		OffsetBasedPageRequest unlimitedSorted = OffsetBasedPageRequest.withMaxPageSize(sort);
		OffsetBasedPageRequest unlimitedUnsorted = OffsetBasedPageRequest.withMaxPageSize();

		// Then
		Assert.assertEquals(unlimitedSorted.getPageSize(), Integer.MAX_VALUE);
		Assert.assertEquals(unlimitedSorted.getOffset(), 0L);
		Assert.assertEquals(unlimitedSorted.getSort(), sort);

		Assert.assertEquals(unlimitedUnsorted.getPageSize(), Integer.MAX_VALUE);
		Assert.assertEquals(unlimitedUnsorted.getOffset(), 0L);
	}

	/**
	 * Pinning test: confirms that the deprecated `unpaged()` / `unpaged(Sort)` methods still cap
	 * their page size at `OffsetBasedPageRequest#DEFAULT_MAX_RESULTS`. This test exists to fail
	 * loudly if the deprecated methods are ever redirected to an unbounded page size.
	 */
	@Test(description = "Should keep the default 100-row cap on both deprecated unpaged variants")
	public void shouldStillCapAtDefaultMaxResultsWhenUnpagedIsUsed() {
		// Given / When
		OffsetBasedPageRequest unsorted = OffsetBasedPageRequest.unpaged();
		OffsetBasedPageRequest sorted = OffsetBasedPageRequest.unpaged(Sort.by("someProperty"));

		// Then
		Assert.assertEquals(unsorted.getPageSize(), OffsetBasedPageRequest.DEFAULT_MAX_RESULTS);
		Assert.assertEquals(unsorted.getOffset(), 0L);
		Assert.assertEquals(sorted.getPageSize(), OffsetBasedPageRequest.DEFAULT_MAX_RESULTS);
		Assert.assertEquals(sorted.getOffset(), 0L);
	}

	/**
	 * Verifies that `firstPage(DEFAULT_MAX_RESULTS, sort)` is offset-, size- and sort-equivalent to
	 * `unpaged(sort)`, confirming it is a drop-in, behaviour-identical replacement.
	 */
	@Test(description = "Should produce an offset-, size- and sort-equivalent request when firstPage(100, sort) replaces unpaged(sort)")
	public void shouldProduceEqualRequestWhenFirstPageReplacesUnpaged() {
		// Given
		Sort sort = Sort.by("someProperty");

		// When
		OffsetBasedPageRequest viaFirstPage = OffsetBasedPageRequest.firstPage(OffsetBasedPageRequest.DEFAULT_MAX_RESULTS, sort);
		OffsetBasedPageRequest viaUnpaged = OffsetBasedPageRequest.unpaged(sort);

		// Then
		Assert.assertEquals(viaFirstPage.getOffset(), viaUnpaged.getOffset());
		Assert.assertEquals(viaFirstPage.getPageSize(), viaUnpaged.getPageSize());
		Assert.assertEquals(viaFirstPage.getSort(), viaUnpaged.getSort());
	}


	@DataProvider(name = "hasPreviousOffsets")
	public Object[][] hasPreviousOffsets() {
		// offset, expected hasPrevious
		return new Object[][] {
				{ 0, false },
				{ 4, true },
				{ PAGE_SIZE, true },
				{ 25, true },
		};
	}

	@DataProvider(name = "previousOffsets")
	public Object[][] previousOffsets() {
		// offset, expected offset of previous()
		return new Object[][] {
				{ 0, 0L },
				{ 4, 0L },
				{ PAGE_SIZE, 0L },
				{ 25, 15L },
		};
	}

	@Test(dataProvider = "hasPreviousOffsets", description = "Should report a previous page if and only if the offset is greater than zero")
	public void shouldReportPreviousOnlyWhenOffsetIsGreaterThanZero(int offset, boolean expectedHasPrevious) {
		// Given
		OffsetBasedPageRequest request = OffsetBasedPageRequest.ofOffset(offset, PAGE_SIZE, SORT);

		// When
		boolean hasPrevious = request.hasPrevious();

		// Then
		Assert.assertEquals(hasPrevious, expectedHasPrevious);
	}

	@Test(dataProvider = "previousOffsets", description = "Should step back by one page size without passing zero")
	public void shouldStepBackByOnePageSizeWhenPreviousPageExists(int offset, long expectedPreviousOffset) {
		// Given
		OffsetBasedPageRequest request = OffsetBasedPageRequest.ofOffset(offset, PAGE_SIZE, SORT);

		// When
		OffsetBasedPageRequest previous = request.previous();

		// Then
		Assert.assertEquals(previous.getOffset(), expectedPreviousOffset);
		Assert.assertTrue(previous.getOffset() >= 0, "previous() must never produce a negative offset");
		Assert.assertEquals(previous.getPageSize(), PAGE_SIZE);
		Assert.assertEquals(previous.getSort(), SORT);
	}

	@Test(description = "Should return the same request when the offset is already zero")
	public void shouldReturnSameRequestWhenOffsetIsZero() {
		// Given
		OffsetBasedPageRequest request = OffsetBasedPageRequest.ofOffset(0, PAGE_SIZE, SORT);

		// When
		OffsetBasedPageRequest previous = request.previous();

		// Then
		Assert.assertSame(previous, request);
	}

	@Test(description = "Should walk back to the first page without throwing")
	public void shouldWalkBackToFirstPageWhenPagingBackwards() {
		// Given
		OffsetBasedPageRequest request = OffsetBasedPageRequest.ofOffset(25, PAGE_SIZE, SORT);

		// When
		while (request.hasPrevious()) {
			request = request.previous();
		}

		// Then
		Assert.assertEquals(request.getOffset(), 0L);
		Assert.assertEquals(request.getPageNumber(), 0);
	}
}
