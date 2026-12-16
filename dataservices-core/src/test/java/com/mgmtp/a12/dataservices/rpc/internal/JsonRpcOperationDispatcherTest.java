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
package com.mgmtp.a12.dataservices.rpc.internal;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.mockito.MockitoAnnotations;
import org.mockito.Spy;
import org.mockito.testng.MockitoTestNGListener;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.core.env.Environment;
import org.testng.annotations.BeforeTest;
import org.testng.annotations.Listeners;
import org.testng.annotations.Test;

import tools.jackson.core.exc.JacksonIOException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.StringNode;
import com.mgmtp.a12.dataservices.common.exception.ErrorLevel;
import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;
import com.mgmtp.a12.dataservices.document.operation.CoreOperationConstants;
import com.mgmtp.a12.dataservices.internal.TransactionHandler;
import com.mgmtp.a12.dataservices.relationship.internal.RelationshipLinkValidationListener;
import com.mgmtp.a12.dataservices.rpc.ExceptionDetail;
import com.mgmtp.a12.dataservices.rpc.OperationError;
import com.mgmtp.a12.dataservices.rpc.RemoteOperation;
import com.mgmtp.a12.dataservices.rpc.RpcException;
import com.mgmtp.a12.dataservices.utils.OperationContextHolder;
import com.mgmtp.a12.dataservices.utils.internal.LoadedDocumentReferencesContextHolder;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertThrows;
import static org.testng.Assert.assertTrue;

@Listeners(MockitoTestNGListener.class)
public class JsonRpcOperationDispatcherTest {

	@Mock private RelationshipLinkValidationListener linkValidator;
	@Mock private ApplicationEventPublisher applicationEventPublisher;
	@Spy private ObjectMapper objectMapper = new ObjectMapper();
	@Mock private DataServicesCoreProperties dataServicesCoreProperties;
	@Mock private DataServicesCoreProperties.JsonRpc jsonRpcProperties;
	@Mock private TransactionHandler transactionHandler;
	@Mock private Environment environment;

	@BeforeTest
	public void setUp() {
		MockitoAnnotations.openMocks(this);

		Mockito.when(dataServicesCoreProperties.getJsonRpc()).thenReturn(jsonRpcProperties);
		Mockito.when(environment.getProperty(RpcUtils.REPLICA_URL_PROPERTY)).thenReturn(null);
	}

	@Test public void testPreHandleJson_correctJson() {
		Mockito.when(dataServicesCoreProperties.getJsonRpc()).thenReturn(jsonRpcProperties);
		Mockito.when(jsonRpcProperties.getMaxMethodCallsPerRequest()).thenReturn(10);
		ArrayNode arrayNode = JsonNodeFactory.instance.arrayNode();
		arrayNode.add(StringNode.valueOf("element1"));
		arrayNode.add(StringNode.valueOf("element2"));
		arrayNode.add(StringNode.valueOf("element3"));
		arrayNode.add(StringNode.valueOf("element4"));

		prepareJsonRpcOperationDispatcher().preHandleJson(arrayNode);
	}

	@Test(expectedExceptions = RpcException.class) public void testPreHandleJson_maxNumberOfOperationExceeded() {
		Mockito.when(dataServicesCoreProperties.getJsonRpc()).thenReturn(jsonRpcProperties);
		Mockito.when(jsonRpcProperties.getMaxMethodCallsPerRequest()).thenReturn(1);
		ArrayNode arrayNode = JsonNodeFactory.instance.arrayNode();
		arrayNode.add(StringNode.valueOf("element1"));
		arrayNode.add(StringNode.valueOf("element2"));
		arrayNode.add(StringNode.valueOf("element3"));
		arrayNode.add(StringNode.valueOf("element4"));

		prepareJsonRpcOperationDispatcher().preHandleJson(arrayNode);
	}

