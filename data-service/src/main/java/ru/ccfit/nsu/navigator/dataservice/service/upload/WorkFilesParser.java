package ru.ccfit.nsu.navigator.dataservice.service.upload;

import org.springframework.stereotype.Service;
import ru.ccfit.nsu.navigator.dataservice.parser.crm.CorrectionParser;
import ru.ccfit.nsu.navigator.dataservice.parser.crm.model.CrmCorrection;
import ru.ccfit.nsu.navigator.dataservice.parser.prm.CalculationParser;
import ru.ccfit.nsu.navigator.dataservice.parser.prm.model.PrmCalculation;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.SurveyParser;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.model.SrvSurvey;

// Единый разбор комплекта двоичных файлов работы в доменные модели
@Service
public class WorkFilesParser {

	private final SurveyParser surveyParser;
	private final CalculationParser calculationParser;
	private final CorrectionParser correctionParser;

	public WorkFilesParser(
			SurveyParser surveyParser,
			CalculationParser calculationParser,
			CorrectionParser correctionParser
	) {
		this.surveyParser = surveyParser;
		this.calculationParser = calculationParser;
		this.correctionParser = correctionParser;
	}

	// Парсинг файлов SRV, PRM и CRM в общую модель комплекта работы
	public ParsedWorkFiles parse(ValidatedWorkFiles files) {
		SrvSurvey survey = surveyParser.parse(files.surveyBytes());
		PrmCalculation calculation = calculationParser.parse(files.calculationBytes());
		CrmCorrection correction = correctionParser.parse(files.correctionBytes());

		return new ParsedWorkFiles(
				files.baseFilename(),
				files.surveyBytes(),
				files.calculationBytes(),
				files.correctionBytes(),
				survey,
				calculation,
				correction
		);
	}
}