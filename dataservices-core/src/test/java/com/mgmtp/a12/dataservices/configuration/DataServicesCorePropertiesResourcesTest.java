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
package com.mgmtp.a12.dataservices.configuration;

import java.util.Map;

import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.testng.annotations.Test;

import static org.testng.Assert.assertEquals;

/**
 * Unit tests verifying property binding and default values for {@link DataServicesCoreProperties.Resources}.
 */
public class DataServicesCorePropertiesResourcesTest {

	/**
	 * Verifies that the fonts path defaults to a location below the user home directory when not configured.
	 */
	@Test(description = "Should default the fonts path to a user home resource location when not configured")
	public void shouldDefaultFontsPathToUserHomeResourceLocationWhenNotConfigured() {
		Binder binder = new Binder(new MapConfigurationPropertySource(Map.of()));

		DataServicesCoreProperties properties = binder.bindOrCreate(DataServicesCoreProperties.PROPERTIES_PREFIX, DataServicesCoreProperties.class);

		assertEquals(properties.getResources().getFonts().getPath(),
			System.getProperty(DataServicesCoreProperties.USER_HOME) + "/a12/dataservices/resources/fonts");
	}

	/**
	 * Verifies that the static images path defaults to a location below the user home directory when not configured.
	 */
	@Test(description = "Should default the static images path to a user home resource location when not configured")
	public void shouldDefaultStaticImagesPathToUserHomeResourceLocationWhenNotConfigured() {
		Binder binder = new Binder(new MapConfigurationPropertySource(Map.of()));

		DataServicesCoreProperties properties = binder.bindOrCreate(DataServicesCoreProperties.PROPERTIES_PREFIX, DataServicesCoreProperties.class);

		assertEquals(properties.getResources().getStaticImages().getPath(),
			System.getProperty(DataServicesCoreProperties.USER_HOME) + "/a12/dataservices/resources/static-images");
	}

	/**
	 * Verifies that the fonts path binds from the core property prefix, without any SME Workspace path segment.
	 */
	@Test(description = "Should bind the fonts path from the core property prefix")
	public void shouldBindFontsPathFromCorePropertyPrefix() {
		Map<String, String> configuration = Map.of(
			DataServicesCoreProperties.PROPERTIES_PREFIX + ".resources.fonts.path", "/var/lib/a12/dataservices/resources/fonts");
		Binder binder = new Binder(new MapConfigurationPropertySource(configuration));

		DataServicesCoreProperties properties = binder.bindOrCreate(DataServicesCoreProperties.PROPERTIES_PREFIX, DataServicesCoreProperties.class);

		assertEquals(properties.getResources().getFonts().getPath(), "/var/lib/a12/dataservices/resources/fonts");
	}

	/**
	 * Verifies that the static images path binds correctly when the configuration key uses the kebab-case form
	 * `static-images`.
	 */
	@Test(description = "Should bind the static images path when the kebab-case property name is used")
	public void shouldBindStaticImagesPathWhenKebabCasePropertyNameIsUsed() {
		Map<String, String> configuration = Map.of(
			DataServicesCoreProperties.PROPERTIES_PREFIX + ".resources.static-images.path", "/var/lib/a12/dataservices/resources/static-images");
		Binder binder = new Binder(new MapConfigurationPropertySource(configuration));

		DataServicesCoreProperties properties = binder.bindOrCreate(DataServicesCoreProperties.PROPERTIES_PREFIX, DataServicesCoreProperties.class);

		assertEquals(properties.getResources().getStaticImages().getPath(), "/var/lib/a12/dataservices/resources/static-images");
	}
}
