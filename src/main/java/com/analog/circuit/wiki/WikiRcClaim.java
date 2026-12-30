package com.analog.circuit.wiki;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;
import java.util.UUID;

@TableName("wiki_rc_claim")
public class WikiRcClaim {
    @TableId(type = IdType.INPUT)
    private UUID id;
    private UUID sourceId;
    private UUID pageVersionId;
    private double resistanceOhm;
    private double capacitanceFarad;
    private double cutoffHz;
    private String quoteText;
    private String status;
    private UUID relatedClaimId;
    private Instant createdAt;

    protected WikiRcClaim() {}
    public WikiRcClaim(UUID sourceId, double resistanceOhm, double capacitanceFarad,
                       double cutoffHz, String quoteText, String status, UUID relatedClaimId) {
        id = UUID.randomUUID();
        this.sourceId = sourceId;
        this.resistanceOhm = resistanceOhm;
        this.capacitanceFarad = capacitanceFarad;
        this.cutoffHz = cutoffHz;
        this.quoteText = quoteText;
        this.status = status;
        this.relatedClaimId = relatedClaimId;
        createdAt = Instant.now();
    }
    public void linkPage(UUID versionId) { pageVersionId = versionId; }
    public UUID getId() { return id; }
    public UUID getSourceId() { return sourceId; }
    public UUID getPageVersionId() { return pageVersionId; }
    public double getResistanceOhm() { return resistanceOhm; }
    public double getCapacitanceFarad() { return capacitanceFarad; }
    public double getCutoffHz() { return cutoffHz; }
    public String getQuoteText() { return quoteText; }
    public String getStatus() { return status; }
    public UUID getRelatedClaimId() { return relatedClaimId; }
    public Instant getCreatedAt() { return createdAt; }
}
