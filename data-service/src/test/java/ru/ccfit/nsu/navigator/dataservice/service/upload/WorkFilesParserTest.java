package ru.ccfit.nsu.navigator.dataservice.service.upload;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.ccfit.nsu.navigator.dataservice.exception.parsing.CrmParsingException;
import ru.ccfit.nsu.navigator.dataservice.parser.crm.CorrectionParser;
import ru.ccfit.nsu.navigator.dataservice.parser.crm.model.CrmCorrection;
import ru.ccfit.nsu.navigator.dataservice.parser.prm.CalculationParser;
import ru.ccfit.nsu.navigator.dataservice.parser.prm.model.PrmCalculation;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.SurveyParser;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.model.SrvSurvey;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkFilesParserTest {

	@Mock
	private SurveyParser surveyParser;
	@Mock
	private CalculationParser calculationParser;
	@Mock
	private CorrectionParser correctionParser;

	private WorkFilesParser parser;

	@BeforeEach
	void setUp() {
		parser = new WorkFilesParser(surveyParser, calculationParser, correctionParser);
	}

	// Проверка объединения результатов разбора трёх файлов с сохранением исходных байтов
	@Test
	void shouldParseAllThreeFilesAndPreserveBytes() {
		byte[] srvBytes = new byte[]{1, 2};
		byte[] prmBytes = new byte[]{3, 4};
		byte[] crmBytes = new byte[]{5, 6};
		ValidatedWorkFiles input = new ValidatedWorkFiles("work2", srvBytes, prmBytes, crmBytes);

		SrvSurvey survey = createDummySurvey();
		PrmCalculation calculation = createDummyCalculation();
		CrmCorrection correction = createDummyCorrection();

		when(surveyParser.parse(srvBytes)).thenReturn(survey);
		when(calculationParser.parse(prmBytes)).thenReturn(calculation);
		when(correctionParser.parse(crmBytes)).thenReturn(correction);

		ParsedWorkFiles result = parser.parse(input);

		assertEquals("work2", result.baseFilename());
		assertArrayEquals(srvBytes, result.surveyBytes());
		assertArrayEquals(prmBytes, result.calculationBytes());
		assertArrayEquals(crmBytes, result.correctionBytes());
		assertSame(survey, result.survey());
		assertSame(calculation, result.calculation());
		assertSame(correction, result.correction());
	}

	// Проверка проброса ошибки парсинга при некорректном содержимом CRM
	@Test
	void shouldPropagateParsingExceptionWhenCorrectionIsInvalid() {
		byte[] srvBytes = new byte[]{1};
		byte[] prmBytes = new byte[]{2};
		byte[] crmBytes = new byte[]{3};
		ValidatedWorkFiles input = new ValidatedWorkFiles("work2", srvBytes, prmBytes, crmBytes);

		when(surveyParser.parse(srvBytes)).thenReturn(createDummySurvey());
		when(calculationParser.parse(prmBytes)).thenReturn(createDummyCalculation());
		when(correctionParser.parse(crmBytes)).thenThrow(new CrmParsingException("broken crm"));

		assertThrows(CrmParsingException.class, () -> parser.parse(input));
	}

	private SrvSurvey createDummySurvey() {
		return new SrvSurvey(null, Map.of(), List.of(), List.of(), null);
	}

	private PrmCalculation createDummyCalculation() {
		return new PrmCalculation(null, Map.of(), null, List.of(), List.of());
	}

	private CrmCorrection createDummyCorrection() {
		return new CrmCorrection(null, List.of());
	}
}