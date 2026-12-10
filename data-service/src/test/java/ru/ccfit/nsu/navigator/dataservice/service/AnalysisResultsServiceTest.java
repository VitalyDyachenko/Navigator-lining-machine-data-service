package ru.ccfit.nsu.navigator.dataservice.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkEvaluationResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;
import ru.ccfit.nsu.navigator.dataservice.exception.ServiceUnavailableException;
import ru.ccfit.nsu.navigator.dataservice.exception.WorkNotFoundException;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkRepository;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.function.Supplier;

import static org.mockito.Mockito.doThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnalysisResultsServiceTest {

	@Mock
	private WorkRepository workRepository;

	@Mock
	private DatabaseTransactionExecutor transactionExecutor;

	private AnalysisResultsService service;

	@BeforeEach
	void setUp() {
		lenient().when(transactionExecutor.executeReadOnly(any()))
				.thenAnswer(invocation -> invocation.<Supplier<WorkEvaluationResponse>>getArgument(0).get());
		service = new AnalysisResultsService(workRepository, transactionExecutor);
	}

	// Проверка возврата результата оценки при наличии записи
	@Test
	void getWorkEvaluation_shouldReturnEvaluationWhenWorkExists() {
		WorkEvaluationResponse expected = new WorkEvaluationResponse(
				WorkStatus.DONE,
				null,
				new BigDecimal("8.50")
		);
		when(workRepository.findEvaluationById(1L)).thenReturn(Optional.of(expected));

		WorkEvaluationResponse actual = service.getWorkEvaluation(1L);

		assertEquals(expected, actual);
	}

	// Проверка выброса WorkNotFoundException при отсутствии записи
	@Test
	void getWorkEvaluation_shouldThrowWhenWorkNotFound() {
		when(workRepository.findEvaluationById(999L)).thenReturn(Optional.empty());

		assertThrows(WorkNotFoundException.class, () -> service.getWorkEvaluation(999L));
	}

	// Проверка проброса ServiceUnavailableException при недоступности БД
	@Test
	void getWorkEvaluation_shouldPropagateServiceUnavailableWhenDatabaseDown() {
		doThrow(ServiceUnavailableException.database()).when(transactionExecutor).executeReadOnly(any());

		assertThrows(ServiceUnavailableException.class, () -> service.getWorkEvaluation(1L));
	}
}