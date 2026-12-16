package ru.ccfit.nsu.navigator.dataservice.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;

import java.math.BigDecimal;
import java.time.Instant;

// Строка таблицы со статусом обработки, именем файлов и результатом анализа работы
@JsonInclude(JsonInclude.Include.NON_NULL)
public record WorkFilesStatusResponse(
		Instant uploadTime,
		Long id,
		String filename,
		WorkStatus status,
		String statusDescription,
		BigDecimal mark
) {}