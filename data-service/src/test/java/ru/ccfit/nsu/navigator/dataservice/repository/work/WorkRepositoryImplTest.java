package ru.ccfit.nsu.navigator.dataservice.repository.work;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import ru.ccfit.nsu.navigator.dataservice.dto.MarkSortDirection;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkFilesStatusResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class WorkRepositoryImplTest {

	@Mock
	private EntityManager entityManager;

	@Mock
	private TypedQuery<Long> countQuery;

	@Mock
	private TypedQuery<WorkSummaryResponse> dataQuery;

	@Mock
	private TypedQuery<WorkFilesStatusResponse> statusDataQuery;

	@Mock
	private Query summaryStatsQuery;

	@Mock
	private Query hoursStatsQuery;

	@Mock
	private Query weeklyStatsQuery;

	private WorkRepositoryImpl repository;

	@BeforeEach
	void setUp() {
		repository = new WorkRepositoryImpl(entityManager);
		lenient().when(entityManager.createQuery(anyString(), eq(Long.class))).thenReturn(countQuery);
		lenient().when(entityManager.createQuery(anyString(), eq(WorkSummaryResponse.class))).thenReturn(dataQuery);
		lenient().when(entityManager.createQuery(anyString(), eq(WorkFilesStatusResponse.class))).thenReturn(statusDataQuery);
		lenient().when(countQuery.getSingleResult()).thenReturn(1L);
		lenient().when(dataQuery.getResultList()).thenReturn(List.of(
				new WorkSummaryResponse(
						1L,
						LocalDateTime.of(2025, 1, 17, 14, 55),
						"КВЛ-П",
						110L,
						"Новосибирск-Красноярск",
						new BigDecimal("8.50")
				)
		));
		lenient().when(statusDataQuery.getResultList()).thenReturn(List.of(
				new WorkFilesStatusResponse(
						Instant.parse("2025-01-17T14:55:00Z"),
						1L,
						"#83000235",
						WorkStatus.DONE,
						null,
						new BigDecimal("8.50")
				)
		));

		lenient().when(entityManager.createNativeQuery(
				argThat(sql -> sql != null && sql.contains("AVG(w.mark)"))
		)).thenReturn(summaryStatsQuery);
		lenient().when(entityManager.createNativeQuery(
				argThat(sql -> sql != null && sql.contains("EXTRACT(EPOCH"))
		)).thenReturn(hoursStatsQuery);
		lenient().when(entityManager.createNativeQuery(
				argThat(sql -> sql != null && sql.contains("date_trunc('week'"))
		)).thenReturn(weeklyStatsQuery);
	}

	// Проверка построения запроса без дат, опциональных фильтров и сортировки по оценке
	@Test
	void findDoneWorkSummaries_withoutDatesFiltersAndSort_shouldOmitOptionalPredicatesAndPaginate() {
		Page<WorkSummaryResponse> result = repository.findDoneWorkSummaries(
				null,
				null,
				null,
				null,
				null,
				null,
				PageRequest.of(0, 50)
		);

		assertEquals(1, result.getContent().size());
		assertEquals(1L, result.getTotalElements());

		ArgumentCaptor<String> jpqlCaptor = ArgumentCaptor.forClass(String.class);
		verify(entityManager).createQuery(jpqlCaptor.capture(), eq(WorkSummaryResponse.class));
		String jpql = jpqlCaptor.getValue();

		assertFalse(jpql.contains("c.correctionTime >= :fromInclusive"));
		assertFalse(jpql.contains("c.correctionTime < :toExclusive"));
		assertFalse(jpql.contains("m.name = :machineName"));
		assertFalse(jpql.contains("m.number = :machineNumber"));
		assertFalse(jpql.contains("d.name = :directionName"));
		assertTrue(jpql.endsWith("ORDER BY c.correctionTime DESC, w.id DESC"));

		verify(countQuery).setParameter("status", WorkStatus.DONE);
		verify(dataQuery).setParameter("status", WorkStatus.DONE);
		verify(dataQuery).setFirstResult(0);
		verify(dataQuery).setMaxResults(50);
	}

	// Проверка включения всех фильтров, сортировки по возрастанию оценки и смещения страницы
	@Test
	void findDoneWorkSummaries_withDatesFiltersAscSortAndPage_shouldApplyOffsetAndLimit() {
		LocalDateTime from = LocalDateTime.of(2020, 1, 1, 0, 0);
		LocalDateTime to = LocalDateTime.of(2026, 1, 1, 0, 0);
		lenient().when(countQuery.getSingleResult()).thenReturn(120L);

		Page<WorkSummaryResponse> result = repository.findDoneWorkSummaries(
				from,
				to,
				"КВЛ-П",
				74L,
				"Новосибирск-Красноярск",
				MarkSortDirection.ASC,
				PageRequest.of(2, 25)
		);

		assertEquals(120L, result.getTotalElements());
		assertEquals(5, result.getTotalPages());

		ArgumentCaptor<String> jpqlCaptor = ArgumentCaptor.forClass(String.class);
		verify(entityManager).createQuery(jpqlCaptor.capture(), eq(WorkSummaryResponse.class));
		String jpql = jpqlCaptor.getValue();

		assertTrue(jpql.contains("AND c.correctionTime >= :fromInclusive"));
		assertTrue(jpql.contains("AND c.correctionTime < :toExclusive"));
		assertTrue(jpql.contains("AND m.name = :machineName"));
		assertTrue(jpql.contains("AND m.number = :machineNumber"));
		assertTrue(jpql.contains("AND d.name = :directionName"));
		assertTrue(jpql.endsWith("ORDER BY w.mark ASC, c.correctionTime DESC, w.id DESC"));

		verify(dataQuery).setParameter("fromInclusive", from);
		verify(dataQuery).setParameter("toExclusive", to);
		verify(dataQuery).setParameter("machineName", "КВЛ-П");
		verify(dataQuery).setParameter("machineNumber", 74L);
		verify(dataQuery).setParameter("directionName", "Новосибирск-Красноярск");
		verify(dataQuery).setFirstResult(50);
		verify(dataQuery).setMaxResults(25);
	}

	// Проверка пропуска запроса содержимого, если смещение страницы превышает общее число записей
	@Test
	void findDoneWorkSummaries_whenOffsetExceedsTotal_shouldSkipDataQuery() {
		lenient().when(countQuery.getSingleResult()).thenReturn(10L);

		Page<WorkSummaryResponse> result = repository.findDoneWorkSummaries(
				LocalDateTime.of(2025, 1, 1, 0, 0),
				null,
				null,
				null,
				null,
				MarkSortDirection.DESC,
				PageRequest.of(1, 50)
		);

		assertTrue(result.isEmpty());
		assertEquals(10L, result.getTotalElements());
		verify(entityManager, never()).createQuery(anyString(), eq(WorkSummaryResponse.class));
	}

	// Проверка выборки статусов файлов работ без фильтров с сортировкой по убыванию даты загрузки
	@Test
	void findWorkFilesStatuses_withoutFilters_shouldOmitWhereAndOrderByUploadTimeDesc() {
		Page<WorkFilesStatusResponse> result = repository.findWorkFilesStatuses(
				null,
				null,
				null,
				PageRequest.of(0, 50)
		);

		assertEquals(1, result.getContent().size());
		assertEquals(1L, result.getTotalElements());

		ArgumentCaptor<String> jpqlCaptor = ArgumentCaptor.forClass(String.class);
		verify(entityManager).createQuery(jpqlCaptor.capture(), eq(WorkFilesStatusResponse.class));
		String jpql = jpqlCaptor.getValue();

		assertFalse(jpql.contains("WHERE "));
		assertTrue(jpql.endsWith("ORDER BY w.uploadTime DESC, w.id DESC"));

		verify(statusDataQuery).setFirstResult(0);
		verify(statusDataQuery).setMaxResults(50);
	}

	// Проверка фильтрации статусов файлов работ по UTC-периоду, статусу и смещению страницы
	@Test
	void findWorkFilesStatuses_withPeriodStatusAndPage_shouldApplyPredicatesAndPagination() {
		Instant from = LocalDateTime.of(2025, 1, 1, 0, 0).toInstant(ZoneOffset.UTC);
		Instant to = LocalDateTime.of(2026, 1, 1, 0, 0).toInstant(ZoneOffset.UTC);
		lenient().when(countQuery.getSingleResult()).thenReturn(120L);

		Page<WorkFilesStatusResponse> result = repository.findWorkFilesStatuses(
				from,
				to,
				WorkStatus.ERROR,
				PageRequest.of(2, 25)
		);

		assertEquals(120L, result.getTotalElements());
		assertEquals(5, result.getTotalPages());

		ArgumentCaptor<String> jpqlCaptor = ArgumentCaptor.forClass(String.class);
		verify(entityManager).createQuery(jpqlCaptor.capture(), eq(WorkFilesStatusResponse.class));
		String jpql = jpqlCaptor.getValue();

		assertTrue(jpql.contains("WHERE w.uploadTime >= :fromInclusive"));
		assertTrue(jpql.contains("AND w.uploadTime < :toExclusive"));
		assertTrue(jpql.contains("AND w.status = :status"));
		assertTrue(jpql.endsWith("ORDER BY w.uploadTime DESC, w.id DESC"));

		verify(statusDataQuery).setParameter("fromInclusive", from);
		verify(statusDataQuery).setParameter("toExclusive", to);
		verify(statusDataQuery).setParameter("status", WorkStatus.ERROR);
		verify(statusDataQuery).setFirstResult(50);
		verify(statusDataQuery).setMaxResults(25);
	}

	// Проверка пропуска запроса содержимого таблицы статусов при смещении за пределы общего числа записей
	@Test
	void findWorkFilesStatuses_whenOffsetExceedsTotal_shouldSkipDataQuery() {
		lenient().when(countQuery.getSingleResult()).thenReturn(10L);

		Page<WorkFilesStatusResponse> result = repository.findWorkFilesStatuses(
				null,
				null,
				WorkStatus.ANALYZING,
				PageRequest.of(1, 50)
		);

		assertTrue(result.isEmpty());
		assertEquals(10L, result.getTotalElements());
		verify(entityManager, never()).createQuery(anyString(), eq(WorkFilesStatusResponse.class));
	}

	// Проверка выборки агрегатов и недельных строк статистики машины с фильтром по датам
	@Test
	void findMachineStatistics_withPeriod_shouldBindFiltersAndMapWeeklyRows() {
		LocalDateTime from = LocalDateTime.of(2025, 9, 1, 0, 0);
		LocalDateTime to = LocalDateTime.of(2025, 10, 1, 0, 0);

		lenient().when(summaryStatsQuery.getSingleResult()).thenReturn(new Object[]{
				3L,
				new BigDecimal("3786875"),
				new BigDecimal("8.755")
		});
		lenient().when(hoursStatsQuery.getSingleResult()).thenReturn(new BigDecimal("13020"));
		lenient().when(weeklyStatsQuery.getResultList()).thenReturn(List.of(
				new Object[]{Date.valueOf(LocalDate.of(2025, 9, 8)), new BigDecimal("2670625")},
				new Object[]{LocalDate.of(2025, 9, 15), new BigDecimal("1116250")}
		));

		MachineStatisticsData result = repository.findMachineStatistics(
				"Duomatic 09-32 CSM K",
				44L,
				from,
				to
		);

		assertEquals(3L, result.totalWorks());
		assertEquals(new BigDecimal("13020"), result.totalSeconds());
		assertEquals(new BigDecimal("3786875"), result.totalMillimeters());
		assertEquals(new BigDecimal("8.755"), result.averageMark());
		assertEquals(
				List.of(
						new MachineWeeklyMillimeters(LocalDate.of(2025, 9, 8), new BigDecimal("2670625")),
						new MachineWeeklyMillimeters(LocalDate.of(2025, 9, 15), new BigDecimal("1116250"))
				),
				result.weeklyMillimeters()
		);

		ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
		verify(entityManager, times(3)).createNativeQuery(sqlCaptor.capture());
		List<String> executedSqls = sqlCaptor.getAllValues();
		assertEquals(3, executedSqls.size());

		String summarySql = executedSqls.get(0);
		String hoursSql = executedSqls.get(1);
		String weeklySql = executedSqls.get(2);

		assertTrue(summarySql.contains("AVG(w.mark)"));
		assertTrue(summarySql.contains("AND c.correction_time >= :fromInclusive"));
		assertTrue(summarySql.contains("AND c.correction_time < :toExclusive"));

		assertTrue(hoursSql.contains("EXTRACT(EPOCH FROM (cf.end_time - cf.start_time))"));
		assertTrue(hoursSql.contains("AND c.correction_time >= :fromInclusive"));
		assertTrue(hoursSql.contains("AND c.correction_time < :toExclusive"));

		assertTrue(weeklySql.contains("date_trunc('week', c.correction_time)"));
		assertTrue(weeklySql.contains("AND c.correction_time >= :fromInclusive"));
		assertTrue(weeklySql.contains("AND c.correction_time < :toExclusive"));
		assertTrue(weeklySql.contains("ORDER BY week_start ASC"));

		verify(summaryStatsQuery).setParameter("status", "done");
		verify(summaryStatsQuery).setParameter("machineName", "Duomatic 09-32 CSM K");
		verify(summaryStatsQuery).setParameter("machineNumber", 44L);
		verify(summaryStatsQuery).setParameter("fromInclusive", from);
		verify(summaryStatsQuery).setParameter("toExclusive", to);
		verify(hoursStatsQuery).setParameter("status", "done");
		verify(weeklyStatsQuery).setParameter("status", "done");
	}

	// Проверка пропуска запросов часов и недель при отсутствии выполненных работ в периоде
	@Test
	void findMachineStatistics_whenNoDoneWorksAndNoDates_shouldSkipHoursAndWeeklyQueries() {
		lenient().when(summaryStatsQuery.getSingleResult()).thenReturn(new Object[]{
				0L,
				BigDecimal.ZERO,
				null
		});

		MachineStatisticsData result = repository.findMachineStatistics(
				"Duomatic 09-32 CSM K",
				44L,
				null,
				null
		);

		assertEquals(0L, result.totalWorks());
		assertEquals(BigDecimal.ZERO, result.totalSeconds());
		assertEquals(BigDecimal.ZERO, result.totalMillimeters());
		assertNull(result.averageMark());
		assertEquals(List.of(), result.weeklyMillimeters());

		ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
		verify(entityManager).createNativeQuery(sqlCaptor.capture());
		String summarySql = sqlCaptor.getValue();
		assertFalse(summarySql.contains("c.correction_time >= :fromInclusive"));
		assertFalse(summarySql.contains("c.correction_time < :toExclusive"));
		verify(hoursStatsQuery, never()).getSingleResult();
		verify(weeklyStatsQuery, never()).getResultList();
	}
}