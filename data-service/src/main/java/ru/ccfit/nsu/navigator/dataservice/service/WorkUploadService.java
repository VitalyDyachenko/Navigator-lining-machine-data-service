package ru.ccfit.nsu.navigator.dataservice.service;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import ru.ccfit.nsu.navigator.dataservice.messaging.WorkAnalysisRequestedEvent;
import ru.ccfit.nsu.navigator.dataservice.persistence.DatabaseTransactionExecutor;
import ru.ccfit.nsu.navigator.dataservice.service.persistence.WorkPersistenceData;
import ru.ccfit.nsu.navigator.dataservice.service.persistence.WorkPersistenceService;
import ru.ccfit.nsu.navigator.dataservice.service.upload.ParsedWorkFiles;
import ru.ccfit.nsu.navigator.dataservice.service.upload.ValidatedWorkFiles;
import ru.ccfit.nsu.navigator.dataservice.service.upload.WorkFilesParser;
import ru.ccfit.nsu.navigator.dataservice.service.upload.WorkFilesValidator;
import ru.ccfit.nsu.navigator.dataservice.service.upload.WorkValidator;

import java.io.IOException;

// Оркестрация валидации, разбора, сохранения комплекта файлов работы и запуска анализа
@Service
public class WorkUploadService {
	private final WorkFilesValidator filesValidator;
	private final WorkFilesParser filesParser;
	private final WorkValidator workValidator;
	private final WorkPersistenceService workPersistenceService;
	private final ApplicationEventPublisher eventPublisher;
	private final DatabaseTransactionExecutor transactionExecutor;

	public WorkUploadService(
			WorkFilesValidator filesValidator,
			WorkFilesParser filesParser,
			WorkValidator workValidator,
			WorkPersistenceService workPersistenceService,
			ApplicationEventPublisher eventPublisher,
			DatabaseTransactionExecutor transactionExecutor
	) {
		this.filesValidator = filesValidator;
		this.filesParser = filesParser;
		this.workValidator = workValidator;
		this.workPersistenceService = workPersistenceService;
		this.eventPublisher = eventPublisher;
		this.transactionExecutor = transactionExecutor;
	}

	// Выполнение проверок и парсинга до транзакции, сохранение в БД и публикация события анализа
	public Long saveFiles(
			MultipartFile surveyFile,
			MultipartFile calculationFile,
			MultipartFile correctionFile
	) throws IOException {
		ValidatedWorkFiles validatedFiles = filesValidator.validate(
				surveyFile,
				calculationFile,
				correctionFile
		);
		ParsedWorkFiles parsedWork = filesParser.parse(validatedFiles);
		workValidator.validate(parsedWork);

		WorkPersistenceData persistenceData = new WorkPersistenceData(
				parsedWork.baseFilename(),
				parsedWork.surveyBytes(),
				parsedWork.calculationBytes(),
				parsedWork.correctionBytes(),
				parsedWork.survey(),
				parsedWork.calculation(),
				parsedWork.correction()
		);

		return transactionExecutor.execute(() -> {
			Long workId = workPersistenceService.save(persistenceData);
			eventPublisher.publishEvent(new WorkAnalysisRequestedEvent(workId));
			return workId;
		});
	}
}