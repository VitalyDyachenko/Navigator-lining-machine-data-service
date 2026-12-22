package ru.ccfit.nsu.navigator.dataservice.service;

import ru.ccfit.nsu.navigator.dataservice.exception.InvalidFilterException;

import java.util.Locale;

// Направление сортировки строк таблицы работ по оценке
public enum SortDirection {
	ASC,
	DESC;

	// Разбор строкового параметра сортировки без учёта регистра
	public static SortDirection fromQueryParam(String value, String parameterName) {
		if (value == null || value.isBlank()) {
			return null;
		}
		String normalized = value.trim().toUpperCase(Locale.ROOT);
		return switch (normalized) {
			case "ASC" -> ASC;
			case "DESC" -> DESC;
			default -> throw new InvalidFilterException(
					"Invalid " + parameterName + " value: '" + value + "'. Allowed values: asc, desc"
			);
		};
	}
}