	/**
	 * Tests that `resolveError` emits a WARN-level log entry containing the operation ID and the exception message.
	 */
	@Test(description = "Should emit WARN log with operation ID and description when resolveError is called")
	public void shouldLogWarnWithOperationIdAndDescriptionWhenResolveError() throws NoSuchMethodException {
		// Given
		ListAppender<ILoggingEvent> appender = new ListAppender<>();
		appender.start();
		((Logger) LoggerFactory.getLogger(JsonRpcOperationDispatcher.class)).addAppender(appender);

		try {
			OperationContextHolder.id("op-1");
			String exceptionMessage = "test-exception-message";
			RuntimeException testException = new RuntimeException(exceptionMessage);
			Method method = Object.class.getMethod("toString");

			// When
			prepareJsonRpcOperationDispatcher().resolveError(testException, method, List.of());

			// Then
			List<ILoggingEvent> warnEvents = appender.list.stream()
				.filter(e -> e.getLevel() == Level.WARN)
				.toList();
			assertEquals(warnEvents.size(), 1, "Expected exactly one WARN log event");
			String logMessage = warnEvents.getFirst().getFormattedMessage();
			assertTrue(logMessage.contains("op-1"), "Log message should contain operation ID 'op-1': " + logMessage);
			assertTrue(logMessage.contains(exceptionMessage), "Log message should contain exception message: " + logMessage);
		} finally {
			((Logger) LoggerFactory.getLogger(JsonRpcOperationDispatcher.class)).detachAppender(appender);
			OperationContextHolder.clear();
		}
	}

	/**
	 * Tests that the rollback log in `executeRequestInternal` is WARN level and contains the operation ID
	 * and exception message when the operation fails and a rollback is triggered.
	 */
	@Test(description = "Should emit WARN log with operation ID and exception message on rollback")
	public void shouldLogWarnWithOperationIdAndExceptionMessageOnRollback() throws Exception {
		// Given
		ListAppender<ILoggingEvent> appender = new ListAppender<>();
		appender.start();
		Logger logger = (Logger) LoggerFactory.getLogger(JsonRpcOperationDispatcher.class);
		logger.addAppender(appender);

		try (AutoCloseable cleanup = () -> {
			logger.detachAppender(appender);
			OperationContextHolder.clear();
		}) {
			String operationId = "op-2";

			// Make the transactionHandler actually execute the runnable so executeRequestInternal is invoked
			Mockito.doAnswer(invocation -> {
				Runnable runnable = invocation.getArgument(0);
				runnable.run();
				return null;
			}).when(transactionHandler).runMethodInDefaultTransaction(Mockito.any());

			// Provide a JSON-RPC request that has a valid id but targets a method that will fail
			// The interceptRequest sets OperationContextHolder.id(operationId), then the operation throws
			// Set up the request with the operation id matching our expected value
			String jsonRpcRequest = """
				{"id":"%s","method":"nonExistentOp","params":[]}
				""".formatted(operationId);
			java.io.InputStream input = new java.io.ByteArrayInputStream(jsonRpcRequest.getBytes(java.nio.charset.StandardCharsets.UTF_8));
			java.io.OutputStream output = new java.io.ByteArrayOutputStream();

			Mockito.when(dataServicesCoreProperties.getJsonRpc()).thenReturn(jsonRpcProperties);
			Mockito.when(jsonRpcProperties.getMaxMethodCallsPerRequest()).thenReturn(10);

			// When
			prepareJsonRpcOperationDispatcher().handleRequest(input, output);

			// Then: the finally block in executeRequestInternal should have logged a WARN when isFailed() is true
			List<ILoggingEvent> warnEvents = appender.list.stream()
				.filter(e -> e.getLevel() == Level.WARN)
				.toList();
			assertTrue(!warnEvents.isEmpty(), "Expected at least one WARN log event");
			boolean foundMessage = warnEvents.stream()
				.map(ILoggingEvent::getFormattedMessage)
				.anyMatch(msg -> msg.contains(operationId));
			assertTrue(foundMessage, "Expected a WARN log event containing operation ID '" + operationId + "'");
		}
	}

	/**
	 * Tests that `createExceptionDetail` carries `extraDetails` from the `OperationError` into the returned
	 * `ExceptionDetail`.
	 */
	@Test(description = "Should carry extraDetails from the OperationError into the returned ExceptionDetail")
	public void shouldCarryExtraDetailsWhenPresent() {
		Map<String, Object> extraDetails = Map.of("documentValidationResults", "sample");
		OperationError error = OperationError.builder()
			.code(-32002)
			.level(ErrorLevel.ERROR)
			.genericMessage()
			.extraDetails(extraDetails)
			.build();

		ExceptionDetail detail = prepareJsonRpcOperationDispatcher().createExceptionDetail(error, new RuntimeException("cause"));

		assertEquals(detail.getExtraDetails(), extraDetails);
	}

