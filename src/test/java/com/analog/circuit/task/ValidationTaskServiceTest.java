package com.analog.circuit.task;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

class ValidationTaskServiceTest {
    private final ValidationTaskMapper tasks = mock(ValidationTaskMapper.class);
    private final OutboxEventMapper outbox = mock(OutboxEventMapper.class);
    private final TransactionTemplate writes = mock(TransactionTemplate.class);
    private final TransactionTemplate reads = mock(TransactionTemplate.class);
    private final ValidationTaskService service = new ValidationTaskService(tasks, outbox, writes, reads);

    @Test
    void sameIdempotencyKeyAndBodyReturnsOriginalTask() throws Exception {
        String netlist = "Example\n.end";
        ValidationTask existing = new ValidationTask(netlist, "request-1", hash(netlist));
        when(tasks.selectOne(any())).thenReturn(existing);

        assertSame(existing, service.create(netlist, "request-1"));
        verify(tasks, never()).insert(any(ValidationTask.class));
        verify(outbox, never()).insert(any(OutboxEvent.class));
    }

    @Test
    void sameIdempotencyKeyWithDifferentBodyConflicts() throws Exception {
        ValidationTask existing = new ValidationTask("Example\n.end", "request-1", hash("Example\n.end"));
        when(tasks.selectOne(any())).thenReturn(existing);

        assertThrows(IdempotencyConflictException.class, () -> service.create("Other\n.end", "request-1"));
    }

    @Test
    void duplicateDeliveryDoesNotUpdateCompletedTask() {
        ValidationTask existing = new ValidationTask("Example\n.end", "request-1", "hash");
        existing.start();
        existing.finish(TaskStatus.COMPLETED, "done");
        when(tasks.selectForUpdate(eq(existing.getId()))).thenReturn(existing);

        service.preflight(existing.getId());

        assertEquals("done", existing.getResult());
        verify(tasks, never()).updateById(any(ValidationTask.class));
    }

    private String hash(String value) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8)));
    }
}
