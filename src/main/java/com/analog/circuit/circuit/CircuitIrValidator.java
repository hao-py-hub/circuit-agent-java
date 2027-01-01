package com.analog.circuit.circuit;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Checks the supported Circuit IR schema before a netlist can be generated. */
public class CircuitIrValidator {
    public void validate(CircuitIr ir) {
        if (ir == null || ir.schemaVersion() != 1 || ir.components() == null
                || ir.nodes() == null || ir.analysis() == null || ir.type() == null
                || !Set.of("RC_LOW_PASS", "GENERAL_AC").contains(ir.type())) {
            throw new CircuitInputException("Unsupported Circuit IR schema");
        }
        if (ir.components().isEmpty() || ir.components().size() > 1000) {
            throw new CircuitInputException("Circuit IR needs supported components");
        }
        Set<String> declaredNodes = new HashSet<>(ir.nodes());
        if (declaredNodes.size() != ir.nodes().size() || !declaredNodes.contains("0")) {
            throw new CircuitInputException("Circuit IR needs unique nodes and ground 0");
        }
        for (String node : declaredNodes) {
            if (node == null || !node.matches("[A-Z0-9_]+")) {
                throw new CircuitInputException("Circuit IR has an invalid node");
            }
        }
        Set<String> names = new HashSet<>();
        Set<String> connectedNodes = new HashSet<>();
        boolean hasSource = false;
        for (CircuitIr.Component component : ir.components()) {
            if (component == null || component.kind() == null || component.name() == null
                    || !Set.of("R", "C", "V").contains(component.kind())
                    || !component.name().matches(component.kind() + "[A-Z0-9_]+")
                    || !names.add(component.name()) || component.pins() == null
                    || component.pins().size() != 2
                    || component.pins().get(0) == null || component.pins().get(1) == null
                    || component.pins().get(0).equals(component.pins().get(1))
                    || !declaredNodes.containsAll(component.pins())
                    || !Double.isFinite(component.valueSi()) || component.valueSi() <= 0
                    || !expectedUnit(component.kind()).equals(component.unit())) {
                throw new CircuitInputException("Circuit IR has an invalid component");
            }
            connectedNodes.addAll(component.pins());
            hasSource |= component.kind().equals("V");
        }
        if (!hasSource || !connectedNodes.equals(declaredNodes)) {
            throw new CircuitInputException("Circuit IR needs a source and connected declared nodes");
        }
        CircuitIr.Analysis analysis = ir.analysis();
        if (!"AC_DEC".equals(analysis.kind()) || analysis.pointsPerDecade() < 1
                || analysis.pointsPerDecade() > 1000 || !Double.isFinite(analysis.startHz())
                || !Double.isFinite(analysis.stopHz()) || analysis.startHz() <= 0
                || analysis.stopHz() <= analysis.startHz()) {
            throw new CircuitInputException("Circuit IR has an invalid AC analysis");
        }
        if (ir.type().equals("RC_LOW_PASS") && !isRcLowPass(ir.components())) {
            throw new CircuitInputException("Circuit IR RC topology does not match its type");
        }
    }

    private String expectedUnit(String kind) {
        return switch (kind) {
            case "R" -> "ohm";
            case "C" -> "farad";
            case "V" -> "volt";
            default -> throw new CircuitInputException("Unsupported component kind");
        };
    }

    private boolean isRcLowPass(List<CircuitIr.Component> components) {
        if (components.size() != 3) return false;
        CircuitIr.Component source = find(components, "V");
        CircuitIr.Component resistor = find(components, "R");
        CircuitIr.Component capacitor = find(components, "C");
        if (source == null || resistor == null || capacitor == null
                || !source.pins().get(1).equals("0") || !capacitor.pins().contains("0")) return false;
        String input = source.pins().get(0);
        String output = capacitor.pins().get(0).equals("0")
                ? capacitor.pins().get(1) : capacitor.pins().get(0);
        return resistor.pins().contains(input) && resistor.pins().contains(output);
    }

    private CircuitIr.Component find(List<CircuitIr.Component> components, String kind) {
        return components.stream().filter(c -> c.kind().equals(kind)).findFirst().orElse(null);
    }
}
