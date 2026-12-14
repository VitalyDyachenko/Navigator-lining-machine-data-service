package ru.ccfit.nsu.navigator.dataservice.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// Строка таблицы с основными параметрами, скоростью выправки и оценкой выполненной работы
public record WorkSummaryResponse(
		Long id,
		LocalDateTime date,
		String machine,
		Long machineNumber,
		String peregon,
		String trackNumber,
		BigDecimal metersPerHour,
		BigDecimal mark
) {}