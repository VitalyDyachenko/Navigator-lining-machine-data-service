package ru.ccfit.nsu.navigator.dataservice.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkEvaluationResponse;
import ru.ccfit.nsu.navigator.dataservice.service.AnalysisResultsService;

// Контроллер выдачи результатов анализа работ
@RestController
@RequestMapping("/api/works")
@Tag(name = "Analysis Results", description = "Операции для получения результатов анализа работ")
public class AnalysisResultsController {

	private final AnalysisResultsService service;

	public AnalysisResultsController(AnalysisResultsService service) {
		this.service = service;
	}

	// Получение статуса обработки и оценки работы
	@Operation(summary = "Получить оценку работы")
	@GetMapping("/{id}/evaluation")
	public ResponseEntity<WorkEvaluationResponse> getWorkEvaluation(@PathVariable Long id) {
		return ResponseEntity.ok(service.getWorkEvaluation(id));
	}
}