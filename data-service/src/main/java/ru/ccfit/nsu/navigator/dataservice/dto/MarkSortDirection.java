package ru.ccfit.nsu.navigator.dataservice.dto;

import ru.ccfit.nsu.navigator.dataservice.exception.InvalidFilterException;

import java.util.Locale;

// Направление сортировки строк таблицы работ по оценке
public enum MarkSortDirection {
	ASC,
	DESC;

	// Разбор строкового параметра сортировки без учёта регистра
	public static MarkSortDirection fromQueryParam(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		String normalized = value.trim().toUpperCase(Locale.ROOT);
		return switch (normalized) {
			case "ASC" -> ASC;
			case "DESC" -> DESC;
			default -> throw new InvalidFilterException(
					"Invalid markSort value: '" + value + "'. Allowed values: asc, desc"
			);
		};
	}
}