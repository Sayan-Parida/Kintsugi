package dev.kintsugi.orchestrator;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.kintsugi.shirudo.VerificationPolicy;
import java.io.*;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

@org.junit.jupiter.api.condition.EnabledOnOs(org.junit.jupiter.api.condition.OS.LINUX)
class DoctorCommandTest {
    @TempDir Path root;
    final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    final ObjectMapper json = new ObjectMapper();
    Path proc() throws IOException {
        Path proc = root.resolve("proc");
        Files.createDirectories(proc.resolve("self/ns"));
        Files.createDirectories(proc.resolve("sys/kernel/random"));
        for (String file : List.of("stat", "status", "cmdline", "environ"))
            Files.writeString(proc.resolve("self/" + file), "private-proc-data");
        Files.writeString(proc.resolve("sys/kernel/random/boot_id"), "fake");
        Files.createSymbolicLink(proc.resolve("self/exe"), root.resolve("java"));
        Files.createSymbolicLink(proc.resolve("self/ns/pid"), Path.of("pid:[1]"));
        Files.createSymbolicLink(proc.resolve("self/ns/mnt"), Path.of("mnt:[2]"));
        return proc;
    }
    int run(Path proc, boolean linux, String... args) {
        bytes.reset();
        return new AssessmentCli(proc, linux).run(args, new PrintStream(bytes));
    }
    @Test void cleanObservationDoesNotRequireShirudoOrProfile() throws Exception {
        assertEquals(0, run(proc(), true, "doctor", "--shirudo-dir=" + root.resolve("absent"), "--json"));
        var result = json.readTree(bytes.toByteArray());
        assertFalse(result.path("trustVerified").asBoolean());
        assertEquals(7, result.path("checks").size());
        assertEquals("NOT_CONFIGURED", result.path("checks").get(6).path("status").asText());
        assertFalse(bytes.toString().contains("private-proc-data"));
        assertFalse(bytes.toString().contains(root.toString()));
    }
    @Test void inaccessibleProcfsAndUnsupportedPlatformAreNotReady() throws Exception {
        Path proc = proc();
        Files.delete(proc.resolve("self/environ"));
        assertEquals(3, run(proc, true, "doctor", "--json"));
        assertTrue(bytes.toString().contains("procfs_self_inaccessible"));
        assertEquals(3, run(proc, false, "doctor", "--json"));
        assertTrue(bytes.toString().contains("linux_required"));
    }
    @Test void localArtifactIsOnlyAvailabilityAndTerminalExplainsLimits() throws Exception {
        Path shields = Files.createDirectory(root.resolve("shields"));
        Files.writeString(shields.resolve("java-base64.jar"), "not-a-valid-signed-shield");
        var checks = DoctorCommand.inspect(proc(), true, shields, null);
        assertEquals("local_artifact_readable", checks.get(4).reason());
        assertTrue(checks.get(4).guidance().contains("not signature"));
        assertEquals("local_artifact_unavailable", checks.get(5).reason());
        assertEquals(0, run(root.resolve("proc"), true, "doctor", "--shirudo-dir=" + shields));
        assertTrue(bytes.toString().contains("trust and protection remain UNKNOWN"));
    }
    @Test void missingAndInvalidProfilesAndOptionsHaveSafeActionableErrors() throws Exception {
        Path proc = proc();
        assertEquals(2, run(proc, true, "doctor", "--profile=" + root.resolve("private-missing"), "--json"));
        assertTrue(bytes.toString().contains("existing operator profile"));
        assertFalse(bytes.toString().contains("private-missing"));
        Path invalid = root.resolve("secret-profile");
        Files.writeString(invalid, "{\"password\":\"do-not-leak\"}");
        assertEquals(2, run(proc, true, "doctor", "--profile=" + invalid, "--json"));
        assertTrue(bytes.toString().contains("examples/operator-profile.example.json"));
        assertFalse(bytes.toString().contains("do-not-leak"));
        assertEquals(2, run(proc, true, "doctor", "--shirudo-dir=relative", "--json"));
        assertEquals(2, run(proc, true, "doctor", "--pid=1", "--json"));
        assertEquals(2, run(proc, true, "doctor", "--json", "--json"));
    }
    OperatorProfile profile(Path executable, Path evidence, boolean fresh) {
        String digest = "a".repeat(64);
        var policy = new VerificationPolicy("000b" + digest, digest, digest, digest, digest, 8, Map.of(0, digest));
        Instant start = Instant.now().minusSeconds(fresh ? 1 : 120);
        return new OperatorProfile(executable.toString(), evidence.toString(), "ab".repeat(16), policy,
                new OperatorProfile.InstantFields(start.toString(), start.plusSeconds(30).toString()), null);
    }
    @Test void configuredVerifierIsNeverExecutedAndQuoteContentsAreNeverRead() throws Exception {
        Path marker = root.resolve("must-not-exist");
        Path verifier = root.resolve("private-verifier");
        Files.writeString(verifier, "#!/bin/sh\ntouch '" + marker + "'\nexit 99\n");
        assertTrue(verifier.toFile().setExecutable(true));
        Path evidence = root.resolve("private-evidence");
        // Intentionally invalid quote: doctor checks only regular-file readability.
        Files.writeString(evidence, "SECRET-QUOTE-NOT-VERIFIED");
        Path profile = root.resolve("profile.json");
        json.writeValue(profile.toFile(), profile(verifier, evidence, true));
        assertEquals(0, run(proc(), true, "doctor", "--profile=" + profile, "--json"));
        assertEquals(9, json.readTree(bytes.toByteArray()).path("checks").size());
        assertTrue(bytes.toString().contains("file_readable_not_verified"));
        assertFalse(bytes.toString().contains("SECRET-QUOTE"));
        assertFalse(bytes.toString().contains("private-verifier"));
        assertFalse(Files.exists(marker));
    }
    @Test void expiredWindowAndMissingVerifierOrEvidenceAreExplicitErrors() throws Exception {
        var checks = DoctorCommand.inspect(proc(), true, root.resolve("none"),
                profile(root.resolve("absent-verifier"), root.resolve("absent-evidence"), false));
        assertEquals("verifier_executable_unavailable", checks.get(6).reason());
        assertEquals("evidence_file_unavailable", checks.get(7).reason());
        assertEquals("challenge_window_invalid", checks.get(8).reason());
        assertTrue(checks.subList(6, 9).stream().allMatch(c -> c.status().equals("ERROR")));
    }
    @Test void deniedSelfReadAndNonexecutableVerifierAreNotReady() throws Exception {
        Path proc = proc();
        Path status = proc.resolve("self/status");
        var permissions = Files.getPosixFilePermissions(status);
        Files.setPosixFilePermissions(status, Set.of());
        try {
            // Unprivileged Linux environment; root cannot exercise this permission refusal.
            org.junit.jupiter.api.Assumptions.assumeFalse(Files.isReadable(status));
            assertEquals(3, run(proc, true, "doctor", "--json"));
            assertTrue(bytes.toString().contains("procfs_self_inaccessible"));
        } finally { Files.setPosixFilePermissions(status, permissions); }
        Path executable = root.resolve("nonexecutable");
        Files.writeString(executable, "no executable permissions");
        Files.setPosixFilePermissions(executable, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));
        var checks = DoctorCommand.inspect(proc, true, root.resolve("none"),
                profile(executable, root, true));
        assertEquals("ERROR", checks.get(6).status());
        assertEquals("ERROR", checks.get(7).status());
    }
    @Test void exampleCannotBecomeAnAcceptedProfileAndOutputFailuresAreIncomplete() throws Exception {
        Path example = Path.of("../examples/operator-profile.example.json");
        assertEquals(2, run(proc(), true, "doctor", "--profile=" + example, "--json"));
        PrintStream broken = new PrintStream(new OutputStream() {
            public void write(int b) throws IOException { throw new IOException("private-error"); }
        });
        assertEquals(3, new AssessmentCli(root.resolve("proc"), true).run(new String[]{"doctor"}, broken));
    }
}
