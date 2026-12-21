package ru.ccfit.nsu.navigator.dataservice.controller.exception;

import org.hibernate.exception.JDBCConnectionException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.transaction.TransactionSystemException;
import ru.ccfit.nsu.navigator.dataservice.controller.exception.GlobalExceptionHandler;
import ru.ccfit.nsu.navigator.dataservice.dto.ErrorResponse;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class GlobalExceptionHandlerTest {

	private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

	// Проверка преобразования исключения недоступности БД в HTTP 503 SERVICE_UNAVAILABLE
	@Test
	void handleDatabaseException_whenConnectionOrTimeoutFailure_shouldReturn503() {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/works");

		ResponseEntity<ErrorResponse> timeoutResponse = handler.handleDatabaseException(
				new QueryTimeoutException("Timeout"),
				request
		);
		assertEquals(HttpStatus.SERVICE_UNAVAILABLE, timeoutResponse.getStatusCode());
		assertNotNull(timeoutResponse.getBody());
		assertEquals("SERVICE_UNAVAILABLE", timeoutResponse.getBody().code());
		assertEquals("PostgreSQL database is unavailable", timeoutResponse.getBody().message());

		ResponseEntity<ErrorResponse> txResponse = handler.handleDatabaseException(
				new TransactionSystemException(
						"Commit failed",
						new JDBCConnectionException("Closed", new SQLException("Closed", "08003"))
				),
				request
		);
		assertEquals(HttpStatus.SERVICE_UNAVAILABLE, txResponse.getStatusCode());
		assertNotNull(txResponse.getBody());
		assertEquals("SERVICE_UNAVAILABLE", txResponse.getBody().code());
	}

	// Проверка возврата HTTP 500 для ошибок целостности данных БД
	@Test
	void handleDatabaseException_whenDataIntegrityViolation_shouldReturn500() {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/works");
		DataIntegrityViolationException ex = new DataIntegrityViolationException(
				"Unique violation",
				new SQLException("Duplicate", "23505")
		);

		ResponseEntity<ErrorResponse> response = handler.handleDatabaseException(ex, request);

		assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
		assertNotNull(response.getBody());
		assertEquals("INTERNAL_ERROR", response.getBody().code());
	}
}