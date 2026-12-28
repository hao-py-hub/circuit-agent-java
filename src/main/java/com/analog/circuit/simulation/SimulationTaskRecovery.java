package com.analog.circuit.simulation;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class SimulationTaskRecovery {
    private final SimulationTaskMapper tasks;

    public SimulationTaskRecovery(SimulationTaskMapper tasks) { this.tasks = tasks; }

    @Scheduled(fixedDelayString = "${app.simulation.recovery-delay-ms:30000}")
    public void failExpiredRuns() {
        Instant now = Instant.now();
        tasks.failExpired(now.minus(2, ChronoUnit.MINUTES), now);
    }
}
