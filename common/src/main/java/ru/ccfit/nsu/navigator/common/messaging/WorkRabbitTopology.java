package ru.ccfit.nsu.navigator.common.messaging;

// Имена объектов топологии RabbitMQ для задач анализа работ
public final class WorkRabbitTopology {

	public static final String WORK_EXCHANGE = "navigator.work.exchange";
	public static final String WORK_ANALYZE_QUEUE = "work.analyze.queue";
	public static final String WORK_ANALYZE_ROUTING_KEY = "work.analyze";

	public static final String WORK_DLX = "navigator.work.dlx";
	public static final String WORK_ANALYZE_DLQ = "work.analyze.dlq";
	public static final String WORK_ANALYZE_DLQ_ROUTING_KEY = "work.analyze.dlq";

	// Запрет создания экземпляров класса с константами
	private WorkRabbitTopology() {
	}
}