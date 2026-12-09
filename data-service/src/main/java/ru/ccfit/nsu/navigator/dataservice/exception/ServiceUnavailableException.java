package ru.ccfit.nsu.navigator.dataservice.exception;

import org.springframework.http.HttpStatus;

// Исключение при временной недоступности внешнего сервиса или инфраструктуры
public class ServiceUnavailableException extends AppException {

	private ServiceUnavailableException(String message) {
		super(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE", message);
	}

	// Создание исключения при недоступности базы данных PostgreSQL
	public static ServiceUnavailableException database() {
		return new ServiceUnavailableException("PostgreSQL database is unavailable");
	}
}