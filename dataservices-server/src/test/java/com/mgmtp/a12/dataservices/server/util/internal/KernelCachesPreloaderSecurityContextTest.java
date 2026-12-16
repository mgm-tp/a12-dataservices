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
package com.mgmtp.a12.dataservices.server.util.internal;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.commons.lang3.RandomStringUtils;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.invocation.InvocationOnMock;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.mgmtp.a12.dataservices.TestHeader;
import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;
import com.mgmtp.a12.dataservices.initialization.events.DataServicesDocumentModelCachesPreloadedEvent;
import com.mgmtp.a12.dataservices.initialization.events.DataServicesInitializationFinishedEvent;
import com.mgmtp.a12.dataservices.model.document.IValidationCodeProvider;
import com.mgmtp.a12.dataservices.model.document.persistence.DocumentModelReadRepository;
import com.mgmtp.a12.dataservices.model.internal.IndexedModelFieldCache;
import com.mgmtp.a12.dataservices.model.internal.ModelIdsCache;
import com.mgmtp.a12.dataservices.server.AbstractDataServiceServerTest;
import com.mgmtp.a12.kernel.md.facade.DocumentModelServiceFactory;
import com.mgmtp.a12.kernel.md.model.a12internal.DocumentModel;
import com.mgmtp.a12.kernel.md.model.internal.wrapper.DocumentModelWrapper;
import com.mgmtp.a12.kernel.md.rt.api.IDocumentRtService;
import com.mgmtp.a12.uaa.authentication.backend.AuthenticatedUserLoader;
import com.mgmtp.a12.uaa.authentication.backend.BackendAuthenticationService;

import lombok.SneakyThrows;

import static com.mgmtp.a12.dataservices.model.ModelConstants.DOCUMENT_MODEL_TYPE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Reproduces the lost backend authentication during parallel kernel cache pre-loading.
 *
 * The pre-loader processes all document models in a parallel stream and opens a backend
 * authentication per model. `BackendAuthenticationService` writes the backend principal into
 * whatever `SecurityContext` instance is bound to the current thread and resets that very
 * instance to the previously found authentication when the model is done. Data Services runs
 * `SecurityContextHolder` with `MODE_INHERITABLETHREADLOCAL`, so a worker thread that is created
 * while its parent already has a context bound inherits the **same** `SecurityContext` object.
 * All tasks sharing that object then overwrite each other: the first task to finish resets the
 * authentication to `null` while the other tasks are still working with it, and the next
 * permission check of those tasks fails with a `NullPointerException`.
 *
 * The test binds a context on the submitting thread so that the worker threads inherit it,
 * which is the same situation that occurs on a production start when the pool grows while a
 * model is being pre-compiled.
 */
public class KernelCachesPreloaderSecurityContextTest extends AbstractDataServiceServerTest {

	/** Model whose pre-loading finishes first and therefore resets the authentication. */
	private static final String TRIGGER_MODEL_ID = "TriggerModel";

	/** Model whose pre-loading is still running when the trigger model resets the authentication. */
	private static final String VICTIM_MODEL_ID = "VictimModel";

	/** Upper bound the victim waits for its authentication to disappear before it continues. */
	private static final Duration MAX_WAIT_FOR_LOST_AUTHENTICATION = Duration.ofSeconds(2);

	private static final long CONCURRENCY_TIMEOUT_SECONDS = 10;

	@Mock private ApplicationEventPublisher eventPublisher;
	@Mock private IDocumentRtService rtService;
	@Mock private IValidationCodeProvider validationCodeProvider;
	@Mock private ModelIdsCache modelIdsCache;
	@Mock private DocumentModelReadRepository documentModelReadRepository;
	@Spy private DataServicesCoreProperties dataServicesCoreProperties = new DataServicesCoreProperties();
	@Mock private AuthenticatedUserLoader backendUserLoader;
	@Mock private IndexedModelFieldCache indexedModelFieldCache;
	@Mock private DocumentModelServiceFactory documentModelServiceFactory;
	@InjectMocks private BackendAuthenticationService backendAuthenticationService = spy(new BackendAuthenticationService(true));
	@InjectMocks private KernelCachesPreloader kernelCachesPreloader;

	private final Set<Integer> observedSecurityContexts = ConcurrentHashMap.newKeySet();
	private final AtomicReference<Authentication> authenticationSeenByVictim = new AtomicReference<>();
	private final AtomicBoolean modelsWerePreloadedConcurrently = new AtomicBoolean();

	private CyclicBarrier bothModelsStarted;

