package ru.ccfit.nsu.navigator.analystservice.analyzer;

import java.math.BigDecimal;

public interface WorkAnalyzer {

	AnalysisResult analyze(Long workId);

	record AnalysisResult(
			BigDecimal alignmentRmsMm,
			BigDecimal levelRmsMm
	) {}
}