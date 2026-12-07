package ru.ccfit.nsu.navigator.analystservice.analyzer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

// Временная заглушка анализатора для сквозной проверки конвейера обработки
@Component
public class StubWorkAnalyzer implements WorkAnalyzer {

	private static final Logger log = LoggerFactory.getLogger(StubWorkAnalyzer.class);
	private static final BigDecimal DEFAULT_STUB_MARK = new BigDecimal("8.50");

	// Возврат фиксированной оценки до подключения реального алгоритма расчёта
	@Override
	public BigDecimal analyze(Long workId) {
		log.info("Running stub analysis for workId={}", workId);
		return DEFAULT_STUB_MARK;
	}
}