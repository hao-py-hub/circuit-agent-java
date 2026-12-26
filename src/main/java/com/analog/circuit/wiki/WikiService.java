package com.analog.circuit.wiki;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class WikiService {
    private final WikiSourceMapper sources;
    private final WikiPageMapper pages;
    private final WikiPageVersionMapper versions;
    private final WikiCitationMapper citations;

    public WikiService(WikiSourceMapper sources, WikiPageMapper pages,
                       WikiPageVersionMapper versions, WikiCitationMapper citations) {
        this.sources = sources;
        this.pages = pages;
        this.versions = versions;
        this.citations = citations;
    }

    @Transactional
    public WikiSource registerSource(String title, String type, String locator, String content) {
        WikiSource source = new WikiSource(title, type, locator, content, hash(content));
        sources.insert(source);
        return source;
    }

    @Transactional
    public WikiPageVersion createPage(String slug, String title, String content, List<CitationInput> evidence) {
        if (findPage(slug) != null) throw new ResponseStatusException(HttpStatus.CONFLICT, "Wiki slug already exists");
        WikiPage page = new WikiPage(slug, title);
        pages.insert(page);
        return addVersion(page, content, evidence);
    }

    @Transactional
    public WikiPageVersion createDraft(String slug, String content, List<CitationInput> evidence) {
        WikiPage page = pages.selectBySlugForUpdate(slug);
        if (page == null) throw notFound(slug);
        return addVersion(page, content, evidence);
    }

    private WikiPageVersion addVersion(WikiPage page, String content, List<CitationInput> evidence) {
        validateEvidence(content, evidence);
        int number = page.nextVersion();
        WikiPageVersion version = new WikiPageVersion(page.getId(), number, content);
        versions.insert(version);
        for (CitationInput citation : evidence) {
            citations.insert(new WikiCitation(version.getId(), citation.sourceId(), citation.quote()));
        }
        pages.updateById(page);
        return version;
    }

    @Transactional
    public WikiPageVersion publish(String slug) {
        WikiPage page = pages.selectBySlugForUpdate(slug);
        if (page == null) throw notFound(slug);
        WikiPageVersion version = versions.selectVersion(page.getId(), page.getLatestVersion());
        if (version == null) throw new ResponseStatusException(HttpStatus.CONFLICT, "No draft exists");
        if ("PUBLISHED".equals(version.getStatus())) return version;
        if (citations.selectByVersion(version.getId()).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "A Wiki page needs at least one citation");
        }
        version.publish();
        page.publishLatest();
        versions.updateById(version);
        pages.updateById(page);
        return version;
    }

    public PageView getPublished(String slug) {
        WikiPage page = findPage(slug);
        if (page == null || page.getPublishedVersion() == null) throw notFound(slug);
        WikiPageVersion version = versions.selectVersion(page.getId(), page.getPublishedVersion());
        return new PageView(page, version, citations.selectByVersion(version.getId()));
    }

    public List<WikiPageVersion> history(String slug) {
        WikiPage page = findPage(slug);
        if (page == null) throw notFound(slug);
        return versions.selectList(new LambdaQueryWrapper<WikiPageVersion>()
                .eq(WikiPageVersion::getPageId, page.getId())
                .orderByDesc(WikiPageVersion::getVersionNumber));
    }

    private void validateEvidence(String content, List<CitationInput> evidence) {
        if (evidence == null || evidence.size() > 20) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide between 0 and 20 citations");
        }
        for (CitationInput citation : evidence) {
            if (citation.quote() == null || citation.quote().isBlank() || citation.quote().length() > 4_000
                    || !content.contains(citation.quote())) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "Each citation quote must appear in the Wiki page text");
            }
            WikiSource source = sources.selectById(citation.sourceId());
            if (source == null || !source.containsQuote(citation.quote())) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "Citation quote must exactly match its registered source");
            }
        }
    }

    private WikiPage findPage(String slug) {
        return pages.selectOne(new LambdaQueryWrapper<WikiPage>().eq(WikiPage::getSlug, slug));
    }

    private ResponseStatusException notFound(String slug) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Wiki page not found: " + slug);
    }

    private String hash(String content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(content.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    public record CitationInput(UUID sourceId, String quote) {}
    public record PageView(WikiPage page, WikiPageVersion version, List<WikiCitation> citations) {}
}
