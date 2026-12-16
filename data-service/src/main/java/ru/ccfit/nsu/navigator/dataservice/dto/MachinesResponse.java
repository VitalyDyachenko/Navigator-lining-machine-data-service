package ru.ccfit.nsu.navigator.dataservice.dto;

import java.util.List;

// Ответ со списком уникальных машин
public record MachinesResponse(
		List<MachineSummaryResponse> machines
) {}