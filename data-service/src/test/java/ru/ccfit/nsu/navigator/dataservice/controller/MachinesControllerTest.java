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
import ru.ccfit.nsu.navigator.dataservice.dto.MachineStatisticsResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.MachineSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.MachineWeeklyStatisticsResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.MachinesResponse;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidFilterException;
import ru.ccfit.nsu.navigator.dataservice.exception.MachineNotFoundException;
import ru.ccfit.nsu.navigator.dataservice.service.MachinesDataService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.springframework.restdocs.mockmvc.MockMvcRestDocumentation.document;
import static org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders.get;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessResponse;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.prettyPrint;
import static org.springframework.restdocs.payload.PayloadDocumentation.fieldWithPath;
import static org.springframework.restdocs.payload.PayloadDocumentation.responseFields;
import static org.springframework.restdocs.request.RequestDocumentation.parameterWithName;
import static org.springframework.restdocs.request.RequestDocumentation.queryParameters;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static ru.ccfit.nsu.navigator.dataservice.controller.EndpointDocumentation.endpoint;

@WebMvcTest(MachinesController.class)
@AutoConfigureRestDocs
@Import(TraceIdFilter.class)
class MachinesControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private MachinesDataService machinesDataService;

	// Проверка выдачи списка машин и генерация сниппета REST Docs
	@Test
	void getMachines_shouldReturnUniqueItems() throws Exception {
		when(machinesDataService.getMachines())
				.thenReturn(new MachinesResponse(List.of(
						new MachineSummaryResponse("Duomatic 09-32 CSM K", 74L),
						new MachineSummaryResponse("КВЛ-П", 110L)
				)));

		mockMvc.perform(get("/api/machines"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.machines[0].name").value("Duomatic 09-32 CSM K"))
				.andExpect(jsonPath("$.machines[0].number").value(74))
				.andExpect(jsonPath("$.machines[1].name").value("КВЛ-П"))
				.andExpect(jsonPath("$.machines[1].number").value(110))
				.andDo(document("machines/get-machines",
						preprocessResponse(prettyPrint()),
						endpoint(),
						responseFields(
								fieldWithPath("machines").description("Отсортированный список уникальных машин"),
								fieldWithPath("machines[].name").description("Название путевой машины"),
								fieldWithPath("machines[].number").description("Номер путевой машины")
						)
				));
	}

	// Проверка возврата 503 при недоступности БД в списке машин
	@Test
	void getMachines_whenDatabaseUnavailable_shouldReturn503() throws Exception {
		when(machinesDataService.getMachines()).thenThrow(new QueryTimeoutException("Query timed out"));

		mockMvc.perform(get("/api/machines"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status").value(503))
				.andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
				.andDo(document("machines/get-machines-service-unavailable",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка выдачи статистики по машине и генерация сниппета REST Docs
	@Test
	void getMachineStatistics_shouldReturnStatistics() throws Exception {
		MachineStatisticsResponse response = new MachineStatisticsResponse(
				new BigDecimal("4.45"),
				new BigDecimal("3.787"),
				3L,
				new BigDecimal("1.3300"),
				new BigDecimal("1.8250"),
				List.of(
						new MachineWeeklyStatisticsResponse(
								LocalDate.of(2025, 9, 8),
								new BigDecimal("3.787")
						)
				)
		);
		when(machinesDataService.getMachineStatistics(
				"Duomatic 09-32 CSM K",
				44L,
				LocalDate.of(2025, 9, 1),
				LocalDate.of(2025, 9, 30)
		)).thenReturn(response);

		mockMvc.perform(get("/api/machines/statistics")
						.param("name", "Duomatic 09-32 CSM K")
						.param("number", "44")
						.param("from", "2025-09-01")
						.param("to", "2025-09-30"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalHours").value(4.45))
				.andExpect(jsonPath("$.totalKilometers").value(3.787))
				.andExpect(jsonPath("$.totalWorks").value(3))
				.andExpect(jsonPath("$.averageAlignmentRmsMm").value(1.33))
				.andExpect(jsonPath("$.averageLevelRmsMm").value(1.825))
				.andExpect(jsonPath("$.weeklyKilometers[0].weekStart").value("2025-09-08"))
				.andExpect(jsonPath("$.weeklyKilometers[0].kilometers").value(3.787))
				.andDo(document("machines/get-machine-statistics",
						preprocessResponse(prettyPrint()),
						endpoint(),
						queryParameters(
								parameterWithName("name")
										.description("Точное название машины из `GET /api/machines`. Обязательный параметр"),
								parameterWithName("number")
										.description("Бортовой номер машины из `GET /api/machines` (неотрицательное целое число). Обязательный параметр"),
								parameterWithName("from").optional()
										.description("Начальная дата периода (включительно, с `00:00:00`) в формате `YYYY-MM-DD`. Необязательный параметр"),
								parameterWithName("to").optional()
										.description("Конечная дата периода (включительно, до конца дня) в формате `YYYY-MM-DD`; не раньше `from`. Необязательный параметр")
						),
						responseFields(
								fieldWithPath("totalHours")
										.description("Суммарно наработано часов по фрагментам выправки выполненных работ за период (с точностью до 2 знаков)"),
								fieldWithPath("totalKilometers")
										.description("Суммарная длина выполненных работ за период в километрах (с точностью до 3 знаков)"),
								fieldWithPath("totalWorks")
										.description("Количество выполненных работ (со статусом `done`) за период"),
								fieldWithPath("averageAlignmentRmsMm")
										.type(JsonFieldType.NUMBER)
										.optional()
										.description("Средняя оценка рихтовки выполненных работ в миллиметрах (с точностью до 4 знаков, или `null`, если данных нет)"),
								fieldWithPath("averageLevelRmsMm")
										.type(JsonFieldType.NUMBER)
										.optional()
										.description("Средняя оценка уровня выполненных работ в миллиметрах (с точностью до 4 знаков, или `null`, если данных нет)"),
								fieldWithPath("weeklyKilometers")
										.description("Список календарных недель с выполненными работами, отсортированный по возрастанию даты"),
								fieldWithPath("weeklyKilometers[].weekStart")
										.description("Дата понедельника календарной недели в формате `YYYY-MM-DD`"),
								fieldWithPath("weeklyKilometers[].kilometers")
										.description("Сумма километров по работам за эту неделю, отнесённым по `correction.correction_time` (с точностью до 3 знаков)")
						)
				));
	}

	// Проверка ответа статистики машины при отсутствии выполненных работ в периоде
	@Test
	void getMachineStatistics_whenEmptyPeriod_shouldReturnZerosAndEmptyWeeks() throws Exception {
		when(machinesDataService.getMachineStatistics(
				"Duomatic 09-32 CSM K",
				74L,
				LocalDate.of(2025, 1, 1),
				LocalDate.of(2025, 1, 31)
		)).thenReturn(new MachineStatisticsResponse(
				new BigDecimal("0.00"),
				new BigDecimal("0.000"),
				0L,
				null,
				null,
				List.of()
		));

		mockMvc.perform(get("/api/machines/statistics")
						.param("name", "Duomatic 09-32 CSM K")
						.param("number", "74")
						.param("from", "2025-01-01")
						.param("to", "2025-01-31"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalHours").value(0.0))
				.andExpect(jsonPath("$.totalKilometers").value(0.0))
				.andExpect(jsonPath("$.totalWorks").value(0))
				.andExpect(jsonPath("$.averageAlignmentRmsMm").value(nullValue()))
				.andExpect(jsonPath("$.averageLevelRmsMm").value(nullValue()))
				.andExpect(jsonPath("$.weeklyKilometers").isEmpty());
	}

	// Проверка возврата ошибки при отсутствии машины в базе данных
	@Test
	void getMachineStatistics_whenMachineNotFound_shouldReturnNotFound() throws Exception {
		when(machinesDataService.getMachineStatistics("Unknown", 999L, null, null))
				.thenThrow(new MachineNotFoundException("Unknown", 999L));

		mockMvc.perform(get("/api/machines/statistics")
						.param("name", "Unknown")
						.param("number", "999"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.code").value("MACHINE_NOT_FOUND"))
				.andDo(document("machines/get-machine-statistics-not-found",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка возврата ошибки при некорректном фильтре статистики машины
	@Test
	void getMachineStatistics_whenFilterInvalid_shouldReturnBadRequest() throws Exception {
		when(machinesDataService.getMachineStatistics(
				"Duomatic 09-32 CSM K",
				44L,
				LocalDate.of(2025, 9, 15),
				LocalDate.of(2025, 9, 1)
		)).thenThrow(new InvalidFilterException("Start date 'from' must not be after end date 'to'"));

		mockMvc.perform(get("/api/machines/statistics")
						.param("name", "Duomatic 09-32 CSM K")
						.param("number", "44")
						.param("from", "2025-09-15")
						.param("to", "2025-09-01"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.code").value("INVALID_FILTER"))
				.andDo(document("machines/get-machine-statistics-invalid-filter",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка возврата ошибки при неверном формате или отсутствии обязательного параметра статистики
	@Test
	void getMachineStatistics_whenParamInvalidOrMissing_shouldReturnBadRequest() throws Exception {
		mockMvc.perform(get("/api/machines/statistics")
						.param("name", "Duomatic 09-32 CSM K")
						.param("number", "44")
						.param("from", "01.09.2025"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.code").value("BAD_REQUEST"))
				.andExpect(jsonPath("$.message").value(
						"Invalid value '01.09.2025' for parameter 'from': expected date in format YYYY-MM-DD"
				))
				.andDo(document("machines/get-machine-statistics-invalid-param",
						preprocessResponse(prettyPrint())
				));

		mockMvc.perform(get("/api/machines/statistics")
						.param("name", "Duomatic 09-32 CSM K")
						.param("number", "abc"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.code").value("BAD_REQUEST"))
				.andExpect(jsonPath("$.message").value(
						"Invalid value 'abc' for parameter 'number': expected an integer"
				));

		mockMvc.perform(get("/api/machines/statistics")
						.param("name", "Duomatic 09-32 CSM K"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.code").value("BAD_REQUEST"));
	}

	// Проверка возврата 503 при недоступности БД в статистике машины
	@Test
	void getMachineStatistics_whenDatabaseUnavailable_shouldReturn503() throws Exception {
		when(machinesDataService.getMachineStatistics("Duomatic 09-32 CSM K", 44L, null, null))
				.thenThrow(new QueryTimeoutException("Query timed out"));

		mockMvc.perform(get("/api/machines/statistics")
						.param("name", "Duomatic 09-32 CSM K")
						.param("number", "44"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status").value(503))
				.andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
				.andDo(document("machines/get-machine-statistics-service-unavailable",
						preprocessResponse(prettyPrint())
				));
	}
}