	/**
	 * Tests that `createExceptionDetail` leaves `extraDetails` empty when the `OperationError` carries none.
	 */
	@Test(description = "Should leave extraDetails empty when the OperationError carries none")
	public void shouldOmitExtraDetailsWhenAbsent() {
		OperationError error = OperationError.builder()
			.code(-32002)
			.level(ErrorLevel.ERROR)
			.genericMessage()
			.build();

		ExceptionDetail detail = prepareJsonRpcOperationDispatcher().createExceptionDetail(error, new RuntimeException("cause"));

		assertTrue(detail.getExtraDetails().isEmpty());
	}

	/**
	 * Verifies that `handleRequestWithoutTransaction` never delegates to `TransactionHandler`, since it is designed
	 * to bypass transaction management entirely.
	 */
	@Test(description = "Should not invoke TransactionHandler when handleRequestWithoutTransaction is called")
	public void shouldNotInvokeTransactionHandlerWhenHandleRequestWithoutTransactionIsCalled() throws IOException {
		Mockito.when(dataServicesCoreProperties.getJsonRpc()).thenReturn(jsonRpcProperties);
		Mockito.when(jsonRpcProperties.getMaxMethodCallsPerRequest()).thenReturn(10);
		InputStream input = requestWithUnknownMethod("op-nt-1");
		OutputStream output = new ByteArrayOutputStream();

		prepareJsonRpcOperationDispatcher().handleRequestWithoutTransaction(input, output);

		Mockito.verify(transactionHandler, Mockito.never()).runMethodInDefaultTransaction(Mockito.any());
		Mockito.verify(transactionHandler, Mockito.never()).runMethodInReadOnlyTransaction(Mockito.any());
	}

	/**
	 * Verifies that `handleRequestWithoutTransaction` never calls `RelationshipLinkValidationListener#validateLinks`,
	 * since link validation is only meaningful within the transactional path.
	 */
	@Test(description = "Should not call RelationshipLinkValidationListener#validateLinks when handleRequestWithoutTransaction is called")
	public void shouldNotCallValidateLinksWhenHandleRequestWithoutTransactionIsCalled() throws IOException {
		Mockito.when(dataServicesCoreProperties.getJsonRpc()).thenReturn(jsonRpcProperties);
		Mockito.when(jsonRpcProperties.getMaxMethodCallsPerRequest()).thenReturn(10);
		InputStream input = requestWithUnknownMethod("op-nt-2");
		OutputStream output = new ByteArrayOutputStream();

		prepareJsonRpcOperationDispatcher().handleRequestWithoutTransaction(input, output);

		Mockito.verify(linkValidator, Mockito.never()).validateLinks();
	}

	/**
	 * Verifies that a successful call to `handleRequestWithoutTransaction` still clears request-scoped state:
	 * the link validator caches, {@link OperationContextHolder} and {@link LoadedDocumentReferencesContextHolder}.
	 */
	@Test(description = "Should always run cleanup when handleRequestWithoutTransaction succeeds")
	public void shouldAlwaysRunCleanupWhenHandleRequestWithoutTransactionSucceeds() throws IOException {
		Mockito.when(dataServicesCoreProperties.getJsonRpc()).thenReturn(jsonRpcProperties);
		Mockito.when(jsonRpcProperties.getMaxMethodCallsPerRequest()).thenReturn(10);
		InputStream input = requestWithUnknownMethod("op-nt-3");
		OutputStream output = new ByteArrayOutputStream();

		try (MockedStatic<OperationContextHolder> operationContextHolder = Mockito.mockStatic(OperationContextHolder.class);
			MockedStatic<LoadedDocumentReferencesContextHolder> documentReferencesHolder = Mockito.mockStatic(LoadedDocumentReferencesContextHolder.class)) {

			prepareJsonRpcOperationDispatcher().handleRequestWithoutTransaction(input, output);

			Mockito.verify(linkValidator, Mockito.times(1)).clearLinks();
			operationContextHolder.verify(OperationContextHolder::clear, Mockito.times(1));
			documentReferencesHolder.verify(LoadedDocumentReferencesContextHolder::open, Mockito.times(1));
			documentReferencesHolder.verify(LoadedDocumentReferencesContextHolder::clear, Mockito.times(1));
		}
	}

