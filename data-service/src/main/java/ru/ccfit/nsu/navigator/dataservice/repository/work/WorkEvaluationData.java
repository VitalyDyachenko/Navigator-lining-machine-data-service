package ru.ccfit.nsu.navigator.dataservice.repository.work;

import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;

import java.math.BigDecimal;

// Проекция статуса и RMS-оценок работы из слоя хранения
public record WorkEvaluationData(
		WorkStatus status,
		String statusDescription,
		BigDecimal alignmentRmsMm,
		BigDecimal levelRmsMm
) {}