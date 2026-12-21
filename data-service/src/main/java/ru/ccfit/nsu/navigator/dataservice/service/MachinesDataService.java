package ru.ccfit.nsu.navigator.dataservice.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.ccfit.nsu.navigator.dataservice.dto.MachineStatisticsResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.MachineSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.MachineWeeklyStatisticsResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.MachinesResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidFilterException;
import ru.ccfit.nsu.navigator.dataservice.exception.MachineNotFoundException;
import ru.ccfit.nsu.navigator.dataservice.repository.machine.MachineStatisticsData;
import ru.ccfit.nsu.navigator.dataservice.repository.machine.MachineStatisticsRepository;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

// Сервис чтения списка путевых машин и статистики по ним
@Service
@Transactional(readOnly = true)
public class MachinesDataService {

	private static final int HOURS_SCALE = 2;
	private static final int KILOMETERS_SCALE = 3;
	private static final int RMS_SCALE = 4;
	private static final BigDecimal SECONDS_PER_HOUR = new BigDecimal("3600");
	private static final BigDecimal MILLIMETERS_PER_KILOMETER = new BigDecimal("1000000");

	private final WorkRepository workRepository;
	private final MachineStatisticsRepository machineStatisticsRepository;

	public MachinesDataService(
			WorkRepository workRepository,
			MachineStatisticsRepository machineStatisticsRepository
	) {
		this.workRepository = workRepository;
		this.machineStatisticsRepository = machineStatisticsRepository;
	}

	// Получение списка уникальных машин, имеющих хотя бы одну работу в статусе DONE
	public MachinesResponse getMachines() {
		List<MachineSummaryResponse> machines = machineStatisticsRepository
				.findDistinctDoneWorkMachines(WorkStatus.DONE)
				.stream()
				.map(machine -> new MachineSummaryResponse(machine.name(), machine.number()))
				.toList();
		return new MachinesResponse(machines);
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

		if (!workRepository.existsByMachine_NameAndMachine_NumberAndStatus(
				normalizedName,
				number,
				WorkStatus.DONE
		)) {
			throw new MachineNotFoundException(normalizedName, number);
		}

		LocalDateTime fromInclusive = from != null ? from.atStartOfDay() : null;
		LocalDateTime toExclusive = to != null ? to.plusDays(1).atStartOfDay() : null;

		MachineStatisticsData data = machineStatisticsRepository.findMachineStatistics(
				normalizedName,
				number,
				fromInclusive,
				toExclusive
		);

		BigDecimal totalHours = toHours(data.totalSeconds());
		BigDecimal totalKilometers = toKilometers(data.totalMillimeters());
		BigDecimal averageAlignmentRmsMm = scaleRms(data.averageAlignmentRmsMm());
		BigDecimal averageLevelRmsMm = scaleRms(data.averageLevelRmsMm());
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
				averageAlignmentRmsMm,
				averageLevelRmsMm,
				weeklyKilometers
		);
	}

	private BigDecimal toHours(BigDecimal totalSeconds) {
		return totalSeconds.divide(SECONDS_PER_HOUR, HOURS_SCALE, RoundingMode.HALF_UP);
	}

	private BigDecimal toKilometers(BigDecimal totalMillimeters) {
		return totalMillimeters.divide(MILLIMETERS_PER_KILOMETER, KILOMETERS_SCALE, RoundingMode.HALF_UP);
	}

	private BigDecimal scaleRms(BigDecimal value) {
		return value != null ? value.setScale(RMS_SCALE, RoundingMode.HALF_UP) : null;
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

	private void validatePeriod(LocalDate from, LocalDate to) {
		if (from != null && to != null && from.isAfter(to)) {
			throw new InvalidFilterException("Start date 'from' must not be after end date 'to'");
		}
	}
}