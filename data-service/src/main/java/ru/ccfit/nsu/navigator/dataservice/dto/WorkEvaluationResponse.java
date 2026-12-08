package ru.ccfit.nsu.navigator.dataservice.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;

import java.math.BigDecimal;

// Ответ со статусом, описанием ошибки и итоговой оценкой работы
@JsonInclude(JsonInclude.Include.NON_NULL)
public record WorkEvaluationResponse(
		WorkStatus status,
		@JsonProperty("status_description")
		String statusDescription,
		BigDecimal mark
) {}