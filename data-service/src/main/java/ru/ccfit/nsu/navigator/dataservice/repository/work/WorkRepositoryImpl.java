package ru.ccfit.nsu.navigator.dataservice.repository.work;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;
import ru.ccfit.nsu.navigator.dataservice.dto.MarkSortDirection;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkFilesStatusResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

// Реализация динамических запросов таблиц и статистики работ через EntityManager
@Repository
public class WorkRepositoryImpl implements WorkRepositoryCustom {

	private static final String SELECT_PROJECTION = """
			SELECT new ru.ccfit.nsu.navigator.dataservice.dto.WorkSummaryResponse(
				w.id,
				c.correctionTime,
				m.name,
				m.number,
				d.name,
				w.mark
			)
			""";

	private static final String BASE_FROM_WHERE = """
			FROM Work w
			JOIN Correction c ON c.workId = w.id
			JOIN w.machine m
			JOIN w.peregon p
			JOIN p.direction d
			WHERE w.status = :status
			""";

	private static final String FILES_STATUS_SELECT_PROJECTION = """
			SELECT new ru.ccfit.nsu.navigator.dataservice.dto.WorkFilesStatusResponse(
				w.uploadTime,
				w.id,
				wf.filename,
				w.status,
				w.statusDescription,
				w.mark
			)
			""";

	private static final String FILES_STATUS_BASE_FROM = """
			FROM Work w
			JOIN WorkFiles wf ON wf.id = w.id
			""";

