package com.analog.circuit.simulation;

import com.analog.circuit.circuit.CircuitInputException;
import com.analog.circuit.circuit.CircuitService;
import com.analog.circuit.circuit.NgspiceSandbox;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SimulationTaskService {
    private final SimulationTaskMapper tasks;
    private final SimulationOutboxMapper outbox;
    private final SimulationRequestMapper requests;
    private final CircuitService circuits;
    private final NgspiceSandbox sandbox;
    private final TransactionTemplate transactions;

    public SimulationTaskService(SimulationTaskMapper tasks, SimulationOutboxMapper outbox,
                                 SimulationRequestMapper requests,
                                 CircuitService circuits, NgspiceSandbox sandbox,
                                 TransactionTemplate transactions) {
        this.tasks = tasks;
        this.outbox = outbox;
        this.requests = requests;
        this.circuits = circuits;
        this.sandbox = sandbox;
        this.transactions = transactions;
    }

    public SimulationTask create(String rawNetlist, String key) {
        var circuit = circuits.importNetlist(rawNetlist);
        if (!circuit.ir().type().equals("RC_LOW_PASS")) {
            throw new CircuitInputException("Async simulation currently supports RC low-pass circuits only");
        }
        String netlist = circuit.netlist();
        String hash = hash(netlist);
        SimulationRequest previous = findRequest(key);
        if (previous != null) return sameRequest(previous, hash);
        SimulationTask legacy = findLegacyTask(key);
        if (legacy != null) return sameLegacyRequest(legacy, hash);
        String fingerprint = hash("simulation-fingerprint-v1\n" + sandbox.executionEnvironment()
                + "\n" + netlist);
        SimulationTask existing = findByFingerprint(fingerprint);
        if (existing != null && (existing.getStatus().equals("FAILED")
                || existing.getStatus().equals("COMPLETED") && !validEvidence(existing))) {
            tasks.releaseStaleFingerprint(existing.getId());
        }
        try {
            return transactions.execute(status -> {
                SimulationTask match = findByFingerprint(fingerprint);
                if (match != null && match.getStatus().equals("FAILED")) {
                    tasks.releaseStaleFingerprint(match.getId());
                    match = null;
                }
                if (match != null) {
                    requests.insert(new SimulationRequest(key, hash, match.getId()));
                    return match;
                }
                SimulationTask task = new SimulationTask(key, hash, netlist, fingerprint);
                tasks.insert(task);
                requests.insert(new SimulationRequest(key, hash, task.getId()));
                outbox.insert(new SimulationOutbox(task.getId()));
                return task;
            });
        } catch (DataIntegrityViolationException exception) {
            SimulationRequest raced = findRequest(key);
            if (raced != null) return sameRequest(raced, hash);
            return transactions.execute(status -> {
                SimulationTask match = findByFingerprint(fingerprint);
                if (match == null || match.getStatus().equals("FAILED")) throw exception;
                requests.insert(new SimulationRequest(key, hash, match.getId()));
                return match;
            });
        }
    }

    public SimulationTask get(UUID id) {
        SimulationTask task = tasks.selectById(id);
        if (task == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Simulation task not found");
        return task;
    }

    private SimulationRequest findRequest(String key) {
        return requests.selectOne(new LambdaQueryWrapper<SimulationRequest>()
                .eq(SimulationRequest::getIdempotencyKey, key));
    }

    private SimulationTask findLegacyTask(String key) {
        return tasks.selectOne(new LambdaQueryWrapper<SimulationTask>()
                .eq(SimulationTask::getIdempotencyKey, key));
    }

    private SimulationTask findByFingerprint(String fingerprint) {
        return tasks.selectOne(new LambdaQueryWrapper<SimulationTask>()
                .eq(SimulationTask::getFingerprint, fingerprint));
    }

    private boolean validEvidence(SimulationTask task) {
        return sandbox.evidenceExists(task.getRunId(), task.getNetlistSha256(),
                task.getLogSha256(), task.getGainSha256());
    }

    private SimulationTask sameRequest(SimulationRequest request, String hash) {
        if (!request.getRequestHash().equals(hash)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Idempotency-Key belongs to a different simulation input");
        }
        return get(request.getTaskId());
    }

    private SimulationTask sameLegacyRequest(SimulationTask task, String hash) {
        if (!task.getRequestHash().equals(hash)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Idempotency-Key belongs to a different simulation input");
        }
        return task;
    }

    @Transactional
    public String claim(UUID id) {
        SimulationTask task = tasks.selectForUpdate(id);
        if (task == null || !task.getStatus().equals("QUEUED")) return null;
        task.start();
        tasks.updateById(task);
        return task.getNetlist();
    }

    @Transactional
    public void complete(UUID id, NgspiceSandbox.SimulationResult result) {
        SimulationTask task = tasks.selectForUpdate(id);
        if (task == null || !task.getStatus().equals("RUNNING")) return;
        task.complete(result);
        tasks.updateById(task);
    }

    @Transactional
    public void fail(UUID id, SimulationFailureCode code, String reason) {
        SimulationTask task = tasks.selectForUpdate(id);
        if (task == null || !task.getStatus().equals("RUNNING")) return;
        task.fail(code, reason);
        tasks.updateById(task);
    }

    private String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
