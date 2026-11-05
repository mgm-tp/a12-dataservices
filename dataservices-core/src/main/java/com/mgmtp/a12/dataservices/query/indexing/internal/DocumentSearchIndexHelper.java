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
package com.mgmtp.a12.dataservices.query.indexing.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;

import com.mgmtp.a12.dataservices.query.generator.sql.QueryGeneratorConstants;
import com.mgmtp.a12.dataservices.utils.internal.DateFieldFormatter;
import com.mgmtp.a12.dataservices.utils.internal.DateFragmentFieldFormatter;
import com.mgmtp.a12.dataservices.utils.internal.DateRangeFieldFormatter;
import com.mgmtp.a12.dataservices.utils.internal.DefaultFieldFormatter;
import com.mgmtp.a12.dataservices.utils.internal.DocumentModelUtils;
import com.mgmtp.a12.dataservices.utils.internal.FieldFormatter;
import com.mgmtp.a12.kernel.md.document.apiV2.immutable.FieldInstanceV2;
import com.mgmtp.a12.kernel.md.model.api.IGroup;
import com.mgmtp.a12.kernel.md.model.api.fieldtypes.IDateFragmentType;
import com.mgmtp.a12.kernel.md.model.api.fieldtypes.IDateRangeType;
import com.mgmtp.a12.kernel.md.model.api.fieldtypes.IDateType;
import com.mgmtp.a12.kernel.md.model.api.fieldtypes.IEnumerationType;
import com.mgmtp.a12.kernel.md.model.api.fieldtypes.IFieldType;
import com.mgmtp.a12.kernel.md.model.api.fieldtypes.INumberType;
import com.mgmtp.a12.kernel.md.model.api.services.IDocumentModelSearchService;

import io.hypersistence.utils.hibernate.type.range.Range;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import tools.jackson.databind.node.ObjectNode;

