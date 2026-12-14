package ru.ccfit.nsu.navigator.dataservice.dto;

import java.math.BigDecimal;
import java.util.List;

// Агрегированная статистика выполненных работ машины за период
public record MachineStatisticsResponse(
		BigDecimal totalHours,
		BigDecimal totalKilometers,
		long totalWorks,
		BigDecimal averageMark,
		List<MachineWeeklyStatisticsResponse> weeklyKilometers
) {}