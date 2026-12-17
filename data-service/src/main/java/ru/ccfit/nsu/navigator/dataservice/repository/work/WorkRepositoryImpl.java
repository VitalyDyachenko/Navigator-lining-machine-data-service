package ru.ccfit.nsu.navigator.dataservice.repository.work;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;
import ru.ccfit.nsu.navigator.dataservice.dto.SortDirection;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkFilesStatusResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

// Реализация динамических запросов таблиц и статистики работ через EntityManager
@Repository
public class WorkRepositoryImpl implements WorkRepositoryCustom {

	private static final int METERS_PER_HOUR_SCALE = 0;
	private static final BigDecimal SECONDS_PER_HOUR = new BigDecimal("3600");
	private static final BigDecimal MILLIMETERS_PER_METER = new BigDecimal("1000");

	private static final String WORKS_COUNT_SELECT = """
			SELECT COUNT(w.id)
			""";

	private static final String WORKS_DATA_SELECT = """
			SELECT w.id,
			       c.correction_time,
			       w.machine_name,
			       w.machine_number,
			       p.name,
			       w.track_number,
			       frag.total_millimeters,
			       frag.total_seconds,
			       w.alignment_rms_mm,
			       w.level_rms_mm
			""";

	private static final String WORKS_COUNT_FROM = """
			FROM works w
			JOIN correction c ON c.work_id = w.id
			JOIN peregon p ON p.id = w.peregon_id
			""";

	private static final String WORKS_DATA_FROM = """
			FROM works w
			JOIN correction c ON c.work_id = w.id
			JOIN peregon p ON p.id = w.peregon_id
			LEFT JOIN (
				SELECT cf.work_id,
				       COALESCE(SUM(CAST(cf.step_count AS NUMERIC) * cf.step_size_mm), 0) AS total_millimeters,
				       COALESCE(SUM(EXTRACT(EPOCH FROM (cf.end_time - cf.start_time))), 0) AS total_seconds
				FROM correction_fragment cf
				GROUP BY cf.work_id
			) frag ON frag.work_id = w.id
			""";

	private static final String FILES_STATUS_SELECT_PROJECTION = """
			SELECT new ru.ccfit.nsu.navigator.dataservice.dto.WorkFilesStatusResponse(
				w.uploadTime,
				w.id,
				wf.filename,
				w.status,
				w.statusDescription
			)
			""";

