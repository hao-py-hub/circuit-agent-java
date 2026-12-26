package com.analog.circuit.wiki;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;
import java.util.UUID;

@TableName("wiki_source")
public class WikiSource {
    @TableId(type = IdType.INPUT) private UUID id;
    private String title;
    private String sourceType;
    private String sourceLocator;
    private String content;
    private String contentHash;
    private Instant createdAt;
    protected WikiSource() {}
    public WikiSource(String title, String sourceType, String sourceLocator, String content, String hash) {
        id = UUID.randomUUID(); this.title = title; this.sourceType = sourceType;
        this.sourceLocator = sourceLocator; this.content = content; contentHash = hash; createdAt = Instant.now();
    }
    public UUID getId() { return id; }
    public String getTitle() { return title; }
    public String getSourceType() { return sourceType; }
    public String getSourceLocator() { return sourceLocator; }
    public String getContentHash() { return contentHash; }
    public Instant getCreatedAt() { return createdAt; }
    public boolean containsQuote(String quote) { return content.contains(quote); }
}
