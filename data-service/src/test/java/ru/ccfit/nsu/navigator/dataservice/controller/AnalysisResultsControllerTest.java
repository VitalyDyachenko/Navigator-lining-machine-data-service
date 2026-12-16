package ru.ccfit.nsu.navigator.dataservice.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.restdocs.test.autoconfigure.AutoConfigureRestDocs;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.restdocs.payload.JsonFieldType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ru.ccfit.nsu.navigator.dataservice.config.TraceIdFilter;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkEvaluationResponse;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;
import ru.ccfit.nsu.navigator.dataservice.exception.ServiceUnavailableException;
import ru.ccfit.nsu.navigator.dataservice.exception.WorkNotFoundException;
import ru.ccfit.nsu.navigator.dataservice.service.AnalysisResultsService;

import java.math.BigDecimal;

import static org.mockito.Mockito.when;
import static org.springframework.restdocs.mockmvc.MockMvcRestDocumentation.document;
import static org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders.get;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessResponse;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.prettyPrint;
import static org.springframework.restdocs.payload.PayloadDocumentation.fieldWithPath;
import static org.springframework.restdocs.payload.PayloadDocumentation.responseFields;
import static org.springframework.restdocs.request.RequestDocumentation.parameterWithName;
import static org.springframework.restdocs.request.RequestDocumentation.pathParameters;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static ru.ccfit.nsu.navigator.dataservice.controller.EndpointDocumentation.endpoint;

@WebMvcTest(AnalysisResultsController.class)
@AutoConfigureRestDocs
@Import(TraceIdFilter.class)
class AnalysisResultsControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private AnalysisResultsService service;

	// Проверка ответа со статусом DONE, исключением null-полей и генерация сниппета REST Docs
	@Test
	void getWorkEvaluation_whenDone_shouldReturnStatusAndMarkWithoutNulls() throws Exception {
		when(service.getWorkEvaluation(1L)).thenReturn(
				new WorkEvaluationResponse(WorkStatus.DONE, null, new BigDecimal("8.50"))
		);

		mockMvc.perform(get("/api/works/{id}/evaluation", 1L))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("DONE"))
				.andExpect(jsonPath("$.mark").value(8.50))
				.andExpect(jsonPath("$.statusDescription").doesNotExist())
				.andDo(document("analysis-results/get-evaluation",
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
								fieldWithPath("mark")
										.type(JsonFieldType.NUMBER)
										.optional()
										.description("Итоговая оценка работы от 0.00 до 10.00 (передаётся только при `status = DONE`)")
						)
				));
	}

	// Проверка ответа со статусом ANALYZING без mark и statusDescription
	@Test
	void getWorkEvaluation_whenAnalyzing_shouldReturnOnlyStatus() throws Exception {
		when(service.getWorkEvaluation(3L)).thenReturn(
				new WorkEvaluationResponse(WorkStatus.ANALYZING, null, null)
		);

		mockMvc.perform(get("/api/works/{id}/evaluation", 3L))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("ANALYZING"))
				.andExpect(jsonPath("$.statusDescription").doesNotExist())
				.andExpect(jsonPath("$.mark").doesNotExist());
	}

	// Проверка ответа со статусом ERROR и полем statusDescription в camelCase
	@Test
	void getWorkEvaluation_whenError_shouldReturnStatusAndDescriptionWithoutNulls() throws Exception {
		when(service.getWorkEvaluation(2L)).thenReturn(
				new WorkEvaluationResponse(WorkStatus.ERROR, "Work analysis failed after retry attempts", null)
		);

		mockMvc.perform(get("/api/works/{id}/evaluation", 2L))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("ERROR"))
				.andExpect(jsonPath("$.statusDescription").value("Work analysis failed after retry attempts"))
				.andExpect(jsonPath("$.mark").doesNotExist());
	}

	// Проверка возврата ошибки 404 при отсутствии работы
	@Test
	void getWorkEvaluation_whenNotFound_shouldReturn404() throws Exception {
		when(service.getWorkEvaluation(999L)).thenThrow(new WorkNotFoundException(999L));

		mockMvc.perform(get("/api/works/{id}/evaluation", 999L))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.code").value("WORK_NOT_FOUND"))
				.andDo(document("analysis-results/get-evaluation-not-found",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка возврата ошибки 503 при недоступности базы данных
	@Test
	void getWorkEvaluation_whenDatabaseUnavailable_shouldReturn503() throws Exception {
		when(service.getWorkEvaluation(1L)).thenThrow(ServiceUnavailableException.database());

		mockMvc.perform(get("/api/works/{id}/evaluation", 1L))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status").value(503))
				.andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
				.andExpect(jsonPath("$.message").value("PostgreSQL database is unavailable"))
				.andDo(document("analysis-results/get-evaluation-service-unavailable",
						preprocessResponse(prettyPrint())
				));
	}
}