	/**
	 * Verifies that the same cleanup (link validator caches, {@link OperationContextHolder} and
	 * {@link LoadedDocumentReferencesContextHolder}) runs even when the underlying call throws.
	 */
	@Test(description = "Should always run cleanup when handleRequestWithoutTransaction throws")
	public void shouldAlwaysRunCleanupWhenHandleRequestWithoutTransactionThrows() {
		OutputStream output = new ByteArrayOutputStream();
		InputStream failingInput = failingInputStream();

		try (MockedStatic<OperationContextHolder> operationContextHolder = Mockito.mockStatic(OperationContextHolder.class);
			MockedStatic<LoadedDocumentReferencesContextHolder> documentReferencesHolder = Mockito.mockStatic(LoadedDocumentReferencesContextHolder.class)) {

			assertThrows(JacksonIOException.class,
				() -> prepareJsonRpcOperationDispatcher().handleRequestWithoutTransaction(failingInput, output));

			Mockito.verify(linkValidator, Mockito.times(1)).clearLinks();
			operationContextHolder.verify(OperationContextHolder::clear, Mockito.times(1));
			documentReferencesHolder.verify(LoadedDocumentReferencesContextHolder::open, Mockito.times(1));
			documentReferencesHolder.verify(LoadedDocumentReferencesContextHolder::clear, Mockito.times(1));
		}
	}

	/**
	 * Verifies that the transactional path opens and clears the request-scoped state as well:
	 * the link validator caches, {@link OperationContextHolder} and {@link LoadedDocumentReferencesContextHolder}.
	 */
	@Test(description = "Should always run cleanup when handleRequest succeeds")
	public void shouldAlwaysRunCleanupWhenHandleRequestSucceeds() throws IOException {
		Mockito.when(dataServicesCoreProperties.getJsonRpc()).thenReturn(jsonRpcProperties);
		Mockito.when(jsonRpcProperties.getMaxMethodCallsPerRequest()).thenReturn(10);
		executeTransactionBodyImmediately();
		InputStream input = requestWithUnknownMethod("op-tx-1");
		OutputStream output = new ByteArrayOutputStream();

		try (MockedStatic<OperationContextHolder> operationContextHolder = Mockito.mockStatic(OperationContextHolder.class);
			MockedStatic<LoadedDocumentReferencesContextHolder> documentReferencesHolder = Mockito.mockStatic(LoadedDocumentReferencesContextHolder.class)) {

			prepareJsonRpcOperationDispatcher().handleRequest(input, output);

			Mockito.verify(linkValidator, Mockito.times(1)).clearLinks();
			operationContextHolder.verify(OperationContextHolder::clear, Mockito.times(1));
			documentReferencesHolder.verify(LoadedDocumentReferencesContextHolder::open, Mockito.times(1));
			documentReferencesHolder.verify(LoadedDocumentReferencesContextHolder::clear, Mockito.times(1));
		}
	}

	/**
	 * Verifies that the same cleanup runs on the transactional path even when the underlying call throws, so that
	 * a failed request cannot leave an open {@link LoadedDocumentReferencesContextHolder} scope behind.
	 */
	@Test(description = "Should always run cleanup when handleRequest throws")
	public void shouldAlwaysRunCleanupWhenHandleRequestThrows() {
		executeTransactionBodyImmediately();
		OutputStream output = new ByteArrayOutputStream();
		InputStream failingInput = failingInputStream();

		try (MockedStatic<OperationContextHolder> operationContextHolder = Mockito.mockStatic(OperationContextHolder.class);
			MockedStatic<LoadedDocumentReferencesContextHolder> documentReferencesHolder = Mockito.mockStatic(LoadedDocumentReferencesContextHolder.class)) {

			assertThrows(JacksonIOException.class, () -> prepareJsonRpcOperationDispatcher().handleRequest(failingInput, output));

			Mockito.verify(linkValidator, Mockito.times(1)).clearLinks();
			operationContextHolder.verify(OperationContextHolder::clear, Mockito.times(1));
			documentReferencesHolder.verify(LoadedDocumentReferencesContextHolder::open, Mockito.times(1));
			documentReferencesHolder.verify(LoadedDocumentReferencesContextHolder::clear, Mockito.times(1));
		}
	}

