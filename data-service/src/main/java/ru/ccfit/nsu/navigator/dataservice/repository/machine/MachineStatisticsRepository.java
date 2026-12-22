package ru.ccfit.nsu.navigator.dataservice.repository.machine;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import org.springframework.stereotype.Repository;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

// Репозиторий запросов справочника машин и агрегированной статистики по работам машины
@Repository
public class MachineStatisticsRepository {

	private static final String DISTINCT_MACHINES_JPQL = """
			SELECT DISTINCT new ru.ccfit.nsu.navigator.dataservice.repository.machine.MachineSummaryData(
				m.name,
				m.number
			)
			FROM Work w
			JOIN w.machine m
			WHERE w.status = :status
			ORDER BY m.name ASC, m.number ASC
			""";

	private static final String MACHINE_STATS_SUMMARY_SELECT = """
			SELECT COUNT(w.id),
			       COALESCE(SUM(CAST(w.step_count AS NUMERIC) * w.step_size_mm), 0),
			       AVG(w.alignment_rms_mm),
			       AVG(w.level_rms_mm)
			FROM works w
			JOIN correction c ON c.work_id = w.id
			""";

	private static final String MACHINE_STATS_HOURS_SELECT = """
			SELECT COALESCE(SUM(EXTRACT(EPOCH FROM (cf.end_time - cf.start_time))), 0)
			FROM works w
			JOIN correction c ON c.work_id = w.id
			JOIN correction_fragment cf ON cf.work_id = c.work_id
			""";

	private static final String MACHINE_STATS_WEEKLY_SELECT = """
			SELECT CAST(date_trunc('week', c.correction_time) AS DATE) AS week_start,
			       COALESCE(SUM(CAST(w.step_count AS NUMERIC) * w.step_size_mm), 0) AS total_millimeters
			FROM works w
			JOIN correction c ON c.work_id = w.id
			""";

	private final EntityManager entityManager;

	public MachineStatisticsRepository(EntityManager entityManager) {
		this.entityManager = entityManager;
	}

	// Выборка отсортированного списка уникальных машин по статусу работы
	public List<MachineSummaryData> findDistinctDoneWorkMachines(WorkStatus status) {
		TypedQuery<MachineSummaryData> query = entityManager.createQuery(
				DISTINCT_MACHINES_JPQL,
				MachineSummaryData.class
		);
		query.setParameter("status", status);
		return query.getResultList();
	}

	// Выполнение нативных запросов агрегированной и недельной статистики по машине
	public MachineStatisticsData findMachineStatistics(
			String machineName,
			Long machineNumber,
			LocalDateTime fromInclusive,
			LocalDateTime toExclusive
	) {
		String whereClause = buildMachineStatisticsWhereClause(fromInclusive, toExclusive);
		Query summaryQuery = entityManager.createNativeQuery(MACHINE_STATS_SUMMARY_SELECT + whereClause);
		bindMachineStatisticsParameters(summaryQuery, machineName, machineNumber, fromInclusive, toExclusive);
		Object[] summaryRow = (Object[]) summaryQuery.getSingleResult();
		long totalWorks = toLong(summaryRow[0]);
		if (totalWorks == 0L) {
			return new MachineStatisticsData(0L, BigDecimal.ZERO, BigDecimal.ZERO, null, null, List.of());
		}
		BigDecimal totalMillimeters = toBigDecimal(summaryRow[1]);
		BigDecimal averageAlignmentRmsMm = summaryRow[2] != null ? toBigDecimal(summaryRow[2]) : null;
		BigDecimal averageLevelRmsMm = summaryRow[3] != null ? toBigDecimal(summaryRow[3]) : null;
		Query hoursQuery = entityManager.createNativeQuery(MACHINE_STATS_HOURS_SELECT + whereClause);
		bindMachineStatisticsParameters(hoursQuery, machineName, machineNumber, fromInclusive, toExclusive);
		BigDecimal totalSeconds = toBigDecimal(hoursQuery.getSingleResult());
		String weeklySql = MACHINE_STATS_WEEKLY_SELECT
				+ whereClause
				+ "GROUP BY CAST(date_trunc('week', c.correction_time) AS DATE)\n"
				+ "ORDER BY week_start ASC";
		Query weeklyQuery = entityManager.createNativeQuery(weeklySql);
		bindMachineStatisticsParameters(weeklyQuery, machineName, machineNumber, fromInclusive, toExclusive);
		@SuppressWarnings("unchecked")
		List<Object[]> weeklyRows = weeklyQuery.getResultList();
		List<MachineWeeklyMillimeters> weeklyMillimeters = new ArrayList<>(weeklyRows.size());
		for (Object[] row : weeklyRows) {
			weeklyMillimeters.add(new MachineWeeklyMillimeters(
					toLocalDate(row[0]),
					toBigDecimal(row[1])
			));
		}
		return new MachineStatisticsData(
				totalWorks,
				totalSeconds,
				totalMillimeters,
				averageAlignmentRmsMm,
				averageLevelRmsMm,
				weeklyMillimeters
		);
	}

	private String buildMachineStatisticsWhereClause(
			LocalDateTime fromInclusive,
			LocalDateTime toExclusive
	) {
		StringBuilder sql = new StringBuilder("""
				WHERE w.status = :status
				  AND w.machine_name = :machineName
				  AND w.machine_number = :machineNumber
				""");
		if (fromInclusive != null) {
			sql.append("  AND c.correction_time >= :fromInclusive\n");
		}
		if (toExclusive != null) {
			sql.append("  AND c.correction_time < :toExclusive\n");
		}
		return sql.toString();
	}

	private void bindMachineStatisticsParameters(
			Query query,
			String machineName,
			Long machineNumber,
			LocalDateTime fromInclusive,
			LocalDateTime toExclusive
	) {
		query.setParameter("status", WorkStatus.DONE.getDbValue());
		query.setParameter("machineName", machineName);
		query.setParameter("machineNumber", machineNumber);
		if (fromInclusive != null) {
			query.setParameter("fromInclusive", fromInclusive);
		}
		if (toExclusive != null) {
			query.setParameter("toExclusive", toExclusive);
		}
	}

	private long toLong(Object value) {
		if (value == null) {
			return 0L;
		}
		if (value instanceof Number number) {
			return number.longValue();
		}
		return Long.parseLong(value.toString());
	}

	private BigDecimal toBigDecimal(Object value) {
		if (value == null) {
			return BigDecimal.ZERO;
		}
		if (value instanceof BigDecimal bigDecimal) {
			return bigDecimal;
		}
		if (value instanceof Number number) {
			return new BigDecimal(number.toString());
		}
		return new BigDecimal(value.toString());
	}

	private LocalDate toLocalDate(Object value) {
		if (value instanceof LocalDate localDate) {
			return localDate;
		}
		if (value instanceof Date sqlDate) {
			return sqlDate.toLocalDate();
		}
		if (value instanceof LocalDateTime localDateTime) {
			return localDateTime.toLocalDate();
		}
		if (value instanceof Timestamp timestamp) {
			return timestamp.toLocalDateTime().toLocalDate();
		}
		return LocalDate.parse(value.toString());
	}
}