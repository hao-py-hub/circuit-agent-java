package com.analog.circuit.wiki;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;
import java.util.UUID;

@TableName("wiki_page")
public class WikiPage {
    @TableId(type = IdType.INPUT) private UUID id;
    private String slug;
    private String title;
    private int latestVersion;
    private Integer publishedVersion;
    private Instant createdAt;
    private Instant updatedAt;
    protected WikiPage() {}
    public WikiPage(String slug, String title) {
        id = UUID.randomUUID(); this.slug = slug; this.title = title; createdAt = Instant.now(); updatedAt = createdAt;
    }
    public int nextVersion() { updatedAt = Instant.now(); return ++latestVersion; }
    public void publishLatest() { publishedVersion = latestVersion; updatedAt = Instant.now(); }
    public UUID getId() { return id; }
    public String getSlug() { return slug; }
    public String getTitle() { return title; }
    public int getLatestVersion() { return latestVersion; }
    public Integer getPublishedVersion() { return publishedVersion; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
