package ru.ccfit.nsu.navigator.analystservice.analyzer;

import java.math.BigDecimal;

// Контракт компонента расчёта оценки качества выполненной работы
public interface WorkAnalyzer {

	// Выполнение анализа работы и возврат итоговой оценки в диапазоне от 0.00 до 10.00
	BigDecimal analyze(Long workId);
}