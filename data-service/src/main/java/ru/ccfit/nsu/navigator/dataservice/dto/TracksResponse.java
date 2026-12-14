package ru.ccfit.nsu.navigator.dataservice.dto;

import java.util.List;

// Ответ со списком уникальных пар перегона и номера пути
public record TracksResponse(
		List<TrackSummaryResponse> tracks
) {}