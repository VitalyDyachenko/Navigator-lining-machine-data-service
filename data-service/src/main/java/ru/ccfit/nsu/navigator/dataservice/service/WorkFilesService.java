package ru.ccfit.nsu.navigator.dataservice.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.ccfit.nsu.navigator.dataservice.dto.DownloadFileResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkFilesResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkFiles;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidFileTypeException;
import ru.ccfit.nsu.navigator.dataservice.exception.WorkNotFoundException;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkFilesRepository;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

// Сервис чтения метаданных и скачивания исходных файлов работ
@Service
@Transactional(readOnly = true)
public class WorkFilesService {

    private static final String SURVEY_EXTENSION = ".srv";
    private static final String CALCULATION_EXTENSION = ".prm";
    private static final String CORRECTION_EXTENSION = ".crm";

    private final WorkFilesRepository filesRepository;

    public WorkFilesService(WorkFilesRepository filesRepository) {
        this.filesRepository = filesRepository;
    }

    // Получение базового имени файлов работы по идентификатору
    public WorkFilesResponse getWorkFilesInfo(Long id) {
        return filesRepository.findFilesInfoById(id)
                .map(info -> new WorkFilesResponse(info.id(), info.filename()))
                .orElseThrow(() -> new WorkNotFoundException(id));
    }

    // Получение содержимого и имени одного исходного файла работы по типу
    public DownloadFileResponse getFile(Long id, String type) {
        WorkFiles files = findFilesOrThrow(id);
        String baseName = files.getFilename();

        return switch (type) {
            case "srv" -> new DownloadFileResponse(
                    baseName + SURVEY_EXTENSION,
                    files.getSurveyFile()
            );
            case "prm" -> new DownloadFileResponse(
                    baseName + CALCULATION_EXTENSION,
                    files.getCalculationFile()
            );
            case "crm" -> new DownloadFileResponse(
                    baseName + CORRECTION_EXTENSION,
                    files.getWorkFile()
            );
            default -> throw new InvalidFileTypeException(type);
        };
    }

    // Формирование ZIP-архива со всеми тремя файлами работы
    public byte[] getFilesArchive(Long id) throws IOException {
        WorkFiles files = findFilesOrThrow(id);
        String baseName = sanitizeBaseFilename(files.getFilename());

        ByteArrayOutputStream output = new ByteArrayOutputStream();

        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            addToZip(zip, baseName + SURVEY_EXTENSION, files.getSurveyFile());
            addToZip(zip, baseName + CALCULATION_EXTENSION, files.getCalculationFile());
            addToZip(zip, baseName + CORRECTION_EXTENSION, files.getWorkFile());
        }

        return output.toByteArray();
    }

    private WorkFiles findFilesOrThrow(Long id) {
        return filesRepository.findById(id)
                .orElseThrow(() -> new WorkNotFoundException(id));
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
}