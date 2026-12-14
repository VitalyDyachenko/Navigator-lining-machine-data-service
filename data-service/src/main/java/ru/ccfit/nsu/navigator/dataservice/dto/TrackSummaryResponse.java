package ru.ccfit.nsu.navigator.dataservice.dto;

// Пара названия перегона и номера пути
public record TrackSummaryResponse(
		String peregon,
		String trackNumber
) {}