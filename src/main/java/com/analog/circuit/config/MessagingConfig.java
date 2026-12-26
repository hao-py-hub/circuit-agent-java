package com.analog.circuit.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MessagingConfig {
    public static final String EXCHANGE = "circuit.tasks";
    public static final String QUEUE = "circuit.validation";
    public static final String ROUTING_KEY = "validation";
    public static final String DEAD_EXCHANGE = "circuit.tasks.dead";
    public static final String DEAD_QUEUE = "circuit.validation.dead";

    @Bean
    DirectExchange taskExchange() {
        return new DirectExchange(EXCHANGE);
    }

    @Bean
    Queue validationQueue() {
        return QueueBuilder.durable(QUEUE)
                .deadLetterExchange(DEAD_EXCHANGE)
                .deadLetterRoutingKey(ROUTING_KEY)
                .build();
    }

    @Bean
    Binding validationBinding(Queue validationQueue, DirectExchange taskExchange) {
        return BindingBuilder.bind(validationQueue).to(taskExchange).with(ROUTING_KEY);
    }

    @Bean
    DirectExchange deadExchange() {
        return new DirectExchange(DEAD_EXCHANGE);
    }

    @Bean
    Queue deadQueue() {
        return QueueBuilder.durable(DEAD_QUEUE).build();
    }

    @Bean
    Binding deadBinding(Queue deadQueue, DirectExchange deadExchange) {
        return BindingBuilder.bind(deadQueue).to(deadExchange).with(ROUTING_KEY);
    }
}
