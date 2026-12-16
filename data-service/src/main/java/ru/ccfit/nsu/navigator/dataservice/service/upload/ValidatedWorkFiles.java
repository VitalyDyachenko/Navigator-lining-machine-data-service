package ru.ccfit.nsu.navigator.dataservice.service.upload;

// Проверенный комплект байтов файлов работы с единым базовым именем
public record ValidatedWorkFiles(
		String baseFilename,
		byte[] surveyBytes,
		byte[] calculationBytes,
		byte[] correctionBytes
) {
}