	private static final String FILES_STATUS_BASE_FROM = """
			FROM Work w
			JOIN WorkFiles wf ON wf.id = w.id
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

	public WorkRepositoryImpl(EntityManager entityManager) {
		this.entityManager = entityManager;
	}

	// Построение нативного запроса подсчёта и выборки страницы выполненных работ с фильтрами и сортировкой
	@Override
	public Page<WorkSummaryResponse> findDoneWorkSummaries(
			LocalDateTime fromInclusive,
			LocalDateTime toExclusive,
			String machineName,
			Long machineNumber,
			String peregonName,
			String trackNumber,
			SortDirection alignmentRmsMmSort,
			SortDirection levelRmsMmSort,
			Pageable pageable
	) {
		String whereClause = buildDoneWorksWhereClause(
				fromInclusive,
				toExclusive,
				machineName,
				machineNumber,
				peregonName,
				trackNumber
		);

		Query countQuery = entityManager.createNativeQuery(WORKS_COUNT_SELECT + WORKS_COUNT_FROM + whereClause);
		bindDoneWorksParameters(
				countQuery,
				fromInclusive,
				toExclusive,
				machineName,
				machineNumber,
				peregonName,
				trackNumber
		);
		long totalElements = toLong(countQuery.getSingleResult());

		if (totalElements == 0L || pageable.getOffset() >= totalElements) {
			return new PageImpl<>(List.of(), pageable, totalElements);
		}

		String dataSql = WORKS_DATA_SELECT
				+ WORKS_DATA_FROM
				+ whereClause
				+ resolveOrderByClause(alignmentRmsMmSort, levelRmsMmSort);
		Query dataQuery = entityManager.createNativeQuery(dataSql);
		bindDoneWorksParameters(
				dataQuery,
				fromInclusive,
				toExclusive,
				machineName,
				machineNumber,
				peregonName,
				trackNumber
		);
		dataQuery.setFirstResult(Math.toIntExact(pageable.getOffset()));
		dataQuery.setMaxResults(pageable.getPageSize());

		@SuppressWarnings("unchecked")
		List<Object[]> rows = dataQuery.getResultList();
		List<WorkSummaryResponse> content = new ArrayList<>(rows.size());
		for (Object[] row : rows) {
			content.add(mapWorkSummaryRow(row));
		}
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

	private WorkSummaryResponse mapWorkSummaryRow(Object[] row) {
		return new WorkSummaryResponse(
				toLong(row[0]),
				toLocalDateTime(row[1]),
				toStringOrNull(row[2]),
				toLong(row[3]),
				toStringOrNull(row[4]),
				toStringOrNull(row[5]),
				computeMetersPerHour(row[6], row[7]),
				row[8] != null ? toBigDecimal(row[8]) : null,
				row[9] != null ? toBigDecimal(row[9]) : null
		);
	}

	// Расчёт производительности в метрах в час с округлением до целого значения
	private BigDecimal computeMetersPerHour(Object totalMillimetersValue, Object totalSecondsValue) {
		if (totalMillimetersValue == null || totalSecondsValue == null) {
			return null;
		}
		BigDecimal totalSeconds = toBigDecimal(totalSecondsValue);
		if (totalSeconds.compareTo(BigDecimal.ZERO) <= 0) {
			return null;
		}
		BigDecimal totalMillimeters = toBigDecimal(totalMillimetersValue);
		return totalMillimeters
				.multiply(SECONDS_PER_HOUR)
				.divide(totalSeconds.multiply(MILLIMETERS_PER_METER), METERS_PER_HOUR_SCALE, RoundingMode.HALF_UP);
	}

	private String buildDoneWorksWhereClause(
			LocalDateTime fromInclusive,
			LocalDateTime toExclusive,
			String machineName,
			Long machineNumber,
			String peregonName,
			String trackNumber
	) {
		StringBuilder sql = new StringBuilder("WHERE w.status = :status\n");
		if (fromInclusive != null) {
			sql.append("  AND c.correction_time >= :fromInclusive\n");
		}
		if (toExclusive != null) {
			sql.append("  AND c.correction_time < :toExclusive\n");
		}
		if (machineName != null) {
			sql.append("  AND w.machine_name = :machineName\n");
		}
		if (machineNumber != null) {
			sql.append("  AND w.machine_number = :machineNumber\n");
		}
		if (peregonName != null) {
			sql.append("  AND p.name = :peregonName\n");
		}
		if (trackNumber != null) {
			sql.append("  AND w.track_number = :trackNumber\n");
		}
		return sql.toString();
	}

	private void bindDoneWorksParameters(
			Query query,
			LocalDateTime fromInclusive,
			LocalDateTime toExclusive,
			String machineName,
			Long machineNumber,
			String peregonName,
			String trackNumber
	) {
		query.setParameter("status", WorkStatus.DONE.getDbValue());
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
		if (peregonName != null) {
			query.setParameter("peregonName", peregonName);
		}
		if (trackNumber != null) {
			query.setParameter("trackNumber", trackNumber);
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

	private LocalDateTime toLocalDateTime(Object value) {
		if (value instanceof LocalDateTime localDateTime) {
			return localDateTime;
		}
		if (value instanceof Timestamp timestamp) {
			return timestamp.toLocalDateTime();
		}
		if (value instanceof Instant instant) {
			return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
		}
		return LocalDateTime.parse(value.toString());
	}

	private String toStringOrNull(Object value) {
		return value != null ? value.toString() : null;
	}

	private String resolveOrderByClause(
			SortDirection alignmentRmsMmSort,
			SortDirection levelRmsMmSort
	) {
		if (alignmentRmsMmSort == SortDirection.ASC) {
			return "ORDER BY w.alignment_rms_mm ASC NULLS LAST, c.correction_time DESC, w.id DESC";
		}
		if (alignmentRmsMmSort == SortDirection.DESC) {
			return "ORDER BY w.alignment_rms_mm DESC NULLS LAST, c.correction_time DESC, w.id DESC";
		}
		if (levelRmsMmSort == SortDirection.ASC) {
			return "ORDER BY w.level_rms_mm ASC NULLS LAST, c.correction_time DESC, w.id DESC";
		}
		if (levelRmsMmSort == SortDirection.DESC) {
			return "ORDER BY w.level_rms_mm DESC NULLS LAST, c.correction_time DESC, w.id DESC";
		}
		return "ORDER BY c.correction_time DESC, w.id DESC";
	}
}