package ru.ccfit.nsu.navigator.dataservice.persistence;

import org.hibernate.exception.JDBCConnectionException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.transaction.CannotCreateTransactionException;

import java.sql.SQLException;
import java.sql.SQLNonTransientConnectionException;
import java.sql.SQLTimeoutException;
import java.sql.SQLTransientConnectionException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

// Классификатор сбоев подключения и таймаутов БД по цепочке причин исключения
public final class DatabaseFailureClassifier {

	private static final String SQLSTATE_CONNECTION_PREFIX = "08";
	private static final String SQLSTATE_OPERATOR_INTERVENTION_PREFIX = "57P";

	private DatabaseFailureClassifier() {
	}

	// Проверка цепочки причин на ошибки подключения или таймаута БД
	public static boolean isDatabaseUnavailable(Throwable root) {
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

	private static boolean isConnectionSqlState(String sqlState) {
		return sqlState != null
				&& (sqlState.startsWith(SQLSTATE_CONNECTION_PREFIX)
				|| sqlState.startsWith(SQLSTATE_OPERATOR_INTERVENTION_PREFIX));
	}
}