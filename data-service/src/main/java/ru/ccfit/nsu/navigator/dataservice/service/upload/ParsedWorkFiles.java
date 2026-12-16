package ru.ccfit.nsu.navigator.dataservice.service.upload;

import ru.ccfit.nsu.navigator.dataservice.parser.crm.model.CrmCorrection;
import ru.ccfit.nsu.navigator.dataservice.parser.prm.model.PrmCalculation;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.model.SrvSurvey;

// Результат разбора комплекта файлов работы с сохранением исходных байтов
public record ParsedWorkFiles(
		String baseFilename,
		byte[] surveyBytes,
		byte[] calculationBytes,
		byte[] correctionBytes,
		SrvSurvey survey,
		PrmCalculation calculation,
		CrmCorrection correction
) {
}