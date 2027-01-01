package com.analog.circuit.simulation;

import com.analog.circuit.circuit.NgspiceSandbox;
import com.analog.circuit.config.MessagingConfig;
import java.util.UUID;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class SimulationWorker {
    private final SimulationTaskService tasks;
    private final NgspiceSandbox sandbox;

    public SimulationWorker(SimulationTaskService tasks, NgspiceSandbox sandbox) {
        this.tasks = tasks;
        this.sandbox = sandbox;
    }

    @RabbitListener(queues = MessagingConfig.SIMULATION_QUEUE, concurrency = "1-2")
    public void process(String taskId) {
        UUID id = UUID.fromString(taskId);
        String netlist = tasks.claim(id);
        if (netlist == null) return;
        try {
            tasks.complete(id, sandbox.runRcAc(netlist));
        } catch (Exception exception) {
            tasks.fail(id, SimulationFailureCode.from(exception),
                    exception.getMessage() == null ? exception.getClass().getSimpleName()
                    : exception.getMessage());
        }
    }
}
