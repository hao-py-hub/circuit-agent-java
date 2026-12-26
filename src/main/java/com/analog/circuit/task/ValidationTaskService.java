package com.analog.circuit.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ValidationTaskService {
    private final ValidationTaskMapper repository;
    private final OutboxEventMapper outbox;
    private final TransactionTemplate transactions;
    private final org.springframework.transaction.support.TransactionTemplate readTransactions;

    public ValidationTaskService(ValidationTaskMapper repository, OutboxEventMapper outbox,
                                 TransactionTemplate transactions,
                                 org.springframework.transaction.support.TransactionTemplate readTransactions) {
        this.repository = repository;
        this.outbox = outbox;
        this.transactions = transactions;
        this.readTransactions = readTransactions;
    }

    public ValidationTask create(String netlist, String idempotencyKey) {
        String requestHash = hash(netlist);
        ValidationTask existing = findByKey(idempotencyKey);
        return existing == null ? createNew(netlist, idempotencyKey, requestHash)
                : sameRequest(existing, requestHash);
    }

    private ValidationTask createNew(String netlist, String idempotencyKey, String requestHash) {
        try {
            return transactions.execute(status -> {
                ValidationTask task = new ValidationTask(netlist, idempotencyKey, requestHash);
                repository.insert(task);
                outbox.insert(new OutboxEvent(task.getId()));
                return task;
            });
        } catch (DataIntegrityViolationException exception) {
            ValidationTask existing = readTransactions.execute(status -> findByKey(idempotencyKey));
            if (existing == null) throw exception;
            return sameRequest(existing, requestHash);
        }
    }

    private ValidationTask findByKey(String idempotencyKey) {
        return repository.selectOne(new LambdaQueryWrapper<ValidationTask>()
                .eq(ValidationTask::getIdempotencyKey, idempotencyKey));
    }

    private ValidationTask sameRequest(ValidationTask existing, String requestHash) {
        if (!existing.getRequestHash().equals(requestHash)) throw new IdempotencyConflictException();
        return existing;
    }

    public ValidationTask get(UUID id) {
        ValidationTask task = repository.selectById(id);
        if (task == null) throw new TaskNotFoundException(id);
        return task;
    }

    public ValidationTask getByIdempotencyKey(String idempotencyKey) {
        return findByKey(idempotencyKey);
    }

    @Transactional(rollbackFor = Exception.class)
    public void preflight(UUID id) {
        ValidationTask task = repository.selectForUpdate(id);
        if (task == null) throw new TaskNotFoundException(id);
        if (task.getStatus() != TaskStatus.QUEUED) return;
        task.start();
        repository.updateById(task);
        String netlist = task.getNetlist().strip();
        boolean hasEnd = netlist.lines().anyMatch(line -> line.strip().equalsIgnoreCase(".end"));
        task.finish(hasEnd ? TaskStatus.COMPLETED : TaskStatus.FAILED,
                hasEnd ? "Basic netlist preflight passed; SPICE simulation has not run."
                       : "Basic netlist preflight failed: missing .end directive.");
        repository.updateById(task);
    }

    private String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
