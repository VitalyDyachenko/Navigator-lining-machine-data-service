package ru.ccfit.nsu.navigator.dataservice.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import ru.ccfit.nsu.navigator.dataservice.dto.UploadResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkEvaluationResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkFilesStatusTableResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorksTableResponse;
import ru.ccfit.nsu.navigator.dataservice.service.AnalysisResultsService;
import ru.ccfit.nsu.navigator.dataservice.service.WorkDataService;
import ru.ccfit.nsu.navigator.dataservice.service.WorkUploadService;

import java.io.IOException;
import java.time.LocalDate;

// Контроллер загрузки работ, чтения таблиц работ и получения результатов анализа
@RestController
@RequestMapping("/api/works")
@Tag(name = "Works", description = "Операции для загрузки работ, и чтения информации о работах")
public class WorksController {

	private final WorkUploadService workUploadService;
	private final WorkDataService workDataService;
	private final AnalysisResultsService analysisResultsService;

	public WorksController(
			WorkUploadService workUploadService,
			WorkDataService workDataService,
			AnalysisResultsService analysisResultsService
	) {
		this.workUploadService = workUploadService;
		this.workDataService = workDataService;
		this.analysisResultsService = analysisResultsService;
	}

	// Загрузка комплекта файлов работы и постановка задачи на анализ
	@Operation(summary = "Загрузить файлы работы")
	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<UploadResponse> uploadFiles(
			@RequestParam("surveyFile") MultipartFile surveyFile,
			@RequestParam("calculationFile") MultipartFile calculationFile,
			@RequestParam("correctionFile") MultipartFile correctionFile
	) throws IOException {
		Long id = workUploadService.saveFiles(surveyFile, calculationFile, correctionFile);
		return ResponseEntity.ok(new UploadResponse(id));
	}

	// Получение страницы таблицы выполненных работ с опциональной фильтрацией и сортировкой
	@Operation(summary = "Получить таблицу работ")
	@GetMapping
	public ResponseEntity<WorksTableResponse> getWorks(
			@Parameter(
					description = "Начальная дата периода (включительно, с 00:00:00) в формате YYYY-MM-DD; при отсутствии ограничение снизу не применяется",
					example = "2025-01-01"
			)
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@Parameter(
					description = "Конечная дата периода (включительно, до конца дня) в формате YYYY-MM-DD; не раньше from; при отсутствии ограничение сверху не применяется",
					example = "2025-12-31"
			)
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@Parameter(
					description = "Точное название машины из GET /api/machines; при отсутствии или пустом значении фильтр отключён"
			)
			@RequestParam(required = false) String machineName,
			@Parameter(
					description = "Номер машины из GET /api/machines; при отсутствии фильтр отключён"
			)
			@RequestParam(required = false) Long machineNumber,
			@Parameter(
					description = "Точное название перегона из GET /api/tracks; при отсутствии или пустом значении фильтр отключён"
			)
			@RequestParam(required = false) String peregonName,
			@Parameter(
					description = "Номер пути из GET /api/tracks (допустим только вместе с peregonName); при отсутствии или пустом значении фильтр отключён"
			)
			@RequestParam(required = false) String trackNumber,
			@Parameter(
					description = "Сортировка по оценке рихтовки (без учёта регистра, строки с null в конце); нельзя использовать одновременно с levelRmsMmSort",
					schema = @Schema(allowableValues = {"asc", "desc"})
			)
			@RequestParam(required = false) String alignmentRmsMmSort,
			@Parameter(
					description = "Сортировка по оценке уровня (без учёта регистра, строки с null в конце); нельзя использовать одновременно с alignmentRmsMmSort",
					schema = @Schema(allowableValues = {"asc", "desc"})
			)
			@RequestParam(required = false) String levelRmsMmSort,
			@Parameter(
					description = "Номер страницы (начиная с 0)",
					schema = @Schema(defaultValue = "0", minimum = "0")
			)
			@RequestParam(defaultValue = "0") int page,
			@Parameter(
					description = "Количество записей на странице (от 1 до 200)",
					schema = @Schema(defaultValue = "50", minimum = "1", maximum = "200")
			)
			@RequestParam(defaultValue = "50") int size
	) {
		return ResponseEntity.ok(
				workDataService.getWorksTable(
						from,
						to,
						machineName,
						machineNumber,
						peregonName,
						trackNumber,
						alignmentRmsMmSort,
						levelRmsMmSort,
						page,
						size
				)
		);
	}

	// Получение таблицы статусов обработки загруженных работ
	@Operation(summary = "Получить таблицу статусов работ")
	@GetMapping("/statuses")
	public ResponseEntity<WorkFilesStatusTableResponse> getWorkFilesStatus(
			@Parameter(
					description = "Начальная дата загрузки в UTC (включительно, с 00:00:00Z) в формате YYYY-MM-DD; при отсутствии ограничение снизу не применяется",
					example = "2025-01-01"
			)
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@Parameter(
					description = "Конечная дата загрузки в UTC (включительно, до конца дня) в формате YYYY-MM-DD; не раньше from; при отсутствии ограничение сверху не применяется",
					example = "2025-12-31"
			)
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@Parameter(
					description = "Фильтр по статусу обработки (без учёта регистра); при отсутствии возвращаются работы со всеми статусами",
					schema = @Schema(allowableValues = {"ANALYZING", "DONE", "ERROR"})
			)
			@RequestParam(required = false) String status,
			@Parameter(
					description = "Номер страницы (начиная с 0)",
					schema = @Schema(defaultValue = "0", minimum = "0")
			)
			@RequestParam(defaultValue = "0") int page,
			@Parameter(
					description = "Количество записей на странице (от 1 до 200)",
					schema = @Schema(defaultValue = "50", minimum = "1", maximum = "200")
			)
			@RequestParam(defaultValue = "50") int size
	) {
		return ResponseEntity.ok(workDataService.getWorkFilesStatus(from, to, status, page, size));
	}

	// Получение статуса обработки и оценок работы
	@Operation(summary = "Получить оценку работы")
	@GetMapping("/{id}/evaluation")
	public ResponseEntity<WorkEvaluationResponse> getWorkEvaluation(@PathVariable Long id) {
		return ResponseEntity.ok(analysisResultsService.getWorkEvaluation(id));
	}
}