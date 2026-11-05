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
package com.mgmtp.a12.examples.operation;

import java.util.Optional;

import org.springframework.stereotype.Component;

import com.googlecode.jsonrpc4j.JsonRpcParam;
import com.mgmtp.a12.dataservices.rpc.RemoteOperation;
import com.mgmtp.a12.examples.extra.ExtraEntity;
import com.mgmtp.a12.examples.extra.ExtraEntityRepository;

import lombok.extern.slf4j.Slf4j;

/**
 * Demonstrates a custom operation reachable on the non-transactional JSON-RPC endpoint (`POST {contextPath}/v2/non-transactional-rpc`),
 * see `Non-Transactional JSON-RPC Endpoint` in `rpc_processing.adoc`.
 *
 * `@Transactional` remains available to operation code on this endpoint; only the single outer transaction wrapping the whole
 * request is absent. Each call below opens and commits its own independent transaction. `{@link ExtraEntityRepository}`, a
 * Spring Data JPA repository, is used here specifically because its `@Transactional` methods live on a proxy bean the operation
 * calls into, rather than on the operation itself: a `@Transactional` method called via self-invocation (`this.someMethod()`)
 * is not intercepted by Spring's AOP proxy and would silently run without a transaction.
 */
@Slf4j @Component
@RemoteOperation(name = "NON_TRANSACTIONAL_EXAMPLE") public class ExampleNonTransactionalOperation {

	private final ExtraEntityRepository extraEntityRepository;

	public ExampleNonTransactionalOperation(ExtraEntityRepository extraEntityRepository) {
		this.extraEntityRepository = extraEntityRepository;
	}

	/**
	 * @param id the identifier of the record to read before, and write after, the simulated third-party call; never null.
	 * @param text the value to persist for `id`; never null.
	 * @return the previous value stored for `id`, or `+"none"+` if there was none.
	 */
	public String rpc(@JsonRpcParam("id") String id, @JsonRpcParam("text") String text) {
		// Step 1: short read-only transaction, committed and its connection released before this method continues.
		Optional<ExtraEntity> existing = extraEntityRepository.findById(id);

		// Step 2: simulate a long-running, non-transactional call to a third-party API. No JDBC connection is held
		// during this step, unlike on the transactional `/v2/rpc` endpoint, where the connection acquired for the
		// request would remain checked out from the pool for the entire duration of this call.
		simulateThirdPartyApiCall();

		// Step 3: short write transaction, independent of the read above; it commits on its own regardless of
		// whether a later operation in the same batch fails, since there is no outer transaction to roll back.
		extraEntityRepository.save(ExtraEntity.builder().id(id).text(text).build());

		return existing.map(ExtraEntity::getText).orElse("none");
	}

	private void simulateThirdPartyApiCall() {
		try {
			Thread.sleep(50);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
