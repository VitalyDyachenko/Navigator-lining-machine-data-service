package ru.ccfit.nsu.navigator.analystservice.analyzer;

import org.springframework.stereotype.Component;
import ru.ccfit.nsu.navigator.analystservice.service.WorkDeviationService;

import java.math.BigDecimal;

@Component
public class RmsWorkAnalyzer implements WorkAnalyzer {
	private final WorkDeviationService deviationService;

	public RmsWorkAnalyzer(WorkDeviationService deviationService) {
		this.deviationService = deviationService;
	}

	@Override
	public AnalysisResult analyze(Long workId) {
		var deviation = deviationService.calculate(workId);

		BigDecimal alignment = deviation.alignment()
				.map(result -> BigDecimal.valueOf(result.rmsMm()))
				.orElse(null);

		BigDecimal level = deviation.level()
				.map(result -> BigDecimal.valueOf(result.rmsMm()))
				.orElse(null);

		return new AnalysisResult(alignment, level);
	}
}