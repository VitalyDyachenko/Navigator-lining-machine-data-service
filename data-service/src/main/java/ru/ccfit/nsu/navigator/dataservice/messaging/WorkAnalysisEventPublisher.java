package ru.ccfit.nsu.navigator.dataservice.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import ru.ccfit.nsu.navigator.common.messaging.WorkAnalysisMessage;
import ru.ccfit.nsu.navigator.common.messaging.WorkRabbitTopology;

// Отправка задачи анализа в RabbitMQ строго после фиксации транзакции БД
@Component
public class WorkAnalysisEventPublisher {

	private static final Logger log = LoggerFactory.getLogger(WorkAnalysisEventPublisher.class);
	private static final String TRACE_ID = "traceId";

	private final RabbitTemplate rabbitTemplate;

	public WorkAnalysisEventPublisher(RabbitTemplate rabbitTemplate) {
		this.rabbitTemplate = rabbitTemplate;
	}

	// Обработка события после COMMIT с передачей workId и traceId в брокер
	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void onWorkAnalysisRequested(WorkAnalysisRequestedEvent event) {
		WorkAnalysisMessage message = new WorkAnalysisMessage(event.workId(), MDC.get(TRACE_ID));
		rabbitTemplate.convertAndSend(
				WorkRabbitTopology.WORK_EXCHANGE,
				WorkRabbitTopology.WORK_ANALYZE_ROUTING_KEY,
				message
		);
		log.info("Published work analysis task to RabbitMQ: workId={}", event.workId());
	}
}