package ru.ccfit.nsu.navigator.common.messaging;

// Контракт сообщения о необходимости анализа работы
public record WorkAnalysisMessage(
		Long workId,
		String traceId
) {
	// Проверка обязательного идентификатора работы при создании сообщения
	public WorkAnalysisMessage {
		if (workId == null) {
			throw new IllegalArgumentException("Work id must not be null");
		}
	}
}