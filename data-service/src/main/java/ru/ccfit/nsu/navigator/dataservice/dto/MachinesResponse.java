package ru.ccfit.nsu.navigator.dataservice.dto;

import java.util.List;

// Ответ со списком уникальных названий машин
public record MachinesResponse(
		List<String> machines
) {}