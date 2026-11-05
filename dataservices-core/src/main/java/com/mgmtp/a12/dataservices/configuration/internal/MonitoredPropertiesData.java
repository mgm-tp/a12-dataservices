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
package com.mgmtp.a12.dataservices.configuration.internal;

import java.beans.PropertyDescriptor;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.NotNull;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.core.env.ConfigurableEnvironment;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

/**
 * Collects a fixed set of configuration values, for startup monitoring/diagnostics purposes.
 *
 * For each monitored property key, the true unbound default is read from a freshly created,
 * unconfigured instance of the owning `ConfigurationProperties` bean, then overridden with the
 * actual environment value if one is set. Only beans whose `ConfigurationProperties` prefix
 * belongs to the monitored property namespace are scanned, so unrelated beans (e.g. datasource
 * beans) are never instantiated or introspected.
 */
@Slf4j
public class MonitoredPropertiesData {

	private static final List<String> MONITORED_PROPERTIES = List.of(
		"mgmtp.a12.dataservices.query.simpleSearch.minSearchableTokenSize",
		"mgmtp.a12.dataservices.jsonRpc.maxMethodCallsPerRequest",
		"mgmtp.a12.dataservices.query.maxQueryDepth",
		"mgmtp.a12.dataservices.query.maxLinksSize"
	);

	@Getter private final Map<String, Object> monitoredProperties = new HashMap<>();

	public MonitoredPropertiesData(ApplicationContext applicationContext, ConfigurableEnvironment environment) {

		Map<String, Object> defaultValues = new PropertiesExtractor().extractDefaultProperties(applicationContext);
		MONITORED_PROPERTIES.forEach((monitoredProperty) -> {
			String propertyName = PropertiesExtractor.toKebabCase(monitoredProperty);
			monitoredProperties.put(
				monitoredProperty,
				Optional.ofNullable(environment.getProperty(propertyName))
					.orElse(Objects.toString(defaultValues.get(propertyName))));
		});
	}

	private static final class PropertiesExtractor {

		private static final String CLASS_PROPERTY = "class";

		private static final Set<Class<?>> SIMPLE_TYPES =
			Set.of(String.class, Boolean.class, Character.class, Byte.class, Short.class, Integer.class, Long.class, Float.class, Double.class);

		private final Set<Object> visitedBeans = new HashSet<>();

		Map<String, Object> extractDefaultProperties(ApplicationContext applicationContext) {

			ConfigurableListableBeanFactory beanFactory = ((ConfigurableApplicationContext) applicationContext).getBeanFactory();
			return Arrays.stream(beanFactory.getBeanNamesForAnnotation(ConfigurationProperties.class))
				.flatMap(beanName -> getBeanProperties(applicationContext, beanName, beanFactory))
				.collect(HashMap::new, (map, entry) -> map.put(entry.getKey(), entry.getValue()), HashMap::putAll);
		}

		@NotNull private Stream<Map.Entry<String, Object>> getBeanProperties(ApplicationContext applicationContext, String beanName,
			ConfigurableListableBeanFactory beanFactory) {

			Object bean = applicationContext.getBean(beanName);
			if (!visitedBeans.add(bean)) {
				return Stream.empty();
			}

			Class<?> beanClass = resolveTargetClass(bean.getClass());

			return Optional.of(beanClass)
				.map(c -> AnnotationUtils.findAnnotation(c, ConfigurationProperties.class))
				.or(() -> findAnnotationOnFactoryMethod(beanName, applicationContext, beanFactory.getBeanDefinition(beanName)))

				.map(annotation -> annotation.prefix().isEmpty() ? annotation.value() : annotation.prefix())
				.filter(PropertiesExtractor::isMonitoredPrefix)
				.stream()
				.flatMap(prefix -> extractProperties(beanClass, prefix));
		}

