package ru.ccfit.nsu.navigator.analystservice.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.ccfit.nsu.navigator.analystservice.analyzer.WorkAnalysisException;
import ru.ccfit.nsu.navigator.analystservice.analyzer.WorkAnalyzer;
import ru.ccfit.nsu.navigator.analystservice.entity.work.Work;
import ru.ccfit.nsu.navigator.analystservice.entity.work.WorkStatus;
import ru.ccfit.nsu.navigator.analystservice.repository.WorkRepository;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkAnalysisServiceTest {

	@Mock
	private WorkRepository workRepository;

	@Mock
	private WorkAnalyzer workAnalyzer;

	@InjectMocks
	private WorkAnalysisService workAnalysisService;

	@Test
	void shouldCompleteAnalysisWhenWorkIsAnalyzing() {
		Work work = Work.createPending();
		when(workRepository.findById(10L)).thenReturn(Optional.of(work));
		when(workAnalyzer.analyze(10L)).thenReturn(new BigDecimal("8.50"));

		workAnalysisService.processAnalysis(10L);

		assertEquals(WorkStatus.DONE, work.getStatus());
		assertEquals(new BigDecimal("8.50"), work.getMark());
		assertNull(work.getStatusDescription());
		verify(workRepository).save(work);
	}

	@Test
	void shouldMarkWorkAsErrorWhenAnalyzerThrowsBusinessException() {
		Work work = Work.createPending();
		when(workRepository.findById(10L)).thenReturn(Optional.of(work));
		when(workAnalyzer.analyze(10L)).thenThrow(new WorkAnalysisException("Invalid survey track geometry"));

		workAnalysisService.processAnalysis(10L);

		assertEquals(WorkStatus.ERROR, work.getStatus());
		assertNull(work.getMark());
		assertEquals("Invalid survey track geometry", work.getStatusDescription());
		verify(workRepository).save(work);
	}

	@Test
	void shouldSkipAnalysisWhenWorkIsNotAnalyzing() {
		Work work = Work.createPending();
		work.completeAnalysis(new BigDecimal("9.00"));
		when(workRepository.findById(10L)).thenReturn(Optional.of(work));

		workAnalysisService.processAnalysis(10L);

		verifyNoInteractions(workAnalyzer);
		verify(workRepository, never()).save(any());
	}

	@Test
	void shouldThrowExceptionWhenWorkNotFound() {
		when(workRepository.findById(999L)).thenReturn(Optional.empty());

		assertThrows(IllegalStateException.class, () -> workAnalysisService.processAnalysis(999L));
		verifyNoInteractions(workAnalyzer);
		verify(workRepository, never()).save(any());
	}

	@Test
	void shouldPropagateUnexpectedRuntimeExceptionForRetry() {
		Work work = Work.createPending();
		when(workRepository.findById(10L)).thenReturn(Optional.of(work));
		when(workAnalyzer.analyze(10L)).thenThrow(new RuntimeException("Temporary DB outage"));

		assertThrows(RuntimeException.class, () -> workAnalysisService.processAnalysis(10L));
		verify(workRepository, never()).save(any());
	}
}