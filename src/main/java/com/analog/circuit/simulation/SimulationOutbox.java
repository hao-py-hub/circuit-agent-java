package com.analog.circuit.simulation;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;
import java.util.UUID;

@TableName("simulation_outbox")
public class SimulationOutbox {
    @TableId(type = IdType.INPUT)
    private UUID id;
    private UUID taskId;
    private Instant publishedAt;
    private Instant createdAt;

    protected SimulationOutbox() {}
    public SimulationOutbox(UUID taskId) {
        id = UUID.randomUUID();
        this.taskId = taskId;
        createdAt = Instant.now();
    }
    public UUID getId() { return id; }
    public UUID getTaskId() { return taskId; }
    public Instant getPublishedAt() { return publishedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public void markPublished() { publishedAt = Instant.now(); }
}
