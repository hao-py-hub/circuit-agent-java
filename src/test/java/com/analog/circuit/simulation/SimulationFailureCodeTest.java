package com.analog.circuit.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.analog.circuit.circuit.CircuitInputException;
import com.analog.circuit.circuit.SandboxResourceLimitException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class SimulationFailureCodeTest {
    @Test
    void classifiesSandboxFailuresAndPersistsReasonWithoutSuccessEvidence() {
        assertEquals(SimulationFailureCode.TIMEOUT, SimulationFailureCode.from(
                new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT)));
        assertEquals(SimulationFailureCode.CAPACITY_LIMIT, SimulationFailureCode.from(
                new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS)));
        assertEquals(SimulationFailureCode.ENVIRONMENT_UNAVAILABLE, SimulationFailureCode.from(
                new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE)));
        assertEquals(SimulationFailureCode.EXECUTION_FAILED, SimulationFailureCode.from(
                new ResponseStatusException(HttpStatus.BAD_GATEWAY)));
        assertEquals(SimulationFailureCode.INPUT_REJECTED,
                SimulationFailureCode.from(new CircuitInputException("bad input")));
        assertEquals(SimulationFailureCode.RESOURCE_LIMIT,
                SimulationFailureCode.from(new SandboxResourceLimitException(UUID.randomUUID().toString())));

        SimulationTask task = new SimulationTask("key", "hash", "netlist", UUID.randomUUID().toString());
        task.start();
        task.fail(SimulationFailureCode.TIMEOUT, "ngspice sandbox timed out");
        assertEquals("FAILED", task.getStatus());
        assertEquals("TIMEOUT", task.getFailureCode());
        assertNull(task.getFingerprint());
        assertNull(task.getRunId());
        assertNull(task.getCutoffHz());
    }
}
