package ru.ccfit.nsu.navigator.dataservice.dto;

// Пара названия и номера машины
public record MachineSummaryResponse(
		String name,
		Long number
) {}