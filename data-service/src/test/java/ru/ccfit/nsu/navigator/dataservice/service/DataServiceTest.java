package ru.ccfit.nsu.navigator.dataservice.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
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
import ru.ccfit.nsu.navigator.dataservice.exception.ServiceUnavailableException;
import ru.ccfit.nsu.navigator.dataservice.repository.machine.MachineRepository;
import ru.ccfit.nsu.navigator.dataservice.repository.work.MachineStatisticsData;
import ru.ccfit.nsu.navigator.dataservice.repository.work.MachineWeeklyMillimeters;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DataServiceTest {

	@Mock
	private WorkRepository workRepository;

	@Mock
	private MachineRepository machineRepository;

	@Mock
	private DatabaseTransactionExecutor transactionExecutor;

	private DataService dataService;

	@BeforeEach
	void setUp() {
		lenient().when(transactionExecutor.executeReadOnly(any()))
				.thenAnswer(invocation -> invocation.<Supplier<?>>getArgument(0).get());
		dataService = new DataService(
				workRepository,
				machineRepository,
				transactionExecutor
		);
	}

	// Проверка расчёта границ периода свыше года, нормализации фильтров и сборки метаданных пагинации
	@Test
	void getWorksTable_shouldAllowMultiYearPeriodAndMapPageMetadata() {
		LocalDate from = LocalDate.of(2020, 1, 1);
		LocalDate to = LocalDate.of(2026, 1, 1);
		List<WorkSummaryResponse> rows = List.of(
				new WorkSummaryResponse(
						1L,
						LocalDateTime.of(2025, 5, 10, 14, 30),
						"КВЛ-П",
						110L,
						"ТЯГУН - АЛАМБАЙ",
						"1",
						new BigDecimal("1250"),
						new BigDecimal("8.50")
				)
		);
		PageRequest pageable = PageRequest.of(1, 25);
		when(workRepository.findDoneWorkSummaries(
				LocalDateTime.of(2020, 1, 1, 0, 0),
				LocalDateTime.of(2026, 1, 2, 0, 0),
				"КВЛ-П",
				110L,
				"ТЯГУН - АЛАМБАЙ",
				"1",
				MarkSortDirection.ASC,
				pageable
		)).thenReturn(new PageImpl<>(rows, pageable, 55));

		WorksTableResponse response = dataService.getWorksTable(
				from,
				to,
				" КВЛ-П ",
				110L,
				" ТЯГУН - АЛАМБАЙ ",
				" 1 ",
				"asc",
				1,
				25
		);

		assertEquals(rows, response.works());
		assertEquals(1, response.page());
		assertEquals(25, response.size());
		assertEquals(55L, response.totalElements());
		assertEquals(3, response.totalPages());
	}

	// Проверка вызова без дат и с пустыми строковыми фильтрами
	@Test
	void getWorksTable_whenDatesAndOptionalParamsOmitted_shouldPassNulls() {
		PageRequest pageable = PageRequest.of(0, 50);
		when(workRepository.findDoneWorkSummaries(
				null,
				null,
				null,
				null,
				null,
				null,
				null,
				pageable
		)).thenReturn(new PageImpl<>(List.of(), pageable, 0));

		WorksTableResponse response = dataService.getWorksTable(null, null, "  ", null, "", "   ", null, 0, 50);

		assertEquals(List.of(), response.works());
		assertEquals(0, response.totalPages());
		assertEquals(0L, response.totalElements());
	}

	// Проверка отклонения номера пути без указанного перегона
	@Test
	void getWorksTable_whenTrackNumberWithoutPeregonName_shouldThrowInvalidFilter() {
		assertThrows(
				InvalidFilterException.class,
				() -> dataService.getWorksTable(null, null, null, null, null, "1", null, 0, 50)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> dataService.getWorksTable(null, null, null, null, "   ", "1", null, 0, 50)
		);
		verifyNoInteractions(transactionExecutor, workRepository);
	}

	// Проверка отклонения инвертированного диапазона дат без обращения к БД
	@Test
	void getWorksTable_whenFromAfterTo_shouldThrowInvalidWorkFilter() {
		assertThrows(
				InvalidFilterException.class,
				() -> dataService.getWorksTable(
						LocalDate.of(2025, 5, 10),
						LocalDate.of(2025, 5, 1),
						null,
						null,
						null,
						null,
						null,
						0,
						50
				)
		);
		verifyNoInteractions(transactionExecutor, workRepository);
	}

	// Проверка отклонения отрицательного номера машины и некорректных параметров пагинации
	@Test
	void getWorksTable_whenMachineNumberOrPaginationInvalid_shouldThrowInvalidWorkFilter() {
		assertThrows(
				InvalidFilterException.class,
				() -> dataService.getWorksTable(null, null, null, -1L, null, null, null, 0, 50)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> dataService.getWorksTable(null, null, null, null, null, null, null, -1, 50)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> dataService.getWorksTable(null, null, null, null, null, null, null, 0, 0)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> dataService.getWorksTable(null, null, null, null, null, null, null, 0, 201)
		);
		verifyNoInteractions(transactionExecutor, workRepository);
	}

	// Проверка отклонения неизвестного значения сортировки по оценке
	@Test
	void getWorksTable_whenInvalidMarkSort_shouldThrowInvalidWorkFilter() {
		assertThrows(
				InvalidFilterException.class,
				() -> dataService.getWorksTable(null, null, null, null, null, null, "random", 0, 50)
		);
		verifyNoInteractions(transactionExecutor, workRepository);
	}

	// Проверка расчёта и округления статистики машины за период
	@Test
	void getMachineStatistics_shouldConvertUnitsAndRoundValues() {
		MachineId machineId = new MachineId("Duomatic 09-32 CSM K", 44L);
		when(machineRepository.existsById(machineId)).thenReturn(true);
		when(workRepository.findMachineStatistics(
				"Duomatic 09-32 CSM K",
				44L,
				LocalDateTime.of(2025, 9, 1, 0, 0),
				LocalDateTime.of(2025, 10, 1, 0, 0)
		)).thenReturn(new MachineStatisticsData(
				3L,
				new BigDecimal("16020"),
				new BigDecimal("3786875"),
				new BigDecimal("8.755"),
				List.of(
						new MachineWeeklyMillimeters(LocalDate.of(2025, 9, 8), new BigDecimal("2670625")),
						new MachineWeeklyMillimeters(LocalDate.of(2025, 9, 15), new BigDecimal("1116250"))
				)
		));

		MachineStatisticsResponse response = dataService.getMachineStatistics(
				" Duomatic 09-32 CSM K ",
				44L,
				LocalDate.of(2025, 9, 1),
				LocalDate.of(2025, 9, 30)
		);

		assertEquals(new BigDecimal("4.45"), response.totalHours());
		assertEquals(new BigDecimal("3.787"), response.totalKilometers());
		assertEquals(3L, response.totalWorks());
		assertEquals(new BigDecimal("8.76"), response.averageMark());
		assertEquals(
				List.of(
						new MachineWeeklyStatisticsResponse(LocalDate.of(2025, 9, 8), new BigDecimal("2.671")),
						new MachineWeeklyStatisticsResponse(LocalDate.of(2025, 9, 15), new BigDecimal("1.116"))
				),
				response.weeklyKilometers()
		);
	}

	// Проверка выдачи нулевых агрегатов, отсутствующей средней оценки и пустого списка недель
	@Test
	void getMachineStatistics_whenNoDoneWorksInPeriod_shouldReturnZerosNullMarkAndEmptyWeeks() {
		MachineId machineId = new MachineId("Duomatic 09-32 CSM K", 74L);
		when(machineRepository.existsById(machineId)).thenReturn(true);
		when(workRepository.findMachineStatistics(
				"Duomatic 09-32 CSM K",
				74L,
				null,
				null
		)).thenReturn(new MachineStatisticsData(
				0L,
				BigDecimal.ZERO,
				BigDecimal.ZERO,
				null,
				List.of()
		));

		MachineStatisticsResponse response = dataService.getMachineStatistics(
				"Duomatic 09-32 CSM K",
				74L,
				null,
				null
		);

		assertEquals(new BigDecimal("0.00"), response.totalHours());
		assertEquals(new BigDecimal("0.000"), response.totalKilometers());
		assertEquals(0L, response.totalWorks());
		assertNull(response.averageMark());
		assertEquals(List.of(), response.weeklyKilometers());
	}

	// Проверка выброса MachineNotFoundException при отсутствии машины в справочнике
	@Test
	void getMachineStatistics_whenMachineNotFound_shouldThrowMachineNotFoundException() {
		MachineId machineId = new MachineId("Unknown", 999L);
		when(machineRepository.existsById(machineId)).thenReturn(false);

		assertThrows(
				MachineNotFoundException.class,
				() -> dataService.getMachineStatistics("Unknown", 999L, null, null)
		);
		verifyNoInteractions(workRepository);
	}

	// Проверка валидации параметров статистики машины без обращения к БД
	@Test
	void getMachineStatistics_whenParametersInvalid_shouldThrowInvalidFilterException() {
		assertThrows(
				InvalidFilterException.class,
				() -> dataService.getMachineStatistics(null, 44L, null, null)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> dataService.getMachineStatistics("   ", 44L, null, null)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> dataService.getMachineStatistics("Duomatic 09-32 CSM K", null, null, null)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> dataService.getMachineStatistics("Duomatic 09-32 CSM K", -1L, null, null)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> dataService.getMachineStatistics(
						"Duomatic 09-32 CSM K",
						44L,
						LocalDate.of(2025, 9, 15),
						LocalDate.of(2025, 9, 1)
				)
		);
		verifyNoInteractions(transactionExecutor, machineRepository, workRepository);
	}

	// Проверка выдачи списков машин и пар перегона с номером пути
	@Test
	void getFilterOptions_shouldReturnMachinesAndTracks() {
		List<MachineSummaryResponse> machineRows = List.of(
				new MachineSummaryResponse("Duomatic 09-32 CSM K", 44L),
				new MachineSummaryResponse("Duomatic 09-32 CSM K", 74L),
				new MachineSummaryResponse("КВЛ-П", 110L)
		);
		List<TrackSummaryResponse> trackRows = List.of(
				new TrackSummaryResponse("ТЯГУН - АЛАМБАЙ", "1"),
				new TrackSummaryResponse("ТЯГУН - АЛАМБАЙ", "2")
		);
		when(machineRepository.findAllSummaries()).thenReturn(machineRows);
		when(workRepository.findDistinctDoneWorkTracks(WorkStatus.DONE)).thenReturn(trackRows);

		MachinesResponse machines = dataService.getMachines();
		TracksResponse tracks = dataService.getTracks();

		assertEquals(machineRows, machines.machines());
		assertEquals(trackRows, tracks.tracks());
		verify(machineRepository).findAllSummaries();
		verify(workRepository).findDistinctDoneWorkTracks(WorkStatus.DONE);
	}

	// Проверка проброса ServiceUnavailableException при недоступности БД
	@Test
	void methods_whenDatabaseDown_shouldPropagateServiceUnavailable() {
		doThrow(ServiceUnavailableException.database()).when(transactionExecutor).executeReadOnly(any());

		assertThrows(
				ServiceUnavailableException.class,
				() -> dataService.getWorksTable(null, null, null, null, null, null, null, 0, 50)
		);
		assertThrows(
				ServiceUnavailableException.class,
				() -> dataService.getMachineStatistics("Duomatic 09-32 CSM K", 44L, null, null)
		);
		assertThrows(ServiceUnavailableException.class, () -> dataService.getMachines());
		assertThrows(ServiceUnavailableException.class, () -> dataService.getTracks());
	}
}