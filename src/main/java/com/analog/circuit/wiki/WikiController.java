package com.analog.circuit.wiki;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1/wiki")
public class WikiController {
    private final WikiService wiki;

    public WikiController(WikiService wiki) { this.wiki = wiki; }

    @PostMapping("/sources")
    @ResponseStatus(HttpStatus.CREATED)
    public SourceResponse registerSource(@Valid @RequestBody RegisterSourceRequest request) {
        return SourceResponse.from(wiki.registerSource(request.title(), request.type(), request.locator(), request.content()));
    }

    @PostMapping("/pages")
    @ResponseStatus(HttpStatus.CREATED)
    public VersionResponse createPage(@Valid @RequestBody CreatePageRequest request) {
        return VersionResponse.from(wiki.createPage(request.slug(), request.title(), request.content(), toInputs(request.citations())));
    }

    @PostMapping("/pages/{slug}/drafts")
    @ResponseStatus(HttpStatus.CREATED)
    public VersionResponse createDraft(@PathVariable String slug, @Valid @RequestBody DraftRequest request) {
        return VersionResponse.from(wiki.createDraft(slug, request.content(), toInputs(request.citations())));
    }

    @PostMapping("/pages/{slug}/publish")
    public VersionResponse publish(@PathVariable String slug) {
        return VersionResponse.from(wiki.publish(slug));
    }

    @GetMapping("/pages/{slug}")
    public PublishedPageResponse getPublished(@PathVariable String slug) {
        WikiService.PageView view = wiki.getPublished(slug);
        return new PublishedPageResponse(view.page().getSlug(), view.page().getTitle(), view.version().getVersionNumber(),
                view.version().getContent(), view.citations().stream().map(CitationResponse::from).toList());
    }

    @GetMapping("/pages/{slug}/versions")
    public List<VersionResponse> history(@PathVariable String slug) {
        return wiki.history(slug).stream().map(VersionResponse::from).toList();
    }

    public record RegisterSourceRequest(@NotBlank @Size(max = 200) String title,
                                        @NotBlank @Size(max = 40) String type,
                                        @Size(max = 500) String locator,
                                        @NotBlank @Size(max = 1_000_000) String content) {}
    public record CreatePageRequest(@NotBlank @Pattern(regexp = "[a-z0-9]+(?:-[a-z0-9]+)*") @Size(max = 160) String slug,
                                    @NotBlank @Size(max = 200) String title,
                                    @NotBlank @Size(max = 100_000) String content,
                                    @Size(max = 20) List<@Valid CitationRequest> citations) {}
    public record DraftRequest(@NotBlank @Size(max = 100_000) String content,
                               @Size(max = 20) List<@Valid CitationRequest> citations) {}
    private List<WikiService.CitationInput> toInputs(List<CitationRequest> requests) {
        return requests == null ? List.of() : requests.stream().map(CitationRequest::toInput).toList();
    }
    public record CitationRequest(@NotNull UUID sourceId, @NotBlank @Size(max = 4_000) String quote) {
        WikiService.CitationInput toInput() { return new WikiService.CitationInput(sourceId, quote); }
    }
    public record SourceResponse(UUID id, String title, String type, String locator, String contentHash, Instant createdAt) {
        static SourceResponse from(WikiSource source) {
            return new SourceResponse(source.getId(), source.getTitle(), source.getSourceType(), source.getSourceLocator(),
                    source.getContentHash(), source.getCreatedAt());
        }
    }
    public record VersionResponse(UUID id, int version, String status, String content, Instant createdAt, Instant publishedAt) {
        static VersionResponse from(WikiPageVersion version) {
            return new VersionResponse(version.getId(), version.getVersionNumber(), version.getStatus(),
                    version.getContent(), version.getCreatedAt(), version.getPublishedAt());
        }
    }
    public record CitationResponse(UUID sourceId, String quote, Instant createdAt) {
        static CitationResponse from(WikiCitation citation) {
            return new CitationResponse(citation.getSourceId(), citation.getQuoteText(), citation.getCreatedAt());
        }
    }
    public record PublishedPageResponse(String slug, String title, int version, String content,
                                        List<CitationResponse> citations) {}
}
