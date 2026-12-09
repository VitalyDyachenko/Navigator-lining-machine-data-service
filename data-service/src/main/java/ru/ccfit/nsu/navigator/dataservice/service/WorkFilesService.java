package ru.ccfit.nsu.navigator.dataservice.service;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import ru.ccfit.nsu.navigator.dataservice.dto.DownloadFileResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkFilesResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkFiles;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidFileTypeException;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidWorkFilesException;
import ru.ccfit.nsu.navigator.dataservice.exception.WorkNotFoundException;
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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Service
public class WorkFilesService {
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

    public WorkFilesService(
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

    public Long saveFiles(
            MultipartFile surveyFile,
            MultipartFile calculationFile,
            MultipartFile correctionFile
    ) throws IOException {
        // Проверка пустых файлов, расширений и извлечение базового имени без формата
        String surveyBaseName = extractAndValidateBaseFilename(surveyFile, SURVEY_SPEC);
        String calculationBaseName = extractAndValidateBaseFilename(calculationFile, CALCULATION_SPEC);
        String correctionBaseName = extractAndValidateBaseFilename(correctionFile, WORK_SPEC);

        // Сверка базовых имён файлов с учётом регистра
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

        // Отсечение файлов с чужой известной сигнатурой до запуска парсеров
        validateKnownSignature(surveyBytes, SURVEY_SPEC);
        validateKnownSignature(calculationBytes, CALCULATION_SPEC);
        validateKnownSignature(workBytes, WORK_SPEC);

        SrvSurvey survey = new SurveyParser().parse(surveyBytes);
        PrmCalculation calculation = new CalculationParser().parse(calculationBytes);
        CrmCorrection correction = new CorrectionParser().parse(workBytes);

        // Выполнение записи в БД и постановки события после завершения парсинга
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

    public WorkFilesResponse getWorkFilesInfo(Long id) {
        return transactionExecutor.executeReadOnly(() ->
                filesRepository.findFilesInfoById(id)
                        .orElseThrow(() -> new WorkNotFoundException(id))
        );
    }

    public DownloadFileResponse getFile(Long id, String type) {
        WorkFiles files = transactionExecutor.executeReadOnly(() ->
                filesRepository.findById(id)
                        .orElseThrow(() -> new WorkNotFoundException(id))
        );
        String baseName = files.getFilename();

        return switch (type) {
            case "survey" -> new DownloadFileResponse(
                    baseName + SURVEY_SPEC.extension(),
                    files.getSurveyFile()
            );
            case "calculation" -> new DownloadFileResponse(
                    baseName + CALCULATION_SPEC.extension(),
                    files.getCalculationFile()
            );
            case "work" -> new DownloadFileResponse(
                    baseName + WORK_SPEC.extension(),
                    files.getWorkFile()
            );
            default -> throw new InvalidFileTypeException(type);
        };
    }

    public byte[] getFilesArchive(Long id) throws IOException {
        WorkFiles files = transactionExecutor.executeReadOnly(() ->
                filesRepository.findById(id)
                        .orElseThrow(() -> new WorkNotFoundException(id))
        );
        String baseName = sanitizeBaseFilename(files.getFilename());

        ByteArrayOutputStream output = new ByteArrayOutputStream();

        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            addToZip(zip, baseName + SURVEY_SPEC.extension(), files.getSurveyFile());
            addToZip(zip, baseName + CALCULATION_SPEC.extension(), files.getCalculationFile());
            addToZip(zip, baseName + WORK_SPEC.extension(), files.getWorkFile());
        }

        return output.toByteArray();
    }

    private void addToZip(
            ZipOutputStream zip,
            String entryName,
            byte[] content
    ) throws IOException {
        zip.putNextEntry(new ZipEntry(entryName));
        zip.write(content);
        zip.closeEntry();
    }

    private String sanitizeBaseFilename(String filename) {
        String safeName = stripPath(filename);
        if (safeName.isBlank() || safeName.equals(".") || safeName.equals("..")) {
            return "work";
        }
        return safeName;
    }

    private String stripPath(String filename) {
        String normalized = filename.replace('\\', '/');
        return normalized.substring(normalized.lastIndexOf('/') + 1);
    }

    private record ExpectedFileSpec(String partName, String extension, String signature) {
    }
}