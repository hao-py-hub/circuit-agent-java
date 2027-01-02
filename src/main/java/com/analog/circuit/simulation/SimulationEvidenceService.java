package com.analog.circuit.simulation;

import com.analog.circuit.circuit.NgspiceSandbox;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SimulationEvidenceService {
    private final SimulationTaskService tasks;
    private final NgspiceSandbox sandbox;

    public SimulationEvidenceService(SimulationTaskService tasks, NgspiceSandbox sandbox) {
        this.tasks = tasks;
        this.sandbox = sandbox;
    }

    public NgspiceSandbox.Evidence get(UUID taskId) {
        SimulationTask task = tasks.get(taskId);
        if (!"COMPLETED".equals(task.getStatus()) || task.getCutoffHz() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Simulation evidence is not available");
        }
        NgspiceSandbox.Evidence evidence = sandbox.readEvidence(task.getRunId(),
                task.getNetlistSha256(), task.getLogSha256(), task.getGainSha256());
        if (task.getSampleCount() == null || evidence.gainSamples().size() != task.getSampleCount()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Simulation sample count differs from task record");
        }
        return evidence;
    }
}
