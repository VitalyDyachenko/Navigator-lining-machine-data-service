package ru.ccfit.nsu.navigator.dataservice.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.ccfit.nsu.navigator.dataservice.dto.MachineStatisticsResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.MachinesResponse;
import ru.ccfit.nsu.navigator.dataservice.service.MachinesDataService;

import java.time.LocalDate;

// Контроллер выдачи списка путевых машин и статистики по ним
@RestController
@RequestMapping("/api/machines")
@Tag(name = "Machines", description = "Операции для получения информации о машинах")
public class MachinesController {

	private final MachinesDataService machinesDataService;

	public MachinesController(MachinesDataService machinesDataService) {
		this.machinesDataService = machinesDataService;
	}

	// Получение списка машин с названием и номером для фильтрации
	@Operation(summary = "Получить список машин")
	@GetMapping
	public ResponseEntity<MachinesResponse> getMachines() {
		return ResponseEntity.ok(machinesDataService.getMachines());
	}

	// Получение агрегированной и недельной статистики выполненных работ по машине за период
	@Operation(summary = "Получить статистику по машине")
	@GetMapping("/statistics")
	public ResponseEntity<MachineStatisticsResponse> getMachineStatistics(
			@Parameter(
					description = "Точное название машины из GET /api/machines",
					required = true,
					example = "Duomatic 09-32 CSM K"
			)
			@RequestParam String name,
			@Parameter(
					description = "Бортовой номер машины из GET /api/machines (неотрицательное целое число)",
					required = true,
					example = "44"
			)
			@RequestParam Long number,
			@Parameter(
					description = "Начальная дата периода (включительно, с 00:00:00) в формате YYYY-MM-DD; при отсутствии ограничение снизу не применяется",
					example = "2025-01-01"
			)
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@Parameter(
					description = "Конечная дата периода (включительно, до конца дня) в формате YYYY-MM-DD; не раньше from; при отсутствии ограничение сверху не применяется",
					example = "2025-12-31"
			)
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
	) {
		return ResponseEntity.ok(machinesDataService.getMachineStatistics(name, number, from, to));
	}
}