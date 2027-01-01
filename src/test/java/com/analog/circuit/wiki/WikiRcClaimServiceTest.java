package com.analog.circuit.wiki;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class WikiRcClaimServiceTest {
    private final WikiRcClaimMapper claims = mock(WikiRcClaimMapper.class);
    private final WikiSourceMapper sources = mock(WikiSourceMapper.class);
    private final WikiPageMapper pages = mock(WikiPageMapper.class);
    private final WikiCitationMapper citations = mock(WikiCitationMapper.class);
    private final WikiPageVersionMapper versions = mock(WikiPageVersionMapper.class);
    private final WikiService wiki = mock(WikiService.class);
    private final WikiRcClaimService service = new WikiRcClaimService(
            claims, sources, pages, citations, versions, wiki);

    @Test
    void draftClaimIsNotApplicableUntilItsVersionIsPublished() {
        WikiPage page = new WikiPage("rc-low-pass-governed", "RC");
        WikiPageVersion publishedV1 = new WikiPageVersion(page.getId(), 1, "R=10000 ohm; C=1.59e-8 F; cutoff=1000 Hz");
        WikiPageVersion draftV2 = new WikiPageVersion(page.getId(), 2, publishedV1.getContent());
        UUID sourceId = UUID.randomUUID();
        String quote = publishedV1.getContent();
        WikiRcClaim claim = new WikiRcClaim(sourceId, 10000, 1.59e-8, 1000,
                quote, "ACCEPTED", null);
        claim.linkPage(draftV2.getId());
        when(claims.selectList(any())).thenReturn(List.of(claim));
        when(versions.selectById(draftV2.getId())).thenReturn(draftV2);
        when(wiki.getPublished("rc-low-pass-governed")).thenReturn(new WikiService.PageView(
                page, publishedV1, List.of(new WikiCitation(publishedV1.getId(), sourceId, quote))));

        assertEquals(0, service.publishedApplicable(10000, 1.59e-8, 1000).size());

        draftV2.publish();
        when(wiki.getPublished("rc-low-pass-governed")).thenReturn(new WikiService.PageView(
                page, draftV2, List.of(new WikiCitation(draftV2.getId(), sourceId, quote))));
        assertEquals(1, service.publishedApplicable(10000, 1.59e-8, 1000).size());
    }
}
