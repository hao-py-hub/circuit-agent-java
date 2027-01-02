package com.analog.circuit.circuit;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Docker confirmed an OOM kill for this run; no simulation evidence is valid. */
public class SandboxResourceLimitException extends ResponseStatusException {
    public SandboxResourceLimitException(String runId) {
        super(HttpStatus.INSUFFICIENT_STORAGE, "ngspice container exceeded its memory limit; runId=" + runId);
    }
}
