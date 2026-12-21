package ru.ccfit.nsu.navigator.dataservice.messaging;

import com.rabbitmq.client.Channel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import ru.ccfit.nsu.navigator.common.messaging.WorkAnalysisMessage;
import ru.ccfit.nsu.navigator.common.messaging.WorkRabbitTopology;
import ru.ccfit.nsu.navigator.dataservice.entity.work.Work;
import ru.ccfit.nsu.navigator.dataservice.entity.work.WorkStatus;
import ru.ccfit.nsu.navigator.dataservice.exception.ServiceUnavailableException;
import ru.ccfit.nsu.navigator.dataservice.repository.work.WorkRepository;
import ru.ccfit.nsu.navigator.dataservice.persistence.DatabaseTransactionExecutor;

import static org.mockito.Mockito.doThrow;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkAnalysisDlqListenerTest {

	@Mock
	private WorkRepository workRepository;

	@Mock
	private DatabaseTransactionExecutor transactionExecutor;

	@Mock
	private Channel channel;

	private WorkAnalysisDlqListener listener;

	@BeforeEach
	void setUp() {
		lenient().when(transactionExecutor.execute(any()))
				.thenAnswer(invocation -> invocation.<Supplier<?>>getArgument(0).get());
		listener = new WorkAnalysisDlqListener(workRepository, transactionExecutor, 0L);
	}

	@AfterEach
	void clearMdc() {
		MDC.clear();
	}

	// Проверка перевода работы в ERROR при истечении TTL в основной очереди
	@Test
	void handleDeadLetter_whenExpired_shouldMarkWorkAsErrorWithTimeoutDescriptionAndAck() throws Exception {
		Work work = Work.createPending();
		when(workRepository.findById(42L)).thenReturn(Optional.of(work));
		Message amqpMessage = messageWithXDeath("expired");

		listener.handleDeadLetter(new WorkAnalysisMessage(42L, "trace-123"), amqpMessage, channel, 7L);

		assertEquals(WorkStatus.ERROR, work.getStatus());
		assertTrue(work.getStatusDescription().contains("AnalystService"));
		verify(workRepository).save(work);
		verify(channel).basicAck(7L, false);
		assertNull(MDC.get("traceId"));
	}

	// Проверка перевода работы в ERROR при отклонении после исчерпания повторов
	@Test
	void handleDeadLetter_whenRejected_shouldMarkWorkAsErrorWithRetryDescriptionAndAck() throws Exception {
		Work work = Work.createPending();
		when(workRepository.findById(42L)).thenReturn(Optional.of(work));
		Message amqpMessage = messageWithXDeath("rejected");

		listener.handleDeadLetter(new WorkAnalysisMessage(42L, "trace-123"), amqpMessage, channel, 8L);

		assertEquals(WorkStatus.ERROR, work.getStatus());
		assertTrue(work.getStatusDescription().contains("retry"));
		verify(workRepository).save(work);
		verify(channel).basicAck(8L, false);
	}

	// Проверка идемпотентности при получении DLQ-сообщения для уже завершённой работы
	@Test
	void handleDeadLetter_whenWorkAlreadyDone_shouldNotOverwriteAndShouldAck() throws Exception {
		Work work = Work.createPending();
		work.completeAnalysis(new BigDecimal("9.00"), null);
		when(workRepository.findById(42L)).thenReturn(Optional.of(work));
		Message amqpMessage = messageWithXDeath("expired");

		listener.handleDeadLetter(new WorkAnalysisMessage(42L, null), amqpMessage, channel, 9L);

		assertEquals(WorkStatus.DONE, work.getStatus());
		verify(workRepository, never()).save(any());
		verify(channel).basicAck(9L, false);
	}

	// Проверка возврата сообщения в DLQ при временной недоступности БД
	@Test
	void handleDeadLetter_whenDatabaseUnavailable_shouldNackWithRequeue() throws Exception {
		doThrow(ServiceUnavailableException.database()).when(transactionExecutor).execute(any());
		Message amqpMessage = messageWithXDeath("expired");

		listener.handleDeadLetter(new WorkAnalysisMessage(42L, "trace-123"), amqpMessage, channel, 10L);

		verify(channel).basicNack(10L, false, true);
		assertNull(MDC.get("traceId"));
	}

	// Проверка отклонения сообщения без возврата в очередь при невосстановимой ошибке
	@Test
	void handleDeadLetter_whenUnexpectedRuntimeException_shouldNackWithoutRequeue() throws Exception {
		doThrow(new IllegalStateException("Unexpected bug")).when(transactionExecutor).execute(any());
		Message amqpMessage = messageWithXDeath("rejected");

		listener.handleDeadLetter(new WorkAnalysisMessage(42L, "trace-123"), amqpMessage, channel, 11L);

		verify(channel).basicNack(11L, false, false);
		assertNull(MDC.get("traceId"));
	}

	private Message messageWithXDeath(String reason) {
		MessageProperties properties = new MessageProperties();
		properties.setHeader("x-death", List.of(
				Map.of(
						"queue", WorkRabbitTopology.WORK_ANALYZE_QUEUE,
						"reason", reason
				)
		));
		return new Message(new byte[0], properties);
	}
}