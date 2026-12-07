package ru.ccfit.nsu.navigator.dataservice.messaging;

// Внутреннее событие о готовности работы к постановке в очередь анализа
public record WorkAnalysisRequestedEvent(Long workId) {
}