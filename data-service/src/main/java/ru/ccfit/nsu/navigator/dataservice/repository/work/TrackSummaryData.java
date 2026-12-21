package ru.ccfit.nsu.navigator.dataservice.repository.work;

// Проекция пары названия перегона и номера пути из слоя хранения
public record TrackSummaryData(
		String peregon,
		String trackNumber
) {}