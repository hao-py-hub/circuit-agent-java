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
    public static final String SIMULATION_QUEUE = "circuit.simulation";
    public static final String SIMULATION_ROUTING_KEY = "simulation";
    public static final String SIMULATION_DEAD_QUEUE = "circuit.simulation.dead";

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

    @Bean
    Queue simulationQueue() {
        return QueueBuilder.durable(SIMULATION_QUEUE)
                .deadLetterExchange(DEAD_EXCHANGE)
                .deadLetterRoutingKey(SIMULATION_ROUTING_KEY).build();
    }

    @Bean
    Binding simulationBinding(Queue simulationQueue, DirectExchange taskExchange) {
        return BindingBuilder.bind(simulationQueue).to(taskExchange).with(SIMULATION_ROUTING_KEY);
    }

    @Bean
    Queue simulationDeadQueue() { return QueueBuilder.durable(SIMULATION_DEAD_QUEUE).build(); }

    @Bean
    Binding simulationDeadBinding(Queue simulationDeadQueue, DirectExchange deadExchange) {
        return BindingBuilder.bind(simulationDeadQueue).to(deadExchange).with(SIMULATION_ROUTING_KEY);
    }
}
