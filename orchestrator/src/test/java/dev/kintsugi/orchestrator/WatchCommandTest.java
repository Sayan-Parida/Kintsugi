package dev.kintsugi.orchestrator;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.kintsugi.assurance.CoverageAssessment.Activation;
import java.io.*;
import java.nio.file.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class WatchCommandTest {
    @TempDir Path proc;
    final ObjectMapper json = new ObjectMapper();

    @Test void jsonAndTerminalEventsNeverPromoteStartupCluesToProtection() throws Exception {
        var bytes = new ByteArrayOutputStream();
        var event = JvmWatcher.event("JVM_DISCOVERED", 42L, 7L, null, Activation.EXPECTED_OPTION, "startup_observation_only");
        Path agent = Path.of("/run/shirudo-java/sql.jar");
        WatchCommand.emit(event, true, new PrintStream(bytes), agent);
        var d = json.readTree(bytes.toByteArray());
        assertEquals("UNKNOWN", d.path("coverage").asText());
        assertEquals("UNKNOWN", d.path("hostVerification").asText());
        assertEquals("INCONCLUSIVE", d.path("behaviour").asText());
        assertTrue(d.path("startupObservationOnly").asBoolean());
        assertEquals(agent.toString(), d.path("expectedAgent").asText());
        bytes.reset();
        WatchCommand.emit(event, false, new PrintStream(bytes), agent);
        assertTrue(bytes.toString().contains("startup=EXPECTED_OPTION coverage=UNKNOWN"));
    }

    @Test void validatesPollingOptionsAndRejectsAttestationProfiles() throws Exception {
        for (String interval : new String[]{"0", "249", "3600001", "private-value"}) {
            var bytes = new ByteArrayOutputStream();
            assertEquals(2, new AssessmentCli(proc, true).run(new String[]{"watch", "--shield=java-sql-inj",
                    "--interval-ms=" + interval, "--json"}, new PrintStream(bytes)));
            assertEquals("interval-ms", json.readTree(bytes.toByteArray()).path("field").asText());
            assertFalse(bytes.toString().contains("private-value"));
        }
        var bytes = new ByteArrayOutputStream();
        assertEquals(2, new AssessmentCli(proc, true).run(new String[]{"watch", "--shield=java-sql-inj",
                "--profile=private-expired-profile", "--json"}, new PrintStream(bytes)));
        assertFalse(bytes.toString().contains("private-expired-profile"));
        assertEquals(2, new AssessmentCli(proc, true).run(new String[]{"watch", "--json"}, new PrintStream(bytes)));
        assertEquals(3, new AssessmentCli(proc, false).run(new String[]{"watch", "--shield=java-sql-inj", "--json"}, new PrintStream(bytes)));
    }

    @Test void interruptionStopsLongPollingSleepAndFlushesFinalEvent() throws Exception {
        Files.createDirectories(proc.resolve("sys/kernel/random"));
        Files.writeString(proc.resolve("sys/kernel/random/boot_id"), "boot");
        var bytes = new ByteArrayOutputStream();
        var result = new AtomicInteger(-1);
        var worker = new Thread(() -> result.set(WatchCommand.run(proc, Path.of("/run/shirudo-java/sql.jar"),
                60000, true, new PrintStream(bytes))));
        worker.start();
        try {
            long end = System.nanoTime() + java.time.Duration.ofSeconds(3).toNanos();
            while (!bytes.toString().contains("WATCH_STATUS") && System.nanoTime() < end) Thread.sleep(10);
            assertTrue(bytes.toString().contains("WATCH_STATUS"));
            worker.interrupt();
            worker.join(2000);
            assertFalse(worker.isAlive());
            assertEquals(0, result.get());
            assertTrue(bytes.toString().contains("WATCH_STOPPED"));
        } finally {
            worker.interrupt();
            worker.join(2000);
        }
    }

    @Test void brokenOutputStopsMonitoringRatherThanPollingForever() throws Exception {
        Files.createDirectories(proc.resolve("sys/kernel/random"));
        Files.writeString(proc.resolve("sys/kernel/random/boot_id"), "boot");
        var broken = new PrintStream(new OutputStream() {
            public void write(int value) throws IOException { throw new IOException("private pipe error"); }
        });
        assertEquals(3, WatchCommand.run(proc, Path.of("/run/shirudo-java/sql.jar"), 60000, true, broken));
    }

    @Test void streamingEventsEscapeStringsPreserveNumbersAndLeaveOutputOpen() throws Exception {
        var bytes = new ByteArrayOutputStream();
        var out = new PrintStream(bytes) {
            public void close() { fail("Event writer must not close the caller's output"); }
        };
        String detail = "quote=\" newline=\n unicode=€";
        var event = JvmWatcher.event("PID_REUSED", 42L, 8L, 7L, Activation.OPTION_ABSENT, detail);
        for (int i = 0; i < 2; i++) WatchCommand.emit(event, true, out, Path.of("/run/shirudo-java/sql.jar"));
        var lines = bytes.toString(java.nio.charset.StandardCharsets.UTF_8).split("\n");
        assertEquals(2, lines.length);
        for (String line : lines) {
            var row = json.readTree(line);
            assertEquals(detail, row.path("detail").asText());
            assertTrue(row.path("pid").isIntegralNumber());
            assertEquals(7L, row.path("previousStartTicks").asLong());
            assertEquals("UNKNOWN", row.path("coverage").asText());
        }
    }
}