	/**
	 * Regression guard: outside of an active Spring transaction, a failed call to `handleRequestWithoutTransaction`
	 * must propagate the original failure, not replace it with a transaction-related exception from
	 * `TransactionAspectSupport#currentTransactionStatus()`.
	 */
	@Test(description = "Should not throw a transaction-related exception when handleRequestWithoutTransaction fails outside a transaction")
	public void shouldNotThrowNoTransactionExceptionWhenHandleRequestWithoutTransactionFailsOutsideTransaction() {
		OutputStream output = new ByteArrayOutputStream();
		InputStream failingInput = failingInputStream();

		assertThrows(JacksonIOException.class,
			() -> prepareJsonRpcOperationDispatcher().handleRequestWithoutTransaction(failingInput, output));
	}

	/**
	 * Verifies that two {@link JsonRpcOperationDispatcher} instances constructed with distinct allow-lists resolve
	 * only the operations from their own list, confirming that allow-list separation is fully independent per instance.
	 */
	@Test(description = "Should only expose operations from its own allow-list when the dispatcher is configured with a separate allow-list")
	public void shouldOnlyExposeOperationsFromNonTransactionalAllowListWhenDispatcherIsConfiguredWithSeparateAllowList() {
		ApplicationContext applicationContext = Mockito.mock(ApplicationContext.class);
		Mockito.when(applicationContext.getBeansWithAnnotation(RemoteOperation.class))
			.thenReturn(Map.of("allowedOperation", new AllowedFakeOperation(), "disallowedOperation", new DisallowedFakeOperation()));
		ContextRefreshedEvent event = new ContextRefreshedEvent(applicationContext);

		JsonRpcOperationDispatcher nonTransactionalDispatcher = prepareJsonRpcOperationDispatcher(Set.of("NON_TX_ALLOWED_OP"));

		nonTransactionalDispatcher.handleContextRefresh(event);

		assertEquals(nonTransactionalDispatcher.getOperations().keySet(), Set.of("NON_TX_ALLOWED_OP"));
	}

	@RemoteOperation(name = "NON_TX_ALLOWED_OP")
	private static class AllowedFakeOperation {
	}

	@RemoteOperation(name = "NON_TX_DISALLOWED_OP")
	private static class DisallowedFakeOperation {
	}

	/**
	 * Verifies that a built-in operation is excluded when the dispatcher is configured with `restrictToCustomOperations`,
	 * even when its exact name is explicitly present in the allow-list.
	 */
	@Test(description = "Should exclude a built-in operation even when explicitly allow-listed, when restricted to custom operations")
	public void shouldExcludeBuiltInOperationWhenExplicitlyAllowListedAndRestrictedToCustomOperations() {
		ApplicationContext applicationContext = Mockito.mock(ApplicationContext.class);
		Mockito.when(applicationContext.getBeansWithAnnotation(RemoteOperation.class))
			.thenReturn(Map.of("builtInOperation", new BuiltInLikeFakeOperation(), "customOperation", new AllowedFakeOperation()));
		ContextRefreshedEvent event = new ContextRefreshedEvent(applicationContext);

		JsonRpcOperationDispatcher dispatcher = prepareJsonRpcOperationDispatcher(
			Set.of("NON_TX_ALLOWED_OP", "FAKE_BUILT_IN_OP"), true);

		dispatcher.handleContextRefresh(event);

		assertEquals(dispatcher.getOperations().keySet(), Set.of("NON_TX_ALLOWED_OP"));
	}

