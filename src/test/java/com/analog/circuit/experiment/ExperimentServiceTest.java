package com.analog.circuit.experiment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.analog.circuit.circuit.CircuitInputException;
import com.analog.circuit.circuit.CircuitService;
import com.analog.circuit.circuit.NgspiceSandbox;
import com.analog.circuit.simulation.SimulationFailureCode;
import com.analog.circuit.simulation.SimulationEvidenceService;
import com.analog.circuit.simulation.SimulationTask;
import com.analog.circuit.simulation.SimulationTaskService;
import org.mockito.ArgumentCaptor;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ExperimentServiceTest {
    private final ExperimentBatchMapper batches = mock(ExperimentBatchMapper.class);
    private final ExperimentItemMapper items = mock(ExperimentItemMapper.class);
    private final SimulationTaskService tasks = mock(SimulationTaskService.class);
    private final SimulationEvidenceService evidence = mock(SimulationEvidenceService.class);
    private final ExperimentService service = new ExperimentService(batches, items, tasks, evidence,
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
        assertEquals("R1", view.resistorName());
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

    @Test
    void missingArtifactsCannotBecomeBestResult() {
        ExperimentBatch batch = new ExperimentBatch("netlist", "R1", 1000, 2);
        ExperimentItem item = new ExperimentItem(batch.getId(), 0, 10000, "netlist-a");
        SimulationTask completed = new SimulationTask("a", "hash-a", "netlist-a", "fingerprint-a");
        completed.start();
        completed.complete(new NgspiceSandbox.SimulationResult("run-a", "SIMULATION_VERIFIED",
                "ngspice-39", 81, 1000.0, "input-hash", "log-hash", "gain-hash", List.of()));
        item.attach(completed.getId());
        when(batches.selectById(batch.getId())).thenReturn(batch);
        when(items.selectList(any())).thenReturn(List.of(item));
        when(tasks.get(completed.getId())).thenReturn(completed);
        when(evidence.get(completed.getId())).thenThrow(new ResponseStatusException(HttpStatus.CONFLICT,
                "Simulation artifacts are missing or changed"));

        ExperimentService.ExperimentView view = service.get(batch.getId());

        assertEquals("COMPLETED", view.status());
        assertEquals(0, view.completed());
        assertEquals(1, view.failed());
        assertEquals("EVIDENCE_UNAVAILABLE", view.items().getFirst().status());
        assertEquals("EVIDENCE_UNAVAILABLE", view.items().getFirst().failureCode());
        assertNull(view.items().getFirst().cutoffHz());
        assertNull(view.best());
    }

    @Test
    void twoParameterScanCreatesCartesianProductWithImmutableNetlists() {
        ExperimentService creator = new ExperimentService(batches, items, tasks, evidence, new CircuitService());
        String netlist = "* RC\nV1 IN 0 AC 1\nR1 IN OUT 10k\nC1 OUT 0 15.9n"
                + "\n.ac dec 20 10 100k\n.end\n";
        ExperimentBatch batch = creator.create(netlist, "R1", List.of(9000.0, 10000.0),
                "C1", List.of(15e-9, 20e-9), 1000, 2);
        ArgumentCaptor<ExperimentItem> inserted = ArgumentCaptor.forClass(ExperimentItem.class);
        verify(items, times(4)).insert(inserted.capture());
        List<ExperimentItem> combinations = inserted.getAllValues();
        assertEquals("C1", batch.getCapacitorName());
        assertEquals(List.of(9000.0, 9000.0, 10000.0, 10000.0),
                combinations.stream().map(ExperimentItem::getResistanceOhm).toList());
        assertEquals(List.of(15e-9, 20e-9, 15e-9, 20e-9),
                combinations.stream().map(ExperimentItem::getCapacitanceFarad).toList());
        assertEquals(4, combinations.stream().map(ExperimentItem::getNetlist).distinct().count());
        assertThrows(CircuitInputException.class, () -> creator.create(netlist, "R1",
                List.of(8000.0, 9000.0, 10000.0, 11000.0), "C1",
                List.of(10e-9, 15e-9, 20e-9, 25e-9), 1000, 2));
        assertThrows(CircuitInputException.class, () -> creator.create(netlist, "R1",
                List.of(9000.0, 10000.0), "C1", List.of(15e-9, 15e-9), 1000, 2));
    }
}
