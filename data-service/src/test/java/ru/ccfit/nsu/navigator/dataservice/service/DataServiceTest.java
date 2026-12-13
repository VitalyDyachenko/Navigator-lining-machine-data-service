package ru.ccfit.nsu.navigator.dataservice.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import ru.ccfit.nsu.navigator.dataservice.dto.DirectionsResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.MachineSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.MachinesResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.MarkSortDirection;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorksTableResponse;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidFilterException;
import ru.ccfit.nsu.navigator.dataservice.exception.ServiceUnavailableException;
import ru.ccfit.nsu.navigator.dataservice.repository.machine.MachineRepository;
import ru.ccfit.nsu.navigator.dataservice.repository.railway.DirectionRepository;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
	private DirectionRepository directionRepository;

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
				directionRepository,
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
						"Новосибирск-Красноярск",
						new BigDecimal("8.50")
				)
		);
		PageRequest pageable = PageRequest.of(1, 25);
		when(workRepository.findDoneWorkSummaries(
				LocalDateTime.of(2020, 1, 1, 0, 0),
				LocalDateTime.of(2026, 1, 2, 0, 0),
				"КВЛ-П",
				110L,
				"Новосибирск-Красноярск",
				MarkSortDirection.ASC,
				pageable
		)).thenReturn(new PageImpl<>(rows, pageable, 55));

		WorksTableResponse response = dataService.getWorksTable(
				from,
				to,
				" КВЛ-П ",
				110L,
				" Новосибирск-Красноярск ",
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
				pageable
		)).thenReturn(new PageImpl<>(List.of(), pageable, 0));

		WorksTableResponse response = dataService.getWorksTable(null, null, "  ", null, "", null, 0, 50);

		assertEquals(List.of(), response.works());
		assertEquals(0, response.totalPages());
		assertEquals(0L, response.totalElements());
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
				() -> dataService.getWorksTable(null, null, null, -1L, null, null, 0, 50)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> dataService.getWorksTable(null, null, null, null, null, null, -1, 50)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> dataService.getWorksTable(null, null, null, null, null, null, 0, 0)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> dataService.getWorksTable(null, null, null, null, null, null, 0, 201)
		);
		verifyNoInteractions(transactionExecutor, workRepository);
	}

	// Проверка отклонения неизвестного значения сортировки по оценке
	@Test
	void getWorksTable_whenInvalidMarkSort_shouldThrowInvalidWorkFilter() {
		assertThrows(
				InvalidFilterException.class,
				() -> dataService.getWorksTable(null, null, null, null, null, "random", 0, 50)
		);
		verifyNoInteractions(transactionExecutor, workRepository);
	}

	// Проверка выдачи списков машин и участков
	@Test
	void getFilterOptions_shouldReturnMachinesAndDirections() {
		List<MachineSummaryResponse> machineRows = List.of(
				new MachineSummaryResponse("Duomatic 09-32 CSM K", 44L),
				new MachineSummaryResponse("Duomatic 09-32 CSM K", 74L),
				new MachineSummaryResponse("КВЛ-П", 110L)
		);
		when(machineRepository.findAllSummaries()).thenReturn(machineRows);
		when(directionRepository.findDistinctNames()).thenReturn(List.of("Новосибирск-Красноярск"));

		MachinesResponse machines = dataService.getMachines();
		DirectionsResponse directions = dataService.getDirectionNames();

		assertEquals(machineRows, machines.machines());
		assertEquals(List.of("Новосибирск-Красноярск"), directions.directions());
		verify(machineRepository).findAllSummaries();
		verify(directionRepository).findDistinctNames();
	}

	// Проверка проброса ServiceUnavailableException при недоступности БД
	@Test
	void methods_whenDatabaseDown_shouldPropagateServiceUnavailable() {
		doThrow(ServiceUnavailableException.database()).when(transactionExecutor).executeReadOnly(any());

		assertThrows(
				ServiceUnavailableException.class,
				() -> dataService.getWorksTable(null, null, null, null, null, null, 0, 50)
		);
		assertThrows(ServiceUnavailableException.class, () -> dataService.getMachines());
		assertThrows(ServiceUnavailableException.class, () -> dataService.getDirectionNames());
	}
}