package ru.ccfit.nsu.navigator.dataservice.repository.machine;

// Проекция пары названия и номера машины из слоя хранения
public record MachineSummaryData(
		String name,
		Long number
) {}