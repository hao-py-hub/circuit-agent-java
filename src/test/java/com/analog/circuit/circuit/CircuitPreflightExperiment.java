package com.analog.circuit.circuit;

/** Fixed fixture experiment; runnable with javac without Spring or JUnit. */
public final class CircuitPreflightExperiment {
    private static final String VALID = "* RC low pass\nV1 IN 0 AC 1\nR1 IN OUT 10k\nC1 OUT 0 15.9n\n.ac dec 100 10 100k\n.end\n";

    public static void main(String[] args) {
        CircuitParser parser = new CircuitParser();
        String[] valid = {
                VALID,
                VALID.replace("10k", "20k"),
                VALID.replace("15.9n", "22n")
        };
        String[] invalid = {
                VALID.replace(".end", ""),
                VALID.replace(".ac dec 100 10 100k", ""),
                VALID.replace("R1 IN OUT 10k", "R1 IN OUT -10k"),
                VALID.replace("C1 OUT 0 15.9n", "C1 OUT OUT 15.9n"),
                VALID.replace("V1 IN 0 AC 1", "V1 IN 0 DC 1"),
                VALID.replace(".ac dec 100 10 100k", ".ac dec 100 100k 10"),
                VALID.replace("R1 IN OUT 10k", "R1 IN OUT 10k\nR1 IN OUT 2k"),
                VALID.replace(".end", ".include model.lib\n.end"),
                VALID.replace(".end", ".end\nR2 IN OUT 1k"),
                VALID.replace("V1 IN 0 AC 1", "V1 IN 0 AC 0")
        };
        int acceptedValid = 0;
        int blockedInvalid = 0;
        for (String sample : valid) {
            try { parser.parse(sample); acceptedValid++; }
            catch (CircuitInputException ignored) { }
        }
        for (String sample : invalid) {
            try { parser.parse(sample); }
            catch (CircuitInputException ignored) { blockedInvalid++; }
        }
        System.out.printf("validAccepted=%d/%d invalidBlocked=%d/%d%n",
                acceptedValid, valid.length, blockedInvalid, invalid.length);
        if (acceptedValid != valid.length || blockedInvalid != invalid.length) {
            throw new AssertionError("Preflight fixture experiment failed");
        }
    }
}
