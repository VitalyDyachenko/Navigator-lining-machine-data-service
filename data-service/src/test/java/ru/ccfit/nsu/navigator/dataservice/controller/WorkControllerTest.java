package ru.ccfit.nsu.navigator.dataservice.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.restdocs.test.autoconfigure.AutoConfigureRestDocs;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ru.ccfit.nsu.navigator.dataservice.config.TraceIdFilter;
import ru.ccfit.nsu.navigator.dataservice.dto.DownloadFileResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkFilesResponse;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidFileTypeException;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidWorkFilesException;
import ru.ccfit.nsu.navigator.dataservice.exception.ServiceUnavailableException;
import ru.ccfit.nsu.navigator.dataservice.exception.WorkNotFoundException;
import ru.ccfit.nsu.navigator.dataservice.exception.parsing.SrvParsingException;
import ru.ccfit.nsu.navigator.dataservice.service.WorkFilesService;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;


import static org.mockito.ArgumentMatchers.any;
import static org.springframework.restdocs.request.RequestDocumentation.*;
import static ru.ccfit.nsu.navigator.dataservice.controller.EndpointDocumentation.endpoint;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.restdocs.mockmvc.MockMvcRestDocumentation.document;
import static org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders.get;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessResponse;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.prettyPrint;
import static org.springframework.restdocs.payload.PayloadDocumentation.fieldWithPath;
import static org.springframework.restdocs.payload.PayloadDocumentation.responseFields;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders.multipart;


