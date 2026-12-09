package ru.ccfit.nsu.navigator.dataservice.repository.work;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;
import ru.ccfit.nsu.navigator.dataservice.dto.MarkSortDirection;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;

import java.time.LocalDateTime;
import java.util.List;

// Реализация динамических запросов таблицы выполненных работ через EntityManager
@Repository
public class WorkRepositoryImpl implements WorkRepositoryCustom {

	private static final String SELECT_PROJECTION = """
			SELECT new ru.ccfit.nsu.navigator.dataservice.dto.WorkSummaryResponse(
				w.id,
				s.surveyTime,
				m.name,
				d.name,
				w.mark
			)
			""";

	private static final String BASE_FROM_WHERE = """
			FROM Work w
			JOIN Survey s ON s.workId = w.id
			JOIN w.machine m
			JOIN w.peregon p
			JOIN p.direction d
			WHERE w.status = :status
			""";

	private final EntityManager entityManager;

	public WorkRepositoryImpl(EntityManager entityManager) {
		this.entityManager = entityManager;
	}

	// Построение запроса подсчёта и выборки страницы только с заданными фильтрами и сортировкой
	@Override
	public Page<WorkSummaryResponse> findDoneWorkSummaries(
			LocalDateTime fromInclusive,
			LocalDateTime toExclusive,
			String machineName,
			String directionName,
			MarkSortDirection markSort,
			Pageable pageable
	) {
		String whereClause = buildWhereClause(fromInclusive, toExclusive, machineName, directionName);

		TypedQuery<Long> countQuery = entityManager.createQuery(
				"SELECT COUNT(w.id)\n" + whereClause,
				Long.class
		);
		bindParameters(countQuery, fromInclusive, toExclusive, machineName, directionName);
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
		bindParameters(dataQuery, fromInclusive, toExclusive, machineName, directionName);
		dataQuery.setFirstResult(Math.toIntExact(pageable.getOffset()));
		dataQuery.setMaxResults(pageable.getPageSize());

		List<WorkSummaryResponse> content = dataQuery.getResultList();
		return new PageImpl<>(content, pageable, totalElements);
	}

	private String buildWhereClause(
			LocalDateTime fromInclusive,
			LocalDateTime toExclusive,
			String machineName,
			String directionName
	) {
		StringBuilder jpql = new StringBuilder(BASE_FROM_WHERE);
		if (fromInclusive != null) {
			jpql.append("  AND s.surveyTime >= :fromInclusive\n");
		}
		if (toExclusive != null) {
			jpql.append("  AND s.surveyTime < :toExclusive\n");
		}
		if (machineName != null) {
			jpql.append("  AND m.name = :machineName\n");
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
		if (directionName != null) {
			query.setParameter("directionName", directionName);
		}
	}

	private String resolveOrderByClause(MarkSortDirection markSort) {
		if (markSort == MarkSortDirection.ASC) {
			return "ORDER BY w.mark ASC, s.surveyTime DESC, w.id DESC";
		}
		if (markSort == MarkSortDirection.DESC) {
			return "ORDER BY w.mark DESC, s.surveyTime DESC, w.id DESC";
		}
		return "ORDER BY s.surveyTime DESC, w.id DESC";
	}
}