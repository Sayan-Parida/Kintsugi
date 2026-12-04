package dev.kintsugi.orchestrator;

import dev.kintsugi.assurance.CoverageAssessment.*;
import dev.kintsugi.linux.JvmInventory;
import java.io.*;
import java.nio.file.Path;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import com.fasterxml.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

class JvmCoverageReportTest {
    static final Instant AT = Instant.parse("2026-12-04T00:00:00Z");
    static Identity id(long pid, long ticks) {
        return new Identity("boot", "pid:[1]", "mnt:[2]", pid, ticks, "/jdk/bin/java", 1, 2, "1000 1000 1000 1000");
    }
    static class Source implements JvmCoverageReport.Source {
        List<JvmInventory.Candidate> candidates = List.of(new JvmInventory.Candidate(9, 90), new JvmInventory.Candidate(2, 20));
        List<Activation> activations = List.of(Activation.EXPECTED_OPTION, Activation.CONFLICTING_OPTIONS);
        int reads, limit; boolean truncated; int unreadable; boolean inaccessible, reused;
        AtomicLong elapsed;
        public JvmInventory.Snapshot scan(Duration budget, int limit) {
            assertEquals(Duration.ofSeconds(1), budget); this.limit = limit;
            return new JvmInventory.Snapshot("boot", candidates, unreadable, truncated);
        }
        public List<Startup> inspect(JvmInventory.Snapshot scan, JvmInventory.Candidate candidate, List<Path> agents) {
            reads++;
            if (elapsed != null) elapsed.set(Duration.ofSeconds(6).toNanos());
            var process = inaccessible ? null : id(candidate.pid(), candidate.startTicks() + (reused ? 1 : 0));
            return java.util.stream.IntStream.range(0, agents.size())
                    .mapToObj(i -> new Startup(process, inaccessible ? Activation.INACCESSIBLE : activations.get(i), AT)).toList();
        }
    }
    static JvmCoverageReport.Snapshot collect(Source source) throws Exception {
        return new JvmCoverageReport(source, () -> 0L).collect(JvmCoverageReport.SHIELDS, 256);
    }
    @Test void deterministicPidThenShieldOrderAndOneBatchPerJvm() throws Exception {
        var source = new Source(); var s = collect(source);
        assertEquals(List.of(2L, 9L), s.jvms().stream().map(JvmCoverageReport.JvmRow::pid).toList());
        assertEquals(JvmCoverageReport.SHIELDS, s.jvms().getFirst().shields().stream().map(JvmCoverageReport.ShieldRow::shield).toList());
        assertEquals(2, source.reads); assertEquals(256, source.limit);
        assertFalse(s.incomplete());
        var first = new ByteArrayOutputStream(); var second = new ByteArrayOutputStream();
        ReportCommand.writeJson(s, new PrintStream(first)); ReportCommand.writeJson(collect(new Source()), new PrintStream(second));
        assertArrayEquals(first.toByteArray(), second.toByteArray());
    }
    @Test void expectedOptionNeverBecomesVerifiedBehaviourOrCoverage() throws Exception {
        var bytes = new ByteArrayOutputStream();
        ReportCommand.writeJson(collect(new Source()), new PrintStream(bytes));
        var root = new ObjectMapper().readTree(bytes.toByteArray());
        assertTrue(root.path("startupObservationOnly").asBoolean());
        for (var jvm : root.path("jvms")) {
            assertFalse(jvm.path("identity").isNull());
            for (var row : jvm.path("shields")) {
                assertEquals("UNKNOWN", row.path("coverage").asText());
                assertEquals("UNKNOWN", row.path("hostVerification").asText());
                assertEquals("INCONCLUSIVE", row.path("behaviour").asText());
                assertFalse(row.path("freshBehaviouralProtection").asBoolean());
                assertTrue(row.path("reasons").toString().contains("host_evidence_missing"));
                assertTrue(row.path("reasons").toString().contains("behavior_evidence_missing"));
            }
        }
    }
    @Test void missingAndAmbiguousOptionsHaveActionableCodesWithoutQualifiedGap() throws Exception {
        var source = new Source(); source.activations = List.of(Activation.OPTION_ABSENT, Activation.UNKNOWN);
        var s = collect(source);
        assertTrue(s.jvms().getFirst().shields().getFirst().reasons().contains("startup_option_absent"));
        assertTrue(s.guidance().get("startup_option_absent").contains("not a qualified coverage gap"));
        assertTrue(s.guidance().containsKey("startup_unknown"));
    }
    @Test void permissionFailureAndPidReuseCannotPublishStableIdentity() throws Exception {
        for (boolean reused : List.of(false, true)) {
            var source = new Source(); source.reused = reused; source.inaccessible = !reused;
            var s = collect(source);
            assertTrue(s.incomplete());
            assertTrue(s.jvms().stream().allMatch(x -> x.identity() == null));
            assertTrue(s.jvms().getFirst().shields().getFirst().reasons().contains("startup_identity_unavailable_or_changed"));
        }
    }
    @Test void candidateAndTimeBoundsAreExplicit() throws Exception {
        var source = new Source();
        var limited = new JvmCoverageReport(source, () -> 0).collect(JvmCoverageReport.SHIELDS, 1);
        assertEquals(1, limited.jvms().size()); assertTrue(limited.discoveryTruncated()); assertTrue(limited.incomplete());
        var elapsed = new AtomicLong(); source = new Source(); source.elapsed = elapsed;
        var timed = new JvmCoverageReport(source, elapsed::get).collect(JvmCoverageReport.SHIELDS, 256);
        assertEquals(1, timed.jvms().size()); assertTrue(timed.inspectionTruncated());
        assertEquals(List.of("inspection_budget_exhausted"), timed.reasons());
    }
    @Test void emptyAndPartiallyVisibleSnapshotsAreNotConfused() throws Exception {
        var source = new Source(); source.candidates = List.of();
        assertFalse(collect(source).incomplete());
        source.unreadable = 2;
        var partial = collect(source);
        assertTrue(partial.incomplete()); assertTrue(partial.reasons().contains("inventory_unreadable_processes"));
    }
    @Test void reportDoesNotCachePriorProcessObservations() throws Exception {
        var source = new Source(); var report = new JvmCoverageReport(source, () -> 0);
        var before = report.collect(JvmCoverageReport.SHIELDS, 256);
        source.candidates = List.of(new JvmInventory.Candidate(2, 200));
        source.activations = List.of(Activation.OPTION_ABSENT, Activation.OPTION_ABSENT);
        var after = report.collect(JvmCoverageReport.SHIELDS, 256);
        assertEquals(200, after.jvms().getFirst().identity().startTicks());
        assertEquals(Activation.OPTION_ABSENT, after.jvms().getFirst().shields().getFirst().startup());
        assertEquals(20, before.jvms().getFirst().identity().startTicks());
    }
    @Test void invalidSelectionRejectedBeforeDiscovery() {
        var source = new Source(); var report = new JvmCoverageReport(source, () -> 0);
        assertThrows(IllegalArgumentException.class, () -> report.collect(List.of("unknown"), 256));
        assertThrows(IllegalArgumentException.class, () -> report.collect(JvmCoverageReport.SHIELDS, 1025));
        assertThrows(IllegalArgumentException.class, () -> report.collect(List.of("java-base64", "java-base64"), 256));
        assertEquals(0, source.reads);
    }
    @Test void terminalOutputHasTablesFullIdentityAndNoControlInjection() throws Exception {
        var bytes = new ByteArrayOutputStream();
        ReportCommand.writeTable(collect(new Source()), new PrintStream(bytes));
        String text = bytes.toString();
        assertTrue(text.contains("PID") && text.contains("START_TICKS") && text.contains("REASON_CODES"));
        assertTrue(text.contains("pidns=pid:[1]") && text.contains("dev:ino=1:2"));
        assertTrue(text.contains("coverage UNKNOWN"));
        assertEquals("a?[31m?b", ReportCommand.safe("a\u001b[31m\nb"));
        assertEquals(163, ReportCommand.safe("x".repeat(5000)).length());
    }
    @Test void mixedIdentityBatchCannotMergeObservations() throws Exception {
        var source = new Source() {
            public List<Startup> inspect(JvmInventory.Snapshot snapshot, JvmInventory.Candidate c, List<Path> agents) {
                return List.of(new Startup(id(c.pid(), c.startTicks()), Activation.EXPECTED_OPTION, AT),
                        new Startup(id(c.pid(), c.startTicks() + 1), Activation.EXPECTED_OPTION, AT));
            }
        };
        var s = collect(source);
        assertTrue(s.incomplete());
        assertTrue(s.jvms().stream().allMatch(x -> x.identity() == null));
        assertTrue(s.jvms().stream().flatMap(x -> x.shields().stream()).allMatch(x -> x.startup() == Activation.UNKNOWN));
    }

    @Test void jsonPreservesUnicodeIdentityWithoutTerminalFormattingCharacters() throws Exception {
        String path = "/jdk/evil" + (char) 0x202e + "/java";
        var source = new Source() {
            public List<Startup> inspect(JvmInventory.Snapshot snapshot, JvmInventory.Candidate c, List<Path> agents) {
                var p = new Identity("boot", "pid:[1]", "mnt:[2]", c.pid(), c.startTicks(), path, 1, 2, "1000");
                return agents.stream().map(a -> new Startup(p, Activation.OPTION_ABSENT, AT)).toList();
            }
        };
        var bytes = new ByteArrayOutputStream();
        ReportCommand.writeJson(collect(source), new PrintStream(bytes));
        assertFalse(bytes.toString().contains(Character.toString((char) 0x202e)));
        assertEquals(path, new ObjectMapper().readTree(bytes.toByteArray()).path("jvms").get(0).path("identity").path("executable").asText());
        assertEquals("a?b", ReportCommand.safe("a" + (char) 0x202e + "b"));
    }

}