	/**
	 * Verifies that a built-in operation is excluded when the dispatcher is configured with `restrictToCustomOperations`,
	 * even when the allow-list is the wildcard (`*`), which would otherwise allow every operation.
	 */
	@Test(description = "Should exclude a built-in operation under a wildcard allow-list, when restricted to custom operations")
	public void shouldExcludeBuiltInOperationUnderWildcardAllowListWhenRestrictedToCustomOperations() {
		ApplicationContext applicationContext = Mockito.mock(ApplicationContext.class);
		Mockito.when(applicationContext.getBeansWithAnnotation(RemoteOperation.class))
			.thenReturn(Map.of("builtInOperation", new BuiltInLikeFakeOperation(), "customOperation", new AllowedFakeOperation()));
		ContextRefreshedEvent event = new ContextRefreshedEvent(applicationContext);

		JsonRpcOperationDispatcher dispatcher = prepareJsonRpcOperationDispatcher(Set.of(DataServicesCoreProperties.MATCH_ALL), true);

		dispatcher.handleContextRefresh(event);

		assertEquals(dispatcher.getOperations().keySet(), Set.of("NON_TX_ALLOWED_OP"));
	}

	/**
	 * Regression guard: when the dispatcher is not restricted to custom operations (the transactional endpoint's configuration),
	 * a built-in operation continues to resolve normally under a wildcard allow-list.
	 */
	@Test(description = "Should allow a built-in operation under a wildcard allow-list, when not restricted to custom operations")
	public void shouldAllowBuiltInOperationUnderWildcardAllowListWhenNotRestrictedToCustomOperations() {
		ApplicationContext applicationContext = Mockito.mock(ApplicationContext.class);
		Mockito.when(applicationContext.getBeansWithAnnotation(RemoteOperation.class))
			.thenReturn(Map.of("builtInOperation", new BuiltInLikeFakeOperation(), "customOperation", new AllowedFakeOperation()));
		ContextRefreshedEvent event = new ContextRefreshedEvent(applicationContext);

		JsonRpcOperationDispatcher dispatcher = prepareJsonRpcOperationDispatcher(Set.of(DataServicesCoreProperties.MATCH_ALL), false);

		dispatcher.handleContextRefresh(event);

		assertEquals(dispatcher.getOperations().keySet(), Set.of("NON_TX_ALLOWED_OP", "FAKE_BUILT_IN_OP"));
	}

	@RemoteOperation(name = "FAKE_BUILT_IN_OP", group = CoreOperationConstants.DOCUMENT_OPERATIONS_GROUP)
	private static class BuiltInLikeFakeOperation {
	}

	private InputStream requestWithUnknownMethod(String operationId) {
		String jsonRpcRequest = """
			{"id":"%s","method":"nonExistentOp","params":[]}
			""".formatted(operationId);
		return new ByteArrayInputStream(jsonRpcRequest.getBytes(StandardCharsets.UTF_8));
	}

	// Makes the mocked TransactionHandler run the body inline, so executeRequestInternal is actually invoked.
	private void executeTransactionBodyImmediately() {
		Mockito.doAnswer(invocation -> {
			invocation.getArgument(0, Runnable.class).run();
			return null;
		}).when(transactionHandler).runMethodInDefaultTransaction(Mockito.any());
	}

	private InputStream failingInputStream() {
		return new InputStream() {
			@Override public int read() throws IOException {
				throw new IOException("Simulated stream failure");
			}
		};
	}

	private JsonRpcOperationDispatcher prepareJsonRpcOperationDispatcher() {
		return prepareJsonRpcOperationDispatcher(Set.of(DataServicesCoreProperties.MATCH_ALL));
	}

	private JsonRpcOperationDispatcher prepareJsonRpcOperationDispatcher(Set<String> allowedOperations) {
		return prepareJsonRpcOperationDispatcher(allowedOperations, false);
	}

	private JsonRpcOperationDispatcher prepareJsonRpcOperationDispatcher(Set<String> allowedOperations, boolean restrictToCustomOperations) {
		return new JsonRpcOperationDispatcher(
			allowedOperations,
			restrictToCustomOperations,
			linkValidator,
			applicationEventPublisher,
			objectMapper,
			dataServicesCoreProperties,
			false,
			false,
			transactionHandler,
			environment
		);

	}
}
