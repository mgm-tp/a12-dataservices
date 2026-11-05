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
package com.mgmtp.a12.dataservices.query.constraint.internal;

import java.util.List;

import com.mgmtp.a12.dataservices.query.constraint.FieldAwareOperator;
import com.mgmtp.a12.dataservices.query.constraint.ILogicOperator;

/**
 * Operator that evaluates against a list of fields, as opposed to {@link FieldAwareOperator} which
 * evaluates against a single field. An operator may implement both (analogous to `ValueAware`/`ValuesAware`
 * on {@link com.mgmtp.a12.dataservices.query.constraint.matching.SimpleSearchOperator}); which one is
 * populated is a runtime concern, not enforced by the type system.
 *
 * Not yet part of the public operator API — kept `internal` until the design is confirmed.
 */
public interface FieldsAwareOperator extends ILogicOperator {

	/**
	 * Fields this operator evaluates against.
	 *
	 * @return the list of fields; may be empty if the operator applies to all fields of the target document.
	 */
	List<String> getFields();

	/**
	 * Replaces the fields this operator evaluates against.
	 *
	 * @param fields the new list of fields.
	 */
	void setFields(List<String> fields);

	/**
	 * Creates a copy of this operator with a different set of fields, keeping all other properties unchanged.
	 *
	 * @param fields the fields for the copy.
	 * @return a new operator instance with the given fields.
	 */
	FieldsAwareOperator withFields(List<String> fields);
}
