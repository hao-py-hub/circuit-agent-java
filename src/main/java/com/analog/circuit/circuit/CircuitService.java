package com.analog.circuit.circuit;

import java.util.Locale;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
public class CircuitService {
    private final CircuitParser parser = new CircuitParser();
    private final CircuitIrValidator validator = new CircuitIrValidator();
    private static final Pattern RESISTANCE = Pattern.compile("(?i)(?:电阻|resistance|\\bR\\b)\\s*(?:为|是|=|:)?\\s*([0-9]+(?:\\.[0-9]+)?)\\s*(kΩ|k欧|kohm|Ω|欧|ohm)");
    private static final Pattern FREQUENCY = Pattern.compile("(?i)(?:截止频率|cutoff(?: frequency)?)\\s*(?:为|是|=|:|在)?\\s*([0-9]+(?:\\.[0-9]+)?)\\s*(kHz|Hz)");

    public CircuitView importNetlist(String netlist) {
        CircuitIr ir = parser.parse(netlist);
        validator.validate(ir);
        return new CircuitView(ir, generate(ir), cutoffHz(ir), "CALCULATED_NOT_SIMULATED");
    }

    public CircuitView designRcLowPass(double resistanceOhm, double targetCutoffHz) {
        if (!Double.isFinite(resistanceOhm) || !Double.isFinite(targetCutoffHz)
                || resistanceOhm <= 0 || targetCutoffHz <= 0) {
            throw new CircuitInputException("Resistance and cutoff frequency must be finite and positive");
        }
        double capacitance = 1.0 / (2 * Math.PI * resistanceOhm * targetCutoffHz);
        if (!Double.isFinite(capacitance) || capacitance <= 0) {
            throw new CircuitInputException("Calculated capacitance is outside the supported range");
        }
        String netlist = "* RC low pass\nV1 IN 0 AC 1\nR1 IN OUT " + decimal(resistanceOhm)
                + "\nC1 OUT 0 " + decimal(capacitance)
                + "\n.ac dec 100 " + decimal(targetCutoffHz / 100)
                + " " + decimal(targetCutoffHz * 100) + "\n.end\n";
        return importNetlist(netlist);
    }

    public CircuitView designFromDescription(String description) {
        if (description == null || description.isBlank() || description.length() > 2000) {
            throw new CircuitInputException("Design description must contain 1 to 2000 characters");
        }
        if (!(description.contains("RC") || description.toLowerCase(Locale.ROOT).contains("rc"))
                || !(description.contains("低通") || description.toLowerCase(Locale.ROOT).contains("low pass"))) {
            throw new CircuitInputException("Only RC low-pass design is supported");
        }
        Matcher resistance = RESISTANCE.matcher(description);
        Matcher frequency = FREQUENCY.matcher(description);
        if (!resistance.find() || !frequency.find()) {
            throw new CircuitInputException("Provide resistance and cutoff frequency with units");
        }
        double r = Double.parseDouble(resistance.group(1))
                * (resistance.group(2).toLowerCase(Locale.ROOT).startsWith("k") ? 1000 : 1);
        double f = Double.parseDouble(frequency.group(1))
                * (frequency.group(2).toLowerCase(Locale.ROOT).startsWith("k") ? 1000 : 1);
        return designRcLowPass(r, f);
    }

    public String generate(CircuitIr ir) {
        validator.validate(ir);
        StringBuilder result = new StringBuilder("* Circuit IR v" + ir.schemaVersion() + "\n");
        for (CircuitIr.Component component : ir.components()) {
            result.append(component.name()).append(' ').append(component.pins().get(0)).append(' ')
                    .append(component.pins().get(1)).append(' ');
            if (component.kind().equals("V")) result.append("AC ");
            result.append(decimal(component.valueSi())).append('\n');
        }
        CircuitIr.Analysis analysis = ir.analysis();
        result.append(".ac dec ").append(analysis.pointsPerDecade()).append(' ')
                .append(decimal(analysis.startHz())).append(' ')
                .append(decimal(analysis.stopHz())).append("\n.end\n");
        return result.toString();
    }

    public CircuitView withResistance(CircuitIr ir, String componentName, double resistanceOhm) {
        return withComponentValue(ir, componentName, "R", resistanceOhm);
    }

    public CircuitView withCapacitance(CircuitIr ir, String componentName, double capacitanceFarad) {
        return withComponentValue(ir, componentName, "C", capacitanceFarad);
    }

    private CircuitView withComponentValue(CircuitIr ir, String componentName,
                                           String kind, double valueSi) {
        validator.validate(ir);
        if (componentName == null || !componentName.matches("(?i)" + kind + "[A-Z0-9_]+")
                || !Double.isFinite(valueSi) || valueSi <= 0) {
            throw new CircuitInputException("Component name and positive SI value are required");
        }
        String normalizedName = componentName.toUpperCase(Locale.ROOT);
        boolean found = ir.components().stream().anyMatch(c -> c.name().equals(normalizedName)
                && c.kind().equals(kind));
        if (!found) throw new CircuitInputException("Component is not present in the circuit");
        List<CircuitIr.Component> changed = ir.components().stream().map(c ->
                c.name().equals(normalizedName)
                        ? new CircuitIr.Component(c.name(), c.kind(), c.pins(), valueSi, c.unit())
                        : c).toList();
        return importNetlist(generate(new CircuitIr(ir.schemaVersion(), ir.type(), changed,
                ir.nodes(), ir.analysis())));
    }

    private Double cutoffHz(CircuitIr ir) {
        if (!ir.type().equals("RC_LOW_PASS")) return null;
        double resistance = ir.components().stream().filter(c -> c.kind().equals("R"))
                .findFirst().orElseThrow().valueSi();
        double capacitance = ir.components().stream().filter(c -> c.kind().equals("C"))
                .findFirst().orElseThrow().valueSi();
        return 1.0 / (2 * Math.PI * resistance * capacitance);
    }

    private String decimal(double value) {
        return String.format(Locale.ROOT, "%.12g", value);
    }

    public record CircuitView(CircuitIr ir, String netlist, Double calculatedCutoffHz,
                              String verification) {}
}
