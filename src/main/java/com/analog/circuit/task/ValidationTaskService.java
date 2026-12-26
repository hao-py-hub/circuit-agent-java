package com.analog.circuit.task;

import com.analog.circuit.config.MessagingConfig;
import java.util.UUID;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ValidationTaskService {
    private final ValidationTaskRepository repository;
    private final RabbitTemplate rabbitTemplate;

    public ValidationTaskService(ValidationTaskRepository repository, RabbitTemplate rabbitTemplate) {
        this.repository = repository;
        this.rabbitTemplate = rabbitTemplate;
    }

    public ValidationTask create(String netlist) {
        ValidationTask task = repository.save(new ValidationTask(netlist));
        rabbitTemplate.convertAndSend(MessagingConfig.EXCHANGE, MessagingConfig.ROUTING_KEY, task.getId().toString());
        return task;
    }

    public ValidationTask get(UUID id) {
        return repository.findById(id).orElseThrow(() -> new TaskNotFoundException(id));
    }

    @Transactional
    public void complete(UUID id) {
        ValidationTask task = get(id);
        if (task.getStatus() == TaskStatus.COMPLETED) return;
        task.complete("Netlist received; SPICE execution is not connected yet.");
    }
}