		private static Optional<ConfigurationProperties> findAnnotationOnFactoryMethod(String beanName, ApplicationContext applicationContext,
			BeanDefinition beanDefinition) {

			try {
				return Optional.of(beanDefinition)
					.map(BeanDefinition::getFactoryBeanName)
					.map(applicationContext::getBean)
					.map(Object::getClass)
					.map(PropertiesExtractor::resolveTargetClass)
					.map(Class::getDeclaredMethods)
					.stream()
					.flatMap(Arrays::stream)
					.filter(m -> m.getName().equals(beanDefinition.getFactoryMethodName()))
					.map(m -> AnnotationUtils.findAnnotation(m, ConfigurationProperties.class))
					.filter(Objects::nonNull)
					.findFirst();
			} catch (Exception e) {
				log.debug("Could not inspect factory method for bean: {}", beanName, e);
			}
			return Optional.empty();
		}

		private Stream<Map.Entry<String, Object>> extractProperties(Class<?> beanClass, String prefix) {
			return Optional.of(beanClass)
				.map(PropertiesExtractor::createDefaultInstance)
				.stream()
				.flatMap(i -> extractPropertiesFromInstance(i, beanClass, prefix));
		}

		private Stream<Map.Entry<String, Object>> extractProperty(Object bean, PropertyDescriptor descriptor, String prefix) {
			if (bean != null && !CLASS_PROPERTY.equals(descriptor.getName()) && descriptor.getReadMethod() != null) {
				try {
					Object value = descriptor.getReadMethod().invoke(bean);
					String fullKey = toKebabCase(prefix + "." + descriptor.getName());

					if (value == null || isSimpleType(value.getClass())) {
						return Stream.of(Pair.of(fullKey, value));
					} else if (value instanceof Map<?, ?> map) {
						return map.entrySet().stream()
							.filter(e -> e.getValue() == null || isSimpleType(e.getValue().getClass()))
							.map(e -> Pair.of("%s.%s".formatted(fullKey, toKebabCase(String.valueOf(e.getKey()))), e.getValue()));
					} else if (value instanceof Collection<?> collection) {
						return Stream.of(Pair.of(fullKey, collection.toString()));
					} else if (isConfigurationClass(value.getClass())) {
						return extractPropertiesFromInstance(value, value.getClass(), fullKey);
					}
				} catch (Exception e) {
					// ignore error
				}
			}
			return Stream.empty();
		}

		private Stream<Map.Entry<String, Object>> extractPropertiesFromInstance(Object bean, Class<?> beanClass, String prefix) {
			if (bean == null || !visitedBeans.add(bean)) {
				return Stream.empty();
			}
			return Arrays.stream(BeanUtils.getPropertyDescriptors(beanClass))
				.flatMap(d -> extractProperty(bean, d, prefix));
		}

		static String toKebabCase(String camelCase) {
			return camelCase.replaceAll("([a-z])([A-Z])", "$1-$2").toLowerCase();
		}

		private static Object createDefaultInstance(Class<?> beanClass) {
			try {
				return beanClass.getDeclaredConstructor().newInstance();
			} catch (Exception e) {
				log.debug("Could not create default instance for: {}", beanClass.getName(), e);
				return null;
			}
		}

		/**
		 * Restricts the scan to beans whose `ConfigurationProperties` prefix is an ancestor of one
		 * of {@link MonitoredPropertiesData#MONITORED_PROPERTIES}. Beans outside this namespace (e.g.
		 * datasource beans) are never instantiated or introspected, so their accessors are never
		 * reflectively invoked.
		 */
		private static boolean isMonitoredPrefix(String prefix) {
			String kebabPrefix = toKebabCase(prefix);
			return MONITORED_PROPERTIES.stream()
				.map(PropertiesExtractor::toKebabCase)
				.anyMatch(monitoredKey -> monitoredKey.equals(kebabPrefix) || monitoredKey.startsWith(kebabPrefix + "."));
		}

		private static Class<?> resolveTargetClass(Class<?> clazz) {
			return clazz.getName().contains("$$") ? clazz.getSuperclass() : clazz;
		}

		private static boolean isSimpleType(Class<?> type) {
			return type.isPrimitive() || type.isEnum() || SIMPLE_TYPES.contains(type);
		}

		private static boolean isConfigurationClass(Class<?> type) {
			return !type.isArray()
				&& !type.isInterface()
				&& !type.getName().contains("$$");
		}
	}
}
