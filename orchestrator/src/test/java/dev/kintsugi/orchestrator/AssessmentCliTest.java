package dev.kintsugi.orchestrator;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.*;
import java.nio.file.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class AssessmentCliTest {
    @TempDir Path dir;
    final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    final ObjectMapper json = new ObjectMapper();

    int run(boolean linux, String... args) {
        bytes.reset();
        return new AssessmentCli(dir, linux).run(args, new PrintStream(bytes));
    }

    @Test void helpAndUsageErrorsDoNotEchoArguments() {
        assertEquals(0, run(false, "--help"));
        assertTrue(bytes.toString().contains("verify-host"));
        assertEquals(2, run(false, "assess", "--token=private", "--json"));
        assertFalse(bytes.toString().contains("private"));
        assertEquals(2, run(false, "verify-host"));
        assertEquals(2, run(false, "inventory", "--json", "--json"));
    }

    @Test void discoversAndReportsMissingTarget() throws Exception {
        Files.createDirectories(dir.resolve("sys/kernel/random"));
        Files.writeString(dir.resolve("sys/kernel/random/boot_id"), "test-boot");
        assertEquals(0, run(true, "inventory", "--json"));
        assertEquals(0, json.readTree(bytes.toByteArray()).required("jvms").size());
        assertEquals(3, run(true, "assess", "--pid=42", "--shield=java-sql-inj", "--digest=" + "b".repeat(64), "--json"));
        var report = json.readTree(bytes.toByteArray());
        assertEquals("jvm_not_visible", report.required("reasons").get(0).asText());
        assertEquals("UNKNOWN", report.required("coverage").asText());
        assertTrue(report.has("startup") && report.has("behaviour") && report.has("hostVerification"));
    }

    @Test void verifiesOnlyCurrentCompleteProfiles() throws Exception {
        var file = dir.resolve("profile.json");
        var root = json.createObjectNode();
        root.put("verifier", dir.resolve("missing-verifier").toString());
        root.put("evidence", dir.resolve("missing-evidence").toString());
        root.put("nonce", "ab".repeat(16));
        var policy = root.putObject("policy");
        policy.put("akName", "a".repeat(68));
        for (String key : new String[]{"expectedChain","bindPcr9","bindPcr11","configRoot"})
            policy.put(key, "a".repeat(64));
        policy.putObject("bootPcrs");
        policy.put("configPcr", 8);
        var now = java.time.Instant.now();
        var window = root.putObject("window");
        window.put("issued", now.minusSeconds(1).toString());
        window.put("expires", now.plusSeconds(45).toString());
        json.writeValue(file.toFile(), root);
        assertEquals(3, run(true, "verify-host", "--profile=" + file, "--json"));
        assertEquals("evidence_file_unavailable", json.readTree(bytes.toByteArray()).required("hostReason").asText());
        assertFalse(bytes.toString().contains("ab".repeat(16)));
        window.put("issued", now.minusSeconds(50).toString());
        window.put("expires", now.minusSeconds(10).toString());
        json.writeValue(file.toFile(), root);
        assertEquals(3, run(true, "verify-host", "--profile=" + file, "--json"));
        assertTrue(bytes.toString().contains("challenge_window_invalid"));
        policy.remove("configPcr");
        json.writeValue(file.toFile(), root);
        assertEquals(2, run(true, "verify-host", "--profile=" + file));
    }

    @Test void rejectsUnsupportedProcfsAndUnconfiguredFixture() {
        assertEquals(3, run(false, "inventory", "--json"));
        assertTrue(bytes.toString().contains("unsupported_environment"));
        assertEquals(2, run(false, "assess", "--fixture-pipes", "--pid=42", "--shield=java-sql-inj",
                "--digest=" + "a".repeat(64)));
    }

    @Test void helpExplainsQualifiedCoverageExitOne() {
        assertEquals(0, run(true, "--help"));
        assertTrue(bytes.toString().contains("1 verification failed or qualified COVERAGE_GAP/RESIDUAL_EFFECT"));
        assertTrue(bytes.toString().contains("Inventory success is not a coverage verdict"));
    }

    @Test void missingAndInvalidAssessmentInputsGiveSafeGuidance() throws Exception {
        assertEquals(2, run(true, "assess", "--json"));
        assertEquals("pid", json.readTree(bytes.toByteArray()).path("field").asText());
        for (String pid : new String[]{"private-pid-value", "0", "-1"}) {
            assertEquals(2, run(true, "assess", "--pid=" + pid, "--shield=java-sql-inj",
                    "--digest=" + "a".repeat(64), "--json"));
            var error = json.readTree(bytes.toByteArray());
            assertEquals("pid", error.path("field").asText());
            assertTrue(error.path("guidance").asText().contains("positive decimal"));
            assertFalse(bytes.toString().contains("private-pid-value"));
        }
        assertEquals(2, run(true, "assess", "--pid=42", "--shield=java-sql-inj",
                "--digest=private-digest-value", "--json"));
        assertTrue(bytes.toString().contains("64-digit hexadecimal"));
        assertFalse(bytes.toString().contains("private-digest-value"));
    }

    @Test void optionErrorsExplainCorrectionsWithoutEchoingUnknownInput() throws Exception {
        assertEquals(2, run(true, "private-command", "--json"));
        assertEquals("command", json.readTree(bytes.toByteArray()).path("field").asText());
        assertFalse(bytes.toString().contains("private-command"));
        assertEquals(2, run(true, "inventory", "--private-option=secret-value", "--json"));
        assertTrue(bytes.toString().contains("supported options"));
        assertFalse(bytes.toString().contains("private-option"));
        assertFalse(bytes.toString().contains("secret-value"));
        assertEquals(2, run(true, "inventory", "--json", "--json"));
        assertTrue(bytes.toString().contains("only once"));
        assertEquals(2, run(true, "verify-host", "--profile", "--json"));
        assertTrue(bytes.toString().contains("--option=value"));
    }

    @Test void profileErrorsDistinguishMissingAndMalformedWithoutExposingPaths() throws Exception {
        assertEquals(2, run(true, "verify-host", "--json"));
        assertTrue(bytes.toString().contains("--profile=FILE"));
        var file = dir.resolve("private-profile-name.json");
        assertEquals(2, run(true, "verify-host", "--profile=" + file, "--json"));
        assertTrue(bytes.toString().contains("existing operator profile"));
        assertFalse(bytes.toString().contains(file.toString()));
        Files.writeString(file, "{private-enrollment-value");
        assertEquals(2, run(true, "verify-host", "--profile=" + file, "--json"));
        assertTrue(bytes.toString().contains("regular, non-symlink operator JSON profile"));
        assertFalse(bytes.toString().contains("private-enrollment-value"));
        assertFalse(bytes.toString().contains(file.toString()));
    }

    @Test void unreadableProfileGivesPrivatePermissionGuidance() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.getFileStore(dir).supportsFileAttributeView("posix"));
        var file = Files.writeString(dir.resolve("private-denied-profile.json"), "private-policy-value");
        var permissions = Files.getPosixFilePermissions(file);
        try {
            Files.setPosixFilePermissions(file, java.util.Set.of());
            org.junit.jupiter.api.Assumptions.assumeFalse(Files.isReadable(file), "Requires an unprivileged observer");
            assertEquals(2, run(true, "verify-host", "--profile=" + file, "--json"));
            assertTrue(bytes.toString().contains("permission to read"));
            assertFalse(bytes.toString().contains(file.toString()));
            assertFalse(bytes.toString().contains("private-policy-value"));
        } finally {
            Files.setPosixFilePermissions(file, permissions);
        }
    }

    @Test void semanticProfileFailuresKeepParserDetailsPrivate() throws Exception {
        var file = dir.resolve("private-profile.json");
        Files.writeString(file, "{\"policy\":{\"configPcr\":8},\"verifier\":\"private-verifier-path\","
                + "\"nonce\":\"private-nonce-value\"}");
        assertEquals(2, run(true, "verify-host", "--profile=" + file, "--json"));
        var error = json.readTree(bytes.toByteArray());
        assertEquals("invalid_configuration", error.path("error").asText());
        assertEquals("profile", error.path("field").asText());
        assertTrue(error.path("guidance").asText().contains("complete policy, nonce and window"));
        assertFalse(bytes.toString().contains("private-verifier-path"));
        assertFalse(bytes.toString().contains("private-nonce-value"));
    }

    @Test void rejectsUnsupportedShieldsWithoutEchoingTheirNames() throws Exception {
        for (String command : new String[]{"watch", "assess"}) {
            String[] args = command.equals("watch")
                    ? new String[]{"watch", "--shield=private-unknown-shield", "--json"}
                    : new String[]{"assess", "--pid=42", "--shield=private-unknown-shield", "--digest=" + "a".repeat(64), "--json"};
            assertEquals(2, run(true, args));
            assertEquals("shield", json.readTree(bytes.toByteArray()).path("field").asText());
            assertFalse(bytes.toString().contains("private-unknown-shield"));
        }
    }
}
