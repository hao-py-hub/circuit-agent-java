package com.analog.circuit.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MessagingConfig {
    public static final String EXCHANGE = "circuit.tasks";
    public static final String QUEUE = "circuit.validation";
    public static final String ROUTING_KEY = "validation";

    @Bean
    DirectExchange taskExchange() {
        return new DirectExchange(EXCHANGE);
    }

    @Bean
    Queue validationQueue() {
        return new Queue(QUEUE, true);
    }

    @Bean
    Binding validationBinding(Queue validationQueue, DirectExchange taskExchange) {
        return BindingBuilder.bind(validationQueue).to(taskExchange).with(ROUTING_KEY);
    }
}
