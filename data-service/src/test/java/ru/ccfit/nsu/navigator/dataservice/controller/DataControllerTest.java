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
import ru.ccfit.nsu.navigator.dataservice.dto.MachineStatisticsResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.MachineSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.MachineWeeklyStatisticsResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.MachinesResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.TrackSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.TracksResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorkSummaryResponse;
import ru.ccfit.nsu.navigator.dataservice.dto.WorksTableResponse;
import ru.ccfit.nsu.navigator.dataservice.exception.InvalidFilterException;
import ru.ccfit.nsu.navigator.dataservice.exception.MachineNotFoundException;
import ru.ccfit.nsu.navigator.dataservice.exception.ServiceUnavailableException;
import ru.ccfit.nsu.navigator.dataservice.service.DataService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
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

@WebMvcTest(DataController.class)
@AutoConfigureRestDocs
@Import(TraceIdFilter.class)
class DataControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private DataService dataService;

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
								new BigDecimal("8.50")
						)
				),
				0,
				50,
				1L,
				1
		);
		when(dataService.getWorksTable(
				LocalDate.of(2025, 1, 1),
				LocalDate.of(2025, 12, 31),
				"КВЛ-П",
				74L,
				"ТЯГУН - АЛАМБАЙ",
				"1",
				"desc",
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
						.param("markSort", "desc")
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
				.andExpect(jsonPath("$.works[0].mark").value(8.50))
				.andExpect(jsonPath("$.page").value(0))
				.andExpect(jsonPath("$.size").value(50))
				.andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.totalPages").value(1))
				.andDo(document("data/get-works",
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
								parameterWithName("markSort").optional()
										.description("Сортировка по оценке (`asc` или `desc`, без учёта регистра); по умолчанию — по дате выправки по убыванию"),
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
								fieldWithPath("works[].mark").description("Итоговая оценка работы от 0.00 до 10.00"),
								fieldWithPath("page").description("Индекс текущей страницы (с `0`)"),
								fieldWithPath("size").description("Размер страницы"),
								fieldWithPath("totalElements").description("Общее количество работ, удовлетворяющих фильтру"),
								fieldWithPath("totalPages").description("Общее количество страниц")
						)
				));
	}

	// Проверка возврата ошибки при некорректных фильтрах или пагинации
	@Test
	void getWorks_whenFilterInvalid_shouldReturnBadRequest() throws Exception {
		when(dataService.getWorksTable(
				LocalDate.of(2025, 5, 10),
				LocalDate.of(2025, 5, 1),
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
				.andDo(document("data/get-works-invalid-filter",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка возврата ошибки при некорректном формате даты
	@Test
	void getWorks_whenDateFormatInvalid_shouldReturnBadRequest() throws Exception {
		mockMvc.perform(get("/api/works")
						.param("from", "17.01.2025")
						.param("to", "2025-02-01"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.code").value("BAD_REQUEST"))
				.andExpect(jsonPath("$.message").value(
						"Invalid value '17.01.2025' for parameter 'from': expected date in format YYYY-MM-DD"
				))
				.andDo(document("data/get-works-invalid-date",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка возврата ошибки при нечисловом значении числового параметра запроса
	@Test
	void getWorks_whenPageNotInteger_shouldReturnBadRequest() throws Exception {
		mockMvc.perform(get("/api/works")
						.param("page", "abc"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.code").value("BAD_REQUEST"))
				.andExpect(jsonPath("$.message").value(
						"Invalid value 'abc' for parameter 'page': expected an integer"
				));
	}

	// Проверка выдачи статистики по машине и генерация сниппета REST Docs
	@Test
	void getMachineStatistics_shouldReturnStatistics() throws Exception {
		MachineStatisticsResponse response = new MachineStatisticsResponse(
				new BigDecimal("4.45"),
				new BigDecimal("3.787"),
				3L,
				new BigDecimal("8.75"),
				List.of(
						new MachineWeeklyStatisticsResponse(
								LocalDate.of(2025, 9, 8),
								new BigDecimal("3.787")
						)
				)
		);
		when(dataService.getMachineStatistics(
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
				.andExpect(jsonPath("$.averageMark").value(8.75))
				.andExpect(jsonPath("$.weeklyKilometers[0].weekStart").value("2025-09-08"))
				.andExpect(jsonPath("$.weeklyKilometers[0].kilometers").value(3.787))
				.andDo(document("data/get-machine-statistics",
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
								fieldWithPath("averageMark")
										.type(JsonFieldType.NUMBER)
										.optional()
										.description("Средняя оценка выполненных работ от 0.00 до 10.00 (или `null`, если за период работ нет)"),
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
		when(dataService.getMachineStatistics(
				"Duomatic 09-32 CSM K",
				74L,
				LocalDate.of(2025, 1, 1),
				LocalDate.of(2025, 1, 31)
		)).thenReturn(new MachineStatisticsResponse(
				new BigDecimal("0.00"),
				new BigDecimal("0.000"),
				0L,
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
				.andExpect(jsonPath("$.averageMark").value(nullValue()))
				.andExpect(jsonPath("$.weeklyKilometers").isEmpty());
	}

	// Проверка возврата ошибки при отсутствии машины в базе данных
	@Test
	void getMachineStatistics_whenMachineNotFound_shouldReturnNotFound() throws Exception {
		when(dataService.getMachineStatistics("Unknown", 999L, null, null))
				.thenThrow(new MachineNotFoundException("Unknown", 999L));

		mockMvc.perform(get("/api/machines/statistics")
						.param("name", "Unknown")
						.param("number", "999"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.code").value("MACHINE_NOT_FOUND"))
				.andDo(document("data/get-machine-statistics-not-found",
						preprocessResponse(prettyPrint())
				));
	}

	// Проверка возврата ошибки при некорректном фильтре статистики машины
	@Test
	void getMachineStatistics_whenFilterInvalid_shouldReturnBadRequest() throws Exception {
		when(dataService.getMachineStatistics(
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
				.andDo(document("data/get-machine-statistics-invalid-filter",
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
				.andDo(document("data/get-machine-statistics-invalid-param",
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

	// Проверка выдачи списков машин и пар перегона с номером пути и генерация сниппетов REST Docs
	@Test
	void getMachinesAndTracks_shouldReturnUniqueItems() throws Exception {
		when(dataService.getMachines())
				.thenReturn(new MachinesResponse(List.of(
						new MachineSummaryResponse("Duomatic 09-32 CSM K", 74L),
						new MachineSummaryResponse("КВЛ-П", 110L)
				)));
		when(dataService.getTracks())
				.thenReturn(new TracksResponse(List.of(
						new TrackSummaryResponse("ТЯГУН - АЛАМБАЙ", "1"),
						new TrackSummaryResponse("ТЯГУН - АЛАМБАЙ", "2")
				)));

		mockMvc.perform(get("/api/machines"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.machines[0].name").value("Duomatic 09-32 CSM K"))
				.andExpect(jsonPath("$.machines[0].number").value(74))
				.andExpect(jsonPath("$.machines[1].name").value("КВЛ-П"))
				.andExpect(jsonPath("$.machines[1].number").value(110))
				.andDo(document("data/get-machines",
						preprocessResponse(prettyPrint()),
						endpoint(),
						responseFields(
								fieldWithPath("machines").description("Отсортированный список уникальных машин"),
								fieldWithPath("machines[].name").description("Название путевой машины"),
								fieldWithPath("machines[].number").description("Номер путевой машины")
						)
				));

		mockMvc.perform(get("/api/tracks"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.tracks[0].peregon").value("ТЯГУН - АЛАМБАЙ"))
				.andExpect(jsonPath("$.tracks[0].trackNumber").value("1"))
				.andExpect(jsonPath("$.tracks[1].peregon").value("ТЯГУН - АЛАМБАЙ"))
				.andExpect(jsonPath("$.tracks[1].trackNumber").value("2"))
				.andDo(document("data/get-tracks",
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

	// Проверка возврата ошибки при недоступности БД во всех эндпоинтах контроллера
	@Test
	void endpoints_whenDatabaseUnavailable_shouldReturnServiceUnavailable() throws Exception {
		when(dataService.getWorksTable(null, null, null, null, null, null, null, 0, 50))
				.thenThrow(ServiceUnavailableException.database());
		when(dataService.getMachines()).thenThrow(ServiceUnavailableException.database());
		when(dataService.getMachineStatistics("Duomatic 09-32 CSM K", 44L, null, null))
				.thenThrow(ServiceUnavailableException.database());
		when(dataService.getTracks()).thenThrow(ServiceUnavailableException.database());

		mockMvc.perform(get("/api/works"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status").value(503))
				.andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
				.andDo(document("data/get-works-service-unavailable",
						preprocessResponse(prettyPrint())
				));

		mockMvc.perform(get("/api/machines"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status").value(503))
				.andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
				.andDo(document("data/get-machines-service-unavailable",
						preprocessResponse(prettyPrint())
				));

		mockMvc.perform(get("/api/machines/statistics")
						.param("name", "Duomatic 09-32 CSM K")
						.param("number", "44"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status").value(503))
				.andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
				.andDo(document("data/get-machine-statistics-service-unavailable",
						preprocessResponse(prettyPrint())
				));

		mockMvc.perform(get("/api/tracks"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status").value(503))
				.andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
				.andDo(document("data/get-tracks-service-unavailable",
						preprocessResponse(prettyPrint())
				));
	}
}