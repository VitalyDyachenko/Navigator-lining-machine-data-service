package ru.ccfit.nsu.navigator.dataservice.persistence;

import org.hibernate.exception.JDBCConnectionException;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;
import ru.ccfit.nsu.navigator.dataservice.exception.WorkNotFoundException;

import java.net.ConnectException;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DatabaseFailureClassifierTest {

	// Проверка распознавания сбоев подключения, таймаутов и SQLState классов 08 и 57P
	@Test
	void shouldRecognizeDatabaseUnavailableCauses() {
		assertTrue(DatabaseFailureClassifier.isDatabaseUnavailable(
				new CannotCreateTransactionException("Connection refused")
		));
		assertTrue(DatabaseFailureClassifier.isDatabaseUnavailable(
				new QueryTimeoutException("Query timed out")
		));
		assertTrue(DatabaseFailureClassifier.isDatabaseUnavailable(
				new TransactionSystemException(
						"Could not commit",
						new JDBCConnectionException("Connection closed", new SQLException("Closed", "08003"))
				)
		));
		assertTrue(DatabaseFailureClassifier.isDatabaseUnavailable(
				new RuntimeException(new SQLException("Terminating connection", "57P01"))
		));
	}

	// Проверка игнорирования бизнес-исключений, ошибок ограничений БД и ошибок RabbitMQ
	@Test
	void shouldIgnoreNonDatabaseAvailabilityExceptions() {
		assertFalse(DatabaseFailureClassifier.isDatabaseUnavailable(new WorkNotFoundException(1L)));
		assertFalse(DatabaseFailureClassifier.isDatabaseUnavailable(
				new DataIntegrityViolationException("Unique violation", new SQLException("Duplicate", "23505"))
		));
		assertFalse(DatabaseFailureClassifier.isDatabaseUnavailable(
				new AmqpConnectException(new ConnectException("RabbitMQ down"))
		));
	}
}