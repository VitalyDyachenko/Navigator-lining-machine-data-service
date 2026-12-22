package ru.ccfit.nsu.navigator.dataservice.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkEvaluationResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;
import ru.ccfit.nsu.navigator.dataservice.exception.WorkNotFoundException;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkEvaluationData;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkRepository;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnalysisResultsServiceTest {

	@Mock
	private WorkRepository workRepository;

	private AnalysisResultsService service;

	@BeforeEach
	void setUp() {
		service = new AnalysisResultsService(workRepository);
	}

	// Проверка возврата результата оценки при наличии записи
	@Test
	void getWorkEvaluation_shouldReturnEvaluationWhenWorkExists() {
		WorkEvaluationData stored = new WorkEvaluationData(
				WorkStatus.DONE,
				null,
				new BigDecimal("1.3300"),
				new BigDecimal("1.8200")
		);
		WorkEvaluationResponse expected = new WorkEvaluationResponse(
				WorkStatus.DONE,
				null,
				new BigDecimal("1.3300"),
				new BigDecimal("1.8200")
		);
		when(workRepository.findEvaluationById(1L)).thenReturn(Optional.of(stored));

		WorkEvaluationResponse actual = service.getWorkEvaluation(1L);

		assertEquals(expected, actual);
	}

	// Проверка выброса WorkNotFoundException при отсутствии записи
	@Test
	void getWorkEvaluation_shouldThrowWhenWorkNotFound() {
		when(workRepository.findEvaluationById(999L)).thenReturn(Optional.empty());

		assertThrows(WorkNotFoundException.class, () -> service.getWorkEvaluation(999L));
	}
}