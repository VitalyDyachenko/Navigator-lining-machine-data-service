package ru.ccfit.nsu.navigator.dataservice.dto;

import java.util.List;

// Ответ со страницей таблицы статусов файлов работ и метаданными пагинации
public record WorkFilesStatusTableResponse(
		List<WorkFilesStatusResponse> works,
		int page,
		int size,
		long totalElements,
		int totalPages
) {}