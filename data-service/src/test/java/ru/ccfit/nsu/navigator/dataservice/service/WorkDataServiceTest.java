package ru.ccfit.nsu.navigator.dataservice.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkFilesStatusResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkFilesStatusTableResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorksTableResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidFilterException;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkFilesStatusData;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkQueryRepository;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkSummaryData;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkDataServiceTest {

	@Mock
	private WorkQueryRepository workQueryRepository;

	private WorkDataService service;

	@BeforeEach
	void setUp() {
		service = new WorkDataService(workQueryRepository);
	}

	// Проверка расчёта границ периода свыше года, нормализации фильтров и сборки метаданных пагинации
	@Test
	void getWorksTable_shouldAllowMultiYearPeriodAndMapPageMetadata() {
		LocalDate from = LocalDate.of(2020, 1, 1);
		LocalDate to = LocalDate.of(2026, 1, 1);
		List<WorkSummaryData> storedRows = List.of(
				new WorkSummaryData(
						1L,
						LocalDateTime.of(2025, 5, 10, 14, 30),
						"КВЛ-П",
						110L,
						"ТЯГУН - АЛАМБАЙ",
						"1",
						new BigDecimal("1250"),
						new BigDecimal("1.3300"),
						new BigDecimal("1.8200")
				)
		);
		List<WorkSummaryResponse> expectedRows = List.of(
				new WorkSummaryResponse(
						1L,
						LocalDateTime.of(2025, 5, 10, 14, 30),
						"КВЛ-П",
						110L,
						"ТЯГУН - АЛАМБАЙ",
						"1",
						new BigDecimal("1250"),
						new BigDecimal("1.3300"),
						new BigDecimal("1.8200")
				)
		);
		PageRequest pageable = PageRequest.of(1, 25);
		when(workQueryRepository.findDoneWorkSummaries(
				LocalDateTime.of(2020, 1, 1, 0, 0),
				LocalDateTime.of(2026, 1, 2, 0, 0),
				"КВЛ-П",
				110L,
				"ТЯГУН - АЛАМБАЙ",
				"1",
				Sort.Direction.ASC,
				null,
				pageable
		)).thenReturn(new PageImpl<>(storedRows, pageable, 55));

		WorksTableResponse response = service.getWorksTable(
				from,
				to,
				" КВЛ-П ",
				110L,
				" ТЯГУН - АЛАМБАЙ ",
				" 1 ",
				"asc",
				null,
				1,
				25
		);

		assertEquals(expectedRows, response.works());
		assertEquals(1, response.page());
		assertEquals(25, response.size());
		assertEquals(55L, response.totalElements());
		assertEquals(3, response.totalPages());
	}

	// Проверка вызова таблицы работ без дат и с пустыми строковыми фильтрами
	@Test
	void getWorksTable_whenDatesAndOptionalParamsOmitted_shouldPassNulls() {
		PageRequest pageable = PageRequest.of(0, 50);
		when(workQueryRepository.findDoneWorkSummaries(
				null,
				null,
				null,
				null,
				null,
				null,
				null,
				null,
				pageable
		)).thenReturn(new PageImpl<>(List.of(), pageable, 0));

		WorksTableResponse response = service.getWorksTable(null, null, "  ", null, "", "   ", null, "  ", 0, 50);

		assertEquals(List.of(), response.works());
		assertEquals(0, response.totalPages());
		assertEquals(0L, response.totalElements());
	}

	// Проверка отклонения некорректных фильтров, одновременной сортировки и пагинации без обращения к БД
	@Test
	void getWorksTable_whenFiltersInvalid_shouldThrowInvalidFilter() {
		assertThrows(
				InvalidFilterException.class,
				() -> service.getWorksTable(null, null, null, null, null, "1", null, null, 0, 50)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> service.getWorksTable(null, null, null, null, "   ", "1", null, null, 0, 50)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> service.getWorksTable(
						LocalDate.of(2025, 5, 10),
						LocalDate.of(2025, 5, 1),
						null, null, null, null, null, null, 0, 50
				)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> service.getWorksTable(null, null, null, -1L, null, null, null, null, 0, 50)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> service.getWorksTable(null, null, null, null, null, null, null, null, -1, 50)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> service.getWorksTable(null, null, null, null, null, null, null, null, 0, 0)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> service.getWorksTable(null, null, null, null, null, null, null, null, 0, 201)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> service.getWorksTable(null, null, null, null, null, null, "random", null, 0, 50)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> service.getWorksTable(null, null, null, null, null, null, null, "random", 0, 50)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> service.getWorksTable(null, null, null, null, null, null, "asc", "desc", 0, 50)
		);
		verifyNoInteractions(workQueryRepository);
	}

	// Проверка расчёта UTC-границ периода, разбора статуса без учёта регистра и сборки пагинации
	@Test
	void getWorkFilesStatus_shouldConvertDatesToUtcAndMapPageMetadata() {
		List<WorkFilesStatusData> storedRows = List.of(
				new WorkFilesStatusData(
						Instant.parse("2025-05-10T14:30:00Z"),
						1L,
						"#83000235",
						WorkStatus.DONE,
						null
				)
		);
		List<WorkFilesStatusResponse> expectedRows = List.of(
				new WorkFilesStatusResponse(
						Instant.parse("2025-05-10T14:30:00Z"),
						1L,
						"#83000235",
						WorkStatus.DONE,
						null
				)
		);
		PageRequest pageable = PageRequest.of(1, 25);
		when(workQueryRepository.findWorkFilesStatuses(
				Instant.parse("2025-01-01T00:00:00Z"),
				Instant.parse("2026-01-01T00:00:00Z"),
				WorkStatus.DONE,
				pageable
		)).thenReturn(new PageImpl<>(storedRows, pageable, 55));

		WorkFilesStatusTableResponse response = service.getWorkFilesStatus(
				LocalDate.of(2025, 1, 1),
				LocalDate.of(2025, 12, 31),
				" done ",
				1,
				25
		);

		assertEquals(expectedRows, response.works());
		assertEquals(1, response.page());
		assertEquals(25, response.size());
		assertEquals(55L, response.totalElements());
		assertEquals(3, response.totalPages());
	}

	// Проверка вызова таблицы статусов без периода и фильтра статуса
	@Test
	void getWorkFilesStatus_whenFiltersOmitted_shouldPassNulls() {
		PageRequest pageable = PageRequest.of(0, 50);
		when(workQueryRepository.findWorkFilesStatuses(null, null, null, pageable))
				.thenReturn(new PageImpl<>(List.of(), pageable, 0));

		WorkFilesStatusTableResponse response = service.getWorkFilesStatus(null, null, "  ", 0, 50);

		assertEquals(List.of(), response.works());
		assertEquals(0L, response.totalElements());
		assertEquals(0, response.totalPages());
	}

	// Проверка отклонения неверного периода, пагинации и неизвестного статуса без обращения к БД
	@Test
	void getWorkFilesStatus_whenParamsInvalid_shouldThrowInvalidFilterException() {
		assertThrows(
				InvalidFilterException.class,
				() -> service.getWorkFilesStatus(
						LocalDate.of(2025, 5, 10),
						LocalDate.of(2025, 5, 1),
						null, 0, 50
				)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> service.getWorkFilesStatus(null, null, "unknown", 0, 50)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> service.getWorkFilesStatus(null, null, null, -1, 50)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> service.getWorkFilesStatus(null, null, null, 0, 0)
		);
		assertThrows(
				InvalidFilterException.class,
				() -> service.getWorkFilesStatus(null, null, null, 0, 201)
		);
		verifyNoInteractions(workQueryRepository);
	}
}