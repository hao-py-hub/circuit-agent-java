package com.analog.circuit.experiment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.analog.circuit.circuit.CircuitService;
import com.analog.circuit.circuit.NgspiceSandbox;
import com.analog.circuit.simulation.SimulationFailureCode;
import com.analog.circuit.simulation.SimulationTask;
import com.analog.circuit.simulation.SimulationTaskService;
import java.util.List;
import org.junit.jupiter.api.Test;

class ExperimentServiceTest {
    private final ExperimentBatchMapper batches = mock(ExperimentBatchMapper.class);
    private final ExperimentItemMapper items = mock(ExperimentItemMapper.class);
    private final SimulationTaskService tasks = mock(SimulationTaskService.class);
    private final ExperimentService service = new ExperimentService(batches, items, tasks,
            mock(CircuitService.class));

    @Test
    void failedItemsExposeReasonAndCannotBecomeBestResult() {
        ExperimentBatch batch = new ExperimentBatch("netlist", "R1", 1000, 2);
        ExperimentItem failedItem = new ExperimentItem(batch.getId(), 0, 9000, "netlist-a");
        SimulationTask failed = new SimulationTask("a", "hash-a", "netlist-a", "fingerprint-a");
        failed.start();
        failed.fail(SimulationFailureCode.TIMEOUT, "timed out");
        failedItem.attach(failed.getId());
        ExperimentItem pendingItem = new ExperimentItem(batch.getId(), 1, 10000, "netlist-b");
        when(batches.selectById(batch.getId())).thenReturn(batch);
        when(items.selectList(any())).thenReturn(List.of(failedItem, pendingItem));
        when(tasks.get(failed.getId())).thenReturn(failed);

        ExperimentService.ExperimentView view = service.get(batch.getId());

        assertEquals(1, view.failed());
        assertEquals(0, view.completed());
        assertEquals("TIMEOUT", view.items().getFirst().failureCode());
        assertNull(view.items().getFirst().errorPercent());
        assertNull(view.best());
    }

    @Test
    void partialFailureRanksOnlyTheSuccessfulMeasurement() {
        ExperimentBatch batch = new ExperimentBatch("netlist", "R1", 1000, 2);
        ExperimentItem failedItem = new ExperimentItem(batch.getId(), 0, 9000, "netlist-a");
        ExperimentItem successfulItem = new ExperimentItem(batch.getId(), 1, 10000, "netlist-b");
        SimulationTask failed = new SimulationTask("a", "hash-a", "netlist-a", "fingerprint-a");
        failed.start();
        failed.fail(SimulationFailureCode.TIMEOUT, "timed out");
        SimulationTask successful = new SimulationTask("b", "hash-b", "netlist-b", "fingerprint-b");
        successful.start();
        successful.complete(new NgspiceSandbox.SimulationResult("run-b", "SIMULATION_VERIFIED",
                "ngspice-39", 81, 1002.0, "input-hash", "log-hash", "gain-hash", List.of()));
        failedItem.attach(failed.getId());
        successfulItem.attach(successful.getId());
        when(batches.selectById(batch.getId())).thenReturn(batch);
        when(items.selectList(any())).thenReturn(List.of(failedItem, successfulItem));
        when(tasks.get(failed.getId())).thenReturn(failed);
        when(tasks.get(successful.getId())).thenReturn(successful);

        ExperimentService.ExperimentView view = service.get(batch.getId());

        assertEquals("COMPLETED", view.status());
        assertEquals(1, view.completed());
        assertEquals(1, view.failed());
        assertEquals(10000, view.best().resistanceOhm());
        assertEquals(0.2, view.best().errorPercent(), 1e-9);
        assertNull(view.best().failureCode());
    }
}
