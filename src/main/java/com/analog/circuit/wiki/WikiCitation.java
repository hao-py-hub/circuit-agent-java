package com.analog.circuit.wiki;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;
import java.util.UUID;

@TableName("wiki_citation")
public class WikiCitation {
    @TableId(type = IdType.INPUT) private UUID id;
    private UUID pageVersionId;
    private UUID sourceId;
    private String quoteText;
    private Instant createdAt;
    protected WikiCitation() {}
    public WikiCitation(UUID pageVersionId, UUID sourceId, String quoteText) {
        id = UUID.randomUUID(); this.pageVersionId = pageVersionId; this.sourceId = sourceId;
        this.quoteText = quoteText; createdAt = Instant.now();
    }
    public UUID getId() { return id; }
    public UUID getPageVersionId() { return pageVersionId; }
    public UUID getSourceId() { return sourceId; }
    public String getQuoteText() { return quoteText; }
    public Instant getCreatedAt() { return createdAt; }
}
