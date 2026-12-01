package dev.kintsugi.fixtures;

import com.sun.management.HotSpotDiagnosticMXBean;
import java.io.*;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;

/** Fixed read-only Base64 checks. Never exercises the candidate with AVX-512 enabled. */
public final class Base64ShieldFixture {
    private static final String GUARD = "Rejected Base64 x64 tail-underflow candidate";
    private static final String CANDIDATE = "A".repeat(64) + "A=";
    private Base64ShieldFixture() {}

    public static void main(String[] args) throws Exception {
        if (args.length != 1 || !args[0].matches("[A-Za-z0-9_-]{1,40}"))
            throw new IllegalArgumentException("Supply one fixture instance label");
        var process = ProcessHandle.current();
        String identity = "label=" + args[0] + "\tinstance=" + UUID.randomUUID() + "\tpid=" + process.pid()
                + "\tstarted=" + process.info().startInstant().map(Instant::toString).orElse("unavailable")
                + "\tboot=" + linuxValue("sys/kernel/random/boot_id")
                + "\tpid_namespace=" + namespace() + "\tstart_ticks=" + startTicks();
        String metadata = "\tshield=java-base64\tfixture=base64-tail-v1\tjava_feature=" + Runtime.version().feature()
                + "\tarchitecture=" + architecture();
        var used = new HashSet<UUID>();
        try (var input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            var output = new PrintWriter(System.out, true, StandardCharsets.UTF_8);
            output.println("event=ready\t" + identity + metadata + "\tsafety=" + safety());
            for (String line; (line = boundedLine(input)) != null;) {
                if (line.equals("QUIT")) { output.println("event=stopped\t" + identity); return; }
                String[] fields = line.split(" ", -1);
                if (fields.length != 4 || !fields[0].equals("CHECK") || !fields[2].equals("java-base64")
                        || !fields[3].matches("[0-9a-f]{64}")) {
                    output.println("event=error\treason=expected_bound_CHECK");
                    continue;
                }
                UUID nonce;
                try {
                    nonce = UUID.fromString(fields[1]);
                    if (!nonce.toString().equals(fields[1])) throw new IllegalArgumentException();
                } catch (IllegalArgumentException invalid) {
                    output.println("event=error\treason=invalid_nonce"); continue;
                }
                if (used.size() >= 10000 || !used.add(nonce)) {
                    output.println("event=error\treason=nonce_reused_or_limit"); continue;
                }
                String lane = safety();
                String control = control();
                String discriminator = probe(lane.equals("avx_le_2"));
                String after = control();
                boolean healthy = control.equals("decoded") && after.equals("decoded") && lane.equals("avx_le_2");
                String behavior = healthy && discriminator.equals("guard_exception") ? "guard_observed"
                        : healthy && discriminator.equals("jdk_rejection") ? "baseline_observed" : "inconclusive";
                // The digest is a challenge binding echo, never an independently trusted reference.
                output.println("event=check\t" + identity + metadata + "\tsafety=" + lane + "\tnonce=" + nonce
                        + "\tdigest=" + fields[3] + "\tat=" + Instant.now() + "\tcontrol=" + control
                        + "\tafter_control=" + after + "\thealth=" + (healthy ? "ok" : "failed")
                        + "\tdiscriminator=" + discriminator + "\tbehavior=" + behavior);
            }
        }
    }

    static String probe(boolean safe) {
        if (!safe || !safety().equals("avx_le_2")) return "safety_blocked";
        try {
            Base64.getDecoder().decode(CANDIDATE);
            return "unexpected_decoded";
        } catch (IllegalArgumentException rejected) {
            return rejection(rejected.getMessage());
        } catch (RuntimeException failed) { return "other_error"; }
    }

    static String rejection(String message) {
        if (GUARD.equals(message)) return "guard_exception";
        if ("Input byte array has wrong 4-byte ending unit".equals(message)
                || "Last unit does not have enough valid bits".equals(message)) return "jdk_rejection";
        return "other_rejection";
    }

    private static String control() {
        try {
            return Arrays.equals("kintsugi-control".getBytes(StandardCharsets.US_ASCII),
                    Base64.getDecoder().decode("a2ludHN1Z2ktY29udHJvbA==")) ? "decoded" : "unexpected_value";
        } catch (RuntimeException failure) { return "error"; }
    }

    static boolean safeConfiguration(String arch, String avx) {
        if (!"amd64".equals(arch) && !"x86_64".equals(arch)) return false;
        try { int value = Integer.parseInt(avx); return value >= 0 && value <= 2; }
        catch (RuntimeException invalid) { return false; }
    }

    private static String architecture() {
        String arch = System.getProperty("os.arch");
        return arch.equals("amd64") || arch.equals("x86_64") ? "x86_64" : "unsupported";
    }

    private static String safety() {
        try {
            var bean = ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean.class);
            return bean != null && safeConfiguration(System.getProperty("os.arch"), bean.getVMOption("UseAVX").getValue())
                    ? "avx_le_2" : "safety_blocked";
        } catch (RuntimeException invalid) { return "safety_blocked"; }
    }

    private static String boundedLine(Reader input) throws IOException {
        var line = new StringBuilder();
        for (int c; (c = input.read()) >= 0;) {
            if (c == '\n') return line.toString();
            if (c == '\r') {
                if (input.read() == '\n') return line.toString();
                throw new IOException("Invalid command framing");
            }
            if (line.length() >= 256) throw new IOException("Fixture command limit");
            line.append((char) c);
        }
        if (!line.isEmpty()) throw new IOException("Unterminated fixture command");
        return null;
    }

    private static String linuxValue(String file) {
        try { return Files.readString(Path.of("/proc").resolve(file)).strip(); }
        catch (IOException failure) { return "unavailable"; }
    }
    private static String namespace() {
        try { return Files.readSymbolicLink(Path.of("/proc/self/ns/pid")).toString(); }
        catch (IOException failure) { return "unavailable"; }
    }
    private static String startTicks() {
        String stat = linuxValue("self/stat");
        int end = stat.lastIndexOf(')');
        if (end < 0) return "unavailable";
        String[] fields = stat.substring(end + 1).strip().split("\\s+");
        return fields.length >= 20 ? fields[19] : "unavailable";
    }
}
