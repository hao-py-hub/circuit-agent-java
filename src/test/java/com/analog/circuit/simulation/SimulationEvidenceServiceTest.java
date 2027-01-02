package com.analog.circuit.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.analog.circuit.circuit.CircuitService;
import com.analog.circuit.circuit.NgspiceSandbox;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class SimulationEvidenceServiceTest {
    @TempDir Path root;

    @Test
    void returnsOnlyUntamperedCompletedEvidence() throws Exception {
        UUID taskId = UUID.randomUUID();
        String runId = UUID.randomUUID().toString();
        Path directory = Files.createDirectory(root.resolve(runId));
        Path netlist = Files.writeString(directory.resolve("circuit.cir"), "* RC\n.end\n");
        Path log = Files.writeString(directory.resolve("ngspice.log"), "ngspice-39 done\n");
        Path gain = Files.writeString(directory.resolve("gain.dat"), "10 1\n100 0.9\n1000 0.7\n");
        SimulationTask task = mock(SimulationTask.class);
        when(task.getStatus()).thenReturn("COMPLETED");
        when(task.getCutoffHz()).thenReturn(1000.0);
        when(task.getRunId()).thenReturn(runId);
        when(task.getNetlistSha256()).thenReturn(hash(netlist));
        when(task.getLogSha256()).thenReturn(hash(log));
        when(task.getGainSha256()).thenReturn(hash(gain));
        when(task.getSampleCount()).thenReturn(3);
        SimulationTaskService tasks = mock(SimulationTaskService.class);
        when(tasks.get(taskId)).thenReturn(task);
        var service = new SimulationEvidenceService(tasks,
                new NgspiceSandbox(new CircuitService(), root.toString(), "unused", 20, 128));

        var evidence = service.get(taskId);
        assertEquals(3, evidence.gainSamples().size());
        assertEquals("* RC\n.end\n", evidence.executedNetlist());

        Files.writeString(gain, "10 1\n100 0.9\n1000 0.6\n");
        var changed = assertThrows(ResponseStatusException.class, () -> service.get(taskId));
        assertEquals(HttpStatus.CONFLICT, changed.getStatusCode());
    }

    @Test
    void rejectsUnfinishedTask() {
        UUID taskId = UUID.randomUUID();
        SimulationTask task = mock(SimulationTask.class);
        when(task.getStatus()).thenReturn("RUNNING");
        SimulationTaskService tasks = mock(SimulationTaskService.class);
        when(tasks.get(taskId)).thenReturn(task);
        var service = new SimulationEvidenceService(tasks,
                new NgspiceSandbox(new CircuitService(), root.toString(), "unused", 20, 128));
        var error = assertThrows(ResponseStatusException.class, () -> service.get(taskId));
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
    }

    private String hash(Path file) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(Files.readString(file).getBytes(StandardCharsets.UTF_8)));
    }
}
