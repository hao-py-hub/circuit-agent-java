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
    private final CircuitService circuits;
    private final NgspiceSandbox sandbox;
    private final TransactionTemplate transactions;

    public SimulationTaskService(SimulationTaskMapper tasks, SimulationOutboxMapper outbox,
                                 CircuitService circuits, NgspiceSandbox sandbox,
                                 TransactionTemplate transactions) {
        this.tasks = tasks;
        this.outbox = outbox;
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
        SimulationTask existing = findByKey(key);
        if (existing != null) return sameRequest(existing, hash);
        try {
            return transactions.execute(status -> {
                SimulationTask task = new SimulationTask(key, hash, netlist);
                tasks.insert(task);
                outbox.insert(new SimulationOutbox(task.getId()));
                return task;
            });
        } catch (DataIntegrityViolationException exception) {
            SimulationTask raced = findByKey(key);
            if (raced == null) throw exception;
            return sameRequest(raced, hash);
        }
    }

    public SimulationTask get(UUID id) {
        SimulationTask task = tasks.selectById(id);
        if (task == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Simulation task not found");
        return task;
    }

    private SimulationTask findByKey(String key) {
        return tasks.selectOne(new LambdaQueryWrapper<SimulationTask>()
                .eq(SimulationTask::getIdempotencyKey, key));
    }

    private SimulationTask sameRequest(SimulationTask task, String hash) {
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
    public void fail(UUID id, String reason) {
        SimulationTask task = tasks.selectForUpdate(id);
        if (task == null || !task.getStatus().equals("RUNNING")) return;
        task.fail(reason);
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
