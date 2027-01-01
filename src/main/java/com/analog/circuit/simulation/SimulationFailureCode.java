package com.analog.circuit.simulation;

import com.analog.circuit.circuit.CircuitInputException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Stable reason categories; a failed ngspice run is never treated as verified evidence. */
public enum SimulationFailureCode {
    INPUT_REJECTED,
    TIMEOUT,
    CAPACITY_LIMIT,
    ENVIRONMENT_UNAVAILABLE,
    EXECUTION_FAILED,
    WORKER_FAILURE,
    WORKER_RECOVERY_EXPIRED;

    public static SimulationFailureCode from(Exception exception) {
        if (exception instanceof CircuitInputException) return INPUT_REJECTED;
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
