package com.analog.circuit.experiment;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;
import java.util.UUID;

@TableName("experiment_batch")
public class ExperimentBatch {
    @TableId(type = IdType.INPUT)
    private UUID id;
    private String baseNetlist;
    private String resistorName;
    private String capacitorName;
    private double targetCutoffHz;
    private int maxConcurrent;
    private Instant createdAt;
    private Instant completedAt;
    private Instant canceledAt;

    protected ExperimentBatch() {}
    public ExperimentBatch(String baseNetlist, String resistorName,
                           double targetCutoffHz, int maxConcurrent) {
        this(baseNetlist, resistorName, null, targetCutoffHz, maxConcurrent);
    }
    public ExperimentBatch(String baseNetlist, String resistorName, String capacitorName,
                           double targetCutoffHz, int maxConcurrent) {
        id = UUID.randomUUID();
        this.baseNetlist = baseNetlist;
        this.resistorName = resistorName;
        this.capacitorName = capacitorName;
        this.targetCutoffHz = targetCutoffHz;
        this.maxConcurrent = maxConcurrent;
        createdAt = Instant.now();
    }
    public void cancel() { if (canceledAt == null) canceledAt = Instant.now(); }
    public void complete() { if (completedAt == null) completedAt = Instant.now(); }
    public UUID getId() { return id; }
    public String getBaseNetlist() { return baseNetlist; }
    public String getResistorName() { return resistorName; }
    public String getCapacitorName() { return capacitorName; }
    public double getTargetCutoffHz() { return targetCutoffHz; }
    public int getMaxConcurrent() { return maxConcurrent; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getCompletedAt() { return completedAt; }
    public Instant getCanceledAt() { return canceledAt; }
}
