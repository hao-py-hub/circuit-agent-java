package com.analog.circuit.circuit;

/** A fixed, labeled parser fixture set; independent of Spring and infrastructure. */
public final class CircuitParserMetricExperiment {
    private static final String BASE = "* RC\nV1 IN 0 AC 1\nR1 IN OUT 10k\nC1 OUT 0 15.9n\n.ac dec 20 10 100k\n.end\n";

    public static void main(String[] args) {
        CircuitParser parser = new CircuitParser();
        int accepted = 0;
        int blocked = 0;
        for (int i = 1; i <= 20; i++) {
            String valid = BASE.replace("10k", (5 + i) + "k")
                    .replace("15.9n", (10 + i) + "n");
            try {
                if (parser.parse(valid).type().equals("RC_LOW_PASS")) accepted++;
            } catch (CircuitInputException ignored) { }
        }
        String[] invalid = {
                BASE.replace(".end", ""),
                BASE.replace(".ac dec 20 10 100k", ""),
                BASE.replace("10k", "-10k"),
                BASE.replace("10k", "0"),
                BASE.replace("15.9n", "-15.9n"),
                BASE.replace("15.9n", "0"),
                BASE.replace("IN OUT", "OUT OUT"),
                BASE.replace("OUT 0", "OUT OUT"),
                BASE.replace("AC 1", "DC 1"),
                BASE.replace("AC 1", "AC 0"),
                BASE.replace(".ac dec 20 10 100k", ".ac dec 20 100k 10"),
                BASE.replace(".ac dec 20", ".ac dec 0"),
                BASE.replace(".ac dec 20", ".ac dec 1001"),
                BASE.replace("R1 IN OUT 10k", "R1 IN OUT 10k\nR1 IN OUT 2k"),
                BASE.replace(".end", ".include model.lib\n.end"),
                BASE.replace(".end", ".control\n.end"),
                BASE.replace(".end", ".param X=1\n.end"),
                BASE.replace(".end", ".end\nR2 IN OUT 1k"),
                BASE.replace("R1 IN OUT", "R1 IN-1 OUT"),
                BASE.replace(".ac dec 20", ".ac lin 20")
        };
        for (String sample : invalid) {
            try { parser.parse(sample); }
            catch (CircuitInputException ignored) { blocked++; }
        }
        System.out.printf("validAccepted=%d/20 invalidBlocked=%d/%d%n", accepted, blocked, invalid.length);
        if (accepted != 20 || blocked != invalid.length) throw new AssertionError("Parser fixture mismatch");
    }
}
