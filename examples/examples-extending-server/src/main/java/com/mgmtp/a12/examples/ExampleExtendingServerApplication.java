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
package com.mgmtp.a12.examples;

import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;

import com.mgmtp.a12.dataservices.DataServicesApplication;
import com.mgmtp.a12.dataservices.configuration.DataServicesCoreProperties;

import lombok.extern.slf4j.Slf4j;

/**
 * Example Extending Server application. Extends the Data Services server with additional scan packages for custom components.
 */
@Slf4j
@DataServicesApplication
@ComponentScan(basePackages = {
	DataServicesCoreProperties.DS_PACKAGE_PREFIX,
	"com.mgmtp.a12.examples"
})
@ComponentScan(basePackages = "com.mgmtp.a12.rmc", excludeFilters = {
	@ComponentScan.Filter(pattern = "com\\.mgmtp\\.a12\\.rmc\\.workspacestructure\\.WorkspaceStructureConverter", type = FilterType.REGEX),
	@ComponentScan.Filter(pattern = "com\\.mgmtp\\.a12\\.rmc\\.kernel\\.KernelModelsConverter", type = FilterType.REGEX),
	@ComponentScan.Filter(pattern = "com\\.mgmtp\\.a12\\.rmc\\.metadata\\.MetadataConverter", type = FilterType.REGEX)
})
// Disable the converters for RMC models, as they are not needed in this example application.
public class ExampleExtendingServerApplication {
	/**
	 * Starts the example server application with custom configuration.
	 *
	 * @param args command-line arguments; may be empty.
	 */
	public static void main(String[] args) {
		new SpringApplicationBuilder(ExampleExtendingServerApplication.class)
			.run(args)
			.start();
	}
}
