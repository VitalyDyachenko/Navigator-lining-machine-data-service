package ru.ccfit.nsu.navigator.dataservice.persistence;

import org.hibernate.exception.JDBCConnectionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.TransactionSystemException;
import ru.ccfit.nsu.navigator.dataservice.exception.ServiceUnavailableException;
import ru.ccfit.nsu.navigator.dataservice.exception.WorkNotFoundException;

import java.net.ConnectException;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DatabaseTransactionExecutorTest {

	@Mock
	private PlatformTransactionManager transactionManager;

	@Mock
	private TransactionStatus transactionStatus;

	private DatabaseTransactionExecutor executor;

	@BeforeEach
	void setUp() {
		executor = new DatabaseTransactionExecutor(transactionManager);
	}

	// Проверка преобразования CannotCreateTransactionException в ServiceUnavailableException
	@Test
	void execute_whenTransactionCreationFails_shouldThrowServiceUnavailable() {
		when(transactionManager.getTransaction(any()))
				.thenThrow(new CannotCreateTransactionException("Connection refused"));

		ServiceUnavailableException ex = assertThrows(
				ServiceUnavailableException.class,
				() -> executor.execute(() -> 1L)
		);

		assertEquals("SERVICE_UNAVAILABLE", ex.getCode());
	}

	// Проверка преобразования ошибки коммита с причиной JDBCConnectionException в ServiceUnavailableException
	@Test
	void execute_whenCommitFailsWithJdbcConnectionException_shouldThrowServiceUnavailable() {
		when(transactionManager.getTransaction(any())).thenReturn(transactionStatus);
		doThrow(new TransactionSystemException(
				"Could not commit",
				new JDBCConnectionException("Connection closed", new SQLException("Closed", "08003"))
		)).when(transactionManager).commit(transactionStatus);

		assertThrows(ServiceUnavailableException.class, () -> executor.execute(() -> 1L));
	}

	// Проверка проброса бизнес-исключений и ошибок ограничений БД без подмены на 503
	@Test
	void execute_whenBusinessOrConstraintOrAmqpException_shouldRethrowOriginalException() {
		when(transactionManager.getTransaction(any())).thenReturn(transactionStatus);

		assertThrows(
				WorkNotFoundException.class,
				() -> executor.execute(() -> {
					throw new WorkNotFoundException(1L);
				})
		);

		assertThrows(
				DataIntegrityViolationException.class,
				() -> executor.execute(() -> {
					throw new DataIntegrityViolationException("Unique violation", new SQLException("Duplicate", "23505"));
				})
		);

		doThrow(new AmqpConnectException(new ConnectException("RabbitMQ down")))
				.when(transactionManager).commit(transactionStatus);
		assertThrows(AmqpConnectException.class, () -> executor.execute(() -> 1L));
	}

	// Проверка установки PROPAGATION_REQUIRES_NEW и преобразования ошибки подключения к БД
	@Test
	void executeInNewTransaction_shouldUseRequiresNewAndHandleDbFailure() {
		when(transactionManager.getTransaction(any())).thenReturn(transactionStatus);

		executor.executeInNewTransaction(() -> {});

		ArgumentCaptor<TransactionDefinition> defCaptor = ArgumentCaptor.forClass(TransactionDefinition.class);
		verify(transactionManager).getTransaction(defCaptor.capture());
		assertEquals(TransactionDefinition.PROPAGATION_REQUIRES_NEW, defCaptor.getValue().getPropagationBehavior());

		when(transactionManager.getTransaction(any()))
				.thenThrow(new CannotCreateTransactionException("Connection refused"));
		assertThrows(ServiceUnavailableException.class, () -> executor.executeInNewTransaction(() -> {}));
	}
}