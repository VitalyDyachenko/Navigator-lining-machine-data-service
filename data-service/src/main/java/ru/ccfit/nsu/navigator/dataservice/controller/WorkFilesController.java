package ru.ccfit.nsu.navigator.dataservice.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.ccfit.nsu.navigator.dataservice.dto.DownloadFileResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkFilesResponse;
import ru.ccfit.nsu.navigator.dataservice.service.WorkFilesService;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

// Контроллер получения информации и скачивания исходных файлов работ
@RestController
@RequestMapping("/api/workfiles")
@Tag(name = "Work Files", description = "Операции для получения информации и скачивания файлов работ")
public class WorkFilesController {

    private final WorkFilesService service;

    public WorkFilesController(WorkFilesService service) {
        this.service = service;
    }

    // Получение метаданных файлов работы
    @Operation(summary = "Получить информацию о файлах работы")
    @GetMapping("/{id}/info")
    public ResponseEntity<WorkFilesResponse> getWorkFilesInfo(@PathVariable Long id) {
        WorkFilesResponse response = service.getWorkFilesInfo(id);
        return ResponseEntity.ok(response);
    }

    // Скачивание ZIP-архива со всеми файлами работы
    @Operation(summary = "Скачать все файлы работы")
    @GetMapping("/{id}/archive")
    public ResponseEntity<byte[]> downloadWorkFiles(@PathVariable Long id) throws IOException {
        byte[] archive = service.getFilesArchive(id);

        return ResponseEntity.ok()
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename("work-" + id + ".zip")
                                .build()
                                .toString()
                )
                .contentType(MediaType.parseMediaType("application/zip"))
                .body(archive);
    }

    // Скачивание одного файла работы по типу (srv, prm, crm)
    @Operation(summary = "Скачать 1 файл работы")
    @GetMapping("/{id}/{type}")
    public ResponseEntity<byte[]> downloadFile(
            @PathVariable Long id,
            @Parameter(schema = @Schema(allowableValues = {"srv", "prm", "crm"}))
            @PathVariable String type
    ) {
        DownloadFileResponse file = service.getFile(id, type);

        return ResponseEntity.ok()
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(file.filename(), StandardCharsets.UTF_8)
                                .build()
                                .toString()
                )
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(file.content());
    }
}