package ru.ccfit.nsu.navigator.dataservice.exception;

import org.springframework.http.HttpStatus;

public class InvalidWorkFilesException extends AppException {

	private InvalidWorkFilesException(String message) {
		super(HttpStatus.BAD_REQUEST, "INVALID_WORK_FILES", message);
	}

	// Создание исключения для пустого загруженного файла
	public static InvalidWorkFilesException emptyFile(String partName, String expectedExtension) {
		return new InvalidWorkFilesException(
				"Empty file for '" + partName + "': expected " + expectedExtension + " file"
		);
	}

	// Создание исключения при несоответствии расширения файла
	public static InvalidWorkFilesException invalidExtension(
			String partName,
			String expectedExtension,
			String filename
	) {
		return new InvalidWorkFilesException(
				"Invalid file extension for '" + partName + "': expected " + expectedExtension + ", got '" + filename + "'"
		);
	}

	// Создание исключения при обнаружении чужой известной сигнатуры
	public static InvalidWorkFilesException unexpectedSignature(
			String partName,
			String expectedExtension,
			String expectedSignature,
			String actualSignature
	) {
		return new InvalidWorkFilesException(
				"Invalid file content for '" + partName + "': expected "
						+ expectedExtension + " (" + expectedSignature + "), got '" + actualSignature + "'"
		);
	}

	// Создание исключения при несовпадении базовых имён файлов работы
	public static InvalidWorkFilesException mismatchedFilenames(
			String surveyFilename,
			String calculationFilename,
			String correctionFilename
	) {
		return new InvalidWorkFilesException(
				"Work filenames must match (case-sensitive): surveyFile='" + surveyFilename
						+ "', calculationFile='" + calculationFilename
						+ "', correctionFile='" + correctionFilename + "'"
		);
	}
}