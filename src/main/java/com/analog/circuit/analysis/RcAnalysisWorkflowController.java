package com.analog.circuit.analysis;

import com.analog.circuit.circuit.CircuitService;
import com.analog.circuit.simulation.SimulationTask;
import com.analog.circuit.simulation.SimulationTaskService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/rc-analysis")
public class RcAnalysisWorkflowController {
    private final CircuitService circuits;
    private final SimulationTaskService tasks;
    private final CircuitAnalysisService analysis;

    public RcAnalysisWorkflowController(CircuitService circuits, SimulationTaskService tasks,
                                        CircuitAnalysisService analysis) {
        this.circuits = circuits;
        this.tasks = tasks;
        this.analysis = analysis;
    }

    @PostMapping
    public ResponseEntity<Submission> submit(@RequestHeader("Idempotency-Key") @NotBlank @Size(max = 128) String key,
                                              @Valid @RequestBody Request request) {
        if ((request.netlist() == null) == (request.description() == null)
                || request.netlist() != null && request.netlist().isBlank()
                || request.description() != null && request.description().isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Provide exactly one of netlist or description");
        }
        if (!supportedQuestion(request.question())) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Only RC low-pass cutoff frequency and target matching are supported");
        }
        String netlist = request.netlist() != null
                ? circuits.importNetlist(request.netlist()).netlist()
                : circuits.designFromDescription(request.description()).netlist();
        SimulationTask task = tasks.create(netlist, key);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(task.getId()).toUri();
        return ResponseEntity.accepted().location(location)
                .body(new Submission(task.getId(), task.getStatus(), request.targetCutoffHz(),
                        "GET " + location + "?targetCutoffHz=" + request.targetCutoffHz()));
    }

    @GetMapping("/{id}")
    public Result get(@PathVariable UUID id, @RequestParam @Positive double targetCutoffHz) {
        SimulationTask task = tasks.get(id);
        if (task.getStatus().equals("COMPLETED")) {
            return new Result(task.getId(), task.getStatus(), analysis.analyze(id, targetCutoffHz),
                    "Measured cutoff and evidence are available");
        }
        return new Result(task.getId(), task.getStatus(), null,
                task.getStatus().equals("FAILED") ? task.getFailureCode() : "Simulation is pending");
    }

    static boolean supportedQuestion(String question) {
        String value = question.toLowerCase(Locale.ROOT);
        return value.contains("截止频率") || value.contains("cutoff")
                || value.contains("目标频率");
    }

    public record Request(@Size(max = 100_000) String netlist,
                          @Size(max = 2000) String description,
                          @NotBlank @Size(max = 500) String question,
                          @Positive double targetCutoffHz) {}
    public record Submission(UUID taskId, String status, double targetCutoffHz, String resultUrl) {}
    public record Result(UUID taskId, String status, CircuitAnalysisService.AnalysisResponse analysis,
                         String note) {}
}