	private static final String MACHINE_STATS_SUMMARY_SELECT = """
			SELECT COUNT(w.id),
			       COALESCE(SUM(CAST(w.step_count AS NUMERIC) * w.step_size_mm), 0),
			       AVG(w.mark)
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

	public WorkRepositoryImpl(EntityManager entityManager) {
		this.entityManager = entityManager;
	}

	// Построение запроса подсчёта и выборки страницы выполненных работ с фильтрами и сортировкой
	@Override
	public Page<WorkSummaryResponse> findDoneWorkSummaries(
			LocalDateTime fromInclusive,
			LocalDateTime toExclusive,
			String machineName,
			Long machineNumber,
			String directionName,
			MarkSortDirection markSort,
			Pageable pageable
	) {
		String whereClause = buildWhereClause(fromInclusive, toExclusive, machineName, machineNumber, directionName);

		TypedQuery<Long> countQuery = entityManager.createQuery(
				"SELECT COUNT(w.id)\n" + whereClause,
				Long.class
		);
		bindParameters(countQuery, fromInclusive, toExclusive, machineName, machineNumber, directionName);
		Long totalResult = countQuery.getSingleResult();
		long totalElements = totalResult != null ? totalResult : 0L;

		if (totalElements == 0L || pageable.getOffset() >= totalElements) {
			return new PageImpl<>(List.of(), pageable, totalElements);
		}

		String dataJpql = SELECT_PROJECTION + whereClause + resolveOrderByClause(markSort);
		TypedQuery<WorkSummaryResponse> dataQuery = entityManager.createQuery(
				dataJpql,
				WorkSummaryResponse.class
		);
		bindParameters(dataQuery, fromInclusive, toExclusive, machineName, machineNumber, directionName);
		dataQuery.setFirstResult(Math.toIntExact(pageable.getOffset()));
		dataQuery.setMaxResults(pageable.getPageSize());

		List<WorkSummaryResponse> content = dataQuery.getResultList();
		return new PageImpl<>(content, pageable, totalElements);
	}

	// Построение запроса подсчёта и выборки страницы статусов загруженных файлов работ
	@Override
	public Page<WorkFilesStatusResponse> findWorkFilesStatuses(
			Instant fromInclusive,
			Instant toExclusive,
			WorkStatus status,
			Pageable pageable
	) {
		String fromAndWhereClause = FILES_STATUS_BASE_FROM + buildFilesStatusWhereClause(fromInclusive, toExclusive, status);

		TypedQuery<Long> countQuery = entityManager.createQuery(
				"SELECT COUNT(w.id)\n" + fromAndWhereClause,
				Long.class
		);
		bindFilesStatusParameters(countQuery, fromInclusive, toExclusive, status);
		Long totalResult = countQuery.getSingleResult();
		long totalElements = totalResult != null ? totalResult : 0L;

		if (totalElements == 0L || pageable.getOffset() >= totalElements) {
			return new PageImpl<>(List.of(), pageable, totalElements);
		}

		String dataJpql = FILES_STATUS_SELECT_PROJECTION
				+ fromAndWhereClause
				+ "ORDER BY w.uploadTime DESC, w.id DESC";
		TypedQuery<WorkFilesStatusResponse> dataQuery = entityManager.createQuery(
				dataJpql,
				WorkFilesStatusResponse.class
		);
		bindFilesStatusParameters(dataQuery, fromInclusive, toExclusive, status);
		dataQuery.setFirstResult(Math.toIntExact(pageable.getOffset()));
		dataQuery.setMaxResults(pageable.getPageSize());

		List<WorkFilesStatusResponse> content = dataQuery.getResultList();
		return new PageImpl<>(content, pageable, totalElements);
	}

	// Выполнение нативных запросов агрегированной и недельной статистики по машине
	@Override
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
			return new MachineStatisticsData(0L, BigDecimal.ZERO, BigDecimal.ZERO, null, List.of());
		}

		BigDecimal totalMillimeters = toBigDecimal(summaryRow[1]);
		BigDecimal averageMark = summaryRow[2] != null ? toBigDecimal(summaryRow[2]) : null;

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
				averageMark,
				weeklyMillimeters
		);
	}

	private String buildWhereClause(
			LocalDateTime fromInclusive,
			LocalDateTime toExclusive,
			String machineName,
			Long machineNumber,
			String directionName
	) {
		StringBuilder jpql = new StringBuilder(BASE_FROM_WHERE);
		if (fromInclusive != null) {
			jpql.append("  AND c.correctionTime >= :fromInclusive\n");
		}
		if (toExclusive != null) {
			jpql.append("  AND c.correctionTime < :toExclusive\n");
		}
		if (machineName != null) {
			jpql.append("  AND m.name = :machineName\n");
		}
		if (machineNumber != null) {
			jpql.append("  AND m.number = :machineNumber\n");
		}
		if (directionName != null) {
			jpql.append("  AND d.name = :directionName\n");
		}
		return jpql.toString();
	}

	private void bindParameters(
			TypedQuery<?> query,
			LocalDateTime fromInclusive,
			LocalDateTime toExclusive,
			String machineName,
			Long machineNumber,
			String directionName
	) {
		query.setParameter("status", WorkStatus.DONE);
		if (fromInclusive != null) {
			query.setParameter("fromInclusive", fromInclusive);
		}
		if (toExclusive != null) {
			query.setParameter("toExclusive", toExclusive);
		}
		if (machineName != null) {
			query.setParameter("machineName", machineName);
		}
		if (machineNumber != null) {
			query.setParameter("machineNumber", machineNumber);
		}
		if (directionName != null) {
			query.setParameter("directionName", directionName);
		}
	}

	private String buildFilesStatusWhereClause(
			Instant fromInclusive,
			Instant toExclusive,
			WorkStatus status
	) {
		List<String> predicates = new ArrayList<>();
		if (fromInclusive != null) {
			predicates.add("w.uploadTime >= :fromInclusive");
		}
		if (toExclusive != null) {
			predicates.add("w.uploadTime < :toExclusive");
		}
		if (status != null) {
			predicates.add("w.status = :status");
		}
		if (predicates.isEmpty()) {
			return "";
		}
		return "WHERE " + String.join("\n  AND ", predicates) + "\n";
	}

	private void bindFilesStatusParameters(
			TypedQuery<?> query,
			Instant fromInclusive,
			Instant toExclusive,
			WorkStatus status
	) {
		if (fromInclusive != null) {
			query.setParameter("fromInclusive", fromInclusive);
		}
		if (toExclusive != null) {
			query.setParameter("toExclusive", toExclusive);
		}
		if (status != null) {
			query.setParameter("status", status);
		}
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

	private String resolveOrderByClause(MarkSortDirection markSort) {
		if (markSort == MarkSortDirection.ASC) {
			return "ORDER BY w.mark ASC, c.correctionTime DESC, w.id DESC";
		}
		if (markSort == MarkSortDirection.DESC) {
			return "ORDER BY w.mark DESC, c.correctionTime DESC, w.id DESC";
		}
		return "ORDER BY c.correctionTime DESC, w.id DESC";
	}
}