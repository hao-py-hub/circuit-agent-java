package com.analog.circuit.circuit;

import java.util.List;

public record CircuitIr(int schemaVersion, String type, List<Component> components,
                        List<String> nodes, Analysis analysis) {
    public CircuitIr {
        components = List.copyOf(components);
        nodes = List.copyOf(nodes);
    }

    public record Component(String name, String kind, List<String> pins,
                            double valueSi, String unit) {
        public Component {
            pins = List.copyOf(pins);
        }
    }

    public record Analysis(String kind, int pointsPerDecade,
                           double startHz, double stopHz) {}
}
