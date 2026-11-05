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
package com.mgmtp.a12.dataservices;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import org.springframework.core.io.ClassPathResource;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for the Infinispan deployment configurations shipped with Data Services.
 *
 * Guards the network exposure of the cache layer: the opt-in local configuration must not
 * open any socket, and the default clustered configuration must keep the JGroups
 * diagnostics probe channel switched off and bind its failure detection socket
 * explicitly instead of listening on every interface.
 */
public class InfinispanDeploymentConfigurationTest {

	private static final String LOCAL_CONFIG = "infinispan-local.xml";
	private static final String CLUSTERED_CONFIG = "infinispan.xml";
	private static final Pattern XML_COMMENT = Pattern.compile("<!--.*?-->", Pattern.DOTALL);

	@Test(description = "Should not declare any JGroups transport in the local deployment configuration")
	public void shouldNotDeclareAnyTransportInLocalConfiguration() throws IOException {
		String config = readClassPathResource(LOCAL_CONFIG);

		assertThat(config)
			.as("%s must not declare a JGroups stack", LOCAL_CONFIG)
			.doesNotContain("<jgroups");
		assertThat(config)
			.as("%s must not declare a transport, otherwise Infinispan leaves LOCAL mode and opens cluster sockets", LOCAL_CONFIG)
			.doesNotContain("<transport");
	}

	@Test(description = "Should disable the JGroups diagnostics probe channel by default, but keep it explicitly enableable")
	public void shouldDisableDiagnosticsByDefaultInClusteredConfiguration() throws IOException {
		String config = readClassPathResource(CLUSTERED_CONFIG);

		assertThat(config)
			.as("%s must default the JGroups diagnostics probe channel (224.0.75.75:7500/UDP) to off, "
				+ "while leaving it switchable via the jgroups.diag.enabled system property", CLUSTERED_CONFIG)
			.contains("diag.enabled=\"${jgroups.diag.enabled:false}\"");
	}

	@Test(description = "Should bind the FD_SOCK2 failure detection socket explicitly in the clustered deployment configuration")
	public void shouldBindFailureDetectionSocketInClusteredConfiguration() throws IOException {
		String config = readClassPathResource(CLUSTERED_CONFIG);

		assertThat(config)
			.as("%s must bind FD_SOCK2 explicitly, otherwise it listens on every interface", CLUSTERED_CONFIG)
			.contains("<FD_SOCK2 bind_addr=");
	}

	/**
	 * Reads a deployment configuration from the classpath and removes all XML comments,
	 * so that the license header and the explanatory comments -- which mention the very
	 * elements the assertions look for -- cannot influence the result.
	 *
	 * @param location the classpath location of the configuration file
	 * @return the configuration markup without any comment
	 * @throws IOException if the file cannot be read
	 */
	private static String readClassPathResource(String location) throws IOException {
		ClassPathResource resource = new ClassPathResource(location);
		assertThat(resource.exists())
			.as("Classpath resource '%s' must exist", location)
			.isTrue();
		String content = new String(resource.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
		return XML_COMMENT.matcher(content).replaceAll("");
	}
}
