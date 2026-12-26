package com.analog.circuit.task;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import java.time.Instant;
import java.util.UUID;

@Entity
public class ValidationTask {
    @Id
    private UUID id;
    @Lob
    private String netlist;
    @Enumerated(EnumType.STRING)
    private TaskStatus status;
    private String result;
    private Instant createdAt;
    private Instant updatedAt;

    protected ValidationTask() {}

    public ValidationTask(String netlist) {
        this.id = UUID.randomUUID();
        this.netlist = netlist;
        this.status = TaskStatus.QUEUED;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    public void complete(String result) {
        this.status = TaskStatus.COMPLETED;
        this.result = result;
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getNetlist() { return netlist; }
    public TaskStatus getStatus() { return status; }
    public String getResult() { return result; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
