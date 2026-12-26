package com.analog.circuit.wiki;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;
import java.util.UUID;

@TableName("wiki_page_version")
public class WikiPageVersion {
    @TableId(type = IdType.INPUT) private UUID id;
    private UUID pageId;
    private int versionNumber;
    private String content;
    private String status;
    private String modelName;
    private String promptVersion;
    private Instant createdAt;
    private Instant publishedAt;
    protected WikiPageVersion() {}
    public WikiPageVersion(UUID pageId, int versionNumber, String content) {
        id = UUID.randomUUID(); this.pageId = pageId; this.versionNumber = versionNumber;
        this.content = content; status = "DRAFT"; modelName = "manual"; promptVersion = "none"; createdAt = Instant.now();
    }
    public void publish() { status = "PUBLISHED"; publishedAt = Instant.now(); }
    public UUID getId() { return id; }
    public UUID getPageId() { return pageId; }
    public int getVersionNumber() { return versionNumber; }
    public String getContent() { return content; }
    public String getStatus() { return status; }
    public String getModelName() { return modelName; }
    public String getPromptVersion() { return promptVersion; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getPublishedAt() { return publishedAt; }
}
