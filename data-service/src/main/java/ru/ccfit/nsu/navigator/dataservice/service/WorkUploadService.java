package ru.ccfit.nsu.navigator.dataservice.service;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkFiles;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidWorkFilesException;
import ru.ccfit.nsu.navigator.dataservice.messaging.WorkAnalysisRequestedEvent;
import ru.ccfit.nsu.navigator.dataservice.parser.crm.CorrectionParser;
import ru.ccfit.nsu.navigator.dataservice.parser.crm.model.CrmCorrection;
import ru.ccfit.nsu.navigator.dataservice.parser.prm.CalculationParser;
import ru.ccfit.nsu.navigator.dataservice.parser.prm.model.PrmCalculation;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.SurveyParser;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.model.SrvSurvey;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkFilesRepository;
import ru.ccfit.nsu.navigator.dataservice.service.persistence.CalculationPersistenceService;
import ru.ccfit.nsu.navigator.dataservice.service.persistence.CorrectionPersistenceService;
import ru.ccfit.nsu.navigator.dataservice.service.persistence.SurveyPersistenceService;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

// Сервис валидации, разбора, сохранения комплекта файлов работы и запуска анализа
@Service
public class WorkUploadService {

	private static final int SIGNATURE_LENGTH = 6;
	private static final ExpectedFileSpec SURVEY_SPEC = new ExpectedFileSpec("surveyFile", ".srv", "NavSRV");
	private static final ExpectedFileSpec CALCULATION_SPEC = new ExpectedFileSpec("calculationFile", ".prm", "NavPRM");
	private static final ExpectedFileSpec WORK_SPEC = new ExpectedFileSpec("correctionFile", ".crm", "NavCRM");
	private static final Set<String> KNOWN_SIGNATURES = Set.of(
			SURVEY_SPEC.signature(),
			CALCULATION_SPEC.signature(),
			WORK_SPEC.signature()
	);

	private final WorkFilesRepository filesRepository;
	private final SurveyPersistenceService surveyPersistenceService;
	private final CalculationPersistenceService calculationPersistenceService;
	private final CorrectionPersistenceService correctionPersistenceService;
	private final ApplicationEventPublisher eventPublisher;
	private final DatabaseTransactionExecutor transactionExecutor;

	public WorkUploadService(
			WorkFilesRepository filesRepository,
			SurveyPersistenceService surveyPersistenceService,
			CalculationPersistenceService calculationPersistenceService,
			CorrectionPersistenceService correctionPersistenceService,
			ApplicationEventPublisher eventPublisher,
			DatabaseTransactionExecutor transactionExecutor
	) {
		this.filesRepository = filesRepository;
		this.surveyPersistenceService = surveyPersistenceService;
		this.calculationPersistenceService = calculationPersistenceService;
		this.correctionPersistenceService = correctionPersistenceService;
		this.eventPublisher = eventPublisher;
		this.transactionExecutor = transactionExecutor;
	}

	// Разбор файлов до открытия транзакции и сохранение данных работы в БД
	public Long saveFiles(
			MultipartFile surveyFile,
			MultipartFile calculationFile,
			MultipartFile correctionFile
	) throws IOException {
		String surveyBaseName = extractAndValidateBaseFilename(surveyFile, SURVEY_SPEC);
		String calculationBaseName = extractAndValidateBaseFilename(calculationFile, CALCULATION_SPEC);
		String correctionBaseName = extractAndValidateBaseFilename(correctionFile, WORK_SPEC);

		if (!Objects.equals(surveyBaseName, calculationBaseName)
				|| !Objects.equals(surveyBaseName, correctionBaseName)) {
			throw InvalidWorkFilesException.mismatchedFilenames(
					surveyFile.getOriginalFilename(),
					calculationFile.getOriginalFilename(),
					correctionFile.getOriginalFilename()
			);
		}

		byte[] surveyBytes = surveyFile.getBytes();
		byte[] calculationBytes = calculationFile.getBytes();
		byte[] workBytes = correctionFile.getBytes();

		validateKnownSignature(surveyBytes, SURVEY_SPEC);
		validateKnownSignature(calculationBytes, CALCULATION_SPEC);
		validateKnownSignature(workBytes, WORK_SPEC);

		SrvSurvey survey = new SurveyParser().parse(surveyBytes);
		PrmCalculation calculation = new CalculationParser().parse(calculationBytes);
		CrmCorrection correction = new CorrectionParser().parse(workBytes);

		// Сохранение в БД и публикация события анализа после завершения парсинга
		return transactionExecutor.execute(() -> {
			Long workId = surveyPersistenceService.save(survey);
			calculationPersistenceService.save(workId, survey, calculation);
			correctionPersistenceService.save(workId, survey, correction);

			WorkFiles files = new WorkFiles(
					workId,
					surveyBaseName,
					surveyBytes,
					calculationBytes,
					workBytes
			);

			filesRepository.save(files);
			eventPublisher.publishEvent(new WorkAnalysisRequestedEvent(workId));

			return workId;
		});
	}

	// Проверка непустоты файла, расширения и выделение базового имени без пути и формата
	private String extractAndValidateBaseFilename(MultipartFile file, ExpectedFileSpec spec) {
		if (file == null || file.isEmpty()) {
			throw InvalidWorkFilesException.emptyFile(spec.partName(), spec.extension());
		}

		String originalFilename = file.getOriginalFilename();
		if (originalFilename == null || originalFilename.isBlank()) {
			throw InvalidWorkFilesException.invalidExtension(spec.partName(), spec.extension(), "");
		}

		String shortFilename = stripPath(originalFilename);
		String lowerFilename = shortFilename.toLowerCase(Locale.ROOT);
		if (!lowerFilename.endsWith(spec.extension())) {
			throw InvalidWorkFilesException.invalidExtension(spec.partName(), spec.extension(), originalFilename);
		}

		String baseName = shortFilename.substring(0, shortFilename.length() - spec.extension().length());
		if (baseName.isBlank() || baseName.equals(".") || baseName.equals("..")) {
			throw InvalidWorkFilesException.invalidExtension(spec.partName(), spec.extension(), originalFilename);
		}

		return baseName;
	}

	// Проверка первых байт на наличие известной сигнатуры другого формата
	private void validateKnownSignature(byte[] bytes, ExpectedFileSpec spec) {
		if (bytes.length < SIGNATURE_LENGTH) {
			return;
		}

		String actualSignature = new String(bytes, 0, SIGNATURE_LENGTH, StandardCharsets.US_ASCII);
		if (KNOWN_SIGNATURES.contains(actualSignature) && !actualSignature.equals(spec.signature())) {
			throw InvalidWorkFilesException.unexpectedSignature(
					spec.partName(),
					spec.extension(),
					spec.signature(),
					actualSignature
			);
		}
	}

	private String stripPath(String filename) {
		String normalized = filename.replace('\\', '/');
		return normalized.substring(normalized.lastIndexOf('/') + 1);
	}

	private record ExpectedFileSpec(String partName, String extension, String signature) {
	}
}