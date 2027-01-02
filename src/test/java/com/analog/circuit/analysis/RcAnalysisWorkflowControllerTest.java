package com.analog.circuit.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.analog.circuit.circuit.CircuitService;
import com.analog.circuit.simulation.SimulationTask;
import com.analog.circuit.simulation.SimulationTaskService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;

class RcAnalysisWorkflowControllerTest {
    private final CircuitService circuits = new CircuitService();
    private final SimulationTaskService tasks = mock(SimulationTaskService.class);
    private final CircuitAnalysisService analysis = mock(CircuitAnalysisService.class);
    private final RcAnalysisWorkflowController controller =
            new RcAnalysisWorkflowController(circuits, tasks, analysis);

    @Test
    void submitsSupportedDescriptionThroughCircuitNormalization() {
        var request = new MockHttpServletRequest("POST", "/api/v1/rc-analysis");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        try {
            SimulationTask task = mock(SimulationTask.class);
            UUID id = UUID.randomUUID();
            when(task.getId()).thenReturn(id);
            when(task.getStatus()).thenReturn("QUEUED");
            when(tasks.create(anyString(), anyString())).thenReturn(task);
            var result = controller.submit("analysis-1", new RcAnalysisWorkflowController.Request(
                    null, "Design RC low pass, resistance 10kohm, cutoff 1kHz",
                    "Does the cutoff meet my target?", 1000));
            assertEquals(HttpStatus.ACCEPTED, result.getStatusCode());
            assertEquals(id, result.getBody().taskId());
            verify(tasks).create(org.mockito.ArgumentMatchers.contains(".ac dec"),
                    org.mockito.ArgumentMatchers.eq("analysis-1"));
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    @Test
    void rejectsUnsupportedQuestionBeforeCreatingTask() {
        var exception = assertThrows(ResponseStatusException.class,
                () -> controller.submit("analysis-2", new RcAnalysisWorkflowController.Request(
                        "* RC\nV1 IN 0 AC 1\nR1 IN OUT 10k\nC1 OUT 0 15.9n\n.ac dec 100 10 100k\n.end",
                        null, "What is the transistor bias?", 1000)));
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, exception.getStatusCode());
        verify(tasks, never()).create(anyString(), anyString());
    }

    @Test
    void pendingTaskHasNoVerifiedAnalysis() {
        UUID id = UUID.randomUUID();
        SimulationTask task = mock(SimulationTask.class);
        when(task.getId()).thenReturn(id);
        when(task.getStatus()).thenReturn("RUNNING");
        when(tasks.get(id)).thenReturn(task);
        var result = controller.get(id, 1000);
        assertNull(result.analysis());
        assertEquals("RUNNING", result.status());
    }
}
