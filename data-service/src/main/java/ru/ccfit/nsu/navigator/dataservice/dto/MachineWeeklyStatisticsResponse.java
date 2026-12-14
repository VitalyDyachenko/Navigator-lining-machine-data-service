package ru.ccfit.nsu.navigator.dataservice.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

// Статистика выправки машины за календарную неделю
public record MachineWeeklyStatisticsResponse(
		LocalDate weekStart,
		BigDecimal kilometers
) {}