	@BeforeMethod
	public void setUp() {
		reset(rtService, validationCodeProvider, indexedModelFieldCache, documentModelServiceFactory, eventPublisher, modelIdsCache,
			documentModelReadRepository);

		observedSecurityContexts.clear();
		authenticationSeenByVictim.set(null);
		modelsWerePreloadedConcurrently.set(false);
		bothModelsStarted = new CyclicBarrier(2);

		SecurityContextHolder.setStrategyName(SecurityContextHolder.MODE_INHERITABLETHREADLOCAL);

		String username = RandomStringUtils.randomAlphabetic(10);
		dataServicesCoreProperties.getAuthorization().getBackendJob().getPrincipal().setUsername(username);
		dataServicesCoreProperties.getInitialization().getPreCompile().setEnabledForModels(List.of("*"));

		// The user is loaded after the previous authentication has been remembered and before the backend
		// principal is set, so both models reach this point with the same remembered authentication.
		when(backendUserLoader.loadUser(anyString())).thenAnswer(invocation -> {
			awaitSecondModel();
			return User.builder().username(username).password("").build();
		});
		doNothing().when(rtService).precompileDocumentModel(any());
		when(indexedModelFieldCache.getIndexedFields(any())).thenReturn(new HashSet<>());
		when(documentModelServiceFactory.createDocumentModelSearchService(any())).thenReturn(null);
		doAnswer(this::readAuthenticationLikeAuthorizationService).when(validationCodeProvider).getValidationCode(anyString(), any());
	}

	@AfterMethod
	public void resetSecurityContext() {
		SecurityContextHolder.clearContext();
		SecurityContextHolder.setStrategyName(SecurityContextHolder.MODE_THREADLOCAL);
	}

	@Test(description = "Should keep the backend authentication of every model when models are preloaded in parallel")
	public void shouldKeepBackendAuthenticationPerModelWhenModelsArePreloadedInParallel() throws Exception {
		DocumentModelWrapper victim = createDocumentModelWrapper(VICTIM_MODEL_ID);
		DocumentModelWrapper trigger = createDocumentModelWrapper(TRIGGER_MODEL_ID);

		when(modelIdsCache.idsByType(DOCUMENT_MODEL_TYPE)).thenReturn(Set.of(VICTIM_MODEL_ID, TRIGGER_MODEL_ID));
		when(documentModelReadRepository.readModel(VICTIM_MODEL_ID)).thenReturn(victim);
		when(documentModelReadRepository.readModel(TRIGGER_MODEL_ID)).thenReturn(trigger);

		// Given: the thread that starts the pre-loading already has a security context bound, so the worker
		// threads created for the parallel stream inherit that very instance
		SecurityContextHolder.setContext(SecurityContextHolder.createEmptyContext());

		// When
		ForkJoinPool preloadingPool = new ForkJoinPool(2);
		try {
			preloadingPool
				.submit(() -> kernelCachesPreloader.listenOnServicesInitializationFinished(new DataServicesInitializationFinishedEvent()))
				.get(CONCURRENCY_TIMEOUT_SECONDS * 2, TimeUnit.SECONDS);
		} finally {
			preloadingPool.shutdownNow();
		}

		// Then
		assertThat(modelsWerePreloadedConcurrently.get())
			.describedAs("test setup: both models must be pre-loaded by two different threads")
			.isTrue();
		assertThat(authenticationSeenByVictim.get())
			.describedAs("backend authentication of model %s was reset by the concurrently finishing model %s", VICTIM_MODEL_ID,
				TRIGGER_MODEL_ID)
			.isNotNull();
		assertThat(observedSecurityContexts)
			.describedAs("every model must be pre-loaded with its own SecurityContext instance")
			.hasSize(2);
		verify(eventPublisher, times(1)).publishEvent(any(DataServicesDocumentModelCachesPreloadedEvent.class));
	}

	/**
	 * Mimics `com.mgmtp.a12.uaa.authorization.AuthorizationService.createNewExecutionEnvironment`, which reads the
	 * authentication from the `SecurityContextHolder` and dereferences it without a null check.
	 */
	private String readAuthenticationLikeAuthorizationService(InvocationOnMock invocation) {
		observedSecurityContexts.add(System.identityHashCode(SecurityContextHolder.getContext()));

		String documentModelId = invocation.getArgument(0);
		if (VICTIM_MODEL_ID.equals(documentModelId)) {
			awaitLostAuthentication();
			Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
			authenticationSeenByVictim.set(authentication);
			authentication.getPrincipal();
		}
		return "";
	}

	/**
	 * Blocks until the other model is pre-loaded too, which proves that both models run on different threads.
	 */
	@SneakyThrows
	private void awaitSecondModel() {
		bothModelsStarted.await(CONCURRENCY_TIMEOUT_SECONDS, TimeUnit.SECONDS);
		modelsWerePreloadedConcurrently.set(true);
	}

	/**
	 * Waits until the backend authentication of the current thread is gone, which happens as soon as another
	 * model that shares the same `SecurityContext` instance has been pre-loaded. Returns after
	 * `MAX_WAIT_FOR_LOST_AUTHENTICATION` when the authentication survives, which is the expected behaviour.
	 */
	@SneakyThrows
	private void awaitLostAuthentication() {
		long deadline = System.nanoTime() + MAX_WAIT_FOR_LOST_AUTHENTICATION.toNanos();
		while (System.nanoTime() < deadline && SecurityContextHolder.getContext().getAuthentication() != null) {
			Thread.sleep(10);
		}
	}

	private DocumentModelWrapper createDocumentModelWrapper(String documentModelId) {
		TestHeader header = new TestHeader();
		header.setId(documentModelId);
		header.setModelType(DOCUMENT_MODEL_TYPE);
		header.setAnnotations(new ArrayList<>());

		DocumentModel model = new DocumentModel();
		model.setHeader(header);
		return new DocumentModelWrapper(model);
	}
}
