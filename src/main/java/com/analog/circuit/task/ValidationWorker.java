package com.analog.circuit.task;

import com.analog.circuit.config.MessagingConfig;
import java.util.UUID;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class ValidationWorker {
    private final ValidationTaskService tasks;

    public ValidationWorker(ValidationTaskService tasks) {
        this.tasks = tasks;
    }

    @RabbitListener(queues = MessagingConfig.QUEUE)
    public void process(String taskId) {
        tasks.preflight(UUID.fromString(taskId));
    }
}
