package ru.ccfit.nsu.navigator.dataservice.exception;

import org.springframework.http.HttpStatus;

// Исключение при временной недоступности внешнего сервиса или инфраструктуры
public class ServiceUnavailableException extends AppException {

	private ServiceUnavailableException(String message) {
		super(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE", message);
	}

	public static ServiceUnavailableException database() {
		return new ServiceUnavailableException("PostgreSQL database is unavailable");
	}

	public static ServiceUnavailableException rabbitMq() {
		return new ServiceUnavailableException("RabbitMQ broker is unavailable");
	}
}