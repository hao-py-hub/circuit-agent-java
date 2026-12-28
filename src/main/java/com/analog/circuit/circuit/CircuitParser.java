package com.analog.circuit.circuit;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A deliberately small, explicit SPICE subset for the first RC demonstration. */
public class CircuitParser {
    private static final Pattern VALUE = Pattern.compile("(?i)^([0-9]+(?:\\.[0-9]+)?(?:e[+-]?[0-9]+)?)(meg|[kmunp])?$", Pattern.CASE_INSENSITIVE);
    private static final Set<String> RESERVED = Set.of(".control", ".endc", ".include", ".lib", ".param", ".model", ".subckt");

    public CircuitIr parse(String netlist) {
        if (netlist == null || netlist.isBlank() || netlist.length() > 100_000) {
            throw new CircuitInputException("Netlist must contain 1 to 100000 characters");
        }
        List<CircuitIr.Component> components = new ArrayList<>();
        LinkedHashSet<String> nodes = new LinkedHashSet<>();
        Set<String> names = new HashSet<>();
        CircuitIr.Analysis analysis = null;
        boolean ended = false;
        String[] lines = netlist.replace("\r", "").split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].strip();
            if (line.isEmpty() || line.startsWith("*")) continue;
            String[] parts = line.split("\\s+");
            String opcode = parts[0].toLowerCase(Locale.ROOT);
            if (ended) throw invalid(i, "Content after .end is not supported");
            if (opcode.equals(".end")) {
                if (parts.length != 1) throw invalid(i, "Invalid .end directive");
                ended = true;
                continue;
            }
            if (RESERVED.contains(opcode)) throw invalid(i, "Unsupported directive: " + parts[0]);
            if (opcode.equals(".ac")) {
                if (analysis != null || parts.length != 5 || !parts[1].equalsIgnoreCase("dec")) {
                    throw invalid(i, "Expected .ac dec <points> <start> <stop>");
                }
                int points;
                try { points = Integer.parseInt(parts[2]); }
                catch (NumberFormatException e) { throw invalid(i, "Invalid AC points"); }
                double start = value(parts[3], i);
                double stop = value(parts[4], i);
                if (points < 1 || points > 1000 || start <= 0 || stop <= start) {
                    throw invalid(i, "Invalid AC frequency range");
                }
                analysis = new CircuitIr.Analysis("AC_DEC", points, start, stop);
                continue;
            }
            char kind = Character.toUpperCase(parts[0].charAt(0));
            if (kind != 'R' && kind != 'C' && kind != 'V') throw invalid(i, "Unsupported component: " + parts[0]);
            if (!parts[0].matches("(?i)[RCV][A-Z0-9_]+") || !names.add(parts[0].toUpperCase(Locale.ROOT))) {
                throw invalid(i, "Invalid or duplicate component name");
            }
            if (parts.length != (kind == 'V' ? 5 : 4) || (kind == 'V' && !parts[3].equalsIgnoreCase("AC"))) {
                throw invalid(i, "Expected two nodes and a value (voltage sources require AC amplitude)");
            }
            String first = node(parts[1], i);
            String second = node(parts[2], i);
            if (first.equals(second)) throw invalid(i, "Component pins cannot share a node");
            double magnitude = value(parts[kind == 'V' ? 4 : 3], i);
            if (magnitude <= 0) throw invalid(i, "Component value must be positive");
            nodes.add(first);
            nodes.add(second);
            components.add(new CircuitIr.Component(parts[0].toUpperCase(Locale.ROOT), String.valueOf(kind),
                    List.of(first, second), magnitude, kind == 'R' ? "ohm" : kind == 'C' ? "farad" : "volt"));
        }
        if (!ended) throw new CircuitInputException("Missing .end directive");
        if (analysis == null) throw new CircuitInputException("Missing .ac dec analysis directive");
        if (!nodes.contains("0")) throw new CircuitInputException("Circuit needs ground node 0");
        if (components.stream().noneMatch(c -> c.kind().equals("V"))) {
            throw new CircuitInputException("Circuit needs an AC voltage source");
        }
        if (components.isEmpty()) throw new CircuitInputException("Circuit has no components");
        return new CircuitIr(1, classify(components), components, List.copyOf(nodes), analysis);
    }

    private String classify(List<CircuitIr.Component> components) {
        if (components.size() != 3) return "GENERAL_AC";
        CircuitIr.Component source = find(components, "V");
        CircuitIr.Component resistor = find(components, "R");
        CircuitIr.Component capacitor = find(components, "C");
        if (source == null || resistor == null || capacitor == null) return "GENERAL_AC";
        String input = source.pins().get(0);
        if (!source.pins().get(1).equals("0") || !capacitor.pins().contains("0")) return "GENERAL_AC";
        String output = capacitor.pins().get(0).equals("0") ? capacitor.pins().get(1) : capacitor.pins().get(0);
        return resistor.pins().contains(input) && resistor.pins().contains(output) ? "RC_LOW_PASS" : "GENERAL_AC";
    }

    private CircuitIr.Component find(List<CircuitIr.Component> components, String kind) {
        return components.stream().filter(c -> c.kind().equals(kind)).findFirst().orElse(null);
    }

    private String node(String raw, int line) {
        if (!raw.matches("(?i)[A-Z0-9_]+")) throw invalid(line, "Invalid node name");
        return raw.toUpperCase(Locale.ROOT);
    }

    private double value(String raw, int line) {
        Matcher match = VALUE.matcher(raw);
        if (!match.matches()) throw invalid(line, "Invalid numeric value: " + raw);
        double base = Double.parseDouble(match.group(1));
        String suffix = match.group(2) == null ? "" : match.group(2).toLowerCase(Locale.ROOT);
        double factor = switch (suffix) {
            case "meg" -> 1e6;
            case "k" -> 1e3;
            case "m" -> 1e-3;
            case "u" -> 1e-6;
            case "n" -> 1e-9;
            case "p" -> 1e-12;
            default -> 1;
        };
        double result = base * factor;
        if (!Double.isFinite(result) || result <= 0) throw invalid(line, "Value must be finite and positive");
        return result;
    }

    private CircuitInputException invalid(int zeroBasedLine, String message) {
        return new CircuitInputException("Line " + (zeroBasedLine + 1) + ": " + message);
    }
}
