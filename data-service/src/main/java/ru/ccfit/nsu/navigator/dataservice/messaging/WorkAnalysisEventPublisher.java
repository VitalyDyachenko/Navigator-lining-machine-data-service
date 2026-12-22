package ru.ccfit.nsu.navigator.dataservice.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import ru.ccfit.nsu.navigator.common.messaging.WorkAnalysisMessage;
import ru.ccfit.nsu.navigator.common.messaging.WorkRabbitTopology;
import ru.ccfit.nsu.navigator.dataservice.entity.work.Work;
import ru.ccfit.nsu.navigator.dataservice.exception.ServiceUnavailableException;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkRepository;
import ru.ccfit.nsu.navigator.dataservice.persistence.DatabaseTransactionExecutor;

// Отправка задачи анализа в RabbitMQ строго после фиксации транзакции БД
@Component
public class WorkAnalysisEventPublisher {

	private static final Logger log = LoggerFactory.getLogger(WorkAnalysisEventPublisher.class);
	private static final String TRACE_ID = "traceId";
	private static final String RABBITMQ_UNAVAILABLE_DESCRIPTION =
			"Failed to enqueue work analysis: RabbitMQ broker is unavailable";

	private final RabbitTemplate rabbitTemplate;
	private final WorkRepository workRepository;
	private final DatabaseTransactionExecutor transactionExecutor;
	private final long workAnalyzeTtlMs;

	public WorkAnalysisEventPublisher(
			RabbitTemplate rabbitTemplate,
			WorkRepository workRepository,
			DatabaseTransactionExecutor transactionExecutor,
			@Value("${navigator.rabbitmq.work-analyze-ttl-ms:30000}") long workAnalyzeTtlMs
	) {
		this.rabbitTemplate = rabbitTemplate;
		this.workRepository = workRepository;
		this.transactionExecutor = transactionExecutor;
		this.workAnalyzeTtlMs = workAnalyzeTtlMs;
	}

	// Обработка события после COMMIT с установкой TTL сообщения и передачей в брокер
	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void onWorkAnalysisRequested(WorkAnalysisRequestedEvent event) {
		WorkAnalysisMessage message = new WorkAnalysisMessage(event.workId(), MDC.get(TRACE_ID));
		String expiration = String.valueOf(workAnalyzeTtlMs);
		try {
			rabbitTemplate.convertAndSend(
					WorkRabbitTopology.WORK_EXCHANGE,
					WorkRabbitTopology.WORK_ANALYZE_ROUTING_KEY,
					message,
					amqpMessage -> {
						amqpMessage.getMessageProperties().setExpiration(expiration);
						return amqpMessage;
					}
			);
			log.info("Published work analysis task to RabbitMQ: workId={}", event.workId());
		} catch (AmqpException ex) {
			log.error("Failed to publish work analysis task to RabbitMQ: workId={}", event.workId(), ex);
			markWorkAsFailed(event.workId());
			throw ServiceUnavailableException.rabbitMq();
		}
	}

	// Фиксация ошибки постановки в очередь в новой транзакции после завершения основной
	private void markWorkAsFailed(Long workId) {
		try {
			transactionExecutor.executeInNewTransaction(() -> {
				Work work = workRepository.findById(workId)
						.orElseThrow(() -> new IllegalStateException("Work not found: " + workId));
				work.failAnalysis(RABBITMQ_UNAVAILABLE_DESCRIPTION);
				workRepository.save(work);
			});
		} catch (RuntimeException ex) {
			log.error("Failed to update work status after RabbitMQ error: workId={}", workId, ex);
		}
	}
}