package dev.kintsugi.linux;

import dev.kintsugi.assurance.CoverageAssessment.Activation;
import dev.kintsugi.assurance.CoverageAssessment.Identity;
import dev.kintsugi.assurance.CoverageAssessment.Startup;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.io.ByteArrayOutputStream;

/** Passive inspection in the observer's procfs view. Raw arguments and environment are discarded. */
public final class JvmStartupInspector {
    private final Path proc;
    private static final int READ_LIMIT = 1024 * 1024;
    private final byte[] readBuffer = new byte[4096];

    public JvmStartupInspector(Path proc) {
        this.proc = proc;
    }

    public Identity identity(long pid) throws IOException {
        Identity first = readIdentity(pid);
        if (!first.equals(readIdentity(pid))) throw new IOException("Process identity changed during read");
        return first;
    }

    private Identity readIdentity(long pid) throws IOException {
        Path base = proc.resolve(Long.toString(pid));
        String stat = read(base.resolve("stat"));
        String uid = read(base.resolve("status")).lines().filter(line -> line.startsWith("Uid:"))
                .findFirst().orElseThrow(() -> new IOException("UID unavailable")).substring(4).strip();
        var executable = Files.readAttributes(base.resolve("exe"), "unix:dev,ino");
        return new Identity(read(proc.resolve("sys/kernel/random/boot_id")).strip(),
                Files.readSymbolicLink(base.resolve("ns/pid")).toString(),
                Files.readSymbolicLink(base.resolve("ns/mnt")).toString(), pid,
                JvmInventory.startTicks(stat), Files.readSymbolicLink(base.resolve("exe")).toString(),
                ((Number) executable.get("dev")).longValue(),
                ((Number) executable.get("ino")).longValue(), uid);
    }

    public Startup inspect(JvmInventory.Snapshot inventory, JvmInventory.Candidate candidate, Path expectedAgent) {
        return inspectBatch(inventory, candidate, java.util.List.of(expectedAgent)).getFirst();
    }

    /** One fresh, identity-bracketed procfs read for up to two shield observations; no evidence cache. */
    public java.util.List<Startup> inspectBatch(JvmInventory.Snapshot inventory,
            JvmInventory.Candidate candidate, java.util.List<Path> expectedAgents) {
        var agents = java.util.List.copyOf(expectedAgents);
        if (agents.isEmpty() || agents.size() > 2 || agents.stream().anyMatch(p -> !p.isAbsolute()))
            throw new IllegalArgumentException("One or two absolute agent paths required");
        Identity before = null;
        try {
            before = identity(candidate.pid());
            if (!before.bootId().equals(inventory.bootId()) || before.startTicks() != candidate.startTicks()) {
                return java.util.Collections.nCopies(agents.size(), new Startup(null, Activation.UNKNOWN, Instant.now()));
            }
            Path base = proc.resolve(Long.toString(candidate.pid()));
            String command = read(base.resolve("cmdline"));
            String environment = read(base.resolve("environ"));
            if (!before.equals(identity(candidate.pid()))) {
                return java.util.Collections.nCopies(agents.size(), new Startup(null, Activation.UNKNOWN, Instant.now()));
            }
            var at = Instant.now();
            var result = new java.util.ArrayList<Startup>(agents.size());
            for (Path agent : agents) result.add(new Startup(before, classify(command, environment, agent), at));
            return java.util.List.copyOf(result);
        } catch (IOException | IllegalArgumentException | UnsupportedOperationException | SecurityException inaccessible) {
            return java.util.Collections.nCopies(agents.size(), new Startup(before, Activation.INACCESSIBLE, Instant.now()));
        }
    }

    static Activation classify(String command, String environment, Path expectedAgent) {
        var options = new AgentOptions("-javaagent:" + expectedAgent);
        // Arguments after the launcher main/JAR remain clues only, exactly as before.
        for (int start = 0; start < command.length();) {
            int end = command.indexOf('\0', start);
            if (end < 0) end = command.length();
            options.accept(command, start, end);
            start = end + 1;
        }
        for (int start = 0; start < environment.length();) {
            int end = environment.indexOf('\0', start);
            if (end < 0) end = environment.length();
            for (String key : OPTION_VARIABLES) {
                if (!environment.startsWith(key, start)) continue;
                int valueStart = start + key.length();
                for (int i = valueStart; i < end; i++) {
                    char value = environment.charAt(i);
                    if (value == '\'' || value == '"') return Activation.UNKNOWN;
                }
                int position = valueStart;
                while (position < end) {
                    while (position < end && JvmInventory.whitespace(environment.charAt(position))) position++;
                    int token = position;
                    while (position < end && !JvmInventory.whitespace(environment.charAt(position))) position++;
                    options.accept(environment, token, position);
                }
            }
            start = end + 1;
        }
        return options.matches > 1 || options.other ? Activation.CONFLICTING_OPTIONS
                : options.matches == 1 ? Activation.EXPECTED_OPTION : Activation.OPTION_ABSENT;
    }

    private static final String[] OPTION_VARIABLES = {"JAVA_TOOL_OPTIONS=", "JDK_JAVA_OPTIONS=", "_JAVA_OPTIONS="};

    private static final class AgentOptions {
        private final String expected;
        private int matches;
        private boolean other;

        AgentOptions(String expected) { this.expected = expected; }

        void accept(String value, int start, int end) {
            int length = end - start;
            if (length < "-javaagent:".length() || !value.startsWith("-javaagent:", start)) return;
            if (length >= expected.length() && value.regionMatches(start, expected, 0, expected.length())
                    && (length == expected.length() || value.charAt(start + expected.length()) == '=')) matches++;
            else other = true;
        }
    }

    /** Reuse only scratch bytes, never identity, environment or startup evidence. */
    private synchronized String read(Path file) throws IOException {
        try (var input = Files.newInputStream(file)) {
            int size = input.readNBytes(readBuffer, 0, readBuffer.length);
            if (size < readBuffer.length) return new String(readBuffer, 0, size, StandardCharsets.UTF_8);
            int next = input.read();
            if (next < 0) return new String(readBuffer, 0, size, StandardCharsets.UTF_8);
            var bytes = new ByteArrayOutputStream(readBuffer.length * 2);
            bytes.write(readBuffer, 0, size);
            bytes.write(next);
            for (int count; (count = input.readNBytes(readBuffer, 0, readBuffer.length)) > 0;) {
                if (bytes.size() + count > READ_LIMIT) throw new IOException("Procfs read limit");
                bytes.write(readBuffer, 0, count);
            }
            return bytes.toString(StandardCharsets.UTF_8);
        } finally {
            java.util.Arrays.fill(readBuffer, (byte) 0);
        }
    }
}
