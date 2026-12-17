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
import ru.ccfit.nsu.navigator.dataservice.dto.SortDirection;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkFilesStatusResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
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
	private TypedQuery<WorkFilesStatusResponse> statusDataQuery;

	@Mock
	private Query worksCountQuery;

	@Mock
	private Query worksDataQuery;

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
		lenient().when(entityManager.createQuery(anyString(), eq(WorkFilesStatusResponse.class))).thenReturn(statusDataQuery);
		lenient().when(countQuery.getSingleResult()).thenReturn(1L);
		lenient().when(statusDataQuery.getResultList()).thenReturn(List.of(
				new WorkFilesStatusResponse(
						Instant.parse("2025-01-17T14:55:00Z"),
						1L,
						"#83000235",
						WorkStatus.DONE,
						null
				)
		));

		lenient().when(entityManager.createNativeQuery(
				argThat(sql -> sql != null && sql.startsWith("SELECT COUNT(w.id)") && sql.contains("JOIN peregon p"))
		)).thenReturn(worksCountQuery);
		lenient().when(entityManager.createNativeQuery(
				argThat(sql -> sql != null && sql.contains("frag.total_millimeters"))
		)).thenReturn(worksDataQuery);
		lenient().when(worksCountQuery.getSingleResult()).thenReturn(1L);
		lenient().when(worksDataQuery.getResultList()).thenReturn(List.<Object[]>of(
				new Object[]{
						1L,
						Timestamp.valueOf(LocalDateTime.of(2025, 1, 17, 14, 55)),
						"КВЛ-П",
						110L,
						"ТЯГУН - АЛАМБАЙ",
						"1",
						new BigDecimal("625000"),
						new BigDecimal("1800"),
						new BigDecimal("1.3300"),
						new BigDecimal("1.8200")
				}
		));

		lenient().when(entityManager.createNativeQuery(
				argThat(sql -> sql != null && sql.contains("AVG(w.alignment_rms_mm)"))
		)).thenReturn(summaryStatsQuery);
		lenient().when(entityManager.createNativeQuery(
				argThat(sql -> sql != null && sql.startsWith("SELECT COALESCE(SUM(EXTRACT(EPOCH"))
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
				null,
				null,
				PageRequest.of(0, 50)
		);

		assertEquals(1, result.getContent().size());
		assertEquals(1L, result.getTotalElements());
		WorkSummaryResponse row = result.getContent().getFirst();
		assertEquals("ТЯГУН - АЛАМБАЙ", row.peregon());
		assertEquals("1", row.trackNumber());
		assertEquals(new BigDecimal("1250"), row.metersPerHour());
		assertEquals(new BigDecimal("1.3300"), row.alignmentRmsMm());
		assertEquals(new BigDecimal("1.8200"), row.levelRmsMm());

		ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
		verify(entityManager, times(2)).createNativeQuery(sqlCaptor.capture());
		String countSql = sqlCaptor.getAllValues().get(0);
		String dataSql = sqlCaptor.getAllValues().get(1);

		assertFalse(countSql.contains("JOIN main_track"));
		assertFalse(dataSql.contains("JOIN main_track"));
		assertFalse(dataSql.contains("c.correction_time >= :fromInclusive"));
		assertFalse(dataSql.contains("c.correction_time < :toExclusive"));
		assertFalse(dataSql.contains("w.machine_name = :machineName"));
		assertFalse(dataSql.contains("w.machine_number = :machineNumber"));
		assertFalse(dataSql.contains("p.name = :peregonName"));
		assertFalse(dataSql.contains("w.track_number = :trackNumber"));
		assertTrue(dataSql.endsWith("ORDER BY c.correction_time DESC, w.id DESC"));

		verify(worksCountQuery).setParameter("status", "done");
		verify(worksDataQuery).setParameter("status", "done");
		verify(worksDataQuery).setFirstResult(0);
		verify(worksDataQuery).setMaxResults(50);
	}

	// Проверка включения всех фильтров, сортировки по возрастанию оценки рихтовки и смещения страницы
	@Test
	void findDoneWorkSummaries_withDatesFiltersAlignmentAscSortAndPage_shouldApplyOffsetAndLimit() {
		LocalDateTime from = LocalDateTime.of(2020, 1, 1, 0, 0);
		LocalDateTime to = LocalDateTime.of(2026, 1, 1, 0, 0);
		lenient().when(worksCountQuery.getSingleResult()).thenReturn(120L);

		Page<WorkSummaryResponse> result = repository.findDoneWorkSummaries(
				from,
				to,
				"КВЛ-П",
				74L,
				"ТЯГУН - АЛАМБАЙ",
				"1",
				SortDirection.ASC,
				null,
				PageRequest.of(2, 25)
		);

		assertEquals(120L, result.getTotalElements());
		assertEquals(5, result.getTotalPages());

		ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
		verify(entityManager, times(2)).createNativeQuery(sqlCaptor.capture());
		String countSql = sqlCaptor.getAllValues().get(0);
		String dataSql = sqlCaptor.getAllValues().get(1);

		assertFalse(countSql.contains("JOIN main_track"));
		assertFalse(dataSql.contains("JOIN main_track"));
		assertTrue(dataSql.contains("AND c.correction_time >= :fromInclusive"));
		assertTrue(dataSql.contains("AND c.correction_time < :toExclusive"));
		assertTrue(dataSql.contains("AND w.machine_name = :machineName"));
		assertTrue(dataSql.contains("AND w.machine_number = :machineNumber"));
		assertTrue(dataSql.contains("AND p.name = :peregonName"));
		assertTrue(dataSql.contains("AND w.track_number = :trackNumber"));
		assertTrue(dataSql.endsWith("ORDER BY w.alignment_rms_mm ASC NULLS LAST, c.correction_time DESC, w.id DESC"));

		verify(worksDataQuery).setParameter("fromInclusive", from);
		verify(worksDataQuery).setParameter("toExclusive", to);
		verify(worksDataQuery).setParameter("machineName", "КВЛ-П");
		verify(worksDataQuery).setParameter("machineNumber", 74L);
		verify(worksDataQuery).setParameter("peregonName", "ТЯГУН - АЛАМБАЙ");
		verify(worksDataQuery).setParameter("trackNumber", "1");
		verify(worksDataQuery).setFirstResult(50);
		verify(worksDataQuery).setMaxResults(25);
	}

	// Проверка сортировки по убыванию оценки уровня с размещением null в конце
	@Test
	void findDoneWorkSummaries_withLevelDescSort_shouldOrderByLevelDescNullsLast() {
		repository.findDoneWorkSummaries(
				null,
				null,
				null,
				null,
				null,
				null,
				null,
				SortDirection.DESC,
				PageRequest.of(0, 50)
		);

		ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
		verify(entityManager, times(2)).createNativeQuery(sqlCaptor.capture());
		String dataSql = sqlCaptor.getAllValues().get(1);

		assertTrue(dataSql.endsWith("ORDER BY w.level_rms_mm DESC NULLS LAST, c.correction_time DESC, w.id DESC"));
	}

	// Проверка расчёта скорости выправки при отсутствии фрагментов, нулевой длительности и округлении
	@Test
	void findDoneWorkSummaries_shouldHandleNullFragmentsZeroDurationAndHalfUpRounding() {
		lenient().when(worksCountQuery.getSingleResult()).thenReturn(3L);
		lenient().when(worksDataQuery.getResultList()).thenReturn(List.<Object[]>of(
				new Object[]{
						1L,
						LocalDateTime.of(2025, 1, 17, 14, 55),
						"КВЛ-П",
						74L,
						"ТЯГУН - АЛАМБАЙ",
						null,
						null,
						null,
						new BigDecimal("1.3300"),
						null
				},
				new Object[]{
						2L,
						LocalDateTime.of(2025, 1, 18, 10, 0),
						"КВЛ-П",
						74L,
						"ТЯГУН - АЛАМБАЙ",
						"2",
						new BigDecimal("100000"),
						BigDecimal.ZERO,
						null,
						new BigDecimal("2.1500")
				},
				new Object[]{
						3L,
						LocalDateTime.of(2025, 1, 19, 12, 0),
						"КВЛ-П",
						74L,
						"ТЯГУН - АЛАМБАЙ",
						"1",
						new BigDecimal("500500"),
						new BigDecimal("3600"),
						new BigDecimal("1.5000"),
						new BigDecimal("1.9000")
				}
		));

		Page<WorkSummaryResponse> result = repository.findDoneWorkSummaries(
				null,
				null,
				null,
				null,
				null,
				null,
				null,
				null,
				PageRequest.of(0, 50)
		);

		assertNull(result.getContent().get(0).trackNumber());
		assertNull(result.getContent().get(0).metersPerHour());
		assertEquals(new BigDecimal("1.3300"), result.getContent().get(0).alignmentRmsMm());
		assertNull(result.getContent().get(0).levelRmsMm());
		assertNull(result.getContent().get(1).metersPerHour());
		assertNull(result.getContent().get(1).alignmentRmsMm());
		assertEquals(new BigDecimal("2.1500"), result.getContent().get(1).levelRmsMm());
		assertEquals(new BigDecimal("501"), result.getContent().get(2).metersPerHour());
	}

	// Проверка пропуска запроса содержимого, если смещение страницы превышает общее число записей
	@Test
	void findDoneWorkSummaries_whenOffsetExceedsTotal_shouldSkipDataQuery() {
		lenient().when(worksCountQuery.getSingleResult()).thenReturn(10L);

		Page<WorkSummaryResponse> result = repository.findDoneWorkSummaries(
				LocalDateTime.of(2025, 1, 1, 0, 0),
				null,
				null,
				null,
				null,
				null,
				SortDirection.DESC,
				null,
				PageRequest.of(1, 50)
		);

		assertTrue(result.isEmpty());
		assertEquals(10L, result.getTotalElements());
		verify(worksDataQuery, never()).getResultList();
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

	// Проверка фильтрации статусов файлов работ по периоду, статусу и смещению страницы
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
				new BigDecimal("1.33005"),
				new BigDecimal("1.82504")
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
		assertEquals(new BigDecimal("1.33005"), result.averageAlignmentRmsMm());
		assertEquals(new BigDecimal("1.82504"), result.averageLevelRmsMm());
		assertEquals(
				List.of(
						new MachineWeeklyMillimeters(LocalDate.of(2025, 9, 8), new BigDecimal("2670625")),
						new MachineWeeklyMillimeters(LocalDate.of(2025, 9, 15), new BigDecimal("1116250"))
				),
				result.weeklyMillimeters()
		);

		ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
		verify(entityManager, times(3)).createNativeQuery(sqlCaptor.capture());
		List<String> capturedSqls = sqlCaptor.getAllValues();
		String summarySql = capturedSqls.get(0);
		String hoursSql = capturedSqls.get(1);
		String weeklySql = capturedSqls.get(2);

		assertTrue(summarySql.contains("AND c.correction_time >= :fromInclusive"));
		assertTrue(hoursSql.contains("JOIN correction_fragment cf"));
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
				null,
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
		assertNull(result.averageAlignmentRmsMm());
		assertNull(result.averageLevelRmsMm());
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