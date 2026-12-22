package ru.ccfit.nsu.navigator.dataservice.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.ccfit.nsu.navigator.dataservice.dto.TracksResponse;
import ru.ccfit.nsu.navigator.dataservice.service.TrackDataService;

// Контроллер выдачи списка уникальных перегонов и путей с выполненными работами
@RestController
@RequestMapping("/api/tracks")
@Tag(name = "Tracks", description = "Операции для получения информации о жд путях")
public class TracksController {

	private final TrackDataService trackDataService;

	public TracksController(TrackDataService trackDataService) {
		this.trackDataService = trackDataService;
	}

	// Получение списка уникальных пар перегона и номера пути с выполненными работами
	@Operation(summary = "Получить список перегонов и путей")
	@GetMapping
	public ResponseEntity<TracksResponse> getTracks() {
		return ResponseEntity.ok(trackDataService.getTracks());
	}
}