package ru.ccfit.nsu.navigator.dataservice.service.persistence;

import ru.ccfit.nsu.navigator.dataservice.parser.crm.model.CrmCorrection;
import ru.ccfit.nsu.navigator.dataservice.parser.prm.model.PrmCalculation;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.model.SrvSurvey;

// Данные комплекта файлов и разобранных моделей для сохранения работы в БД
public record WorkPersistenceData(
		String baseFilename,
		byte[] surveyBytes,
		byte[] calculationBytes,
		byte[] correctionBytes,
		SrvSurvey survey,
		PrmCalculation calculation,
		CrmCorrection correction
) {
}