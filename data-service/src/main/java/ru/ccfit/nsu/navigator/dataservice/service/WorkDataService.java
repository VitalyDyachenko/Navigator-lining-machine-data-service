package ru.ccfit.nsu.navigator.dataservice.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkFilesStatusResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkFilesStatusTableResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorksTableResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidFilterException;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkFilesStatusData;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkQueryRepository;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkSummaryData;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;

// Сервис чтения таблиц выполненных работ и статусов загрузки работ
@Service
@Transactional(readOnly = true)
public class WorkDataService {

	public static final int DEFAULT_PAGE_SIZE = 50;
	public static final int MAX_PAGE_SIZE = 200;

	private final WorkQueryRepository workQueryRepository;

	public WorkDataService(WorkQueryRepository workQueryRepository) {
		this.workQueryRepository = workQueryRepository;
	}

	// Валидация параметров запроса и загрузка страницы таблицы работ со статусом DONE
	public WorksTableResponse getWorksTable(
			LocalDate from,
			LocalDate to,
			String machineName,
			Long machineNumber,
			String peregonName,
			String trackNumber,
			String alignmentRmsMmSortRaw,
			String levelRmsMmSortRaw,
			int page,
			int size
	) {
		validatePeriod(from, to);
		validateMachineNumber(machineNumber);
		validatePagination(page, size);
		SortDirection alignmentRmsMmSort = SortDirection.fromQueryParam(
				alignmentRmsMmSortRaw,
				"alignmentRmsMmSort"
		);
		SortDirection levelRmsMmSort = SortDirection.fromQueryParam(
				levelRmsMmSortRaw,
				"levelRmsMmSort"
		);
		validateSortParameters(alignmentRmsMmSort, levelRmsMmSort);
		String normalizedMachineName = normalizeOptionalFilter(machineName);
		String normalizedPeregonName = normalizeOptionalFilter(peregonName);
		String normalizedTrackNumber = normalizeOptionalFilter(trackNumber);
		validateTrackFilter(normalizedPeregonName, normalizedTrackNumber);

		LocalDateTime fromInclusive = from != null ? from.atStartOfDay() : null;
		LocalDateTime toExclusive = to != null ? to.plusDays(1).atStartOfDay() : null;
		Pageable pageable = PageRequest.of(page, size);

		Page<WorkSummaryData> result = workQueryRepository.findDoneWorkSummaries(
				fromInclusive,
				toExclusive,
				normalizedMachineName,
				machineNumber,
				normalizedPeregonName,
				normalizedTrackNumber,
				toSpringDirection(alignmentRmsMmSort),
				toSpringDirection(levelRmsMmSort),
				pageable
		);
		List<WorkSummaryResponse> content = result.getContent().stream()
				.map(row -> new WorkSummaryResponse(
						row.id(),
						row.date(),
						row.machine(),
						row.machineNumber(),
						row.peregon(),
						row.trackNumber(),
						row.metersPerHour(),
						row.alignmentRmsMm(),
						row.levelRmsMm()
				))
				.toList();
		return new WorksTableResponse(
				content,
				result.getNumber(),
				result.getSize(),
				result.getTotalElements(),
				result.getTotalPages()
		);
	}

	private Sort.Direction toSpringDirection(SortDirection direction) {
		if (direction == null) {
			return null;
		}
		return direction == SortDirection.ASC ? Sort.Direction.ASC : Sort.Direction.DESC;
	}


	// Валидация параметров и загрузка страницы таблицы статусов загрузки работ в UTC
	public WorkFilesStatusTableResponse getWorkFilesStatus(
			LocalDate from,
			LocalDate to,
			String statusRaw,
			int page,
			int size
	) {
		validatePeriod(from, to);
		validatePagination(page, size);
		WorkStatus status = parseStatusFilter(statusRaw);

		Instant fromInclusive = from != null ? from.atStartOfDay(ZoneOffset.UTC).toInstant() : null;
		Instant toExclusive = to != null ? to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant() : null;
		Pageable pageable = PageRequest.of(page, size);

		Page<WorkFilesStatusData> result = workQueryRepository.findWorkFilesStatuses(
				fromInclusive,
				toExclusive,
				status,
				pageable
		);
		List<WorkFilesStatusResponse> content = result.getContent().stream()
				.map(row -> new WorkFilesStatusResponse(
						row.uploadTime(),
						row.id(),
						row.filename(),
						row.status(),
						row.statusDescription()
				))
				.toList();
		return new WorkFilesStatusTableResponse(
				content,
				result.getNumber(),
				result.getSize(),
				result.getTotalElements(),
				result.getTotalPages()
		);
	}

	private void validateSortParameters(
			SortDirection alignmentRmsMmSort,
			SortDirection levelRmsMmSort
	) {
		if (alignmentRmsMmSort != null && levelRmsMmSort != null) {
			throw new InvalidFilterException(
					"Parameters 'alignmentRmsMmSort' and 'levelRmsMmSort' cannot be used together"
			);
		}
	}

	private void validatePeriod(LocalDate from, LocalDate to) {
		if (from != null && to != null && from.isAfter(to)) {
			throw new InvalidFilterException("Start date 'from' must not be after end date 'to'");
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

	private void validateMachineNumber(Long machineNumber) {
		if (machineNumber != null && machineNumber < 0) {
			throw new InvalidFilterException("Machine number 'machineNumber' must not be negative");
		}
	}

	private void validateTrackFilter(String peregonName, String trackNumber) {
		if (trackNumber != null && peregonName == null) {
			throw new InvalidFilterException("Track number 'trackNumber' requires 'peregonName' to be specified");
		}
	}

	private String normalizeOptionalFilter(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.trim();
	}

	private WorkStatus parseStatusFilter(String statusRaw) {
		if (statusRaw == null || statusRaw.isBlank()) {
			return null;
		}
		String normalized = statusRaw.trim().toUpperCase(Locale.ROOT);
		return switch (normalized) {
			case "ANALYZING" -> WorkStatus.ANALYZING;
			case "DONE" -> WorkStatus.DONE;
			case "ERROR" -> WorkStatus.ERROR;
			default -> throw new InvalidFilterException(
					"Invalid status value: '" + statusRaw + "'. Allowed values: ANALYZING, DONE, ERROR"
			);
		};
	}
}