import static com.mgmtp.a12.dataservices.exception.ExceptionKeys.ExecutionPhase.QUERY_INDEXING;
import static com.mgmtp.a12.dataservices.query.internal.QueryTopologyHelper.getEffectiveFieldType;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class DocumentSearchIndexHelper {

	/**
	 * Return the proper FieldFormatter depending on the IFieldType.
	 *
	 * @param fieldType The IFieldType for which the formatter is requested.
	 * @return The proper FieldFormatter for the passed IFieldType.
	 */
	// TODO A12S-7159: `ignored` bindings are required by switch syntax but intentionally never read. Let's replace it by `_` as soon as we upgrade to Java22 or higher.
	@SuppressWarnings("unusedlocalvariable")
	public static FieldFormatter getFieldFormatter(IFieldType fieldType) {
		return switch (fieldType) {
			case IDateType dateType -> new DateFieldFormatter(dateType);
			case IDateRangeType ignored -> new DateRangeFieldFormatter();
			case IDateFragmentType ignored -> new DateFragmentFieldFormatter();
			case null, default -> new DefaultFieldFormatter();
		};
	}

	public static List<String> getColumnNames(String target) {
		return target.equals(DocumentSearchIndexBehaviour.DOCUMENTS_TARGET) ?
			List.of(
				QueryGeneratorConstants.ColumnNames.MODEL_NAME_COLUMN_NAME, QueryGeneratorConstants.ColumnNames.DOC_REF_COLUMN_NAME,
				QueryGeneratorConstants.ColumnNames.ORIGINAL_VALUE_COLUMN_NAME,
				QueryGeneratorConstants.ColumnNames.VALUE_COLUMN_NAME, QueryGeneratorConstants.ColumnNames.SEARCH_DATA_COLUMN_NAME)
			:
			List.of(
				QueryGeneratorConstants.ColumnNames.MODEL_NAME_COLUMN_NAME, QueryGeneratorConstants.ColumnNames.DOC_REF_COLUMN_NAME,
				QueryGeneratorConstants.ColumnNames.FIELD_NAME_COLUMN_NAME,
				QueryGeneratorConstants.ColumnNames.REPETITIONS_COLUMN_NAME, QueryGeneratorConstants.ColumnNames.FIELD_TYPE_ID_COLUMN_NAME,
				QueryGeneratorConstants.ColumnNames.FIELD_TYPE_COLUMN_NAME, QueryGeneratorConstants.ColumnNames.VALUE_COLUMN_NAME,
				QueryGeneratorConstants.ColumnNames.TYPED_VALUE_COLUMN_NAME,
				QueryGeneratorConstants.ColumnNames.NUMBER_VALUE_COLUMN_NAME, QueryGeneratorConstants.ColumnNames.TIMESTAMP_VALUE_COLUMN_NAME,
				QueryGeneratorConstants.ColumnNames.TS_RANGE_VALUE_COLUMN_NAME, QueryGeneratorConstants.ColumnNames.SOURCE_COLUMN_NAME);
	}

	public static boolean isRepeatableGroup(IDocumentModelSearchService documentModelSearchService, String currentPath) {
		return documentModelSearchService.getByPath(currentPath)
			.filter(IGroup.class::isInstance)
			.map(IGroup.class::cast)
			.map(IGroup::getRepeatability)
			.filter(r -> r > 1)
			.isPresent();
	}

	public @NotNull static Optional<IFieldType> getIFieldTypeIfRangeAware(IDocumentModelSearchService documentModelSearchService, String path) {
		return DocumentModelUtils.findField(documentModelSearchService, path)
			.map(field -> getEffectiveFieldType(field, QUERY_INDEXING))
			.filter(DocumentSearchIndexHelper::isRangeAwareFieldType);
	}

	public static Range<LocalDateTime> getRangeValue(String typedValue, IFieldType fieldType) {
		if (fieldType instanceof IDateRangeType && StringUtils.isNotBlank(typedValue)) {
			LocalDateTime from = LocalDateTime.parse(typedValue.split("/")[0]);
			LocalDateTime to = LocalDateTime.parse(typedValue.split("/")[1]);
			return Range.closed(from, to);
		}
		return null;
	}

	public static LocalDateTime getDateTimeValue(String typedValue, IFieldType fieldType) {
		if ((fieldType instanceof IDateType || fieldType instanceof IDateFragmentType) && StringUtils.isNotBlank(typedValue)) {
			if (typedValue.length() == 10) {
				return LocalDate.parse(typedValue).atTime(0, 0, 0);
			}
			return LocalDateTime.parse(typedValue);
		}
		return null;
	}

	public static BigDecimal getNumberValue(String value, IFieldType fieldType) {
		if (fieldType instanceof INumberType && StringUtils.isNotBlank(value)) {
			return new BigDecimal(value);
		}
		return null;
	}

	private static boolean isRangeAwareFieldType(IFieldType fieldType) {
		return fieldType instanceof IDateType
			|| fieldType instanceof INumberType
			|| fieldType instanceof IDateRangeType
			|| fieldType instanceof IDateFragmentType;
	}

	/**
	 * Finds the `IEnumValue` matching the given field instance's raw value, if the field's effective type is an enumeration.
	 *
	 * @param fieldInstance the field instance whose value should be resolved to an enum value
	 * @param documentModelSearchService the document model search service, used to resolve the field's effective type on cache miss
	 * @param path the field path (`DocumentPointer#fullName()`), pre-computed by the caller to avoid recomputing it
	 * @param enumValuesByPath a per-traversal cache of value-to-`IEnumValue` maps, keyed by field path
	 */
	@NotNull static Optional<IEnumerationType.IEnumValue> findEnumValue(FieldInstanceV2 fieldInstance,
		IDocumentModelSearchService documentModelSearchService, String path,
		Map<String, Map<String, IEnumerationType.IEnumValue>> enumValuesByPath) {
		Map<String, IEnumerationType.IEnumValue> valuesByValue = enumValuesByPath.computeIfAbsent(path,
			p -> DocumentModelUtils.findField(documentModelSearchService, p)
				.map(field -> getEffectiveFieldType(field, QUERY_INDEXING))
				.filter(IEnumerationType.class::isInstance)
				.map(IEnumerationType.class::cast)
				.map(DocumentSearchIndexHelper::indexEnumValuesByValue)
				.orElseGet(Map::of));
		return Optional.ofNullable(valuesByValue.get(String.valueOf(fieldInstance.value())));
	}

	/**
	 * Indexes the enum values of the given type by their string value, to avoid repeated linear scans for every field instance.
	 *
	 * @param enumType the enum type to index
	 * @return a map from `IEnumValue#getValue()` to `IEnumValue`
	 */
	static Map<String, IEnumerationType.IEnumValue> indexEnumValuesByValue(IEnumerationType enumType) {
		return enumType.getValues().stream()
			.collect(Collectors.toMap(IEnumerationType.IEnumValue::getValue, Function.identity(), (first, second) -> first));
	}

	static void addEnumField(ObjectNode parent, IEnumerationType.IEnumValue enumValue) {
		enumValue.getLabel().forEach((key, value) -> parent.put(key.toString(), value));
		parent.put(QueryGeneratorConstants.ColumnNames.ENUMERATION_ORIGINAL_VALUE_KEY, enumValue.getValue());
	}
}
