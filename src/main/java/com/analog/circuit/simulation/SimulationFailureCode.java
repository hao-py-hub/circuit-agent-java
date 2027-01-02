package com.analog.circuit.simulation;

import com.analog.circuit.circuit.CircuitInputException;
import com.analog.circuit.circuit.SandboxTimeoutException;
import com.analog.circuit.circuit.SandboxResourceLimitException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Stable reason categories; a failed ngspice run is never treated as verified evidence. */
public enum SimulationFailureCode {
    INPUT_REJECTED,
    TIMEOUT,
    TIMEOUT_ENGINE_COMPLETED,
    TIMEOUT_ENGINE_STARTED,
    TIMEOUT_NO_ENGINE_EVIDENCE,
    CAPACITY_LIMIT,
    RESOURCE_LIMIT,
    ENVIRONMENT_UNAVAILABLE,
    EXECUTION_FAILED,
    WORKER_FAILURE,
    WORKER_RECOVERY_EXPIRED;

    public static SimulationFailureCode from(Exception exception) {
        if (exception instanceof SandboxTimeoutException timeout) {
            return switch (timeout.phase()) {
                case ENGINE_COMPLETED -> TIMEOUT_ENGINE_COMPLETED;
                case ENGINE_STARTED -> TIMEOUT_ENGINE_STARTED;
                case NO_ENGINE_EVIDENCE -> TIMEOUT_NO_ENGINE_EVIDENCE;
            };
        }
        if (exception instanceof CircuitInputException) return INPUT_REJECTED;
        if (exception instanceof SandboxResourceLimitException) return RESOURCE_LIMIT;
        if (exception instanceof ResponseStatusException status) {
            if (status.getStatusCode().value() == HttpStatus.GATEWAY_TIMEOUT.value()) return TIMEOUT;
            if (status.getStatusCode().value() == HttpStatus.TOO_MANY_REQUESTS.value()) return CAPACITY_LIMIT;
            if (status.getStatusCode().value() == HttpStatus.SERVICE_UNAVAILABLE.value()) {
                return ENVIRONMENT_UNAVAILABLE;
            }
            if (status.getStatusCode().value() == HttpStatus.BAD_GATEWAY.value()) return EXECUTION_FAILED;
        }
        return WORKER_FAILURE;
    }
}
