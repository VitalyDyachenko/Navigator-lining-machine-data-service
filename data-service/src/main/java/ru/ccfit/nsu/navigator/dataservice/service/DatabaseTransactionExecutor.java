package ru.ccfit.nsu.navigator.dataservice.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import ru.ccfit.nsu.navigator.dataservice.exception.DatabaseFailureClassifier;
import ru.ccfit.nsu.navigator.dataservice.exception.ServiceUnavailableException;

import java.util.function.Supplier;

// Исполнитель программных транзакций БД с преобразованием сбоев подключения в ServiceUnavailableException
@Component
public class DatabaseTransactionExecutor {

	private static final Logger log = LoggerFactory.getLogger(DatabaseTransactionExecutor.class);

	private final TransactionTemplate writeTemplate;
	private final TransactionTemplate requiresNewTemplate;

	public DatabaseTransactionExecutor(PlatformTransactionManager transactionManager) {
		this.writeTemplate = new TransactionTemplate(transactionManager);
		this.requiresNewTemplate = new TransactionTemplate(transactionManager);
		this.requiresNewTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
	}

	// Выполнение операции записи в транзакции с обработкой недоступности БД
	public <T> T execute(Supplier<T> action) {
		return runInTemplate(writeTemplate, action);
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
			if (DatabaseFailureClassifier.isDatabaseUnavailable(ex)) {
				log.error("PostgreSQL database is unavailable", ex);
				throw ServiceUnavailableException.database();
			}
			throw ex;
		}
	}
}