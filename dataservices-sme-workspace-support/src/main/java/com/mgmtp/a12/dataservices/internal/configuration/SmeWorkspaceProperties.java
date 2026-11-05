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
package com.mgmtp.a12.dataservices.internal.configuration;

import lombok.Data;
import lombok.NonNull;

import static org.apache.commons.lang3.SystemProperties.USER_HOME;

/**
 * Configuration class for SME Workspace initialization.
 * This class defines the structure and properties for managing SME Workspace, including import, export, delete, and metadata settings.
 *
 * @topic sme_workspace
 */
@Data
public class SmeWorkspaceProperties {

	@NonNull private Initialization initialization = new Initialization();
	private Import imports = new Import();

	private Export export = new Export();

	private Delete delete = new Delete();

	private MetaData metaData = new MetaData();

	/**
	 * Nested class representing initialization settings.
	 *
	 * @topic sme_workspace
	 */
	@Data
	public static class Initialization {
		/**
		 * Flag indicating if SME Workspace initialization is enabled.
		 * If enabled, the default dataServicesInitializationService bean is disabled, and SME Workspace will be used for initialization.
		 * @default false
		 */
		private boolean enabled = false;

		private SmeWorkspaceFile smeWorkspaceFile = new SmeWorkspaceFile();

		/**
		 * Nested class representing the seed file settings.
		 */
		@Data
		public static class SmeWorkspaceFile {
			/**
			 * Path to the seed file.
			 */
			private String path = "";
		}
	}

	/**
	 * Gets the import settings.
	 *
	 * @return The import settings.
	 */
	public Import getImport() {
		return imports;
	}

	/**
	 * Sets the import settings.
	 *
	 * @param imports The import settings to set.
	 */
	public void setImport(Import imports) {
		this.imports = imports;
	}

	/**
	 * Nested class representing import settings.
	 *
	 * @topic sme_workspace
	 */
	@Data
	public static class Import {
		/**
		 * Flag indicating if import is enabled.
		 */
		private boolean enabled = false;
	}

	/**
	 * Nested class representing export settings.
	 *
	 * @topic sme_workspace
	 */
	@Data
	public static class Export {
		/**
		 * Flag indicating if export is enabled.
		 */
		private boolean enabled = false;
	}

	/**
	 * Nested class representing delete settings.
	 *
	 * @topic sme_workspace
	 */
	@Data
	public static class Delete {
		/**
		 * Flag indicating if delete is enabled.
		 */
		private boolean enabled = false;
	}

	/**
	 * Nested class representing metadata settings.
	 *
	 * @topic sme_workspace
	 */
	@Data
	public static class MetaData {
		/**
		 * Path to metadata json file.
		 *
		 *
		 * @default `${user.home}/a12/dataservices/meta/workspacedata_items.json`
		 * @example `/var/lib/a12/dataservices/meta/workspacedata_items.json`
		 */
		private String path = System.getProperty(USER_HOME).concat("/a12/dataservices/meta/workspacedata_items.json");
	}

}
