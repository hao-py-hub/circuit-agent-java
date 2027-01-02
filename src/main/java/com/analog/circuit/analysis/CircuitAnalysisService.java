package com.analog.circuit.analysis;

import com.analog.circuit.circuit.CircuitService;
import com.analog.circuit.simulation.SimulationTask;
import com.analog.circuit.simulation.SimulationTaskService;
import com.analog.circuit.simulation.SimulationEvidenceService;
import com.analog.circuit.wiki.WikiCitation;
import com.analog.circuit.wiki.WikiService;
import com.analog.circuit.wiki.WikiSource;
import com.analog.circuit.wiki.WikiSourceMapper;
import com.analog.circuit.wiki.WikiRcClaimService;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CircuitAnalysisService {
    private final SimulationTaskService tasks;
    private final SimulationEvidenceService evidence;
    private final CircuitService circuits;
    private final WikiService wiki;
    private final WikiSourceMapper sources;
    private final WikiRcClaimService governedClaims;

    public CircuitAnalysisService(SimulationTaskService tasks, SimulationEvidenceService evidence,
                                  CircuitService circuits,
                                  WikiService wiki, WikiSourceMapper sources,
                                  WikiRcClaimService governedClaims) {
        this.tasks = tasks;
        this.evidence = evidence;
        this.circuits = circuits;
        this.wiki = wiki;
        this.sources = sources;
        this.governedClaims = governedClaims;
    }

    public AnalysisResponse analyze(UUID taskId, double targetCutoffHz) {
        if (!Double.isFinite(targetCutoffHz) || targetCutoffHz <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Target cutoff must be positive");
        }
        SimulationTask task = tasks.get(taskId);
        if (!task.getStatus().equals("COMPLETED") || task.getCutoffHz() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Simulation evidence is not available");
        }
        evidence.get(taskId);
        var ir = circuits.importNetlist(task.getNetlist());
        if (!ir.ir().type().equals("RC_LOW_PASS")) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "This analysis supports RC low-pass circuits only");
        }
        double measured = task.getCutoffHz();
        double errorPercent = 100 * Math.abs(measured - targetCutoffHz) / targetCutoffHz;
        double resistance = ir.ir().components().stream().filter(c -> c.kind().equals("R"))
                .findFirst().orElseThrow().valueSi();
        double capacitance = ir.ir().components().stream().filter(c -> c.kind().equals("C"))
                .findFirst().orElseThrow().valueSi();
        List<WikiRcClaimService.ApplicableClaim> applicable = governedClaims
                .publishedApplicable(resistance, capacitance, measured);
        List<CitationEvidence> citations = applicable.isEmpty() ? publishedRcEvidence()
                : applicable.stream().map(this::governedEvidence).toList();
        return new AnalysisResponse(taskId, "RC_LOW_PASS", "SIMULATION_VERIFIED",
                ir.calculatedCutoffHz(), measured, targetCutoffHz, errorPercent,
                errorPercent <= 5, task.getRunId(), task.getEngineVersion(),
                task.getNetlistSha256(), task.getLogSha256(), task.getGainSha256(),
                applicable.isEmpty() ? "PAGE_TOPIC_ONLY" : "MATCHED_RC_VALUES",
                citations, citations.isEmpty()
                        ? "No published RC low-pass Wiki evidence is available; the numeric conclusion uses ngspice data."
                        : applicable.isEmpty()
                        ? "RC low-pass page is attached by topic; conditions have not been checked. Numeric conclusion uses ngspice data."
                        : "Published RC claim matches circuit R and C values; numeric conclusion uses ngspice data.");
    }

    private List<CitationEvidence> publishedRcEvidence() {
        WikiService.PageView page;
        try {
            page = wiki.getPublished("rc-low-pass");
        } catch (ResponseStatusException missing) {
            if (missing.getStatusCode().value() == 404) return List.of();
            throw missing;
        }
        return page.citations().stream().map(citation -> evidence(page, citation)).toList();
    }

    private CitationEvidence evidence(WikiService.PageView page, WikiCitation citation) {
        WikiSource source = sources.selectById(citation.getSourceId());
        if (source == null || !source.containsQuote(citation.getQuoteText())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Published Wiki evidence is unavailable");
        }
        return new CitationEvidence(page.page().getSlug(), page.version().getVersionNumber(),
                source.getId(), source.getTitle(), source.getSourceLocator(),
                source.getContentHash(), citation.getQuoteText());
    }

    private CitationEvidence governedEvidence(WikiRcClaimService.ApplicableClaim applicable) {
        var claim = applicable.claim();
        WikiSource source = sources.selectById(claim.getSourceId());
        if (source == null || !source.containsQuote(claim.getQuoteText())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Governed Wiki evidence is unavailable");
        }
        return new CitationEvidence("rc-low-pass-governed", applicable.pageVersion(),
                source.getId(), source.getTitle(), source.getSourceLocator(),
                source.getContentHash(), claim.getQuoteText());
    }

    public record CitationEvidence(String pageSlug, int pageVersion, UUID sourceId,
                                   String sourceTitle, String sourceLocator,
                                   String sourceHash, String quote) {}
    public record AnalysisResponse(UUID simulationTaskId, String circuitType, String verification,
                                   Double calculatedCutoffHz, double simulatedCutoffHz,
                                   double targetCutoffHz, double errorPercent, boolean withinFivePercent,
                                   String runId, String engineVersion, String netlistSha256,
                                   String logSha256, String gainSha256,
                                   String knowledgeApplicability,
                                   List<CitationEvidence> citations, String evidenceNote) {}
}
