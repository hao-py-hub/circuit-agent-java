package com.analog.circuit.simulation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/simulation-tasks")
public class SimulationTaskController {
    private final SimulationTaskService tasks;
    private final SimulationEvidenceService evidence;

    public SimulationTaskController(SimulationTaskService tasks, SimulationEvidenceService evidence) {
        this.tasks = tasks;
        this.evidence = evidence;
    }

    @PostMapping
    public ResponseEntity<TaskResponse> create(@RequestHeader("Idempotency-Key") @NotBlank @Size(max = 128)
                                               String key, @Valid @RequestBody CreateRequest request) {
        SimulationTask task = tasks.create(request.netlist(), key);
        return ResponseEntity.accepted()
                .location(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                        .buildAndExpand(task.getId()).toUri())
                .body(TaskResponse.from(task));
    }

    @GetMapping("/{id}")
    public TaskResponse get(@PathVariable UUID id) { return TaskResponse.from(tasks.get(id)); }

    @GetMapping("/{id}/evidence")
    public com.analog.circuit.circuit.NgspiceSandbox.Evidence evidence(@PathVariable UUID id) {
        return evidence.get(id);
    }

    public record CreateRequest(@NotBlank @Size(max = 100_000) String netlist) {}
    public record TaskResponse(UUID id, String status, String runId, String engineVersion,
                               Integer sampleCount, Double cutoffHz, String netlistSha256,
                               String logSha256, String gainSha256, String errorMessage, String failureCode,
                               Instant createdAt, Instant startedAt, Instant completedAt) {
        static TaskResponse from(SimulationTask task) {
            return new TaskResponse(task.getId(), task.getStatus(), task.getRunId(),
                    task.getEngineVersion(), task.getSampleCount(), task.getCutoffHz(),
                    task.getNetlistSha256(), task.getLogSha256(), task.getGainSha256(),
                    task.getErrorMessage(), task.getFailureCode(), task.getCreatedAt(), task.getStartedAt(),
                    task.getCompletedAt());
        }
    }
}
