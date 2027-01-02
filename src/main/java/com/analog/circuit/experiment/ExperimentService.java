package com.analog.circuit.experiment;

import com.analog.circuit.circuit.CircuitInputException;
import com.analog.circuit.circuit.CircuitService;
import com.analog.circuit.simulation.SimulationTask;
import com.analog.circuit.simulation.SimulationTaskService;
import com.analog.circuit.simulation.SimulationEvidenceService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ExperimentService {
    private final ExperimentBatchMapper batches;
    private final ExperimentItemMapper items;
    private final SimulationTaskService simulations;
    private final SimulationEvidenceService evidence;
    private final CircuitService circuits;

    public ExperimentService(ExperimentBatchMapper batches, ExperimentItemMapper items,
                             SimulationTaskService simulations, SimulationEvidenceService evidence,
                             CircuitService circuits) {
        this.batches = batches;
        this.items = items;
        this.simulations = simulations;
        this.evidence = evidence;
        this.circuits = circuits;
    }

    @Transactional
    public ExperimentBatch create(String netlist, String resistorName, List<Double> values,
                                  double targetCutoffHz, int maxConcurrent) {
        return create(netlist, resistorName, values, null, null, targetCutoffHz, maxConcurrent);
    }

    @Transactional
    public ExperimentBatch create(String netlist, String resistorName, List<Double> values,
                                  String capacitorName, List<Double> capacitances,
                                  double targetCutoffHz, int maxConcurrent) {
        boolean scanCapacitance = capacitorName != null && capacitances != null;
        if ((capacitorName == null) != (capacitances == null)
                || resistorName == null || resistorName.length() > 40
                || (scanCapacitance && capacitorName.length() > 40)
                || values == null || values.isEmpty() || values.size() > 12
                || (scanCapacitance && (capacitances.isEmpty() || capacitances.size() > 12))
                || (!scanCapacitance && values.size() < 2)
                || values.size() * (scanCapacitance ? capacitances.size() : 1) > 12
                || values.size() * (scanCapacitance ? capacitances.size() : 1) < 2
                || !Double.isFinite(targetCutoffHz) || targetCutoffHz <= 0
                || maxConcurrent < 1 || maxConcurrent > 2) {
            throw new CircuitInputException("Provide 2 to 12 combinations, a positive target and concurrency of 1 or 2");
        }
        var circuit = circuits.importNetlist(netlist);
        if (!circuit.ir().type().equals("RC_LOW_PASS")) {
            throw new CircuitInputException("Parameter scan supports RC low-pass circuits only");
        }
        HashSet<Double> unique = new HashSet<>();
        for (Double value : values) {
            if (value == null || !Double.isFinite(value) || value <= 0 || !unique.add(value)) {
                throw new CircuitInputException("Resistance values must be finite, positive and distinct");
            }
        }
        if (scanCapacitance) {
            unique.clear();
            for (Double value : capacitances) {
                if (value == null || !Double.isFinite(value) || value <= 0 || !unique.add(value)) {
                    throw new CircuitInputException("Capacitance values must be finite, positive and distinct");
                }
            }
        }
        List<Candidate> candidates = new ArrayList<>();
        for (Double resistance : values) {
            var resistorVariant = circuits.withResistance(circuit.ir(), resistorName, resistance);
            if (scanCapacitance) {
                for (Double capacitance : capacitances) {
                    var variant = circuits.withCapacitance(resistorVariant.ir(), capacitorName, capacitance);
                    candidates.add(new Candidate(resistance, capacitance, variant.netlist()));
                }
            } else {
                candidates.add(new Candidate(resistance, null, resistorVariant.netlist()));
            }
        }
        ExperimentBatch batch = new ExperimentBatch(circuit.netlist(),
                resistorName.toUpperCase(java.util.Locale.ROOT),
                scanCapacitance ? capacitorName.toUpperCase(java.util.Locale.ROOT) : null,
                targetCutoffHz, maxConcurrent);
        batches.insert(batch);
        for (int index = 0; index < candidates.size(); index++) {
            Candidate candidate = candidates.get(index);
            items.insert(new ExperimentItem(batch.getId(), index, candidate.resistanceOhm(),
                    candidate.capacitanceFarad(), candidate.netlist()));
        }
        return batch;
    }

    public ExperimentView get(UUID id) {
        ExperimentBatch batch = require(id);
        List<ItemView> views = new ArrayList<>();
        int active = 0;
        int completed = 0;
        int failed = 0;
        for (ExperimentItem item : listItems(id)) {
            SimulationTask task = item.getTaskId() == null ? null : simulations.get(item.getTaskId());
            String status = task == null ? (batch.getCanceledAt() == null ? "PENDING" : "CANCELED") : task.getStatus();
            if ("COMPLETED".equals(status)) {
                try {
                    evidence.get(task.getId());
                } catch (ResponseStatusException exception) {
                    if (exception.getStatusCode().value() != HttpStatus.CONFLICT.value()) throw exception;
                    status = "EVIDENCE_UNAVAILABLE";
                }
            }
            if (status.equals("QUEUED") || status.equals("RUNNING")) active++;
            if (status.equals("COMPLETED")) completed++;
            if (status.equals("FAILED") || status.equals("EVIDENCE_UNAVAILABLE")) failed++;
            Double measured = status.equals("COMPLETED") ? task.getCutoffHz() : null;
            Double errorPercent = measured != null
                    ? 100 * Math.abs(measured - batch.getTargetCutoffHz())
                            / batch.getTargetCutoffHz() : null;
            views.add(new ItemView(item.getOrdinalNumber(), item.getResistanceOhm(),
                    item.getCapacitanceFarad(), status,
                    item.getTaskId(), task == null ? null : task.getRunId(),
                    measured, errorPercent,
                    status.equals("EVIDENCE_UNAVAILABLE") ? "EVIDENCE_UNAVAILABLE"
                            : task == null ? null : task.getFailureCode()));
        }
        List<ItemView> ranked = views.stream().filter(item -> item.errorPercent() != null)
                .sorted(Comparator.comparing(ItemView::errorPercent)).toList();
        String status = batch.getCanceledAt() != null ? "CANCELED"
                : completed + failed == views.size() ? "COMPLETED"
                : active > 0 || completed + failed > 0 ? "RUNNING" : "PENDING";
        return new ExperimentView(id, status, batch.getResistorName(), batch.getCapacitorName(),
                batch.getTargetCutoffHz(), batch.getMaxConcurrent(),
                views.size(), active, completed, failed, ranked.isEmpty() ? null : ranked.getFirst(),
                List.copyOf(views), batch.getCreatedAt(), batch.getCanceledAt());
    }

    @Transactional
    public void cancel(UUID id) {
        ExperimentBatch batch = batches.selectForUpdate(id);
        if (batch == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Experiment not found");
        batch.cancel();
        batches.updateById(batch);
    }

    @Transactional
    public void dispatch(UUID id) {
        ExperimentBatch batch = batches.selectForUpdate(id);
        if (batch == null || batch.getCanceledAt() != null) return;
        List<ExperimentItem> batchItems = listItems(id);
        int active = 0;
        for (ExperimentItem item : batchItems) {
            if (item.getTaskId() == null) continue;
            String status = simulations.get(item.getTaskId()).getStatus();
            if (status.equals("QUEUED") || status.equals("RUNNING")) active++;
        }
        for (ExperimentItem item : batchItems) {
            if (active >= batch.getMaxConcurrent()) break;
            if (item.getTaskId() != null) continue;
            String key = "experiment-" + batch.getId() + "-" + item.getOrdinalNumber();
            SimulationTask task = simulations.create(item.getNetlist(), key);
            item.attach(task.getId());
            items.updateById(item);
            if (task.getStatus().equals("QUEUED") || task.getStatus().equals("RUNNING")) active++;
        }
        if (active == 0 && batchItems.stream().allMatch(item -> item.getTaskId() != null)) {
            batch.complete();
            batches.updateById(batch);
        }
    }

    public List<UUID> pendingBatches() {
        return batches.selectList(new LambdaQueryWrapper<ExperimentBatch>()
                .isNull(ExperimentBatch::getCanceledAt)
                .isNull(ExperimentBatch::getCompletedAt)
                .orderByAsc(ExperimentBatch::getCreatedAt))
                .stream().map(ExperimentBatch::getId).toList();
    }

    private ExperimentBatch require(UUID id) {
        ExperimentBatch batch = batches.selectById(id);
        if (batch == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Experiment not found");
        return batch;
    }

    private List<ExperimentItem> listItems(UUID batchId) {
        return items.selectList(new LambdaQueryWrapper<ExperimentItem>()
                .eq(ExperimentItem::getBatchId, batchId)
                .orderByAsc(ExperimentItem::getOrdinalNumber));
    }

    private record Candidate(double resistanceOhm, Double capacitanceFarad, String netlist) {}
    public record ItemView(int ordinal, double resistanceOhm, Double capacitanceFarad,
                           String status, UUID taskId,
                           String runId, Double cutoffHz, Double errorPercent, String failureCode) {}
    public record ExperimentView(UUID id, String status, String resistorName, String capacitorName,
                                 double targetCutoffHz, int maxConcurrent,
                                 int total, int active, int completed, int failed, ItemView best,
                                 List<ItemView> items, Instant createdAt, Instant canceledAt) {}
}
