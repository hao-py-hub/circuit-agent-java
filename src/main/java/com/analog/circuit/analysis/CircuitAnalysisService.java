package com.analog.circuit.analysis;

import com.analog.circuit.circuit.CircuitService;
import com.analog.circuit.simulation.SimulationTask;
import com.analog.circuit.simulation.SimulationTaskService;
import com.analog.circuit.wiki.WikiCitation;
import com.analog.circuit.wiki.WikiService;
import com.analog.circuit.wiki.WikiSource;
import com.analog.circuit.wiki.WikiSourceMapper;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CircuitAnalysisService {
    private final SimulationTaskService tasks;
    private final CircuitService circuits;
    private final WikiService wiki;
    private final WikiSourceMapper sources;

    public CircuitAnalysisService(SimulationTaskService tasks, CircuitService circuits,
                                  WikiService wiki, WikiSourceMapper sources) {
        this.tasks = tasks;
        this.circuits = circuits;
        this.wiki = wiki;
        this.sources = sources;
    }

    public AnalysisResponse analyze(UUID taskId, double targetCutoffHz) {
        if (!Double.isFinite(targetCutoffHz) || targetCutoffHz <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Target cutoff must be positive");
        }
        SimulationTask task = tasks.get(taskId);
        if (!task.getStatus().equals("COMPLETED") || task.getCutoffHz() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Simulation evidence is not available");
        }
        var ir = circuits.importNetlist(task.getNetlist());
        if (!ir.ir().type().equals("RC_LOW_PASS")) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "This analysis supports RC low-pass circuits only");
        }
        double measured = task.getCutoffHz();
        double errorPercent = 100 * Math.abs(measured - targetCutoffHz) / targetCutoffHz;
        List<CitationEvidence> citations = publishedRcEvidence();
        return new AnalysisResponse(taskId, "RC_LOW_PASS", "SIMULATION_VERIFIED",
                ir.calculatedCutoffHz(), measured, targetCutoffHz, errorPercent,
                errorPercent <= 5, task.getRunId(), task.getEngineVersion(),
                task.getNetlistSha256(), task.getLogSha256(), task.getGainSha256(),
                "PAGE_TOPIC_ONLY",
                citations, citations.isEmpty()
                        ? "No published RC low-pass Wiki evidence is available; the numeric conclusion uses ngspice data."
                        : "RC low-pass page and source evidence are attached. Applicability conditions have not been checked; the numeric conclusion uses ngspice data.");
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
