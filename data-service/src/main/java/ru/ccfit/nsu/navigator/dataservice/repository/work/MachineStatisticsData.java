package ru.ccfit.nsu.navigator.dataservice.repository.work;

import java.math.BigDecimal;
import java.util.List;

// Сырые агрегаты статистики выполненных работ машины из базы данных
public record MachineStatisticsData(
		long totalWorks,
		BigDecimal totalSeconds,
		BigDecimal totalMillimeters,
		BigDecimal averageMark,
		List<MachineWeeklyMillimeters> weeklyMillimeters
) {}