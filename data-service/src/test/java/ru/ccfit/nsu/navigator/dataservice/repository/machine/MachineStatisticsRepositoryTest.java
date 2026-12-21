package ru.ccfit.nsu.navigator.dataservice.repository.machine;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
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
class MachineStatisticsRepositoryTest {

	@Mock
	private EntityManager entityManager;

	@Mock
	private TypedQuery<MachineSummaryData> machineSummaryQuery;

	@Mock
	private Query summaryStatsQuery;

	@Mock
	private Query hoursStatsQuery;

	@Mock
	private Query weeklyStatsQuery;

	private MachineStatisticsRepository repository;

	@BeforeEach
	void setUp() {
		repository = new MachineStatisticsRepository(entityManager);
		lenient().when(entityManager.createQuery(anyString(), eq(MachineSummaryData.class)))
				.thenReturn(machineSummaryQuery);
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

	// Проверка выборки уникальных машин со статусом DONE
	@Test
	void findDistinctDoneWorkMachines_shouldBindStatusAndReturnSummaries() {
		List<MachineSummaryData> expected = List.of(
				new MachineSummaryData("Duomatic 09-32 CSM K", 44L),
				new MachineSummaryData("КВЛ-П", 110L)
		);
		lenient().when(machineSummaryQuery.getResultList()).thenReturn(expected);

		List<MachineSummaryData> actual = repository.findDistinctDoneWorkMachines(WorkStatus.DONE);

		assertEquals(expected, actual);
		verify(machineSummaryQuery).setParameter("status", WorkStatus.DONE);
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