package com.analog.circuit.task;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/validation-tasks")
public class ValidationTaskController {
    private final ValidationTaskService tasks;

    public ValidationTaskController(ValidationTaskService tasks) {
        this.tasks = tasks;
    }

    @PostMapping
    public ResponseEntity<TaskResponse> create(@RequestHeader("Idempotency-Key") @NotBlank @Size(max = 128)
                                               String idempotencyKey,
                                               @Valid @RequestBody CreateTaskRequest request) {
        ValidationTask task = tasks.create(request.netlist(), idempotencyKey);
        return ResponseEntity.accepted()
                .location(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(task.getId()).toUri())
                .body(TaskResponse.from(task));
    }

    @GetMapping("/{id}")
    public TaskResponse get(@PathVariable UUID id) {
        return TaskResponse.from(tasks.get(id));
    }

    public record CreateTaskRequest(@NotBlank @Size(max = 100_000) String netlist) {}

    public record TaskResponse(UUID id, TaskStatus status, String result, Instant createdAt, Instant updatedAt) {
        static TaskResponse from(ValidationTask task) {
            return new TaskResponse(task.getId(), task.getStatus(), task.getResult(), task.getCreatedAt(), task.getUpdatedAt());
        }
    }
}
