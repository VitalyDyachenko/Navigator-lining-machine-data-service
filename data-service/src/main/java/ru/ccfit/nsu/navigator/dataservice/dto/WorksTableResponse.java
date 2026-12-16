package ru.ccfit.nsu.navigator.dataservice.dto;

import java.util.List;

// Ответ со страницей таблицы выполненных работ и метаданными пагинации
public record WorksTableResponse(
		List<WorkSummaryResponse> works,
		int page,
		int size,
		long totalElements,
		int totalPages
) {}