package ru.ccfit.nsu.navigator.dataservice.service;

import org.springframework.stereotype.Service;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkEvaluationResponse;
import ru.ccfit.nsu.navigator.dataservice.exception.WorkNotFoundException;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkRepository;

// Сервис чтения результатов анализа работ
@Service
public class AnalysisResultsService {

	private final WorkRepository workRepository;
	private final DatabaseTransactionExecutor transactionExecutor;

	public AnalysisResultsService(
			WorkRepository workRepository,
			DatabaseTransactionExecutor transactionExecutor
	) {
		this.workRepository = workRepository;
		this.transactionExecutor = transactionExecutor;
	}

	// Получение оценки работы по идентификатору с проверкой наличия записи
	public WorkEvaluationResponse getWorkEvaluation(Long id) {
		return transactionExecutor.executeReadOnly(() ->
				workRepository.findEvaluationById(id)
						.orElseThrow(() -> new WorkNotFoundException(id))
		);
	}
}