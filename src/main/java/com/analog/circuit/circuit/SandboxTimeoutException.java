package com.analog.circuit.circuit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Reports what the preserved ngspice log proves when Docker exceeds its deadline. */
public class SandboxTimeoutException extends ResponseStatusException {
    public enum Phase { ENGINE_COMPLETED, ENGINE_STARTED, NO_ENGINE_EVIDENCE }

    private final Phase phase;

    public SandboxTimeoutException(String runId, Phase phase) {
        super(HttpStatus.GATEWAY_TIMEOUT, "ngspice sandbox timed out; phase=" + phase + "; runId=" + runId);
        this.phase = phase;
    }

    public Phase phase() { return phase; }

    public static Phase observedPhase(Path log) {
        try {
            if (!Files.isRegularFile(log)) return Phase.NO_ENGINE_EVIDENCE;
            String text = Files.readString(log, StandardCharsets.UTF_8);
            if (text.matches("(?s).*ngspice-[0-9]+ done.*")) return Phase.ENGINE_COMPLETED;
            if (text.contains("Doing analysis at TEMP")) return Phase.ENGINE_STARTED;
        } catch (IOException ignored) {
            // A missing or unreadable log cannot establish that the engine started.
        }
        return Phase.NO_ENGINE_EVIDENCE;
    }
}
