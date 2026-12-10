package ru.ccfit.nsu.navigator.analystservice.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ru.ccfit.nsu.navigator.common.messaging.WorkRabbitTopology;

// Конфигурация топологии RabbitMQ и JSON-десериализации входящих сообщений
@Configuration
public class RabbitConfig {

	// Объявление основного обменника для задач анализа работ
	@Bean
	public DirectExchange workExchange() {
		return new DirectExchange(WorkRabbitTopology.WORK_EXCHANGE, true, false);
	}

	// Объявление основной очереди с перенаправлением сбойных сообщений в DLX
	@Bean
	public Queue workAnalyzeQueue() {
		return QueueBuilder.durable(WorkRabbitTopology.WORK_ANALYZE_QUEUE)
				.deadLetterExchange(WorkRabbitTopology.WORK_DLX)
				.deadLetterRoutingKey(WorkRabbitTopology.WORK_ANALYZE_DLQ_ROUTING_KEY)
				.build();
	}

	// Привязка основной очереди к обменнику по ключу маршрутизации
	@Bean
	public Binding workAnalyzeBinding(Queue workAnalyzeQueue, DirectExchange workExchange) {
		return BindingBuilder.bind(workAnalyzeQueue)
				.to(workExchange)
				.with(WorkRabbitTopology.WORK_ANALYZE_ROUTING_KEY);
	}

	// Объявление обменника для необработанных сообщений
	@Bean
	public DirectExchange workDeadLetterExchange() {
		return new DirectExchange(WorkRabbitTopology.WORK_DLX, true, false);
	}

	// Объявление очереди ошибок для сообщений после исчерпания повторов
	@Bean
	public Queue workAnalyzeDlq() {
		return QueueBuilder.durable(WorkRabbitTopology.WORK_ANALYZE_DLQ).build();
	}

	// Привязка очереди ошибок к DLX-обменнику
	@Bean
	public Binding workAnalyzeDlqBinding(Queue workAnalyzeDlq, DirectExchange workDeadLetterExchange) {
		return BindingBuilder.bind(workAnalyzeDlq)
				.to(workDeadLetterExchange)
				.with(WorkRabbitTopology.WORK_ANALYZE_DLQ_ROUTING_KEY);
	}

	// Настройка конвертера JSON с разрешением только пакета общих контрактов
	@Bean
	public MessageConverter jacksonJsonMessageConverter() {
		return new JacksonJsonMessageConverter("ru.ccfit.nsu.navigator.common.messaging");
	}
}