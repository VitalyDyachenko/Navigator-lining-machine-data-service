package ru.ccfit.nsu.navigator.dataservice.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import ru.ccfit.nsu.navigator.dataservice.dto.DirectionsResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.MachineSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.MachinesResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.MarkSortDirection;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorksTableResponse;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidFilterException;
import ru.ccfit.nsu.navigator.dataservice.repository.machine.MachineRepository;
import ru.ccfit.nsu.navigator.dataservice.repository.railway.DirectionRepository;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

// Сервис чтения распарсенных данных выполненных работ
@Service
public class DataService {

	public static final int DEFAULT_PAGE_SIZE = 50;
	public static final int MAX_PAGE_SIZE = 200;

	private final WorkRepository workRepository;
	private final MachineRepository machineRepository;
	private final DirectionRepository directionRepository;
	private final DatabaseTransactionExecutor transactionExecutor;

	public DataService(
			WorkRepository workRepository,
			MachineRepository machineRepository,
			DirectionRepository directionRepository,
			DatabaseTransactionExecutor transactionExecutor
	) {
		this.workRepository = workRepository;
		this.machineRepository = machineRepository;
		this.directionRepository = directionRepository;
		this.transactionExecutor = transactionExecutor;
	}

	// Валидация параметров запроса и загрузка страницы таблицы работ со статусом DONE
	public WorksTableResponse getWorksTable(
			LocalDate from,
			LocalDate to,
			String machineName,
			Long machineNumber,
			String directionName,
			String markSortRaw,
			int page,
			int size
	) {
		validatePeriod(from, to);
		validateMachineNumber(machineNumber);
		validatePagination(page, size);
		MarkSortDirection markSort = MarkSortDirection.fromQueryParam(markSortRaw);
		String normalizedMachineName = normalizeOptionalFilter(machineName);
		String normalizedDirectionName = normalizeOptionalFilter(directionName);

		LocalDateTime fromInclusive = from != null ? from.atStartOfDay() : null;
		LocalDateTime toExclusive = to != null ? to.plusDays(1).atStartOfDay() : null;
		Pageable pageable = PageRequest.of(page, size);

		Page<WorkSummaryResponse> result = transactionExecutor.executeReadOnly(() ->
				workRepository.findDoneWorkSummaries(
						fromInclusive,
						toExclusive,
						normalizedMachineName,
						machineNumber,
						normalizedDirectionName,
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

	// Получение списка уникальных машин с названием и номером
	public MachinesResponse getMachines() {
		List<MachineSummaryResponse> machines = transactionExecutor.executeReadOnly(machineRepository::findAllSummaries);
		return new MachinesResponse(machines);
	}

	// Получение списка уникальных названий участков для выпадающего фильтра
	public DirectionsResponse getDirectionNames() {
		List<String> directions = transactionExecutor.executeReadOnly(directionRepository::findDistinctNames);
		return new DirectionsResponse(directions);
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