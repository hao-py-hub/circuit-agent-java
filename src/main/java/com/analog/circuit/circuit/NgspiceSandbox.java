package com.analog.circuit.circuit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Semaphore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Runs only generated RC AC netlists inside a resource-limited, networkless container. */
@Service
public class NgspiceSandbox {
    private static final Logger log = LoggerFactory.getLogger(NgspiceSandbox.class);
    private final Semaphore slots = new Semaphore(2);
    private final CircuitService circuits;
    private final Path workRoot;
    private final String image;
    private final Duration timeout;
    private final int memoryMb;

    public String executionEnvironment() {
        try {
            Process process = new ProcessBuilder("docker", "image", "inspect", "--format", "{{.Id}}", image)
                    .redirectErrorStream(true).start();
            boolean finished = process.waitFor(5, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                throw new IOException("Docker image inspection timed out");
            }
            String imageId = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
            if (process.exitValue() != 0 || !imageId.startsWith("sha256:")) {
                throw new IOException("ngspice image is unavailable: " + imageId);
            }
            return "rc-ac-v2|" + imageId + "|memory=" + memoryMb
                    + "m|cpu=1|pids=64|timeout=" + timeout.toSeconds();
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "ngspice execution environment unavailable", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "ngspice execution environment interrupted", exception);
        }
    }

    public boolean evidenceExists(String runId, String inputHash, String logHash, String gainHash) {
        if (runId == null || !runId.matches("[0-9a-f-]{36}")) return false;
        Path directory = workRoot.resolve(runId).normalize();
        if (!directory.startsWith(workRoot)) return false;
        try {
            return inputHash != null && inputHash.equals(sha256(directory.resolve("circuit.cir")))
                    && logHash != null && logHash.equals(sha256(directory.resolve("ngspice.log")))
                    && gainHash != null && gainHash.equals(sha256(directory.resolve("gain.dat")));
        } catch (IOException exception) {
            return false;
        }
    }

    public Evidence readEvidence(String runId, String inputHash, String logHash, String gainHash) {
        if (!evidenceExists(runId, inputHash, logHash, gainHash)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Simulation artifacts are missing or changed");
        }
        Path directory = workRoot.resolve(runId).normalize();
        try {
            List<Sample> samples = readGain(directory.resolve("gain.dat"));
            if (samples.size() < 3) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Simulation waveform is incomplete");
            }
            return new Evidence(runId, Files.readString(directory.resolve("circuit.cir"), StandardCharsets.US_ASCII),
                    inputHash, logHash, gainHash, samples);
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Simulation artifacts cannot be read", exception);
        }
    }

    public NgspiceSandbox(CircuitService circuits,
                          @Value("${app.simulation.work-root:target/simulation-runs}") String workRoot,
                          @Value("${app.simulation.image:circuit-ngspice:local}") String image,
                          @Value("${app.simulation.timeout-seconds:20}") long timeoutSeconds,
                          @Value("${app.simulation.memory-mb:128}") int memoryMb) {
        if (memoryMb < 16 || memoryMb > 512 || timeoutSeconds < 1 || timeoutSeconds > 300) {
            throw new IllegalArgumentException("Sandbox memory must be 16-512 MB and timeout 1-300 seconds");
        }
        this.circuits = circuits;
        this.workRoot = Path.of(workRoot).toAbsolutePath().normalize();
        this.image = image;
        this.timeout = Duration.ofSeconds(timeoutSeconds);
        this.memoryMb = memoryMb;
    }

    public SimulationResult runRcAc(String netlist) {
        CircuitService.CircuitView view = circuits.importNetlist(netlist);
        CircuitIr ir = view.ir();
        if (!ir.type().equals("RC_LOW_PASS")) {
            throw new CircuitInputException("Sandbox simulation currently supports RC low-pass circuits only");
        }
        if (!slots.tryAcquire()) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Two sandbox simulations are already running");
        }
        String runId = UUID.randomUUID().toString();
        String containerName = "circuit-sim-" + runId;
        boolean containerRemoved = false;
        boolean interrupted = false;
        try {
            Files.createDirectories(workRoot);
            Path runDirectory = Files.createDirectory(workRoot.resolve(runId));
            Path input = runDirectory.resolve("circuit.cir");
            Path log = runDirectory.resolve("ngspice.log");
            Path gain = runDirectory.resolve("gain.dat");
            Path stdout = runDirectory.resolve("docker.stdout");
            Path stderr = runDirectory.resolve("docker.stderr");
            Files.writeString(input, simulationNetlist(ir), StandardCharsets.US_ASCII);

            String memoryLimit = memoryMb + "m";
            List<String> command = List.of("docker", "run", "--name", containerName,
                    "--network", "none", "--memory", memoryLimit, "--memory-swap", memoryLimit,
                    "--cpus", "1", "--ulimit", "fsize=10485760:10485760",
                    "--pids-limit", "64", "--read-only", "--cap-drop", "ALL",
                    "--security-opt", "no-new-privileges", "--tmpfs", "/tmp:rw,noexec,nosuid,size=16m",
                    "--mount", "type=bind,source=" + runDirectory + ",target=/work",
                    image, "-b", "-o", "/work/ngspice.log", "/work/circuit.cir");
            Process process = new ProcessBuilder(command)
                    .redirectOutput(stdout.toFile()).redirectError(stderr.toFile()).start();
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                containerRemoved = removeContainer(containerName);
                throw new SandboxTimeoutException(runId, SandboxTimeoutException.observedPhase(log));
            }
            if (process.exitValue() != 0 && wasOomKilled(containerName)) {
                throw new SandboxResourceLimitException(runId);
            }
            if (process.exitValue() != 0 || !Files.isRegularFile(log) || !Files.isRegularFile(gain)) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                        "ngspice sandbox failed; runId=" + runId);
            }
            List<Sample> samples = readGain(gain);
            if (samples.size() < 3) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                        "ngspice produced insufficient AC data; runId=" + runId);
            }
            String banner = Files.readString(stdout, StandardCharsets.UTF_8);
            String version = banner.lines().filter(line -> line.contains("ngspice-")).findFirst()
                    .map(String::strip).orElse("ngspice version unavailable");
            return new SimulationResult(runId, "SIMULATION_VERIFIED", version, samples.size(),
                    crossing(samples), sha256(input), sha256(log), sha256(gain), samples);
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "ngspice sandbox unavailable: " + exception.getMessage(), exception);
        } catch (InterruptedException exception) {
            interrupted = true;
            containerRemoved = removeContainer(containerName);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "ngspice sandbox interrupted", exception);
        } finally {
            if (!containerRemoved) removeContainer(containerName);
            slots.release();
            if (interrupted) Thread.currentThread().interrupt();
        }
    }

    private boolean wasOomKilled(String containerName) {
        try {
            Process inspect = new ProcessBuilder("docker", "inspect", "--format",
                    "{{.State.OOMKilled}}", containerName).redirectErrorStream(true).start();
            if (!inspect.waitFor(5, TimeUnit.SECONDS)) {
                inspect.destroyForcibly();
                return false;
            }
            return inspect.exitValue() == 0 && new String(inspect.getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8).strip().equals("true");
        } catch (IOException | InterruptedException exception) {
            if (exception instanceof InterruptedException) Thread.currentThread().interrupt();
            return false;
        }
    }

    private String simulationNetlist(CircuitIr ir) {
        CircuitIr.Component source = ir.components().stream().filter(c -> c.kind().equals("V"))
                .findFirst().orElseThrow();
        CircuitIr.Component capacitor = ir.components().stream().filter(c -> c.kind().equals("C"))
                .findFirst().orElseThrow();
        String input = source.pins().get(0);
        String output = capacitor.pins().get(0).equals("0")
                ? capacitor.pins().get(1) : capacitor.pins().get(0);
        String base = circuits.generate(ir);
        int analysisStart = base.indexOf(".ac dec ");
        String components = base.substring(0, analysisStart);
        CircuitIr.Analysis ac = ir.analysis();
        return components + ".control\nset wr_singlescale\nac dec " + ac.pointsPerDecade()
                + " " + ac.startHz() + " " + ac.stopHz()
                + "\nlet gain = mag(v(" + output + ")/v(" + input + "))"
                + "\nwrdata /work/gain.dat gain\nquit\n.endc\n.end\n";
    }

    private List<Sample> readGain(Path file) throws IOException {
        List<Sample> samples = new ArrayList<>();
        for (String line : Files.readAllLines(file, StandardCharsets.US_ASCII)) {
            String[] fields = line.strip().split("\\s+");
            if (fields.length != 2) continue;
            try {
                double frequency = Double.parseDouble(fields[0]);
                double magnitude = Double.parseDouble(fields[1]);
                if (Double.isFinite(frequency) && frequency > 0
                        && Double.isFinite(magnitude) && magnitude >= 0) {
                    samples.add(new Sample(frequency, magnitude));
                }
            } catch (NumberFormatException ignored) {
                // Other ngspice output lines are not waveform samples.
            }
        }
        return List.copyOf(samples);
    }

    private Double crossing(List<Sample> samples) {
        double target = samples.getFirst().magnitude() / Math.sqrt(2);
        for (int i = 1; i < samples.size(); i++) {
            Sample before = samples.get(i - 1);
            Sample after = samples.get(i);
            if (before.magnitude() >= target && after.magnitude() <= target) {
                double fraction = (before.magnitude() - target)
                        / (before.magnitude() - after.magnitude());
                return before.frequencyHz() + fraction * (after.frequencyHz() - before.frequencyHz());
            }
        }
        return null;
    }

    private String sha256(Path file) throws IOException {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private boolean removeContainer(String name) {
        try {
            Process cleanup = new ProcessBuilder("docker", "rm", "-f", name)
                    .redirectErrorStream(true).start();
            if (!cleanup.waitFor(5, TimeUnit.SECONDS)) {
                cleanup.destroyForcibly();
                log.warn("Timed out removing ngspice container {}", name);
                return false;
            }
            String output = new String(cleanup.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (cleanup.exitValue() == 0 || output.contains("No such container")) return true;
            log.warn("Could not remove ngspice container {}: {}", name, output.strip());
        } catch (IOException | InterruptedException exception) {
            if (exception instanceof InterruptedException) Thread.currentThread().interrupt();
            log.warn("Could not remove ngspice container {}", name, exception);
        }
        return false;
    }

    public record Sample(double frequencyHz, double magnitude) {}
    public record Evidence(String runId, String executedNetlist, String netlistSha256,
                           String logSha256, String gainSha256, List<Sample> gainSamples) {}
    public record SimulationResult(String runId, String verification, String engineVersion,
                                   int sampleCount, Double simulatedCutoffHz,
                                   String netlistSha256, String logSha256, String gainSha256,
                                   List<Sample> gainSamples) {}
}
