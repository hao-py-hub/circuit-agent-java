package com.analog.circuit.task;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;
import java.util.UUID;

@TableName("validation_task")
public class ValidationTask {
    @TableId(type = IdType.INPUT)
    private UUID id;
    private String netlist;
    private String idempotencyKey;
    private String requestHash;
    private TaskStatus status;
    private String result;
    private Instant createdAt;
    private Instant updatedAt;

    protected ValidationTask() {}

    public ValidationTask(String netlist, String idempotencyKey, String requestHash) {
        this.id = UUID.randomUUID();
        this.netlist = netlist;
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        this.status = TaskStatus.QUEUED;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    public void start() {
        if (status == TaskStatus.QUEUED) {
            status = TaskStatus.RUNNING;
            updatedAt = Instant.now();
        }
    }

    public void finish(TaskStatus status, String result) {
        if (this.status != TaskStatus.RUNNING) return;
        this.status = status;
        this.result = result;
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getNetlist() { return netlist; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getRequestHash() { return requestHash; }
    public TaskStatus getStatus() { return status; }
    public String getResult() { return result; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
