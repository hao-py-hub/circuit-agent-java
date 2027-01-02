package com.analog.circuit.experiment;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/experiments")
public class ExperimentController {
    private final ExperimentService experiments;

    public ExperimentController(ExperimentService experiments) { this.experiments = experiments; }

    @PostMapping
    public ResponseEntity<ExperimentService.ExperimentView> create(@Valid @RequestBody CreateRequest request) {
        ExperimentBatch batch = experiments.create(request.netlist(), request.resistorName(),
                request.resistanceValuesOhm(), request.capacitorName(), request.capacitanceValuesFarad(),
                request.targetCutoffHz(), request.maxConcurrent());
        return ResponseEntity.accepted()
                .location(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                        .buildAndExpand(batch.getId()).toUri())
                .body(experiments.get(batch.getId()));
    }

    @GetMapping("/{id}")
    public ExperimentService.ExperimentView get(@PathVariable UUID id) { return experiments.get(id); }

    @PostMapping("/{id}/cancel")
    public ExperimentService.ExperimentView cancel(@PathVariable UUID id) {
        experiments.cancel(id);
        return experiments.get(id);
    }

    public record CreateRequest(@NotBlank @Size(max = 100_000) String netlist,
                                @NotBlank @Size(max = 40) String resistorName,
                                @NotNull List<@NotNull @Positive Double> resistanceValuesOhm,
                                @Size(max = 40) String capacitorName,
                                List<@NotNull @Positive Double> capacitanceValuesFarad,
                                @Positive double targetCutoffHz,
                                int maxConcurrent) {}
}
