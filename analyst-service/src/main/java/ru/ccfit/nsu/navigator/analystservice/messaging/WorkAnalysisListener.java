package ru.ccfit.nsu.navigator.analystservice.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import ru.ccfit.nsu.navigator.analystservice.service.WorkAnalysisService;
import ru.ccfit.nsu.navigator.common.messaging.WorkAnalysisMessage;
import ru.ccfit.nsu.navigator.common.messaging.WorkRabbitTopology;

// Обработчик входящих сообщений из очереди анализа работ
@Component
public class WorkAnalysisListener {

	private static final Logger log = LoggerFactory.getLogger(WorkAnalysisListener.class);
	private static final String TRACE_ID = "traceId";

	private final WorkAnalysisService workAnalysisService;

	public WorkAnalysisListener(WorkAnalysisService workAnalysisService) {
		this.workAnalysisService = workAnalysisService;
	}

	// Чтение сообщения из очереди с восстановлением traceId в контексте логирования
	@RabbitListener(queues = WorkRabbitTopology.WORK_ANALYZE_QUEUE)
	public void handleWorkAnalysis(WorkAnalysisMessage message) {
		if (message.traceId() != null && !message.traceId().isBlank()) {
			MDC.put(TRACE_ID, message.traceId());
		}
		try {
			log.info("Received work analysis task from RabbitMQ: workId={}", message.workId());
			workAnalysisService.processAnalysis(message.workId());
		} finally {
			MDC.clear();
		}
	}
}