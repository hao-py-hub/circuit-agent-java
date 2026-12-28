package com.analog.circuit.analysis;

import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/simulation-tasks")
public class CircuitAnalysisController {
    private final CircuitAnalysisService analysis;

    public CircuitAnalysisController(CircuitAnalysisService analysis) {
        this.analysis = analysis;
    }

    @GetMapping("/{id}/analysis")
    public CircuitAnalysisService.AnalysisResponse analyze(@PathVariable UUID id,
            @RequestParam double targetCutoffHz) {
        return analysis.analyze(id, targetCutoffHz);
    }
}
