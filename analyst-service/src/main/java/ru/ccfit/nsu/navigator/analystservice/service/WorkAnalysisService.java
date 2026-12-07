package ru.ccfit.nsu.navigator.analystservice.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.ccfit.nsu.navigator.analystservice.analyzer.WorkAnalysisException;
import ru.ccfit.nsu.navigator.analystservice.analyzer.WorkAnalyzer;
import ru.ccfit.nsu.navigator.analystservice.entity.work.Work;
import ru.ccfit.nsu.navigator.analystservice.repository.WorkRepository;

import java.math.BigDecimal;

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

		try {
			BigDecimal mark = workAnalyzer.analyze(workId);
			work.completeAnalysis(mark);
			workRepository.save(work);
			log.info("Completed work analysis: workId={}, mark={}", workId, work.getMark());
		} catch (WorkAnalysisException ex) {
			work.failAnalysis(ex.getMessage());
			workRepository.save(work);
			log.warn("Work analysis failed with business error: workId={}, reason={}", workId, ex.getMessage());
		}
	}
}