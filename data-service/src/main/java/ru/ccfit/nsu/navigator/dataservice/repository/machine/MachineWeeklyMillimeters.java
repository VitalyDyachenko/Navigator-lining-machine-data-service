package ru.ccfit.nsu.navigator.dataservice.repository.machine;

import java.math.BigDecimal;
import java.time.LocalDate;

// Проекция суммарной длины выправленных работ машины в миллиметрах за календарную неделю
public record MachineWeeklyMillimeters(
		LocalDate weekStart,
		BigDecimal totalMillimeters
) {}