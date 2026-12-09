package ru.ccfit.nsu.navigator.dataservice.service;

import org.hibernate.exception.JDBCConnectionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import ru.ccfit.nsu.navigator.dataservice.exception.ServiceUnavailableException;

import java.sql.SQLException;
import java.sql.SQLNonTransientConnectionException;
import java.sql.SQLTimeoutException;
import java.sql.SQLTransientConnectionException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.Supplier;

// Исполнитель транзакций БД с преобразованием сбоев подключения в ServiceUnavailableException
@Component
public class DatabaseTransactionExecutor {

	private static final Logger log = LoggerFactory.getLogger(DatabaseTransactionExecutor.class);
	private static final String SQLSTATE_CONNECTION_PREFIX = "08";
	private static final String SQLSTATE_OPERATOR_INTERVENTION_PREFIX = "57P";

	private final TransactionTemplate writeTemplate;
	private final TransactionTemplate readOnlyTemplate;
	private final TransactionTemplate requiresNewTemplate;

	public DatabaseTransactionExecutor(PlatformTransactionManager transactionManager) {
		this.writeTemplate = new TransactionTemplate(transactionManager);
		this.readOnlyTemplate = new TransactionTemplate(transactionManager);
		this.readOnlyTemplate.setReadOnly(true);
		this.readOnlyTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);
		this.requiresNewTemplate = new TransactionTemplate(transactionManager);
		this.requiresNewTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
	}

	// Выполнение операции записи в транзакции с обработкой недоступности БД
	public <T> T execute(Supplier<T> action) {
		return runInTemplate(writeTemplate, action);
	}

	// Выполнение операции чтения в read-only транзакции с обработкой недоступности БД
	public <T> T executeReadOnly(Supplier<T> action) {
		return runInTemplate(readOnlyTemplate, action);
	}

	// Выполнение операции в новой независимой транзакции с обработкой недоступности БД
	public void executeInNewTransaction(Runnable action) {
		runInTemplate(requiresNewTemplate, () -> {
			action.run();
			return null;
		});
	}

	private <T> T runInTemplate(TransactionTemplate template, Supplier<T> action) {
		try {
			return template.execute(status -> action.get());
		} catch (RuntimeException ex) {
			if (isDatabaseUnavailable(ex)) {
				log.error("PostgreSQL database is unavailable", ex);
				throw ServiceUnavailableException.database();
			}
			throw ex;
		}
	}

	// Проверка цепочки причин на ошибки подключения или таймаута БД
	private boolean isDatabaseUnavailable(Throwable root) {
		Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
		Throwable current = root;
		while (current != null && visited.add(current)) {
			if (current instanceof CannotCreateTransactionException
					|| current instanceof DataAccessResourceFailureException
					|| current instanceof TransientDataAccessException
					|| current instanceof JDBCConnectionException
					|| current instanceof SQLTransientConnectionException
					|| current instanceof SQLNonTransientConnectionException
					|| current instanceof SQLTimeoutException) {
				return true;
			}
			if (current instanceof SQLException sqlEx && isConnectionSqlState(sqlEx.getSQLState())) {
				return true;
			}
			current = current.getCause();
		}
		return false;
	}

	private boolean isConnectionSqlState(String sqlState) {
		return sqlState != null
				&& (sqlState.startsWith(SQLSTATE_CONNECTION_PREFIX)
				|| sqlState.startsWith(SQLSTATE_OPERATOR_INTERVENTION_PREFIX));
	}
}