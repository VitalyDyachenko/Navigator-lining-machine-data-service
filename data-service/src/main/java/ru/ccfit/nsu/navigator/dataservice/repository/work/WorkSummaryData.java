package ru.ccfit.nsu.navigator.dataservice.repository.work;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// Проекция строки таблицы выполненных работ из слоя хранения
public record WorkSummaryData(
		Long id,
		LocalDateTime date,
		String machine,
		Long machineNumber,
		String peregon,
		String trackNumber,
		BigDecimal metersPerHour,
		BigDecimal alignmentRmsMm,
		BigDecimal levelRmsMm
) {}