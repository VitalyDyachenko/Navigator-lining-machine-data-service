package ru.ccfit.nsu.navigator.dataservice.repository.work;

import jakarta.persistence.EntityManager;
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
import ru.ccfit.nsu.navigator.dataservice.dto.WorkSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class WorkRepositoryImplTest {

	@Mock
	private EntityManager entityManager;

	@Mock
	private TypedQuery<Long> countQuery;

	@Mock
	private TypedQuery<WorkSummaryResponse> dataQuery;

	private WorkRepositoryImpl repository;

	@BeforeEach
	void setUp() {
		repository = new WorkRepositoryImpl(entityManager);
		lenient().when(entityManager.createQuery(anyString(), eq(Long.class))).thenReturn(countQuery);
		lenient().when(entityManager.createQuery(anyString(), eq(WorkSummaryResponse.class))).thenReturn(dataQuery);
		lenient().when(countQuery.getSingleResult()).thenReturn(1L);
		lenient().when(dataQuery.getResultList()).thenReturn(List.of(
				new WorkSummaryResponse(
						1L,
						LocalDateTime.of(2025, 1, 17, 14, 55),
						"КВЛ-П",
						"Новосибирск-Красноярск",
						new BigDecimal("8.50")
				)
		));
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
				PageRequest.of(0, 50)
		);

		assertEquals(1, result.getContent().size());
		assertEquals(1L, result.getTotalElements());

		ArgumentCaptor<String> jpqlCaptor = ArgumentCaptor.forClass(String.class);
		verify(entityManager).createQuery(jpqlCaptor.capture(), eq(WorkSummaryResponse.class));
		String jpql = jpqlCaptor.getValue();

		assertFalse(jpql.contains("s.surveyTime >= :fromInclusive"));
		assertFalse(jpql.contains("s.surveyTime < :toExclusive"));
		assertFalse(jpql.contains("m.name = :machineName"));
		assertFalse(jpql.contains("d.name = :directionName"));
		assertTrue(jpql.endsWith("ORDER BY s.surveyTime DESC, w.id DESC"));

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
				"Новосибирск-Красноярск",
				MarkSortDirection.ASC,
				PageRequest.of(2, 25)
		);

		assertEquals(120L, result.getTotalElements());
		assertEquals(5, result.getTotalPages());

		ArgumentCaptor<String> jpqlCaptor = ArgumentCaptor.forClass(String.class);
		verify(entityManager).createQuery(jpqlCaptor.capture(), eq(WorkSummaryResponse.class));
		String jpql = jpqlCaptor.getValue();

		assertTrue(jpql.contains("AND s.surveyTime >= :fromInclusive"));
		assertTrue(jpql.contains("AND s.surveyTime < :toExclusive"));
		assertTrue(jpql.contains("AND m.name = :machineName"));
		assertTrue(jpql.contains("AND d.name = :directionName"));
		assertTrue(jpql.endsWith("ORDER BY w.mark ASC, s.surveyTime DESC, w.id DESC"));

		verify(dataQuery).setParameter("fromInclusive", from);
		verify(dataQuery).setParameter("toExclusive", to);
		verify(dataQuery).setParameter("machineName", "КВЛ-П");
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
				MarkSortDirection.DESC,
				PageRequest.of(1, 50)
		);

		assertTrue(result.isEmpty());
		assertEquals(10L, result.getTotalElements());
		verify(entityManager, never()).createQuery(anyString(), eq(WorkSummaryResponse.class));
	}
}