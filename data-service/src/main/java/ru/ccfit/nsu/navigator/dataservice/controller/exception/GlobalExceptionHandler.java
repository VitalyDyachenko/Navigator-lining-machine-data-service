package ru.ccfit.nsu.navigator.dataservice.controller.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import ru.ccfit.nsu.navigator.dataservice.dto.ErrorResponse;
import ru.ccfit.nsu.navigator.dataservice.exception.AppException;
import ru.ccfit.nsu.navigator.dataservice.exception.ServiceUnavailableException;
import ru.ccfit.nsu.navigator.dataservice.persistence.DatabaseFailureClassifier;

import java.time.LocalDate;
import java.time.OffsetDateTime;

// Единая точка обработки ошибок внутри DispatcherServlet с приведением ответа к формату ErrorResponse
// Ошибки вне DispatcherServlet (в фильтрах и на уровне Tomcat) перехватываются CustomErrorController (/error)
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
	private static final String TRACE_ID = "traceId";

	// Обработка бизнес-ошибок приложения
	@ExceptionHandler(AppException.class)
	public ResponseEntity<ErrorResponse> handleAppException(
			AppException ex,
			HttpServletRequest request
	) {
		log.warn("AppException on {}: code={}, message={}",
				request.getRequestURI(), ex.getCode(), ex.getMessage());

		ErrorResponse error = buildError(
				ex.getStatus(),
				ex.getCode(),
				ex.getMessage(),
				request.getRequestURI()
		);
		return ResponseEntity.status(ex.getStatus()).body(error);
	}

	// Обработка исключений доступа к БД и транзакций при работе через @Transactional
	@ExceptionHandler({DataAccessException.class, TransactionException.class})
	public ResponseEntity<ErrorResponse> handleDatabaseException(
			Exception ex,
			HttpServletRequest request
	) {
		if (DatabaseFailureClassifier.isDatabaseUnavailable(ex)) {
			log.error("PostgreSQL database is unavailable on {}", request.getRequestURI(), ex);
			ServiceUnavailableException unavailable = ServiceUnavailableException.database();
			ErrorResponse error = buildError(
					unavailable.getStatus(),
					unavailable.getCode(),
					unavailable.getMessage(),
					request.getRequestURI()
			);
			return ResponseEntity.status(unavailable.getStatus()).body(error);
		}

		log.error("Database error on {}", request.getRequestURI(), ex);
		ErrorResponse error = buildError(
				HttpStatus.INTERNAL_SERVER_ERROR,
				"INTERNAL_ERROR",
				"Unexpected error",
				request.getRequestURI()
		);
		return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
	}

	// Обработка ошибок валидации @Valid на @RequestBody
	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(
			MethodArgumentNotValidException ex,
			HttpHeaders headers,
			HttpStatusCode status,
			WebRequest request
	) {
		String message = ex.getBindingResult().getFieldErrors().stream()
				.map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
				.reduce((a, b) -> a + "; " + b)
				.orElse("Validation failed");

		log.warn("Validation error on {}: {}", extractPath(request), message);

		ErrorResponse error = buildError(
				HttpStatus.BAD_REQUEST,
				"VALIDATION_ERROR",
				message,
				extractPath(request)
		);
		return new ResponseEntity<>(error, headers, HttpStatus.BAD_REQUEST);
	}

	// Обработка ошибок преобразования типов параметров запроса (@RequestParam, @PathVariable)
	@Override
	protected ResponseEntity<Object> handleTypeMismatch(
			TypeMismatchException ex,
			HttpHeaders headers,
			HttpStatusCode status,
			WebRequest request
	) {
		String message = buildTypeMismatchMessage(ex);
		String path = extractPath(request);

		log.warn("Type mismatch on {}: {} — {}", path, HttpStatus.BAD_REQUEST.value(), ex.getMessage());

		ErrorResponse error = buildError(
				HttpStatus.BAD_REQUEST,
				HttpStatus.BAD_REQUEST.name(),
				message,
				path
		);
		return new ResponseEntity<>(error, headers, HttpStatus.BAD_REQUEST);
	}

	// Обработка стандартных исключений Spring MVC с сохранением HTTP-статуса и единого формата ответа
	@Override
	protected ResponseEntity<Object> handleExceptionInternal(
			Exception ex,
			Object body,
			HttpHeaders headers,
			HttpStatusCode statusCode,
			WebRequest request
	) {
		HttpStatus status = HttpStatus.valueOf(statusCode.value());

		if (status.is5xxServerError()) {
			log.error("Framework 5xx error on {}", extractPath(request), ex);
		} else {
			log.warn("Framework 4xx error on {}: {} — {}",
					extractPath(request), status.value(), ex.getMessage());
		}

		ErrorResponse error = buildError(
				status,
				status.name(),
				ex.getMessage(),
				extractPath(request)
		);
		return new ResponseEntity<>(error, headers, status);
	}

	// Обработка непредвиденных исключений
	@ExceptionHandler(Exception.class)
	public ResponseEntity<ErrorResponse> handleAnyException(
			Exception ex,
			HttpServletRequest request
	) {
		log.error("Unhandled exception on {}", request.getRequestURI(), ex);

		ErrorResponse error = buildError(
				HttpStatus.INTERNAL_SERVER_ERROR,
				"INTERNAL_ERROR",
				"Unexpected error",
				request.getRequestURI()
		);
		return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
	}

	// Формирование читаемого сообщения при ошибке преобразования типа параметра запроса
	private String buildTypeMismatchMessage(TypeMismatchException ex) {
		if (!(ex instanceof MethodArgumentTypeMismatchException mismatch)) {
			return "Invalid parameter value";
		}

		String paramName = mismatch.getName();
		String value = String.valueOf(mismatch.getValue());
		Class<?> requiredType = mismatch.getRequiredType();

		if (LocalDate.class.equals(requiredType)) {
			return "Invalid value '" + value + "' for parameter '" + paramName + "': expected date in format YYYY-MM-DD";
		}
		if (int.class.equals(requiredType)
				|| Integer.class.equals(requiredType)
				|| long.class.equals(requiredType)
				|| Long.class.equals(requiredType)) {
			return "Invalid value '" + value + "' for parameter '" + paramName + "': expected an integer";
		}
		return "Invalid value '" + value + "' for parameter '" + paramName + "'";
	}

	// Сборка DTO ответа с ошибкой
	private ErrorResponse buildError(HttpStatus status, String code, String message, String path) {
		return new ErrorResponse(
				OffsetDateTime.now().toString(),
				status.value(),
				code,
				message,
				path,
				MDC.get(TRACE_ID)
		);
	}

	// Извлечение URI запроса из WebRequest
	private String extractPath(WebRequest request) {
		if (request instanceof ServletWebRequest servletRequest) {
			return servletRequest.getRequest().getRequestURI();
		}
		return "";
	}
}