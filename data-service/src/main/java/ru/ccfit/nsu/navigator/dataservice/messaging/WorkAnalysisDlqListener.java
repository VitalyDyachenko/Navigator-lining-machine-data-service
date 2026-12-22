package ru.ccfit.nsu.navigator.dataservice.messaging;

import com.rabbitmq.client.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import ru.ccfit.nsu.navigator.common.messaging.WorkAnalysisMessage;
import ru.ccfit.nsu.navigator.common.messaging.WorkRabbitTopology;
import ru.ccfit.nsu.navigator.dataservice.entity.work.Work;
import ru.ccfit.nsu.navigator.dataservice.exception.ServiceUnavailableException;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkRepository;
import ru.ccfit.nsu.navigator.dataservice.persistence.DatabaseTransactionExecutor;

import java.io.IOException;
import java.util.List;
import java.util.Map;

// Обработчик мёртвых сообщений из очереди ошибок анализа работ
@Component
public class WorkAnalysisDlqListener {

	private static final Logger log = LoggerFactory.getLogger(WorkAnalysisDlqListener.class);
	private static final String TRACE_ID = "traceId";
	private static final String DEATH_REASON_EXPIRED = "expired";
	private static final String EXPIRED_DESCRIPTION =
			"Analysis timed out in queue: AnalystService is unavailable or overloaded";
	private static final String REJECTED_DESCRIPTION =
			"Work analysis failed after retry attempts";

	private final WorkRepository workRepository;
	private final DatabaseTransactionExecutor transactionExecutor;
	private final long retryDelayMs;

	public WorkAnalysisDlqListener(
			WorkRepository workRepository,
			DatabaseTransactionExecutor transactionExecutor,
			@Value("${navigator.rabbitmq.dlq-db-retry-delay-ms:10000}") long retryDelayMs
	) {
		this.workRepository = workRepository;
		this.transactionExecutor = transactionExecutor;
		this.retryDelayMs = retryDelayMs;
	}

	// Перевод зависшей или сбойной работы в статус ERROR с возвратом в очередь при падении БД
	@RabbitListener(queues = WorkRabbitTopology.WORK_ANALYZE_DLQ, ackMode = "MANUAL")
	public void handleDeadLetter(
			WorkAnalysisMessage message,
			Message amqpMessage,
			Channel channel,
			@Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag
	) throws IOException {
		if (message.traceId() != null && !message.traceId().isBlank()) {
			MDC.put(TRACE_ID, message.traceId());
		}
		try {
			String description = resolveStatusDescription(amqpMessage);
			markWorkAsFailedIfPending(message.workId(), description);
			channel.basicAck(deliveryTag, false);
		} catch (ServiceUnavailableException ex) {
			log.warn("Database unavailable while processing DLQ message for workId={}, retrying after {} ms",
					message.workId(), retryDelayMs);
			pauseBeforeRetry();
			channel.basicNack(deliveryTag, false, true);
		} catch (RuntimeException ex) {
			log.error("Unrecoverable error while processing DLQ message for workId={}", message.workId(), ex);
			channel.basicNack(deliveryTag, false, false);
		} finally {
			MDC.clear();
		}
	}

	private void markWorkAsFailedIfPending(Long workId, String description) {
		transactionExecutor.execute(() -> {
			Work work = workRepository.findById(workId).orElse(null);
			if (work == null) {
				log.warn("Work not found while processing DLQ message: workId={}", workId);
				return null;
			}
			if (!work.isPendingAnalysis()) {
				log.info("Skipping DLQ message because work status is already {}: workId={}",
						work.getStatus(), workId);
				return null;
			}
			work.failAnalysis(description);
			workRepository.save(work);
			log.warn("Marked work as ERROR from DLQ: workId={}, reason={}", workId, description);
			return null;
		});
	}

	// Определение причины попадания сообщения в DLQ по заголовку x-death
	private String resolveStatusDescription(Message amqpMessage) {
		List<Map<String, ?>> xDeath = amqpMessage.getMessageProperties().getXDeathHeader();
		if (xDeath == null || xDeath.isEmpty()) {
			return REJECTED_DESCRIPTION;
		}

		for (Map<String, ?> entry : xDeath) {
			Object queue = entry.get("queue");
			if (queue != null && WorkRabbitTopology.WORK_ANALYZE_QUEUE.equals(queue.toString())) {
				return isExpiredReason(entry.get("reason")) ? EXPIRED_DESCRIPTION : REJECTED_DESCRIPTION;
			}
		}

		return isExpiredReason(xDeath.getFirst().get("reason")) ? EXPIRED_DESCRIPTION : REJECTED_DESCRIPTION;
	}

	private boolean isExpiredReason(Object reason) {
		return reason != null && DEATH_REASON_EXPIRED.equals(reason.toString());
	}

	// Пауза перед возвратом сообщения в очередь при временной недоступности БД
	private void pauseBeforeRetry() {
		if (retryDelayMs <= 0) {
			return;
		}
		try {
			Thread.sleep(retryDelayMs);
		} catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
		}
	}
}