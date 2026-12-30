package com.analog.circuit.simulation;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;
import java.util.UUID;

@TableName("simulation_request")
public class SimulationRequest {
    @TableId(type = IdType.INPUT)
    private UUID id;
    private String idempotencyKey;
    private String requestHash;
    private UUID taskId;
    private Instant createdAt;

    protected SimulationRequest() {}

    public SimulationRequest(String key, String requestHash, UUID taskId) {
        id = UUID.randomUUID();
        idempotencyKey = key;
        this.requestHash = requestHash;
        this.taskId = taskId;
        createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getRequestHash() { return requestHash; }
    public UUID getTaskId() { return taskId; }
    public Instant getCreatedAt() { return createdAt; }
}
