package com.analog.circuit.experiment;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ExperimentScheduler {
    private static final Logger log = LoggerFactory.getLogger(ExperimentScheduler.class);
    private final ExperimentService experiments;

    public ExperimentScheduler(ExperimentService experiments) { this.experiments = experiments; }

    @Scheduled(fixedDelayString = "${app.experiment.poll-delay-ms:1000}")
    public void dispatch() {
        for (var id : experiments.pendingBatches()) {
            try { experiments.dispatch(id); }
            catch (Exception exception) { log.warn("Experiment {} dispatch failed", id, exception); }
        }
    }
}
