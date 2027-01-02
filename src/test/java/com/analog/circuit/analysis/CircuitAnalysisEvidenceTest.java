package com.analog.circuit.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.analog.circuit.circuit.CircuitService;
import com.analog.circuit.simulation.SimulationEvidenceService;
import com.analog.circuit.simulation.SimulationTask;
import com.analog.circuit.simulation.SimulationTaskService;
import com.analog.circuit.wiki.WikiRcClaimService;
import com.analog.circuit.wiki.WikiService;
import com.analog.circuit.wiki.WikiSourceMapper;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class CircuitAnalysisEvidenceTest {
    @Test
    void completedDatabaseStateDoesNotBypassMissingArtifacts() {
        UUID id = UUID.randomUUID();
        SimulationTask task = mock(SimulationTask.class);
        when(task.getStatus()).thenReturn("COMPLETED");
        when(task.getCutoffHz()).thenReturn(1000.0);
        SimulationTaskService tasks = mock(SimulationTaskService.class);
        when(tasks.get(id)).thenReturn(task);
        SimulationEvidenceService evidence = mock(SimulationEvidenceService.class);
        when(evidence.get(id)).thenThrow(new ResponseStatusException(HttpStatus.CONFLICT,
                "Simulation artifacts are missing or changed"));
        var analysis = new CircuitAnalysisService(tasks, evidence, new CircuitService(),
                mock(WikiService.class), mock(WikiSourceMapper.class), mock(WikiRcClaimService.class));
        var error = assertThrows(ResponseStatusException.class, () -> analysis.analyze(id, 1000));
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
    }
}
