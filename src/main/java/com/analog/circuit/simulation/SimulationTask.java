package com.analog.circuit.simulation;

import com.analog.circuit.circuit.NgspiceSandbox;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;
import java.util.UUID;

@TableName("simulation_task")
public class SimulationTask {
    @TableId(type = IdType.INPUT)
    private UUID id;
    private String idempotencyKey;
    private String requestHash;
    private String fingerprint;
    private String netlist;
    private String status;
    private String runId;
    private String engineVersion;
    private Integer sampleCount;
    private Double cutoffHz;
    private String netlistSha256;
    private String logSha256;
    private String gainSha256;
    private String errorMessage;
    private String failureCode;
    private Instant startedAt;
    private Instant completedAt;
    private Instant createdAt;
    private Instant updatedAt;

    protected SimulationTask() {}

    public SimulationTask(String key, String hash, String netlist, String fingerprint) {
        id = UUID.randomUUID();
        idempotencyKey = key;
        requestHash = hash;
        this.fingerprint = fingerprint;
        this.netlist = netlist;
        status = "QUEUED";
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    public void start() {
        status = "RUNNING";
        startedAt = Instant.now();
        updatedAt = startedAt;
    }

    public void complete(NgspiceSandbox.SimulationResult result) {
        status = "COMPLETED";
        runId = result.runId();
        engineVersion = result.engineVersion();
        sampleCount = result.sampleCount();
        cutoffHz = result.simulatedCutoffHz();
        netlistSha256 = result.netlistSha256();
        logSha256 = result.logSha256();
        gainSha256 = result.gainSha256();
        completedAt = Instant.now();
        updatedAt = completedAt;
    }

    public void fail(SimulationFailureCode code, String error) {
        status = "FAILED";
        fingerprint = null;
        failureCode = code.name();
        errorMessage = error.length() > 500 ? error.substring(0, 500) : error;
        completedAt = Instant.now();
        updatedAt = completedAt;
    }

    public UUID getId() { return id; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getRequestHash() { return requestHash; }
    public String getFingerprint() { return fingerprint; }
    public String getNetlist() { return netlist; }
    public String getStatus() { return status; }
    public String getRunId() { return runId; }
    public String getEngineVersion() { return engineVersion; }
    public Integer getSampleCount() { return sampleCount; }
    public Double getCutoffHz() { return cutoffHz; }
    public String getNetlistSha256() { return netlistSha256; }
    public String getLogSha256() { return logSha256; }
    public String getGainSha256() { return gainSha256; }
    public String getErrorMessage() { return errorMessage; }
    public String getFailureCode() { return failureCode; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
