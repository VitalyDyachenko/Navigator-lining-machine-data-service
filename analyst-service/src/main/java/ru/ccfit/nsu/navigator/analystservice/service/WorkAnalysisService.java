package ru.ccfit.nsu.navigator.analystservice.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.ccfit.nsu.navigator.analystservice.analyzer.WorkAnalyzer;
import ru.ccfit.nsu.navigator.analystservice.entity.work.Work;
import ru.ccfit.nsu.navigator.analystservice.repository.WorkRepository;


// Сервис транзакционной обработки задачи анализа работы
@Service
public class WorkAnalysisService {

	private static final Logger log = LoggerFactory.getLogger(WorkAnalysisService.class);

	private final WorkRepository workRepository;
	private final WorkAnalyzer workAnalyzer;

	public WorkAnalysisService(WorkRepository workRepository, WorkAnalyzer workAnalyzer) {
		this.workRepository = workRepository;
		this.workAnalyzer = workAnalyzer;
	}

	// Выполнение анализа с проверкой идемпотентности и фиксацией статуса в БД
	@Transactional
	public void processAnalysis(Long workId) {
		Work work = workRepository.findById(workId)
				.orElseThrow(() -> new IllegalStateException("Work not found: " + workId));

		if (!work.isPendingAnalysis()) {
			log.info("Skipping analysis because work status is already {}: workId={}", work.getStatus(), workId);
			return;
		}

		var result = workAnalyzer.analyze(workId);

		work.completeAnalysis(
				result.alignmentRmsMm(),
				result.levelRmsMm()
		);

		workRepository.save(work);

		log.info(
				"Completed work analysis: workId={}, alignmentRmsMm={}, levelRmsMm={}, mark={}",
				workId,
				work.getAlignmentRmsMm(),
				work.getLevelRmsMm(),
				work.getMark()
		);
	}
}