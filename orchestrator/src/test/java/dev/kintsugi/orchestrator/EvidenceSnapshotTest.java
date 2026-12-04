package dev.kintsugi.orchestrator;

import dev.kintsugi.shirudo.*;
import java.nio.file.*;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class EvidenceSnapshotTest {
    @TempDir Path dir;
    @Test void verifierUsesPrivateSnapshotAndDeletesIt() throws Exception {
        var original = dir.resolve("input.json");
        Files.writeString(original, "{}");
        var p = new OperatorProfile(dir.resolve("missing-verifier").toString(), original.toString(), "ab".repeat(16),
                new VerificationPolicy("a".repeat(68), "a".repeat(64), "a".repeat(64), "a".repeat(64),
                        "a".repeat(64), 8, Map.of()),
                new OperatorProfile.InstantFields(Instant.now().toString(), Instant.now().plusSeconds(30).toString()), null);
        var r = p.verify(null);
        assertEquals(ShirudoCli.State.UNKNOWN, r.verification().state());
        var arg = r.verification().command().stream().filter(s -> s.startsWith("--evidence=")).findFirst().orElseThrow();
        Path snapshot = Path.of(arg.substring("--evidence=".length()));
        assertNotEquals(original, snapshot);
        assertFalse(Files.exists(snapshot));
        assertEquals("{}", Files.readString(original));
        assertNull(r.epoch());
    }
    @Test
    @org.junit.jupiter.api.condition.EnabledOnOs(org.junit.jupiter.api.condition.OS.LINUX)
    void rejectsFifosDirectoriesAndLinksBeforeReadingOperatorInputs() throws Exception {
        Path fifo = dir.resolve("input.fifo");
        assertEquals(0, new ProcessBuilder("/usr/bin/mkfifo", fifo.toString()).start().waitFor());
        Path regular = Files.writeString(dir.resolve("regular.json"), "{}");
        Path link = Files.createSymbolicLink(dir.resolve("input.link"), regular);
        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        for (Path input : java.util.List.of(fifo, dir, link)) {
            assertTimeoutPreemptively(java.time.Duration.ofSeconds(1), () -> {
                assertThrows(java.io.IOException.class, () -> OperatorProfile.load(input, json));
                var profile = new OperatorProfile(dir.resolve("must-not-execute").toString(), input.toString(),
                        "ab".repeat(16), new VerificationPolicy("a".repeat(68), "a".repeat(64),
                        "a".repeat(64), "a".repeat(64), "a".repeat(64), 8, Map.of()), null, null);
                var receipt = profile.verify(null);
                assertEquals(ShirudoCli.State.UNKNOWN, receipt.verification().state());
                assertEquals("evidence_file_unavailable", receipt.verification().reason());
                assertTrue(receipt.verification().command().isEmpty());
            });
        }
        assertEquals("{}", Files.readString(regular));
    }
    @Test void oversizedEvidenceIsUnknownAndOversizedProfileIsRejected() throws Exception {
        Path oversized = dir.resolve("oversized");
        Files.write(oversized, new byte[8 * 1024 * 1024 + 1]);
        assertThrows(IllegalArgumentException.class,
                () -> OperatorProfile.load(oversized, new com.fasterxml.jackson.databind.ObjectMapper()));
        var profile = new OperatorProfile(dir.resolve("must-not-execute").toString(), oversized.toString(),
                "ab".repeat(16), new VerificationPolicy("a".repeat(68), "a".repeat(64),
                "a".repeat(64), "a".repeat(64), "a".repeat(64), 8, Map.of()), null, null);
        assertEquals(ShirudoCli.State.UNKNOWN, profile.verify(null).verification().state());
    }
}
