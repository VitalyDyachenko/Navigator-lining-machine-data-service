package ru.ccfit.nsu.navigator.dataservice.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkEvaluationResponse;
import ru.ccfit.nsu.navigator.dataservice.exception.WorkNotFoundException;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkRepository;

// Сервис чтения результатов анализа работ
@Service
@Transactional(readOnly = true)
public class AnalysisResultsService {

	private final WorkRepository workRepository;

	public AnalysisResultsService(WorkRepository workRepository) {
		this.workRepository = workRepository;
	}

	// Получение оценки работы по идентификатору с проверкой наличия записи
	public WorkEvaluationResponse getWorkEvaluation(Long id) {
		return workRepository.findEvaluationById(id)
				.map(data -> new WorkEvaluationResponse(
						data.status(),
						data.statusDescription(),
						data.alignmentRmsMm(),
						data.levelRmsMm()
				))
				.orElseThrow(() -> new WorkNotFoundException(id));
	}
}