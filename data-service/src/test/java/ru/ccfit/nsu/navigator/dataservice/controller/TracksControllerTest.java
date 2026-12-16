package ru.ccfit.nsu.navigator.dataservice.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.restdocs.test.autoconfigure.AutoConfigureRestDocs;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.restdocs.payload.JsonFieldType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ru.ccfit.nsu.navigator.dataservice.config.TraceIdFilter;
import ru.ccfit.nsu.navigator.dataservice.dto.TrackSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.TracksResponse;
import ru.ccfit.nsu.navigator.dataservice.service.TrackDataService;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.restdocs.mockmvc.MockMvcRestDocumentation.document;
import static org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders.get;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessResponse;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.prettyPrint;
import static org.springframework.restdocs.payload.PayloadDocumentation.fieldWithPath;
import static org.springframework.restdocs.payload.PayloadDocumentation.responseFields;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static ru.ccfit.nsu.navigator.dataservice.controller.EndpointDocumentation.endpoint;

@WebMvcTest(TracksController.class)
@AutoConfigureRestDocs
@Import(TraceIdFilter.class)
class TracksControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private TrackDataService trackDataService;

	// Проверка выдачи списка пар перегона с номером пути и генерация сниппета REST Docs
	@Test
	void getTracks_shouldReturnUniqueItems() throws Exception {
		when(trackDataService.getTracks())
				.thenReturn(new TracksResponse(List.of(
						new TrackSummaryResponse("ТЯГУН - АЛАМБАЙ", "1"),
						new TrackSummaryResponse("ТЯГУН - АЛАМБАЙ", "2")
				)));

		mockMvc.perform(get("/api/tracks"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.tracks[0].peregon").value("ТЯГУН - АЛАМБАЙ"))
				.andExpect(jsonPath("$.tracks[0].trackNumber").value("1"))
				.andExpect(jsonPath("$.tracks[1].peregon").value("ТЯГУН - АЛАМБАЙ"))
				.andExpect(jsonPath("$.tracks[1].trackNumber").value("2"))
				.andDo(document("tracks/get-tracks",
						preprocessResponse(prettyPrint()),
						endpoint(),
						responseFields(
								fieldWithPath("tracks").description("Отсортированный список уникальных пар перегона и номера пути с выполненными работами"),
								fieldWithPath("tracks[].peregon").description("Название перегона"),
								fieldWithPath("tracks[].trackNumber")
										.type(JsonFieldType.STRING)
										.optional()
										.description("Номер пути (`works.track_number`)")
						)
				));
	}

	// Проверка возврата ошибки 503 при недоступности БД
	@Test
	void getTracks_whenDatabaseUnavailable_shouldReturn503() throws Exception {
		when(trackDataService.getTracks()).thenThrow(new QueryTimeoutException("Query timed out"));

		mockMvc.perform(get("/api/tracks"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status").value(503))
				.andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
				.andDo(document("tracks/get-tracks-service-unavailable",
						preprocessResponse(prettyPrint())
				));
	}
}