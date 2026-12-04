package dev.kintsugi.orchestrator;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

@org.junit.jupiter.api.condition.EnabledOnOs(org.junit.jupiter.api.condition.OS.LINUX)
class ReportCommandTest {
    @TempDir Path proc;
    final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    final ObjectMapper json = new ObjectMapper();
    int run(boolean linux, String... args) {
        bytes.reset();
        return new AssessmentCli(proc, linux).run(args, new PrintStream(bytes));
    }
    void boot() throws Exception {
        Files.createDirectories(proc.resolve("sys/kernel/random"));
        Files.writeString(proc.resolve("sys/kernel/random/boot_id"), "fake-boot");
    }
    void jvm(long pid, String agent) throws Exception {
        Path base = Files.createDirectories(proc.resolve(pid + "/ns"));
        Files.createSymbolicLink(base.resolve("pid"), Path.of("pid:[12]"));
        Files.createSymbolicLink(base.resolve("mnt"), Path.of("mnt:[34]"));
        Path executable = proc.resolve("java");
        if (!Files.exists(executable)) Files.writeString(executable, "fixture executable");
        Files.createSymbolicLink(proc.resolve(pid + "/exe"), executable);
        Files.writeString(proc.resolve(pid + "/stat"), pid + " (java) S" + " 0".repeat(18) + " " + pid * 10 + " 0");
        Files.writeString(proc.resolve(pid + "/status"), "Uid: 1000 1000 1000 1000\n");
        Files.writeString(proc.resolve(pid + "/cmdline"), "java\0" + agent + "\0Main\0private-argument-value");
        Files.writeString(proc.resolve(pid + "/environ"), "SECRET=private-environment-value\0");
    }
    @Test void jsonReportsBothShieldsForEachJvmWithoutArgumentsOrEnvironment() throws Exception {
        boot(); jvm(42, "-javaagent:/run/shirudo-java/java-sql-inj.jar"); jvm(7, "");
        assertEquals(0, run(true, "report", "--json"));
        var root = json.readTree(bytes.toByteArray());
        assertEquals("report", root.path("command").asText());
        assertEquals(2, root.path("jvms").size());
        assertEquals(7, root.path("jvms").get(0).path("pid").asInt());
        for (var j : root.path("jvms")) {
            assertEquals(2, j.path("shields").size());
            assertEquals("pid:[12]", j.path("identity").path("pidNamespace").asText());
            assertTrue(j.path("shields").get(0).path("reasons").toString().contains("host_evidence_missing"));
        }
        var sql = root.path("jvms").get(1).path("shields").get(1);
        assertEquals("java-sql-inj", sql.path("shield").asText());
        assertEquals("EXPECTED_OPTION", sql.path("startup").asText());
        assertEquals("UNKNOWN", sql.path("coverage").asText());
        assertFalse(bytes.toString().contains("private-argument-value"));
        assertFalse(bytes.toString().contains("private-environment-value"));
    }
    @Test void singleShieldSelectionAndInputBounds() throws Exception {
        boot(); jvm(42, "");
        assertEquals(0, run(true, "report", "--shield=java-base64", "--max-jvms=1", "--json"));
        assertEquals(1, json.readTree(bytes.toByteArray()).path("jvms").get(0).path("shields").size());
        for (String value : List.of("0", "1025", "-1", "overflow", "999999999999999")) {
            assertEquals(2, run(true, "report", "--max-jvms=" + value, "--json"));
            assertEquals("max-jvms", json.readTree(bytes.toByteArray()).path("field").asText());
        }
        assertEquals(2, run(true, "report", "--shield=private-unknown", "--json"));
        assertFalse(bytes.toString().contains("private-unknown"));
        assertEquals(2, run(true, "report", "--profile=/private/old-report.json", "--json"));
        assertFalse(bytes.toString().contains("/private/old-report.json"));
    }
    @Test void truncationAndUnavailableStartupStayExplicitlyPartial() throws Exception {
        boot(); jvm(7, ""); jvm(42, "");
        assertEquals(3, run(true, "report", "--max-jvms=1", "--json"));
        assertTrue(json.readTree(bytes.toByteArray()).path("discoveryTruncated").asBoolean());
        Files.delete(proc.resolve("7/environ"));
        assertEquals(3, run(true, "report", "--json"));
        var first = json.readTree(bytes.toByteArray()).path("jvms").get(0);
        assertTrue(first.path("identity").isNull());
        assertEquals("INACCESSIBLE", first.path("shields").get(0).path("startup").asText());
        assertEquals("UNKNOWN", first.path("shields").get(0).path("coverage").asText());
    }
    @Test void emptyReportAndMissingProcfsAndUnsupportedPlatform() throws Exception {
        assertEquals(3, run(true, "report", "--json"));
        var unavailable = json.readTree(bytes.toByteArray());
        assertTrue(unavailable.path("incomplete").asBoolean());
        assertEquals("procfs_unavailable", unavailable.path("reasons").get(0).asText());
        boot();
        assertEquals(0, run(true, "report", "--json"));
        assertEquals(0, json.readTree(bytes.toByteArray()).path("jvms").size());
        assertEquals(2, json.readTree(bytes.toByteArray()).path("selectedShields").size());
        assertEquals(3, run(false, "report", "--json"));
        assertTrue(bytes.toString().contains("unsupported_environment"));
    }
    @Test void terminalIsReadableAndOutputFailureIsNotSuccess() throws Exception {
        boot(); jvm(42, "");
        assertEquals(0, run(true, "report"));
        assertTrue(bytes.toString().contains("REASON_CODES") && bytes.toString().contains("java-base64"));
        assertTrue(bytes.toString().contains("host_evidence_missing: Use assess"));
        PrintStream broken = new PrintStream(new OutputStream() {
            public void write(int value) throws IOException { throw new IOException("private failure"); }
        });
        assertEquals(3, new AssessmentCli(proc, true).run(new String[]{"report"}, broken));
    }
}
