package com.analog.circuit.circuit;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class CircuitServiceTest {
    private final CircuitService service = new CircuitService();

    @Test
    void designAndImportProduceSameCircuit() {
        var design = service.designRcLowPass(10_000, 1_000);
        var imported = service.importNetlist(design.netlist());
        assertEquals("RC_LOW_PASS", imported.ir().type());
        assertEquals(design.ir(), imported.ir());
        assertEquals(1_000, imported.calculatedCutoffHz(), 0.001);
    }

    @Test
    void descriptionUsesSameTemplateAndRejectsMissingConstraints() {
        var fromText = service.designFromDescription("设计 RC 低通滤波器，电阻为 10kΩ，截止频率为 1kHz");
        assertEquals(service.designRcLowPass(10_000, 1_000).ir(), fromText.ir());
        assertThrows(CircuitInputException.class,
                () -> service.designFromDescription("设计 RC 低通滤波器，截止频率为 1kHz"));
    }

    @Test
    void rejectsUnknownDirectivesAndInvalidValues() {
        assertThrows(CircuitInputException.class, () -> service.importNetlist(
                "RC\nV1 IN 0 AC 1\nR1 IN OUT -10\nC1 OUT 0 10n\n.ac dec 10 1 100\n.end"));
        assertThrows(CircuitInputException.class, () -> service.importNetlist(
                "RC\nV1 IN 0 AC 1\nR1 IN OUT 10k\nC1 OUT 0 10n\n.include x\n.ac dec 10 1 100\n.end"));
        assertThrows(CircuitInputException.class, () -> service.importNetlist(
                "RC\nV1 IN 0 AC 1\nR1 IN OUT 10k\nC1 OUT 0 10n\n.ac dec 10 1 100"));
    }
}
