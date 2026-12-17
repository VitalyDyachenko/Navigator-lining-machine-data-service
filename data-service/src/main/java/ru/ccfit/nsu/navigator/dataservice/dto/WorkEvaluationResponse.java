package ru.ccfit.nsu.navigator.dataservice.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;

import java.math.BigDecimal;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record WorkEvaluationResponse(
		WorkStatus status,
		String statusDescription,
		BigDecimal alignmentRmsMm,
		BigDecimal levelRmsMm
) {}