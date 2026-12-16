package ru.ccfit.nsu.navigator.dataservice.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.restdocs.test.autoconfigure.AutoConfigureRestDocs;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ru.ccfit.nsu.navigator.dataservice.config.TraceIdFilter;
import ru.ccfit.nsu.navigator.dataservice.dto.DownloadFileResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkFilesResponse;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidFileTypeException;
import ru.ccfit.nsu.navigator.dataservice.exception.WorkNotFoundException;
import ru.ccfit.nsu.navigator.dataservice.service.WorkFilesService;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.restdocs.mockmvc.MockMvcRestDocumentation.document;
import static org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders.get;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessResponse;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.prettyPrint;
import static org.springframework.restdocs.payload.PayloadDocumentation.fieldWithPath;
import static org.springframework.restdocs.payload.PayloadDocumentation.responseFields;
import static org.springframework.restdocs.request.RequestDocumentation.parameterWithName;
import static org.springframework.restdocs.request.RequestDocumentation.pathParameters;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static ru.ccfit.nsu.navigator.dataservice.controller.EndpointDocumentation.endpoint;

@WebMvcTest(WorkFilesController.class)
@AutoConfigureRestDocs
@Import(TraceIdFilter.class)
class WorkFilesControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private WorkFilesService service;

	// Проверка выдачи информации о файлах работы и генерация сниппета REST Docs
	@Test
	void getWorkFilesInfo_shouldReturnWorkFiles() throws Exception {
		WorkFilesResponse response = new WorkFilesResponse(1L, "#83000235");
		when(service.getWorkFilesInfo(eq(1L))).thenReturn(response);

		mockMvc.perform(get("/api/workfiles/{id}/info", 1L))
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

	// Проверка возврата 404 при отсутствии файлов работы для /info
	@Test
	void getWorkInfo_whenNotFound_shouldReturn404() throws Exception {
		when(service.getWorkFilesInfo(eq(999L)))
				.thenThrow(new WorkNotFoundException(999L));

		mockMvc.perform(get("/api/workfiles/{id}/info", 999L))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.code").value("WORK_NOT_FOUND"))
				.andDo(document("work-files/get-info-not-found",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка возврата ошибки 503 при недоступности БД для информации о файлах
	@Test
	void getWorkFilesInfo_whenDatabaseUnavailable_shouldReturn503() throws Exception {
		when(service.getWorkFilesInfo(1L)).thenThrow(new QueryTimeoutException("Query timed out"));

		mockMvc.perform(get("/api/workfiles/{id}/info", 1L))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status").value(503))
				.andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
				.andExpect(jsonPath("$.message").value("PostgreSQL database is unavailable"))
				.andDo(document("work-files/get-info-service-unavailable",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка скачивания одного файла работы и генерация сниппета REST Docs
	@Test
	void downloadFile_shouldReturnFileContentAndHeader() throws Exception {
		DownloadFileResponse fileResponse = new DownloadFileResponse(
				"#83000235.srv",
				"test binary content".getBytes()
		);
		when(service.getFile(1L, "srv")).thenReturn(fileResponse);

		mockMvc.perform(get("/api/workfiles/{id}/{type}", 1L, "srv"))
				.andExpect(status().isOk())
				.andExpect(header().exists(HttpHeaders.CONTENT_DISPOSITION))
				.andDo(document("work-files/download-file",
						preprocessResponse(prettyPrint()),
						endpoint(),
						pathParameters(
								parameterWithName("id").description("Уникальный ID работы"),
								parameterWithName("type").description("Тип скачиваемого файла (`srv` (съёмка), `prm` (проект) или `crm` (выправка))")
						)
				));
	}

	// Проверка возврата ошибки 400 при неизвестном типе файла
	@Test
	void downloadFile_whenInvalidType_shouldReturn400() throws Exception {
		when(service.getFile(1L, "invalid-type"))
				.thenThrow(new InvalidFileTypeException("invalid-type"));

		mockMvc.perform(get("/api/workfiles/{id}/{type}", 1L, "invalid-type"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.code").value("INVALID_FILE_TYPE"))
				.andDo(document("work-files/download-file-invalid-type",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка возврата 404 при скачивании несуществующего файла работы
	@Test
	void downloadFile_whenNotFound_shouldReturn404() throws Exception {
		when(service.getFile(999L, "srv"))
				.thenThrow(new WorkNotFoundException(999L));

		mockMvc.perform(get("/api/workfiles/{id}/{type}", 999L, "srv"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.code").value("WORK_NOT_FOUND"))
				.andDo(document("work-files/download-file-not-found",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка возврата ошибки 503 при недоступности БД во время скачивания одного файла
	@Test
	void downloadFile_whenDatabaseUnavailable_shouldReturn503() throws Exception {
		when(service.getFile(1L, "srv")).thenThrow(new QueryTimeoutException("Query timed out"));

		mockMvc.perform(get("/api/workfiles/{id}/{type}", 1L, "srv"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status").value(503))
				.andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
				.andExpect(jsonPath("$.message").value("PostgreSQL database is unavailable"))
				.andDo(document("work-files/download-file-service-unavailable",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка скачивания ZIP-архива файлов работы и генерация сниппета REST Docs
	@Test
	void downloadWorkFiles_shouldReturnZipArchive() throws Exception {
		byte[] mockZipContent = "mock zip binary content".getBytes();
		when(service.getFilesArchive(1L)).thenReturn(mockZipContent);

		mockMvc.perform(get("/api/workfiles/{id}/archive", 1L))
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

	// Проверка возврата 404 при скачивании архива несуществующей работы
	@Test
	void downloadWorkFiles_whenNotFound_shouldReturn404() throws Exception {
		when(service.getFilesArchive(999L))
				.thenThrow(new WorkNotFoundException(999L));

		mockMvc.perform(get("/api/workfiles/{id}/archive", 999L))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.code").value("WORK_NOT_FOUND"))
				.andDo(document("work-files/download-archive-not-found",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка возврата ошибки 503 при недоступности БД во время скачивания архива
	@Test
	void downloadWorkFiles_whenDatabaseUnavailable_shouldReturn503() throws Exception {
		when(service.getFilesArchive(1L)).thenThrow(new QueryTimeoutException("Query timed out"));

		mockMvc.perform(get("/api/workfiles/{id}/archive", 1L))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status").value(503))
				.andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
				.andExpect(jsonPath("$.message").value("PostgreSQL database is unavailable"))
				.andDo(document("work-files/download-archive-service-unavailable",
						preprocessResponse(prettyPrint())
				));
	}
}