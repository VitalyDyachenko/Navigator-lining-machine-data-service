package ru.ccfit.nsu.navigator.dataservice.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.restdocs.test.autoconfigure.AutoConfigureRestDocs;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.restdocs.payload.JsonFieldType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ru.ccfit.nsu.navigator.dataservice.config.TraceIdFilter;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkEvaluationResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkFilesStatusResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkFilesStatusTableResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorksTableResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidFilterException;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidWorkFilesException;
import ru.ccfit.nsu.navigator.dataservice.exception.ServiceUnavailableException;
import ru.ccfit.nsu.navigator.dataservice.exception.WorkNotFoundException;
import ru.ccfit.nsu.navigator.dataservice.exception.parsing.ParserException;
import ru.ccfit.nsu.navigator.dataservice.service.AnalysisResultsService;
import ru.ccfit.nsu.navigator.dataservice.service.WorkDataService;
import ru.ccfit.nsu.navigator.dataservice.service.WorkUploadService;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.restdocs.mockmvc.MockMvcRestDocumentation.document;
import static org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders.get;
import static org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders.multipart;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessResponse;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.prettyPrint;
import static org.springframework.restdocs.payload.PayloadDocumentation.fieldWithPath;
import static org.springframework.restdocs.payload.PayloadDocumentation.responseFields;
import static org.springframework.restdocs.request.RequestDocumentation.parameterWithName;
import static org.springframework.restdocs.request.RequestDocumentation.partWithName;
import static org.springframework.restdocs.request.RequestDocumentation.pathParameters;
import static org.springframework.restdocs.request.RequestDocumentation.queryParameters;
import static org.springframework.restdocs.request.RequestDocumentation.requestParts;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static ru.ccfit.nsu.navigator.dataservice.controller.EndpointDocumentation.endpoint;

