package ru.ccfit.nsu.navigator.dataservice.repository.work;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;
import ru.ccfit.nsu.navigator.dataservice.dto.MarkSortDirection;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkFilesStatusResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

// Реализация динамических запросов таблиц работ через EntityManager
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