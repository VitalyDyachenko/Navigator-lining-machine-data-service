package ru.ccfit.nsu.navigator.dataservice.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.ccfit.nsu.navigator.dataservice.dto.MachineStatisticsResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.MachinesResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.TracksResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorksTableResponse;
import ru.ccfit.nsu.navigator.dataservice.service.DataService;

import java.time.LocalDate;

// Контроллер выдачи распарсенных данных
@RestController
@RequestMapping("/api")
@Tag(name = "Data", description = "Операции для получения распарсенных данных работ")
public class DataController {

	private final DataService dataService;

	public DataController(DataService dataService) {
		this.dataService = dataService;
	}

	// Получение страницы таблицы выполненных работ с опциональной фильтрацией и сортировкой
	@Operation(summary = "Получить таблицу работ")
	@GetMapping("/works")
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
					description = "Сортировка по оценке (без учёта регистра); при отсутствии - по дате выправки по убыванию",
					schema = @Schema(allowableValues = {"asc", "desc"})
			)
			@RequestParam(required = false) String markSort,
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
				dataService.getWorksTable(from, to, machineName, machineNumber, peregonName, trackNumber, markSort, page, size)
		);
	}

	// Получение списка машин с названием и номером для фильтрации
	@Operation(summary = "Получить список машин")
	@GetMapping("/machines")
	public ResponseEntity<MachinesResponse> getMachines() {
		return ResponseEntity.ok(dataService.getMachines());
	}

	// Получение агрегированной и недельной статистики выполненных работ по машине за период
	@Operation(summary = "Получить статистику по машине")
	@GetMapping("/machines/statistics")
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
		return ResponseEntity.ok(dataService.getMachineStatistics(name, number, from, to));
	}

	// Получение списка уникальных пар перегона и номера пути с выполненными работами
	@Operation(summary = "Получить список перегонов и путей")
	@GetMapping("/tracks")
	public ResponseEntity<TracksResponse> getTracks() {
		return ResponseEntity.ok(dataService.getTracks());
	}
}