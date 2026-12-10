package ru.ccfit.nsu.navigator.dataservice.dto;

import java.util.List;

// Ответ со списком уникальных названий участков
public record DirectionsResponse(
		List<String> directions
) {}