@WebMvcTest(WorksController.class)
@AutoConfigureRestDocs
@Import(TraceIdFilter.class)
class WorksControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private WorkUploadService workUploadService;

	@MockitoBean
	private WorkDataService workDataService;

	@MockitoBean
	private AnalysisResultsService analysisResultsService;

	// Проверка успешной загрузки комплекта файлов работы и генерация сниппета REST Docs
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

		when(workUploadService.saveFiles(any(), any(), any())).thenReturn(42L);

		mockMvc.perform(multipart("/api/works")
						.file(surveyFile)
						.file(calculationFile)
						.file(correctionFile))
				.andExpect(status().isOk())
				.andDo(document("works/upload",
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

	// Проверка возврата ошибки 400 при пустом файле в запросе
	@Test
	void uploadFiles_whenEmptyFile_shouldReturn400() throws Exception {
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

		when(workUploadService.saveFiles(any(), any(), any()))
				.thenThrow(InvalidWorkFilesException.emptyFile("surveyFile", ".srv"));

		mockMvc.perform(multipart("/api/works")
						.file(surveyFile)
						.file(calculationFile)
						.file(correctionFile))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.code").value("INVALID_WORK_FILES"))
				.andDo(document("works/upload-empty-file",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка возврата ошибки 400 при неверном расширении или формате файла
	@Test
	void uploadFiles_whenInvalidFileFormat_shouldReturn400() throws Exception {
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

		when(workUploadService.saveFiles(any(), any(), any()))
				.thenThrow(InvalidWorkFilesException.invalidExtension("surveyFile", ".srv", "#83000235.prm"));

		mockMvc.perform(multipart("/api/works")
						.file(surveyFile)
						.file(calculationFile)
						.file(correctionFile))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.code").value("INVALID_WORK_FILES"))
				.andDo(document("works/upload-invalid-format",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка возврата ошибки 400 при несовпадающих именах файлов работы
	@Test
	void uploadFiles_whenMismatchedFilenames_shouldReturn400() throws Exception {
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

		when(workUploadService.saveFiles(any(), any(), any()))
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
				.andDo(document("works/upload-mismatched-filenames",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка возврата ошибки 400 при ошибке парсинга файлов
	@Test
	void uploadFiles_whenParserException_shouldReturn400() throws Exception {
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

		when(workUploadService.saveFiles(any(), any(), any()))
				.thenThrow(new ParserException("SRV file parsing error"));

		mockMvc.perform(multipart("/api/works")
						.file(surveyFile)
						.file(calculationFile)
						.file(correctionFile))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.code").value("PARSER_EXCEPTION"))
				.andDo(document("works/upload-parser-error",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка возврата ошибки 503 при недоступности БД во время загрузки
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

		when(workUploadService.saveFiles(any(), any(), any()))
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

		when(workUploadService.saveFiles(any(), any(), any()))
				.thenThrow(ServiceUnavailableException.rabbitMq());

		mockMvc.perform(multipart("/api/works")
						.file(surveyFile)
						.file(calculationFile)
						.file(correctionFile))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status").value(503))
				.andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
				.andExpect(jsonPath("$.message").value("RabbitMQ broker is unavailable"))
				.andDo(document("works/upload-service-unavailable",
						preprocessResponse(prettyPrint())
				));
	}


	// Проверка возврата ошибки 400 при некорректном статусе, периоде или пагинации
	@Test
	void getWorkFilesStatus_whenFilterInvalid_shouldReturn400() throws Exception {
		when(workDataService.getWorkFilesStatus(null, null, "invalid", 0, 50))
				.thenThrow(new InvalidFilterException("Invalid status value: 'invalid'. Allowed values: ANALYZING, DONE, ERROR"));

		mockMvc.perform(get("/api/works/statuses")
						.param("status", "invalid"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.code").value("INVALID_FILTER"))
				.andDo(document("works/get-statuses-invalid-filter",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка возврата ошибки 400 при неверном формате даты или числа в параметрах статусов
	@Test
	void getWorkFilesStatus_whenParamFormatInvalid_shouldReturn400() throws Exception {
		mockMvc.perform(get("/api/works/statuses")
						.param("from", "17.01.2025"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.code").value("BAD_REQUEST"))
				.andExpect(jsonPath("$.message").value(
						"Invalid value '17.01.2025' for parameter 'from': expected date in format YYYY-MM-DD"
				))
				.andDo(document("works/get-statuses-invalid-param",
						preprocessResponse(prettyPrint())
				));

		mockMvc.perform(get("/api/works/statuses")
						.param("page", "abc"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.code").value("BAD_REQUEST"))
				.andExpect(jsonPath("$.message").value(
						"Invalid value 'abc' for parameter 'page': expected an integer"
				));
	}

	// Проверка возврата ошибки 503 при недоступности БД для таблицы статусов работ
	@Test
	void getWorkFilesStatus_whenDatabaseUnavailable_shouldReturn503() throws Exception {
		when(workDataService.getWorkFilesStatus(null, null, null, 0, 50))
				.thenThrow(new QueryTimeoutException("Query timed out"));

		mockMvc.perform(get("/api/works/statuses"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status").value(503))
				.andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
				.andExpect(jsonPath("$.message").value("PostgreSQL database is unavailable"))
				.andDo(document("works/get-statuses-service-unavailable",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка возврата ошибки 404 при отсутствии работы
	@Test
	void getWorkEvaluation_whenNotFound_shouldReturn404() throws Exception {
		when(analysisResultsService.getWorkEvaluation(999L)).thenThrow(new WorkNotFoundException(999L));

		mockMvc.perform(get("/api/works/{id}/evaluation", 999L))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.code").value("WORK_NOT_FOUND"))
				.andDo(document("works/get-evaluation-not-found",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка возврата ошибки 503 при недоступности базы данных в оценке работы
	@Test
	void getWorkEvaluation_whenDatabaseUnavailable_shouldReturn503() throws Exception {
		when(analysisResultsService.getWorkEvaluation(1L))
				.thenThrow(new QueryTimeoutException("Query timed out"));

		mockMvc.perform(get("/api/works/{id}/evaluation", 1L))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status").value(503))
				.andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
				.andExpect(jsonPath("$.message").value("PostgreSQL database is unavailable"))
				.andDo(document("works/get-evaluation-service-unavailable",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка выдачи страницы таблицы работ и генерация сниппета REST Docs
	@Test
	void getWorks_shouldReturnWorksTable() throws Exception {
		WorksTableResponse response = new WorksTableResponse(
				List.of(
						new WorkSummaryResponse(
								1L,
								LocalDateTime.of(2025, 1, 17, 14, 55),
								"КВЛ-П",
								74L,
								"ТЯГУН - АЛАМБАЙ",
								"1",
								new BigDecimal("1250"),
								new BigDecimal("1.3300"),
								new BigDecimal("1.8200")
						)
				),
				0,
				50,
				1L,
				1
		);
		when(workDataService.getWorksTable(
				LocalDate.of(2025, 1, 1),
				LocalDate.of(2025, 12, 31),
				"КВЛ-П",
				74L,
				"ТЯГУН - АЛАМБАЙ",
				"1",
				"desc",
				null,
				0,
				50
		)).thenReturn(response);

		mockMvc.perform(get("/api/works")
						.param("from", "2025-01-01")
						.param("to", "2025-12-31")
						.param("machineName", "КВЛ-П")
						.param("machineNumber", "74")
						.param("peregonName", "ТЯГУН - АЛАМБАЙ")
						.param("trackNumber", "1")
						.param("alignmentRmsMmSort", "desc")
						.param("page", "0")
						.param("size", "50"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.works[0].id").value(1))
				.andExpect(jsonPath("$.works[0].date").value("2025-01-17T14:55:00"))
				.andExpect(jsonPath("$.works[0].machine").value("КВЛ-П"))
				.andExpect(jsonPath("$.works[0].machineNumber").value(74))
				.andExpect(jsonPath("$.works[0].peregon").value("ТЯГУН - АЛАМБАЙ"))
				.andExpect(jsonPath("$.works[0].trackNumber").value("1"))
				.andExpect(jsonPath("$.works[0].metersPerHour").value(1250))
				.andExpect(jsonPath("$.works[0].alignmentRmsMm").value(1.33))
				.andExpect(jsonPath("$.works[0].levelRmsMm").value(1.82))
				.andExpect(jsonPath("$.page").value(0))
				.andExpect(jsonPath("$.size").value(50))
				.andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.totalPages").value(1))
				.andDo(document("works/get-works",
						preprocessResponse(prettyPrint()),
						endpoint(),
						queryParameters(
								parameterWithName("from").optional()
										.description("Начальная дата периода (включительно, с `00:00:00`) в формате `YYYY-MM-DD`. Необязательный параметр"),
								parameterWithName("to").optional()
										.description("Конечная дата периода (включительно, до конца дня) в формате `YYYY-MM-DD`; не раньше `from`. Необязательный параметр"),
								parameterWithName("machineName").optional()
										.description("Точное название машины из `GET /api/machines`; при отсутствии или пустом значении фильтр отключён"),
								parameterWithName("machineNumber").optional()
										.description("Бортовой номер машины из `GET /api/machines`; при отсутствии фильтр отключён"),
								parameterWithName("peregonName").optional()
										.description("Точное название перегона из `GET /api/tracks`; при отсутствии или пустом значении фильтр отключён"),
								parameterWithName("trackNumber").optional()
										.description("Номер пути из `GET /api/tracks` (допустим только при указанном `peregonName`); при отсутствии или пустом значении фильтр отключён"),
								parameterWithName("alignmentRmsMmSort").optional()
										.description("Сортировка по оценке рихтовки (`asc` или `desc`, без учёта регистра, строки с `null` в конце); нельзя использовать одновременно с `levelRmsMmSort`; по умолчанию — по дате выправки по убыванию"),
								parameterWithName("levelRmsMmSort").optional()
										.description("Сортировка по оценке уровня (`asc` или `desc`, без учёта регистра, строки с `null` в конце); нельзя использовать одновременно с `alignmentRmsMmSort`; по умолчанию — по дате выправки по убыванию"),
								parameterWithName("page").optional()
										.description("Номер страницы начиная с `0` (по умолчанию `0`)"),
								parameterWithName("size").optional()
										.description("Количество записей на странице от `1` до `200` (по умолчанию `50`)")
						),
						responseFields(
								fieldWithPath("works").description("Список выполненных работ на текущей странице"),
								fieldWithPath("works[].id").description("Уникальный ID работы"),
								fieldWithPath("works[].date").description("Дата и время выправки (`correction.correction_time`) в формате ISO-8601"),
								fieldWithPath("works[].machine").description("Название путевой машины"),
								fieldWithPath("works[].machineNumber").description("Бортовой номер путевой машины"),
								fieldWithPath("works[].peregon").description("Название перегона"),
								fieldWithPath("works[].trackNumber")
										.type(JsonFieldType.STRING)
										.optional()
										.description("Номер пути (`works.track_number`)"),
								fieldWithPath("works[].metersPerHour")
										.type(JsonFieldType.NUMBER)
										.optional()
										.description("Скорость выправки в метрах в час по сумме фрагментов выправки (целое число, или `null`, если фрагменты отсутствуют)"),
								fieldWithPath("works[].alignmentRmsMm")
										.type(JsonFieldType.NUMBER)
										.optional()
										.description("Оценка рихтовки (`works.alignment_rms_mm`) в миллиметрах (или `null`, если не рассчитана)"),
								fieldWithPath("works[].levelRmsMm")
										.type(JsonFieldType.NUMBER)
										.optional()
										.description("Оценка уровня (`works.level_rms_mm`) в миллиметрах (или `null`, если не рассчитана)"),
								fieldWithPath("page").description("Индекс текущей страницы (с `0`)"),
								fieldWithPath("size").description("Размер страницы"),
								fieldWithPath("totalElements").description("Общее количество работ, удовлетворяющих фильтру"),
								fieldWithPath("totalPages").description("Общее количество страниц")
						)
				));
	}

	// Проверка возврата ошибки при некорректных фильтрах таблицы работ
	@Test
	void getWorks_whenFilterInvalid_shouldReturnBadRequest() throws Exception {
		when(workDataService.getWorksTable(
				LocalDate.of(2025, 5, 10),
				LocalDate.of(2025, 5, 1),
				null,
				null,
				null,
				null,
				null,
				null,
				0,
				50
		)).thenThrow(new InvalidFilterException("Start date 'from' must not be after end date 'to'"));

		mockMvc.perform(get("/api/works")
						.param("from", "2025-05-10")
						.param("to", "2025-05-01"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.code").value("INVALID_FILTER"))
				.andDo(document("works/get-works-invalid-filter",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка возврата ошибки при некорректном формате даты или числа в GET /api/works
	@Test
	void getWorks_whenDateOrPageFormatInvalid_shouldReturnBadRequest() throws Exception {
		mockMvc.perform(get("/api/works")
						.param("from", "17.01.2025")
						.param("to", "2025-02-01"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.code").value("BAD_REQUEST"))
				.andExpect(jsonPath("$.message").value(
						"Invalid value '17.01.2025' for parameter 'from': expected date in format YYYY-MM-DD"
				))
				.andDo(document("works/get-works-invalid-date",
						preprocessResponse(prettyPrint())
				));

		mockMvc.perform(get("/api/works")
						.param("page", "abc"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.code").value("BAD_REQUEST"))
				.andExpect(jsonPath("$.message").value(
						"Invalid value 'abc' for parameter 'page': expected an integer"
				));
	}

	// Проверка возврата ошибки 503 при недоступности БД в GET /api/works
	@Test
	void getWorks_whenDatabaseUnavailable_shouldReturn503() throws Exception {
		when(workDataService.getWorksTable(null, null, null, null, null, null, null, null, 0, 50))
				.thenThrow(new QueryTimeoutException("Query timed out"));

		mockMvc.perform(get("/api/works"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status").value(503))
				.andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
				.andExpect(jsonPath("$.message").value("PostgreSQL database is unavailable"))
				.andDo(document("works/get-works-service-unavailable",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка выдачи страницы таблицы статусов работ и генерация сниппета REST Docs
	@Test
	void getWorkFilesStatus_shouldReturnPagedTable() throws Exception {
		WorkFilesStatusTableResponse response = new WorkFilesStatusTableResponse(
				List.of(
						new WorkFilesStatusResponse(
								Instant.parse("2025-01-17T14:55:00Z"),
								3L,
								"#83000237",
								WorkStatus.ANALYZING,
								null
						),
						new WorkFilesStatusResponse(
								Instant.parse("2025-01-17T14:50:00Z"),
								2L,
								"#83000236",
								WorkStatus.ERROR,
								"Work analysis failed after retry attempts"
						),
						new WorkFilesStatusResponse(
								Instant.parse("2025-01-17T14:40:00Z"),
								1L,
								"#83000235",
								WorkStatus.DONE,
								null
						)
				),
				0,
				50,
				3L,
				1
		);
		when(workDataService.getWorkFilesStatus(
				LocalDate.of(2025, 1, 1),
				LocalDate.of(2025, 12, 31),
				null,
				0,
				50
		)).thenReturn(response);

		mockMvc.perform(get("/api/works/statuses")
						.param("from", "2025-01-01")
						.param("to", "2025-12-31")
						.param("page", "0")
						.param("size", "50"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.works[0].uploadTime").value("2025-01-17T14:55:00Z"))
				.andExpect(jsonPath("$.works[0].id").value(3))
				.andExpect(jsonPath("$.works[0].filename").value("#83000237"))
				.andExpect(jsonPath("$.works[0].status").value("ANALYZING"))
				.andExpect(jsonPath("$.works[0].statusDescription").doesNotExist())
				.andExpect(jsonPath("$.works[1].status").value("ERROR"))
				.andExpect(jsonPath("$.works[1].statusDescription").value("Work analysis failed after retry attempts"))
				.andExpect(jsonPath("$.works[2].status").value("DONE"))
				.andExpect(jsonPath("$.works[2].statusDescription").doesNotExist())
				.andExpect(jsonPath("$.page").value(0))
				.andExpect(jsonPath("$.size").value(50))
				.andExpect(jsonPath("$.totalElements").value(3))
				.andExpect(jsonPath("$.totalPages").value(1))
				.andDo(document("works/get-statuses",
						preprocessResponse(prettyPrint()),
						endpoint(),
						queryParameters(
								parameterWithName("from").optional()
										.description("Начальная дата загрузки в UTC (включительно, с `00:00:00Z`) в формате `YYYY-MM-DD`. Необязательный параметр"),
								parameterWithName("to").optional()
										.description("Конечная дата загрузки в UTC (включительно, до конца дня) в формате `YYYY-MM-DD`; не раньше `from`. Необязательный параметр"),
								parameterWithName("status").optional()
										.description("Фильтр по статусу обработки (`ANALYZING`, `DONE` или `ERROR`, без учёта регистра); по умолчанию — все статусы"),
								parameterWithName("page").optional()
										.description("Номер страницы начиная с `0` (по умолчанию `0`)"),
								parameterWithName("size").optional()
										.description("Количество записей на странице от `1` до `200` (по умолчанию `50`)")
						),
						responseFields(
								fieldWithPath("works").description("Список загруженных работ на текущей странице"),
								fieldWithPath("works[].uploadTime").description("Дата и время загрузки файлов работы в UTC (`works.upload_time`) в формате ISO-8601"),
								fieldWithPath("works[].id").description("Уникальный ID работы"),
								fieldWithPath("works[].filename").description("Базовое имя файлов работы (без расширения)"),
								fieldWithPath("works[].status").description("Статус обработки работы (`ANALYZING`, `DONE` или `ERROR`)"),
								fieldWithPath("works[].statusDescription")
										.type(JsonFieldType.STRING)
										.optional()
										.description("Описание причины ошибки (передаётся только при `status = ERROR`)"),
								fieldWithPath("page").description("Индекс текущей страницы (с `0`)"),
								fieldWithPath("size").description("Размер страницы"),
								fieldWithPath("totalElements").description("Общее количество работ, удовлетворяющих фильтру"),
								fieldWithPath("totalPages").description("Общее количество страниц")
						)
				));
	}

	// Проверка ответа оценки со статусом DONE и генерация сниппета REST Docs
	@Test
	void getWorkEvaluation_whenDone_shouldReturnStatusAndRmsWithoutNulls() throws Exception {
		when(analysisResultsService.getWorkEvaluation(1L)).thenReturn(
				new WorkEvaluationResponse(
						WorkStatus.DONE,
						null,
						new BigDecimal("1.3300"),
						new BigDecimal("1.8200")
				)
		);

		mockMvc.perform(get("/api/works/{id}/evaluation", 1L))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("DONE"))
				.andExpect(jsonPath("$.alignmentRmsMm").value(1.33))
				.andExpect(jsonPath("$.levelRmsMm").value(1.82))
				.andExpect(jsonPath("$.statusDescription").doesNotExist())
				.andDo(document("works/get-evaluation",
						preprocessResponse(prettyPrint()),
						endpoint(),
						pathParameters(
								parameterWithName("id").description("Уникальный ID работы")
						),
						responseFields(
								fieldWithPath("status")
										.description("Статус анализа работы (`ANALYZING`, `DONE` или `ERROR`)"),
								fieldWithPath("statusDescription")
										.type(JsonFieldType.STRING)
										.optional()
										.description("Описание причины ошибки (передаётся только при `status = ERROR`)"),
								fieldWithPath("alignmentRmsMm")
										.type(JsonFieldType.NUMBER)
										.optional()
										.description("Оценка рихтовки (`works.alignment_rms_mm`) в миллиметрах (передаётся при `status = DONE`, если рассчитана)"),
								fieldWithPath("levelRmsMm")
										.type(JsonFieldType.NUMBER)
										.optional()
										.description("Оценка уровня (`works.level_rms_mm`) в миллиметрах (передаётся при `status = DONE`, если рассчитана)")
						)
				));
	}

	// Проверка ответа оценки со статусом ANALYZING без оценок и statusDescription
	@Test
	void getWorkEvaluation_whenAnalyzing_shouldReturnOnlyStatus() throws Exception {
		when(analysisResultsService.getWorkEvaluation(3L)).thenReturn(
				new WorkEvaluationResponse(WorkStatus.ANALYZING, null, null, null)
		);

		mockMvc.perform(get("/api/works/{id}/evaluation", 3L))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("ANALYZING"))
				.andExpect(jsonPath("$.statusDescription").doesNotExist())
				.andExpect(jsonPath("$.alignmentRmsMm").doesNotExist())
				.andExpect(jsonPath("$.levelRmsMm").doesNotExist());
	}

	// Проверка ответа оценки со статусом ERROR и полем statusDescription
	@Test
	void getWorkEvaluation_whenError_shouldReturnStatusAndDescriptionWithoutNulls() throws Exception {
		when(analysisResultsService.getWorkEvaluation(2L)).thenReturn(
				new WorkEvaluationResponse(WorkStatus.ERROR, "Work analysis failed after retry attempts", null, null)
		);

		mockMvc.perform(get("/api/works/{id}/evaluation", 2L))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("ERROR"))
				.andExpect(jsonPath("$.statusDescription").value("Work analysis failed after retry attempts"))
				.andExpect(jsonPath("$.alignmentRmsMm").doesNotExist())
				.andExpect(jsonPath("$.levelRmsMm").doesNotExist());
	}
}