package ru.ccfit.nsu.navigator.analystservice.analyzer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import ru.ccfit.nsu.navigator.analystservice.service.WorkDeviationService;

import java.math.BigDecimal;

@Component
public class StubWorkAnalyzer implements WorkAnalyzer {

	private static final Logger log = LoggerFactory.getLogger(StubWorkAnalyzer.class);
	private static final BigDecimal DEFAULT_STUB_MARK = new BigDecimal("8.50");

	private final WorkDeviationService deviationService;

	public StubWorkAnalyzer(WorkDeviationService deviationService) {
		this.deviationService = deviationService;
	}

	@Override
	public BigDecimal analyze(Long workId) {
		log.info("Running stub analysis for workId={}", workId);

		deviationService.calculate(workId);

		return DEFAULT_STUB_MARK;
	}
}