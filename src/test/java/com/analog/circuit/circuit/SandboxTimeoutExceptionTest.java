package com.analog.circuit.circuit;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.analog.circuit.simulation.SimulationFailureCode;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SandboxTimeoutExceptionTest {
    @TempDir Path directory;

    @Test
    void distinguishesEngineCompletionFromStartedAndMissingEvidence() throws Exception {
        Path log = directory.resolve("ngspice.log");
        assertEquals(SandboxTimeoutException.Phase.NO_ENGINE_EVIDENCE,
                SandboxTimeoutException.observedPhase(log));
        Files.writeString(log, "Doing analysis at TEMP = 27.000000\n");
        assertEquals(SandboxTimeoutException.Phase.ENGINE_STARTED,
                SandboxTimeoutException.observedPhase(log));
        Files.writeString(log, "Doing analysis at TEMP = 27.000000\nngspice-39 done\n");
        var timeout = new SandboxTimeoutException("run-1", SandboxTimeoutException.observedPhase(log));
        assertEquals(SandboxTimeoutException.Phase.ENGINE_COMPLETED, timeout.phase());
        assertEquals(SimulationFailureCode.TIMEOUT_ENGINE_COMPLETED,
                SimulationFailureCode.from(timeout));
    }
}