@WebMvcTest(WorkFilesController.class)
@AutoConfigureRestDocs
@Import(TraceIdFilter.class)
class WorkControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private WorkFilesService service;

	// ТЕСТЫ ДЛЯ КОНТРАКТА API (генерируют документацию target/generated-docs/index.html)

	@Test
	void getWorkFilesInfo_shouldReturnWorkFiles() throws Exception {
		WorkFilesResponse response = new WorkFilesResponse(
				1L,
				"#83000235"
		);
		when(service.getWorkFilesInfo(eq(1L))).thenReturn(response);

		mockMvc.perform(get("/api/works/{id}/files/info", 1L))
				.andExpect(status().isOk())
				.andDo(document("work-files/get-info",
						preprocessResponse(prettyPrint()),
						endpoint(),
						pathParameters(
								parameterWithName("id").description("Уникальный ID работы")
						),
						responseFields(
								fieldWithPath("id").description("Уникальный ID работы"),
								fieldWithPath("filename").description("Базовое имя файлов работы (без расширения)")
						)
				));
	}

	@Test
	void getWorkInfo_whenNotFound_shouldReturn404() throws Exception {
		when(service.getWorkFilesInfo(eq(999L)))
				.thenThrow(new WorkNotFoundException(999L));

		mockMvc.perform(get("/api/works/{id}/files/info", 999L))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.code").value("WORK_NOT_FOUND"))
				.andDo(document("work-files/get-info-not-found",
						preprocessResponse(prettyPrint())
						)
				);
	}

	@Test
	void uploadFiles_shouldSaveFilesAndReturnId() throws Exception {
		MockMultipartFile surveyFile = new MockMultipartFile(
				"surveyFile",
				"#83000235.srv",
				"application/octet-stream",
				"survey content".getBytes()
		);
		MockMultipartFile calculationFile = new MockMultipartFile(
				"calculationFile",
				"#83000235.prm",
				"application/octet-stream",
				"calculation content".getBytes()
		);
		MockMultipartFile correctionFile = new MockMultipartFile(
				"correctionFile",
				"#83000235.crm",
				"application/octet-stream",
				"work content".getBytes()
		);

		when(service.saveFiles(any(), any(), any())).thenReturn(42L);

		mockMvc.perform(multipart("/api/works")
						.file(surveyFile)
						.file(calculationFile)
						.file(correctionFile))
				.andExpect(status().isOk())
				.andDo(document("work-files/upload",
						preprocessResponse(prettyPrint()),
						endpoint(),
						requestParts(
								partWithName("surveyFile").description("Файл съёмки (.srv)"),
								partWithName("calculationFile").description("Файл проекта (.prm)"),
								partWithName("correctionFile").description("Файл выправки (.crm)")
						),
						responseFields(
								fieldWithPath("id").description("Уникальный ID созданной записи с файлами")
						)
				));
	}

	@Test
	void uploadFiles_whenEmptyFile_shouldReturn400() throws Exception {
		// Подготовка частей запроса с пустым файлом съёмки
		MockMultipartFile surveyFile = new MockMultipartFile(
				"surveyFile",
				"#83000235.srv",
				"application/octet-stream",
				new byte[0]
		);
		MockMultipartFile calculationFile = new MockMultipartFile(
				"calculationFile",
				"#83000235.prm",
				"application/octet-stream",
				"calculation content".getBytes()
		);
		MockMultipartFile correctionFile = new MockMultipartFile(
				"correctionFile",
				"#83000235.crm",
				"application/octet-stream",
				"work content".getBytes()
		);

		when(service.saveFiles(any(), any(), any()))
				.thenThrow(InvalidWorkFilesException.emptyFile("surveyFile", ".srv"));

		mockMvc.perform(multipart("/api/works")
						.file(surveyFile)
						.file(calculationFile)
						.file(correctionFile))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.code").value("INVALID_WORK_FILES"))
				.andDo(document("work-files/upload-empty-file",
						preprocessResponse(prettyPrint())
				));
	}

	@Test
	void uploadFiles_whenInvalidFileFormat_shouldReturn400() throws Exception {
		// Подготовка частей запроса с неверным расширением файла съёмки
		MockMultipartFile surveyFile = new MockMultipartFile(
				"surveyFile",
				"#83000235.prm",
				"application/octet-stream",
				"survey content".getBytes()
		);
		MockMultipartFile calculationFile = new MockMultipartFile(
				"calculationFile",
				"#83000235.prm",
				"application/octet-stream",
				"calculation content".getBytes()
		);
		MockMultipartFile correctionFile = new MockMultipartFile(
				"correctionFile",
				"#83000235.crm",
				"application/octet-stream",
				"work content".getBytes()
		);

		when(service.saveFiles(any(), any(), any()))
				.thenThrow(InvalidWorkFilesException.invalidExtension("surveyFile", ".srv", "#83000235.prm"));

		mockMvc.perform(multipart("/api/works")
						.file(surveyFile)
						.file(calculationFile)
						.file(correctionFile))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.code").value("INVALID_WORK_FILES"))
				.andDo(document("work-files/upload-invalid-format",
						preprocessResponse(prettyPrint())
				));
	}

	@Test
	void uploadFiles_whenMismatchedFilenames_shouldReturn400() throws Exception {
		// Подготовка частей запроса с несовпадающими именами файлов
		MockMultipartFile surveyFile = new MockMultipartFile(
				"surveyFile",
				"#83000235.srv",
				"application/octet-stream",
				"survey content".getBytes()
		);
		MockMultipartFile calculationFile = new MockMultipartFile(
				"calculationFile",
				"#83000236.prm",
				"application/octet-stream",
				"calculation content".getBytes()
		);
		MockMultipartFile correctionFile = new MockMultipartFile(
				"correctionFile",
				"#83000235.crm",
				"application/octet-stream",
				"work content".getBytes()
		);

		when(service.saveFiles(any(), any(), any()))
				.thenThrow(InvalidWorkFilesException.mismatchedFilenames(
						"#83000235.srv",
						"#83000236.prm",
						"#83000235.crm"
				));

		mockMvc.perform(multipart("/api/works")
						.file(surveyFile)
						.file(calculationFile)
						.file(correctionFile))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.code").value("INVALID_WORK_FILES"))
				.andDo(document("work-files/upload-mismatched-filenames",
						preprocessResponse(prettyPrint())
				));
	}

	@Test
	void uploadFiles_whenParserException_shouldReturn400() throws Exception {
		// Проверка возврата ошибки разбора или согласованности содержимого файлов
		MockMultipartFile surveyFile = new MockMultipartFile(
				"surveyFile",
				"#83000235.srv",
				"application/octet-stream",
				"broken survey".getBytes()
		);
		MockMultipartFile calculationFile = new MockMultipartFile(
				"calculationFile",
				"#83000235.prm",
				"application/octet-stream",
				"calculation content".getBytes()
		);
		MockMultipartFile correctionFile = new MockMultipartFile(
				"correctionFile",
				"#83000235.crm",
				"application/octet-stream",
				"work content".getBytes()
		);

		when(service.saveFiles(any(), any(), any()))
				.thenThrow(new SrvParsingException("Invalid SRV file structure"));

		mockMvc.perform(multipart("/api/works")
						.file(surveyFile)
						.file(calculationFile)
						.file(correctionFile))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.code").value("PARSER_EXCEPTION"))
				.andDo(document("work-files/upload-parser-error",
						preprocessResponse(prettyPrint())
				));
	}

	@Test
	void downloadFile_shouldReturnFileContentAndHeader() throws Exception {
		DownloadFileResponse fileResponse = new DownloadFileResponse(
				"#83000235.srv",
				"test binary content".getBytes()
		);
		when(service.getFile(1L, "survey")).thenReturn(fileResponse);

		mockMvc.perform(get("/api/works/{id}/files/{type}", 1L, "survey"))
				.andExpect(status().isOk())
				.andExpect(header().exists(HttpHeaders.CONTENT_DISPOSITION))
				.andDo(document("work-files/download-file",
						preprocessResponse(prettyPrint()),
						endpoint(),
						pathParameters(
								parameterWithName("id").description("Уникальный ID работы"),
								parameterWithName("type").description("Тип скачиваемого файла (`survey` (съёмка), `calculation` (проект) или `work` (выправка))")
						)
				));
	}

	@Test
	void downloadFile_whenInvalidType_shouldReturn400() throws Exception {
		when(service.getFile(1L, "invalid-type"))
				.thenThrow(new InvalidFileTypeException("invalid-type"));

		mockMvc.perform(get("/api/works/{id}/files/{type}", 1L, "invalid-type"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.code").value("INVALID_FILE_TYPE"))
				.andDo(document("work-files/download-file-invalid-type",
						preprocessResponse(prettyPrint())
				));
	}

	@Test
	void downloadFile_whenNotFound_shouldReturn404() throws Exception {
		when(service.getFile(999L, "survey"))
				.thenThrow(new WorkNotFoundException(999L));

		mockMvc.perform(get("/api/works/{id}/files/{type}", 999L, "survey"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.code").value("WORK_NOT_FOUND"))
				.andDo(document("work-files/download-file-not-found",
						preprocessResponse(prettyPrint())
				));
	}

	@Test
	void downloadWorkFiles_shouldReturnZipArchive() throws Exception {
		byte[] mockZipContent = "mock zip binary content".getBytes();
		when(service.getFilesArchive(1L)).thenReturn(mockZipContent);

		mockMvc.perform(get("/api/works/{id}/files", 1L))
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/zip"))
				.andExpect(header().exists(HttpHeaders.CONTENT_DISPOSITION))
				.andDo(document("work-files/download-archive",
						preprocessResponse(prettyPrint()),
						endpoint(),
						pathParameters(
								parameterWithName("id").description("Уникальный ID работы")
						)
				));
	}

	@Test
	void downloadWorkFiles_whenNotFound_shouldReturn404() throws Exception {
		when(service.getFilesArchive(999L))
				.thenThrow(new WorkNotFoundException(999L));

		mockMvc.perform(get("/api/works/{id}/files", 999L))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.code").value("WORK_NOT_FOUND"))
				.andDo(document("work-files/download-archive-not-found",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка возврата ошибки 503 при недоступности базы данных во время загрузки
	@Test
	void uploadFiles_whenDatabaseUnavailable_shouldReturn503() throws Exception {
		MockMultipartFile surveyFile = new MockMultipartFile(
				"surveyFile",
				"#83000235.srv",
				"application/octet-stream",
				"survey content".getBytes()
		);
		MockMultipartFile calculationFile = new MockMultipartFile(
				"calculationFile",
				"#83000235.prm",
				"application/octet-stream",
				"calculation content".getBytes()
		);
		MockMultipartFile correctionFile = new MockMultipartFile(
				"correctionFile",
				"#83000235.crm",
				"application/octet-stream",
				"work content".getBytes()
		);

		when(service.saveFiles(any(), any(), any()))
				.thenThrow(ServiceUnavailableException.database());

		mockMvc.perform(multipart("/api/works")
						.file(surveyFile)
						.file(calculationFile)
						.file(correctionFile))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status").value(503))
				.andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
				.andExpect(jsonPath("$.message").value("PostgreSQL database is unavailable"));
	}

	// Проверка возврата ошибки 503 при недоступности RabbitMQ и генерация сниппета REST Docs
	@Test
	void uploadFiles_whenRabbitMqUnavailable_shouldReturn503() throws Exception {
		MockMultipartFile surveyFile = new MockMultipartFile(
				"surveyFile",
				"#83000235.srv",
				"application/octet-stream",
				"survey content".getBytes()
		);
		MockMultipartFile calculationFile = new MockMultipartFile(
				"calculationFile",
				"#83000235.prm",
				"application/octet-stream",
				"calculation content".getBytes()
		);
		MockMultipartFile correctionFile = new MockMultipartFile(
				"correctionFile",
				"#83000235.crm",
				"application/octet-stream",
				"work content".getBytes()
		);

		when(service.saveFiles(any(), any(), any()))
				.thenThrow(ServiceUnavailableException.rabbitMq());

		mockMvc.perform(multipart("/api/works")
						.file(surveyFile)
						.file(calculationFile)
						.file(correctionFile))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status").value(503))
				.andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
				.andExpect(jsonPath("$.message").value("RabbitMQ broker is unavailable"))
				.andDo(document("work-files/upload-service-unavailable",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка возврата ошибки 503 при недоступности БД для информации о файлах
	@Test
	void getWorkFilesInfo_whenDatabaseUnavailable_shouldReturn503() throws Exception {
		when(service.getWorkFilesInfo(1L)).thenThrow(ServiceUnavailableException.database());

		mockMvc.perform(get("/api/works/{id}/files/info", 1L))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status").value(503))
				.andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
				.andExpect(jsonPath("$.message").value("PostgreSQL database is unavailable"))
				.andDo(document("work-files/get-info-service-unavailable",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка возврата ошибки 503 при недоступности БД во время скачивания одного файла
	@Test
	void downloadFile_whenDatabaseUnavailable_shouldReturn503() throws Exception {
		when(service.getFile(1L, "survey")).thenThrow(ServiceUnavailableException.database());

		mockMvc.perform(get("/api/works/{id}/files/{type}", 1L, "survey"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status").value(503))
				.andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
				.andExpect(jsonPath("$.message").value("PostgreSQL database is unavailable"))
				.andDo(document("work-files/download-file-service-unavailable",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка возврата ошибки 503 при недоступности БД во время скачивания архива
	@Test
	void downloadWorkFiles_whenDatabaseUnavailable_shouldReturn503() throws Exception {
		when(service.getFilesArchive(1L)).thenThrow(ServiceUnavailableException.database());

		mockMvc.perform(get("/api/works/{id}/files", 1L))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status").value(503))
				.andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
				.andExpect(jsonPath("$.message").value("PostgreSQL database is unavailable"))
				.andDo(document("work-files/download-archive-service-unavailable",
						preprocessResponse(prettyPrint())
				));
	}
}