package ru.ccfit.nsu.navigator.dataservice.exception;

import org.springframework.http.HttpStatus;

// Исключение при некорректных параметрах фильтрации или сортировки работ
public class InvalidFilterException extends AppException {

	public InvalidFilterException(String message) {
		super(HttpStatus.BAD_REQUEST, "INVALID_FILTER", message);
	}
}