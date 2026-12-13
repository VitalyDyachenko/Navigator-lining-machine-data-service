package ru.ccfit.nsu.navigator.dataservice.dto;

import java.util.List;

// Ответ со списком уникальных названий перегонов
public record PeregonsResponse(
		List<String> peregons
) {}