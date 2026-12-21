package ru.ccfit.nsu.navigator.dataservice.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.ccfit.nsu.navigator.dataservice.dto.MachineStatisticsResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.MachineSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.MachineWeeklyStatisticsResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.MachinesResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidFilterException;
import ru.ccfit.nsu.navigator.dataservice.exception.MachineNotFoundException;
import ru.ccfit.nsu.navigator.dataservice.repository.machine.MachineStatisticsData;
import ru.ccfit.nsu.navigator.dataservice.repository.machine.MachineStatisticsRepository;
import ru.ccfit.nsu.navigator.dataservice.repository.machine.MachineSummaryData;
import ru.ccfit.nsu.navigator.dataservice.repository.machine.MachineWeeklyMillimeters;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MachinesDataServiceTest {

	@Mock
	private WorkRepository workRepository;

	@Mock
	private MachineStatisticsRepository machineStatisticsRepository;

	private MachinesDataService service;

	@BeforeEach
	void setUp() {
		service = new MachinesDataService(workRepository, machineStatisticsRepository);
	}

	// Проверка выдачи списка уникальных машин со статусом DONE
	@Test
	void getMachines_shouldReturnSummaries() {
		List<MachineSummaryData> storedRows = List.of(
				new MachineSummaryData("Duomatic 09-32 CSM K", 44L),
				new MachineSummaryData("Duomatic 09-32 CSM K", 74L),
				new MachineSummaryData("КВЛ-П", 110L)
		);
		List<MachineSummaryResponse> expectedRows = List.of(
				new MachineSummaryResponse("Duomatic 09-32 CSM K", 44L),
				new MachineSummaryResponse("Duomatic 09-32 CSM K", 74L),
				new MachineSummaryResponse("КВЛ-П", 110L)
		);
		when(machineStatisticsRepository.findDistinctDoneWorkMachines(WorkStatus.DONE)).thenReturn(storedRows);

		MachinesResponse machines = service.getMachines();

		assertEquals(expectedRows, machines.machines());
		verify(machineStatisticsRepository).findDistinctDoneWorkMachines(WorkStatus.DONE);
	}

	// Проверка расчёта и округления статистики машины за период
	@Test
	void getMachineStatistics_shouldConvertUnitsAndRoundValues() {
		when(workRepository.existsByMachine_NameAndMachine_NumberAndStatus(
				"Duomatic 09-32 CSM K",
				44L,
				WorkStatus.DONE
		)).thenReturn(true);
		when(machineStatisticsRepository.findMachineStatistics(
				"Duomatic 09-32 CSM K",
				44L,
				LocalDateTime.of(2025, 9, 1, 0, 0),
				LocalDateTime.of(2025, 10, 1, 0, 0)
		)).thenReturn(new MachineStatisticsData(
				3L,
				new BigDecimal("16020"),
				new BigDecimal("3786875"),
				new BigDecimal("1.33005"),
				new BigDecimal("1.82504"),
				List.of(
						new MachineWeeklyMillimeters(LocalDate.of(2025, 9, 8), new BigDecimal("2670625")),
						new MachineWeeklyMillimeters(LocalDate.of(2025, 9, 15), new BigDecimal("1116250"))
				)
		));

		MachineStatisticsResponse response = service.getMachineStatistics(
				" Duomatic 09-32 CSM K ",
				44L,
				LocalDate.of(2025, 9, 1),
				LocalDate.of(2025, 9, 30)
		);

		assertEquals(new BigDecimal("4.45"), response.totalHours());
		assertEquals(new BigDecimal("3.787"), response.totalKilometers());
		assertEquals(3L, response.totalWorks());
		assertEquals(new BigDecimal("1.3301"), response.averageAlignmentRmsMm());
		assertEquals(new BigDecimal("1.8250"), response.averageLevelRmsMm());
		assertEquals(
				List.of(
						new MachineWeeklyStatisticsResponse(LocalDate.of(2025, 9, 8), new BigDecimal("2.671")),
						new MachineWeeklyStatisticsResponse(LocalDate.of(2025, 9, 15), new BigDecimal("1.116"))
				),
				response.weeklyKilometers()
		);
	}

	// Проверка выдачи нулевых агрегатов, отсутствующих средних оценок и пустого списка недель при отсутствии DONE-работ в периоде
	@Test
	void getMachineStatistics_whenNoDoneWorksInPeriod_shouldReturnZerosNullRmsAndEmptyWeeks() {
		when(workRepository.existsByMachine_NameAndMachine_NumberAndStatus(
				"Duomatic 09-32 CSM K",
				74L,
				WorkStatus.DONE
		)).thenReturn(true);
		when(machineStatisticsRepository.findMachineStatistics(
				"Duomatic 09-32 CSM K",
				74L,
				LocalDateTime.of(2025, 1, 1, 0, 0),
				LocalDateTime.of(2025, 2, 1, 0, 0)
		)).thenReturn(new MachineStatisticsData(
				0L,
				BigDecimal.ZERO,
				BigDecimal.ZERO,
				null,
				null,
				List.of()
		));

		MachineStatisticsResponse response = service.getMachineStatistics(
				"Duomatic 09-32 CSM K",
				74L,
				LocalDate.of(2025, 1, 1),
				LocalDate.of(2025, 1, 31)
		);

		assertEquals(new BigDecimal("0.00"), response.totalHours());
		assertEquals(new BigDecimal("0.000"), response.totalKilometers());
		assertEquals(0L, response.totalWorks());
		assertNull(response.averageAlignmentRmsMm());
		assertNull(response.averageLevelRmsMm());
		assertEquals(List.of(), response.weeklyKilometers());
	}

	// Проверка выброса MachineNotFoundException при отсутствии у машины работ в статусе DONE
	@Test
	void getMachineStatistics_whenMachineHasNoDoneWorks_shouldThrowMachineNotFoundException() {
		when(workRepository.existsByMachine_NameAndMachine_NumberAndStatus(
				"Unknown",
				999L,
				WorkStatus.DONE
		)).thenReturn(false);

		assertThrows(
				MachineNotFoundException.class,
				() -> service.getMachineStatistics("Unknown", 999L, null, null)
		);
		verify(machineStatisticsRepository, never()).findMachineStatistics(any(), any(), any(), any());
	}

	// Проверка валидации параметров статистики машины без обращения к БД
	@Test
	void getMachineStatistics_whenParametersInvalid_shouldThrowInvalidFilterException() {
		assertThrows(
				InvalidFilterException.class,
				() -> service.getMachineStatistics(null, 44L, null, null)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> service.getMachineStatistics("   ", 44L, null, null)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> service.getMachineStatistics("Duomatic 09-32 CSM K", null, null, null)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> service.getMachineStatistics("Duomatic 09-32 CSM K", -1L, null, null)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> service.getMachineStatistics(
						"Duomatic 09-32 CSM K",
						44L,
						LocalDate.of(2025, 9, 15),
						LocalDate.of(2025, 9, 1)
				)
		);
		verifyNoInteractions(workRepository, machineStatisticsRepository);
	}
}