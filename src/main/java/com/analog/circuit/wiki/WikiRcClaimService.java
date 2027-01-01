package com.analog.circuit.wiki;

import com.analog.circuit.circuit.CircuitInputException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class WikiRcClaimService {
    private static final String SLUG = "rc-low-pass-governed";
    private static final Pattern FACT = Pattern.compile(
            "(?i)R\\s*=\\s*([0-9.eE+-]+)\\s*ohm\\s*;\\s*C\\s*=\\s*([0-9.eE+-]+)\\s*F"
            + "\\s*;\\s*cutoff\\s*=\\s*([0-9.eE+-]+)\\s*Hz");
    private final WikiRcClaimMapper claims;
    private final WikiSourceMapper sources;
    private final WikiPageMapper pages;
    private final WikiCitationMapper citations;
    private final WikiPageVersionMapper versions;
    private final WikiService wiki;

    public WikiRcClaimService(WikiRcClaimMapper claims, WikiSourceMapper sources,
                              WikiPageMapper pages, WikiCitationMapper citations,
                              WikiPageVersionMapper versions, WikiService wiki) {
        this.claims = claims;
        this.sources = sources;
        this.pages = pages;
        this.citations = citations;
        this.versions = versions;
        this.wiki = wiki;
    }

    @Transactional
    public WikiRcClaim importClaim(UUID sourceId, String quote, double resistanceOhm,
                                   double capacitanceFarad, double cutoffHz) {
        if (sourceId == null || quote == null || quote.isBlank() || quote.length() > 4000
                || !Double.isFinite(resistanceOhm) || resistanceOhm <= 0
                || !Double.isFinite(capacitanceFarad) || capacitanceFarad <= 0
                || !Double.isFinite(cutoffHz) || cutoffHz <= 0) {
            throw new CircuitInputException("Provide a source quote and positive finite RC values");
        }
        WikiSource source = sources.selectById(sourceId);
        if (source == null || !source.containsQuote(quote)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Quote must exactly appear in the registered source");
        }
        Matcher fact = FACT.matcher(quote);
        try {
            if (!fact.find() || !close(Double.parseDouble(fact.group(1)), resistanceOhm)
                    || !close(Double.parseDouble(fact.group(2)), capacitanceFarad)
                    || !close(Double.parseDouble(fact.group(3)), cutoffHz)) {
                throw new CircuitInputException("Quote must explicitly contain matching R, C and cutoff values in SI units");
            }
        } catch (NumberFormatException exception) {
            throw new CircuitInputException("Quote contains invalid numeric evidence");
        }
        // Lock the affected topic page so claim classification and draft creation are serialized.
        WikiPage page = pages.selectBySlugForUpdate(SLUG);
        List<WikiRcClaim> sameCondition = claims.selectList(new LambdaQueryWrapper<WikiRcClaim>()
                .eq(WikiRcClaim::getResistanceOhm, resistanceOhm)
                .eq(WikiRcClaim::getCapacitanceFarad, capacitanceFarad)
                .orderByAsc(WikiRcClaim::getCreatedAt));
        WikiRcClaim accepted = sameCondition.stream().filter(c -> c.getStatus().equals("ACCEPTED"))
                .findFirst().orElse(null);
        if (accepted != null && accepted.getSourceId().equals(sourceId)
                && accepted.getQuoteText().equals(quote) && close(accepted.getCutoffHz(), cutoffHz)) {
            return accepted;
        }
        String status = accepted == null ? "ACCEPTED"
                : close(accepted.getCutoffHz(), cutoffHz) ? "DUPLICATE" : "CONFLICT";
        WikiRcClaim claim = new WikiRcClaim(sourceId, resistanceOhm, capacitanceFarad,
                cutoffHz, quote, status, accepted == null ? null : accepted.getId());
        if (status.equals("ACCEPTED")) {
            String statement = "RC low-pass cutoff claim: R=" + resistanceOhm + " ohm, C="
                    + capacitanceFarad + " F, cutoff=" + cutoffHz + " Hz.\n" + quote;
            WikiPageVersion version;
            if (page == null) {
                version = wiki.createPage(SLUG, "RC low-pass governed claims", statement,
                        List.of(new WikiService.CitationInput(sourceId, quote)));
            } else {
                WikiPageVersion latest = wiki.history(SLUG).getFirst();
                List<WikiService.CitationInput> evidence = new ArrayList<>(citations
                        .selectByVersion(latest.getId()).stream()
                        .map(c -> new WikiService.CitationInput(c.getSourceId(), c.getQuoteText())).toList());
                evidence.add(new WikiService.CitationInput(sourceId, quote));
                if (evidence.size() > 20) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Wiki page citation limit reached; review before importing more claims");
                }
                version = wiki.createDraft(SLUG, latest.getContent() + "\n\n" + statement, evidence);
            }
            claim.linkPage(version.getId());
        }
        claims.insert(claim);
        return claim;
    }

    public List<WikiRcClaim> list() {
        return claims.selectList(new LambdaQueryWrapper<WikiRcClaim>()
                .orderByAsc(WikiRcClaim::getCreatedAt));
    }

    public List<ApplicableClaim> publishedApplicable(double resistanceOhm, double capacitanceFarad,
                                                      double measuredCutoffHz) {
        WikiService.PageView published;
        try {
            published = wiki.getPublished(SLUG);
        } catch (ResponseStatusException exception) {
            if (exception.getStatusCode().value() == 404) return List.of();
            throw exception;
        }
        return claims.selectList(new LambdaQueryWrapper<WikiRcClaim>()
                        .eq(WikiRcClaim::getStatus, "ACCEPTED")
                        .eq(WikiRcClaim::getResistanceOhm, resistanceOhm)
                        .eq(WikiRcClaim::getCapacitanceFarad, capacitanceFarad))
                .stream().filter(claim -> wasPublishedInCurrentHistory(claim, published)
                        && Math.abs(claim.getCutoffHz() - measuredCutoffHz)
                        / measuredCutoffHz <= 0.05
                        && published.version().getContent().contains(claim.getQuoteText())
                        && published.citations().stream().anyMatch(c -> c.getSourceId().equals(claim.getSourceId())
                                && c.getQuoteText().equals(claim.getQuoteText())))
                .map(claim -> new ApplicableClaim(claim, published.version().getVersionNumber()))
                .toList();
    }

    private boolean wasPublishedInCurrentHistory(WikiRcClaim claim, WikiService.PageView published) {
        if (claim.getPageVersionId() == null) return false;
        WikiPageVersion introduced = versions.selectById(claim.getPageVersionId());
        return introduced != null && introduced.getPageId().equals(published.page().getId())
                && introduced.getVersionNumber() <= published.version().getVersionNumber();
    }

    public record ApplicableClaim(WikiRcClaim claim, int pageVersion) {}

    private boolean close(double first, double second) {
        return Math.abs(first - second) <= Math.max(Math.abs(first), Math.abs(second)) * 1e-6;
    }
}
