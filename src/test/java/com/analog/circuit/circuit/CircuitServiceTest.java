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
    void resistorScanCreatesIndependentCircuitVariants() {
        var original = service.designRcLowPass(10_000, 1_000);
        var changed = service.withResistance(original.ir(), "R1", 20_000);
        assertEquals(10_000, original.ir().components().get(1).valueSi());
        assertEquals(20_000, changed.ir().components().get(1).valueSi());
        assertEquals(original.calculatedCutoffHz() / 2, changed.calculatedCutoffHz(), 0.001);
        assertThrows(CircuitInputException.class,
                () -> service.withResistance(original.ir(), "R1", -1));
    }

    @Test
    void capacitorScanCreatesIndependentCircuitVariants() {
        var original = service.designRcLowPass(10_000, 1_000);
        double firstCapacitance = original.ir().components().get(2).valueSi();
        var changed = service.withCapacitance(original.ir(), "C1", firstCapacitance * 2);
        assertEquals(firstCapacitance, original.ir().components().get(2).valueSi());
        assertEquals(firstCapacitance * 2, changed.ir().components().get(2).valueSi(), 1e-15);
        assertEquals(original.calculatedCutoffHz() / 2, changed.calculatedCutoffHz(), 0.001);
        assertThrows(CircuitInputException.class,
                () -> service.withCapacitance(original.ir(), "C1", -1));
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

    @Test
    void spiceSuffixesAreNormalizedToSiAndUnsupportedCommandsAreRejected() {
        String netlist = "* RC\nV1 IN 0 AC 1\nR1 IN OUT 10k\nC1 OUT 0 15.9n"
                + "\n.ac dec 20 10 100k\n.end\n";
        var ir = service.importNetlist(netlist).ir();
        assertEquals(10_000, ir.components().get(1).valueSi(), 1e-9);
        assertEquals("ohm", ir.components().get(1).unit());
        assertEquals(15.9e-9, ir.components().get(2).valueSi(), 1e-18);
        assertEquals("farad", ir.components().get(2).unit());
        assertEquals(100_000, ir.analysis().stopHz(), 1e-9);
        assertThrows(CircuitInputException.class,
                () -> service.importNetlist(netlist.replace(".end", ".control\n.end")));
    }

    @Test
    void generatedNetlistRejectsIrWithInvalidSchemaUnitsOrTopology() {
        var valid = service.designRcLowPass(10_000, 1_000).ir();
        assertThrows(CircuitInputException.class, () -> service.generate(
                new CircuitIr(2, valid.type(), valid.components(), valid.nodes(), valid.analysis())));
        assertThrows(CircuitInputException.class, () -> service.generate(
                new CircuitIr(1, null, valid.components(), valid.nodes(), valid.analysis())));
        var wrongUnit = valid.components().stream().map(component -> component.kind().equals("R")
                ? new CircuitIr.Component(component.name(), component.kind(), component.pins(),
                        component.valueSi(), "farad") : component).toList();
        assertThrows(CircuitInputException.class, () -> service.generate(
                new CircuitIr(1, valid.type(), wrongUnit, valid.nodes(), valid.analysis())));
        var wrongTopology = valid.components().stream().map(component -> component.kind().equals("R")
                ? new CircuitIr.Component(component.name(), component.kind(),
                        java.util.List.of("IN", "0"), component.valueSi(), component.unit())
                : component).toList();
        assertThrows(CircuitInputException.class, () -> service.generate(
                new CircuitIr(1, valid.type(), wrongTopology, valid.nodes(), valid.analysis())));
    }
}
