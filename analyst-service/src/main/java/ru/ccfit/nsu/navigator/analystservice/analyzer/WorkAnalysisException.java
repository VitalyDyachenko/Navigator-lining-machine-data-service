package ru.ccfit.nsu.navigator.analystservice.analyzer;

// Исключение при бизнес-ошибке анализа данных конкретной работы
public class WorkAnalysisException extends RuntimeException {

	public WorkAnalysisException(String message) {
		super(message);
	}
}