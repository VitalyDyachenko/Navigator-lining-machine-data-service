package ru.ccfit.nsu.navigator.dataservice.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import ru.ccfit.nsu.navigator.dataservice.dto.MachineStatisticsResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.MachineSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.MachineWeeklyStatisticsResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.MachinesResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.MarkSortDirection;
import ru.ccfit.nsu.navigator.dataservice.dto.TrackSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.TracksResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorksTableResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.machine.MachineId;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidFilterException;
import ru.ccfit.nsu.navigator.dataservice.exception.MachineNotFoundException;
import ru.ccfit.nsu.navigator.dataservice.repository.machine.MachineRepository;
import ru.ccfit.nsu.navigator.dataservice.repository.work.MachineStatisticsData;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

// Сервис чтения распарсенных данных и статистики выполненных работ
@Service
public class DataService {

	public static final int DEFAULT_PAGE_SIZE = 50;
	public static final int MAX_PAGE_SIZE = 200;

	private static final int HOURS_SCALE = 2;
	private static final int KILOMETERS_SCALE = 3;
	private static final int MARK_SCALE = 2;
	private static final BigDecimal SECONDS_PER_HOUR = new BigDecimal("3600");
	private static final BigDecimal MILLIMETERS_PER_KILOMETER = new BigDecimal("1000000");

	private final WorkRepository workRepository;
	private final MachineRepository machineRepository;
	private final DatabaseTransactionExecutor transactionExecutor;

	public DataService(
			WorkRepository workRepository,
			MachineRepository machineRepository,
			DatabaseTransactionExecutor transactionExecutor
	) {
		this.workRepository = workRepository;
		this.machineRepository = machineRepository;
		this.transactionExecutor = transactionExecutor;
	}

	// Валидация параметров запроса и загрузка страницы таблицы работ со статусом DONE
	public WorksTableResponse getWorksTable(
			LocalDate from,
			LocalDate to,
			String machineName,
			Long machineNumber,
			String peregonName,
			String trackNumber,
			String markSortRaw,
			int page,
			int size
	) {
		validatePeriod(from, to);
		validateMachineNumber(machineNumber);
		validatePagination(page, size);
		MarkSortDirection markSort = MarkSortDirection.fromQueryParam(markSortRaw);
		String normalizedMachineName = normalizeOptionalFilter(machineName);
		String normalizedPeregonName = normalizeOptionalFilter(peregonName);
		String normalizedTrackNumber = normalizeOptionalFilter(trackNumber);
		validateTrackFilter(normalizedPeregonName, normalizedTrackNumber);

		LocalDateTime fromInclusive = from != null ? from.atStartOfDay() : null;
		LocalDateTime toExclusive = to != null ? to.plusDays(1).atStartOfDay() : null;
		Pageable pageable = PageRequest.of(page, size);

		Page<WorkSummaryResponse> result = transactionExecutor.executeReadOnly(() ->
				workRepository.findDoneWorkSummaries(
						fromInclusive,
						toExclusive,
						normalizedMachineName,
						machineNumber,
						normalizedPeregonName,
						normalizedTrackNumber,
						markSort,
						pageable
				)
		);
		return new WorksTableResponse(
				result.getContent(),
				result.getNumber(),
				result.getSize(),
				result.getTotalElements(),
				result.getTotalPages()
		);
	}

	// Расчёт агрегированной и недельной статистики выполненных работ машины за период
	public MachineStatisticsResponse getMachineStatistics(
			String name,
			Long number,
			LocalDate from,
			LocalDate to
	) {
		String normalizedName = normalizeRequiredMachineName(name);
		validateRequiredMachineNumber(number);
		validatePeriod(from, to);

		LocalDateTime fromInclusive = from != null ? from.atStartOfDay() : null;
		LocalDateTime toExclusive = to != null ? to.plusDays(1).atStartOfDay() : null;

		MachineStatisticsData data = transactionExecutor.executeReadOnly(() -> {
			if (!machineRepository.existsById(new MachineId(normalizedName, number))) {
				throw new MachineNotFoundException(normalizedName, number);
			}
			return workRepository.findMachineStatistics(
					normalizedName,
					number,
					fromInclusive,
					toExclusive
			);
		});

		BigDecimal totalHours = toHours(data.totalSeconds());
		BigDecimal totalKilometers = toKilometers(data.totalMillimeters());
		BigDecimal averageMark = data.averageMark() != null
				? data.averageMark().setScale(MARK_SCALE, RoundingMode.HALF_UP)
				: null;
		List<MachineWeeklyStatisticsResponse> weeklyKilometers = data.weeklyMillimeters().stream()
				.map(week -> new MachineWeeklyStatisticsResponse(
						week.weekStart(),
						toKilometers(week.totalMillimeters())
				))
				.toList();

		return new MachineStatisticsResponse(
				totalHours,
				totalKilometers,
				data.totalWorks(),
				averageMark,
				weeklyKilometers
		);
	}

	// Получение списка уникальных машин с названием и номером
	public MachinesResponse getMachines() {
		List<MachineSummaryResponse> machines = transactionExecutor.executeReadOnly(machineRepository::findAllSummaries);
		return new MachinesResponse(machines);
	}

	// Получение списка уникальных пар перегона и номера пути для фильтрации
	public TracksResponse getTracks() {
		List<TrackSummaryResponse> tracks = transactionExecutor.executeReadOnly(
				() -> workRepository.findDistinctDoneWorkTracks(WorkStatus.DONE)
		);
		return new TracksResponse(tracks);
	}

	private BigDecimal toHours(BigDecimal totalSeconds) {
		return totalSeconds.divide(SECONDS_PER_HOUR, HOURS_SCALE, RoundingMode.HALF_UP);
	}

	private BigDecimal toKilometers(BigDecimal totalMillimeters) {
		return totalMillimeters.divide(MILLIMETERS_PER_KILOMETER, KILOMETERS_SCALE, RoundingMode.HALF_UP);
	}

	private String normalizeRequiredMachineName(String name) {
		if (name == null || name.isBlank()) {
			throw new InvalidFilterException("Machine name 'name' must not be blank");
		}
		return name.trim();
	}

	private void validateRequiredMachineNumber(Long number) {
		if (number == null || number < 0) {
			throw new InvalidFilterException("Machine number 'number' must not be negative");
		}
	}

	private void validateTrackFilter(String peregonName, String trackNumber) {
		if (trackNumber != null && peregonName == null) {
			throw new InvalidFilterException("Track number 'trackNumber' requires 'peregonName' to be specified");
		}
	}

	private void validatePeriod(LocalDate from, LocalDate to) {
		if (from != null && to != null && from.isAfter(to)) {
			throw new InvalidFilterException("Start date 'from' must not be after end date 'to'");
		}
	}

	private void validateMachineNumber(Long machineNumber) {
		if (machineNumber != null && machineNumber < 0) {
			throw new InvalidFilterException("Machine number 'machineNumber' must not be negative");
		}
	}

	private void validatePagination(int page, int size) {
		if (page < 0) {
			throw new InvalidFilterException("Page index 'page' must not be negative");
		}
		if (size < 1 || size > MAX_PAGE_SIZE) {
			throw new InvalidFilterException("Page size 'size' must be between 1 and " + MAX_PAGE_SIZE);
		}
	}

	private String normalizeOptionalFilter(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.trim();
	}
}