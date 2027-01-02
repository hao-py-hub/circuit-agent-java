package com.analog.circuit.experiment;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;
import java.util.UUID;

@TableName("experiment_item")
public class ExperimentItem {
    @TableId(type = IdType.INPUT)
    private UUID id;
    private UUID batchId;
    private int ordinalNumber;
    private double resistanceOhm;
    private Double capacitanceFarad;
    private String netlist;
    private UUID taskId;
    private Instant createdAt;

    protected ExperimentItem() {}
    public ExperimentItem(UUID batchId, int ordinalNumber, double resistanceOhm, String netlist) {
        this(batchId, ordinalNumber, resistanceOhm, null, netlist);
    }
    public ExperimentItem(UUID batchId, int ordinalNumber, double resistanceOhm,
                          Double capacitanceFarad, String netlist) {
        id = UUID.randomUUID();
        this.batchId = batchId;
        this.ordinalNumber = ordinalNumber;
        this.resistanceOhm = resistanceOhm;
        this.capacitanceFarad = capacitanceFarad;
        this.netlist = netlist;
        createdAt = Instant.now();
    }
    public void attach(UUID taskId) { this.taskId = taskId; }
    public UUID getId() { return id; }
    public UUID getBatchId() { return batchId; }
    public int getOrdinalNumber() { return ordinalNumber; }
    public double getResistanceOhm() { return resistanceOhm; }
    public Double getCapacitanceFarad() { return capacitanceFarad; }
    public String getNetlist() { return netlist; }
    public UUID getTaskId() { return taskId; }
    public Instant getCreatedAt() { return createdAt; }
}
