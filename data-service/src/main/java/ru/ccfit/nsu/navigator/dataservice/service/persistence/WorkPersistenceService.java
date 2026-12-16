package ru.ccfit.nsu.navigator.dataservice.service.persistence;

import org.springframework.stereotype.Service;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkFiles;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkFilesRepository;
import ru.ccfit.nsu.navigator.dataservice.service.upload.ParsedWorkFiles;

// Единый фасад сохранения всех таблиц и исходных файлов работы в рамках транзакции
@Service
public class WorkPersistenceService {

	private final SurveyPersistenceService surveyPersistenceService;
	private final CalculationPersistenceService calculationPersistenceService;
	private final CorrectionPersistenceService correctionPersistenceService;
	private final WorkFilesRepository filesRepository;

	public WorkPersistenceService(
			SurveyPersistenceService surveyPersistenceService,
			CalculationPersistenceService calculationPersistenceService,
			CorrectionPersistenceService correctionPersistenceService,
			WorkFilesRepository filesRepository
	) {
		this.surveyPersistenceService = surveyPersistenceService;
		this.calculationPersistenceService = calculationPersistenceService;
		this.correctionPersistenceService = correctionPersistenceService;
		this.filesRepository = filesRepository;
	}

	// Сохранение данных съёмки, проекта, выправки и исходного комплекта файлов работы
	public Long save(ParsedWorkFiles work) {
		Long workId = surveyPersistenceService.save(work.survey());
		calculationPersistenceService.save(workId, work.calculation());
		correctionPersistenceService.save(workId, work.correction());

		WorkFiles files = new WorkFiles(
				workId,
				work.baseFilename(),
				work.surveyBytes(),
				work.calculationBytes(),
				work.correctionBytes()
		);
		filesRepository.save(files);

		return workId;
	}
}