package ru.ccfit.nsu.navigator.analystservice.messaging;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import ru.ccfit.nsu.navigator.analystservice.service.WorkAnalysisService;
import ru.ccfit.nsu.navigator.common.messaging.WorkAnalysisMessage;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class WorkAnalysisListenerTest {

	@Mock
	private WorkAnalysisService workAnalysisService;

	@InjectMocks
	private WorkAnalysisListener workAnalysisListener;

	@Test
	void shouldDelegateMessageAndClearMdcAfterProcessing() {
		WorkAnalysisMessage message = new WorkAnalysisMessage(42L, "trace-123");

		workAnalysisListener.handleWorkAnalysis(message);

		verify(workAnalysisService).processAnalysis(42L);
		assertNull(MDC.get("traceId"));
	}

	@Test
	void shouldClearMdcWhenProcessingFails() {
		WorkAnalysisMessage message = new WorkAnalysisMessage(42L, "trace-123");
		doThrow(new IllegalStateException("Work not found")).when(workAnalysisService).processAnalysis(42L);

		assertThrows(IllegalStateException.class, () -> workAnalysisListener.handleWorkAnalysis(message));
		assertNull(MDC.get("traceId"));
	}
}