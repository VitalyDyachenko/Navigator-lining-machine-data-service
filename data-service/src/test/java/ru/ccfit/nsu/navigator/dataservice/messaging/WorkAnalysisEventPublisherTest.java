package ru.ccfit.nsu.navigator.dataservice.messaging;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import ru.ccfit.nsu.navigator.common.messaging.WorkAnalysisMessage;
import ru.ccfit.nsu.navigator.common.messaging.WorkRabbitTopology;
import ru.ccfit.nsu.navigator.dataservice.entity.work.Work;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;
import ru.ccfit.nsu.navigator.dataservice.exception.ServiceUnavailableException;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkRepository;
import ru.ccfit.nsu.navigator.dataservice.persistence.DatabaseTransactionExecutor;

import java.net.ConnectException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkAnalysisEventPublisherTest {

	@Mock
	private RabbitTemplate rabbitTemplate;

	@Mock
	private WorkRepository workRepository;

	@Mock
	private DatabaseTransactionExecutor transactionExecutor;

	private WorkAnalysisEventPublisher publisher;

	@BeforeEach
	void setUp() {
		publisher = new WorkAnalysisEventPublisher(rabbitTemplate, workRepository, transactionExecutor, 30000L);
	}

	@AfterEach
	void clearMdc() {
		MDC.clear();
	}

	// Проверка штатной отправки сообщения с traceId и TTL 30 секунд в RabbitMQ
	@Test
	void onWorkAnalysisRequested_shouldPublishMessageWithTraceIdAndExpiration() {
		MDC.put("traceId", "trace-123");

		publisher.onWorkAnalysisRequested(new WorkAnalysisRequestedEvent(42L));

		ArgumentCaptor<MessagePostProcessor> processorCaptor = ArgumentCaptor.forClass(MessagePostProcessor.class);
		verify(rabbitTemplate).convertAndSend(
				eq(WorkRabbitTopology.WORK_EXCHANGE),
				eq(WorkRabbitTopology.WORK_ANALYZE_ROUTING_KEY),
				eq(new WorkAnalysisMessage(42L, "trace-123")),
				processorCaptor.capture()
		);

		Message processed = processorCaptor.getValue().postProcessMessage(
				new Message(new byte[0], new MessageProperties())
		);
		assertEquals("30000", processed.getMessageProperties().getExpiration());
		verifyNoInteractions(workRepository, transactionExecutor);
	}

	// Проверка перевода работы в ERROR и выброса ServiceUnavailableException при падении RabbitMQ
	@Test
	void onWorkAnalysisRequested_whenRabbitMqDown_shouldMarkWorkAsErrorAndThrow503() {
		Work work = Work.createPending();
		when(workRepository.findById(42L)).thenReturn(Optional.of(work));
		doAnswer(invocation -> {
			invocation.<Runnable>getArgument(0).run();
			return null;
		}).when(transactionExecutor).executeInNewTransaction(any());
		doThrow(new AmqpConnectException(new ConnectException("Connection refused")))
				.when(rabbitTemplate)
				.convertAndSend(any(String.class), any(String.class), any(Object.class), any(MessagePostProcessor.class));

		ServiceUnavailableException ex = assertThrows(
				ServiceUnavailableException.class,
				() -> publisher.onWorkAnalysisRequested(new WorkAnalysisRequestedEvent(42L))
		);

		assertEquals("SERVICE_UNAVAILABLE", ex.getCode());
		assertEquals("RabbitMQ broker is unavailable", ex.getMessage());
		assertEquals(WorkStatus.ERROR, work.getStatus());
		assertNull(work.getAlignmentRmsMm());
		assertNull(work.getLevelRmsMm());
		assertNotNull(work.getStatusDescription());
		verify(workRepository).save(work);
	}

	// Проверка сохранения исходной ошибки RabbitMQ при сбое обновления статуса в БД
	@Test
	void onWorkAnalysisRequested_whenFallbackDbUpdateFails_shouldStillThrowRabbitMqUnavailable() {
		doThrow(new AmqpConnectException(new ConnectException("Connection refused")))
				.when(rabbitTemplate)
				.convertAndSend(any(String.class), any(String.class), any(Object.class), any(MessagePostProcessor.class));
		doThrow(ServiceUnavailableException.database())
				.when(transactionExecutor).executeInNewTransaction(any());

		ServiceUnavailableException ex = assertThrows(
				ServiceUnavailableException.class,
				() -> publisher.onWorkAnalysisRequested(new WorkAnalysisRequestedEvent(42L))
		);

		assertEquals("RabbitMQ broker is unavailable", ex.getMessage());
	}
}