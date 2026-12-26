package com.analog.circuit.task;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/validation-tasks")
public class ValidationTaskController {
    private final ValidationTaskService tasks;

    public ValidationTaskController(ValidationTaskService tasks) {
        this.tasks = tasks;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public TaskResponse create(@Valid @RequestBody CreateTaskRequest request) {
        return TaskResponse.from(tasks.create(request.netlist()));
    }

    @GetMapping("/{id}")
    public TaskResponse get(@PathVariable UUID id) {
        return TaskResponse.from(tasks.get(id));
    }

    public record CreateTaskRequest(@NotBlank String netlist) {}

    public record TaskResponse(UUID id, TaskStatus status, String result, Instant createdAt, Instant updatedAt) {
        static TaskResponse from(ValidationTask task) {
            return new TaskResponse(task.getId(), task.getStatus(), task.getResult(), task.getCreatedAt(), task.getUpdatedAt());
        }
    }
}
