package dev.kintsugi.orchestrator;

import dev.kintsugi.assurance.CoverageAssessment.*;
import dev.kintsugi.linux.JvmInventory;
import java.io.IOException;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class JvmWatcherTest {
    static Identity id(long pid, long ticks) {
        return new Identity("boot", "pid:[1]", "mnt:[2]", pid, ticks, "/jdk/bin/java", 1, 2, "1000");
    }

    static final class Source implements JvmWatcher.Source {
        String boot = "boot";
        boolean failed, truncated;
        int unreadable;
        List<JvmInventory.Candidate> candidates = List.of();
        final Map<Long, Identity> identities = new HashMap<>();
        final Map<Long, Activation> activations = new HashMap<>();
        final Set<Long> absent = new HashSet<>();

        void visible(long pid, long ticks, Activation activation) {
            candidates = List.of(new JvmInventory.Candidate(pid, ticks));
            identities.put(pid, id(pid, ticks));
            activations.put(pid, activation);
            absent.remove(pid);
        }
        public JvmInventory.Snapshot scan() throws IOException {
            if (failed) throw new IOException("private diagnostic");
            return new JvmInventory.Snapshot(boot, candidates, unreadable, truncated);
        }
        public Startup inspect(JvmInventory.Snapshot s, JvmInventory.Candidate c) {
            return new Startup(identities.get(c.pid()), activations.getOrDefault(c.pid(), Activation.INACCESSIBLE), Instant.now());
        }
        public boolean definitelyAbsent(long pid) { return absent.contains(pid); }
        public Identity identity(long pid) throws IOException {
            Identity identity = identities.get(pid);
            if (identity == null) throw new IOException("private permission detail");
            return identity;
        }
    }

    @Test void discoversMissingAgentOnceAndReportsOnlyStateChanges() {
        var source = new Source();
        var watcher = new JvmWatcher(source, 2);
        source.visible(42, 1, Activation.OPTION_ABSENT);
        var first = watcher.poll();
        assertTrue(first.stream().anyMatch(e -> e.event().equals("JVM_DISCOVERED") && e.startup() == Activation.OPTION_ABSENT));
        assertTrue(watcher.poll().isEmpty());
        source.activations.put(42L, Activation.EXPECTED_OPTION);
        var changed = watcher.poll();
        assertEquals(1, changed.size());
        assertEquals("STARTUP_CHANGED", changed.getFirst().event());
        assertEquals(Activation.EXPECTED_OPTION, changed.getFirst().startup());
        assertTrue(watcher.poll().isEmpty());
    }

    @Test void detectsTerminationAndEvictsState() {
        var source = new Source();
        var watcher = new JvmWatcher(source, 2);
        source.visible(42, 1, Activation.OPTION_ABSENT);
        watcher.poll();
        source.candidates = List.of();
        source.absent.add(42L);
        assertEquals("JVM_TERMINATED", watcher.poll().getFirst().event());
        assertEquals(0, watcher.trackedCount());
        assertTrue(watcher.poll().isEmpty());
    }

    @Test void distinguishesPidReuseFromSameLifetimeIdentityChange() {
        var source = new Source();
        var watcher = new JvmWatcher(source, 2);
        source.visible(42, 1, Activation.EXPECTED_OPTION);
        watcher.poll();
        source.visible(42, 2, Activation.OPTION_ABSENT);
        var reused = watcher.poll().getFirst();
        assertEquals("PID_REUSED", reused.event());
        assertEquals(1L, reused.previousStartTicks());
        assertEquals(2L, reused.startTicks());
        source.identities.put(42L, new Identity("boot", "pid:[1]", "mnt:[3]", 42, 2, "/jdk/bin/java", 1, 2, "1000"));
        assertEquals("IDENTITY_CHANGED", watcher.poll().getFirst().event());
    }

    @Test void detectsTrackedPidReplacedByProcessOutsideJvmScan() {
        var source = new Source();
        var watcher = new JvmWatcher(source, 2);
        source.visible(42, 1, Activation.EXPECTED_OPTION);
        watcher.poll();
        source.candidates = List.of();
        source.identities.put(42L, id(42, 2));
        assertEquals("PID_REUSED", watcher.poll().getFirst().event());
        assertEquals(0, watcher.trackedCount());
    }

    @Test void unreadableOrPartialScansDoNotFabricateTermination() {
        var source = new Source();
        var watcher = new JvmWatcher(source, 2);
        source.visible(42, 1, Activation.EXPECTED_OPTION);
        watcher.poll();
        source.candidates = List.of();
        source.truncated = true;
        assertTrue(watcher.poll().stream().noneMatch(e -> e.event().equals("JVM_TERMINATED")));
        assertEquals(1, watcher.trackedCount());
        source.truncated = false;
        source.identities.clear();
        assertTrue(watcher.poll().stream().anyMatch(e -> e.event().equals("OBSERVATION_LOST")));
        assertTrue(watcher.poll().isEmpty());
        assertEquals(1, watcher.trackedCount());
    }

    @Test void scanFailureInvalidatesObservationsAndRecoversWithoutRepetition() {
        var source = new Source();
        var watcher = new JvmWatcher(source, 2);
        source.visible(42, 1, Activation.EXPECTED_OPTION);
        watcher.poll();
        source.failed = true;
        var failure = watcher.poll();
        assertTrue(failure.stream().anyMatch(e -> e.detail().equals("UNAVAILABLE")));
        assertTrue(failure.stream().anyMatch(e -> e.event().equals("OBSERVATION_LOST")));
        assertTrue(watcher.poll().isEmpty());
        source.failed = false;
        assertTrue(watcher.poll().stream().anyMatch(e -> e.event().equals("STARTUP_CHANGED")));
    }

    @Test void boundsStateEvenWhenSourceOffersMoreThanLimit() {
        var source = new Source();
        var watcher = new JvmWatcher(source, 2);
        source.candidates = java.util.stream.LongStream.rangeClosed(1, 20).mapToObj(i -> new JvmInventory.Candidate(i, i)).toList();
        for (long i = 1; i <= 20; i++) source.identities.put(i, id(i, i));
        assertTrue(watcher.poll().stream().anyMatch(e -> e.detail().contains("TRACKING_LIMIT")));
        assertEquals(2, watcher.trackedCount());
        assertTrue(watcher.poll().isEmpty());
    }

    @Test void bootChangeClearsOldIdentityWithoutFalseTerminations() {
        var source = new Source();
        var watcher = new JvmWatcher(source, 2);
        source.visible(42, 1, Activation.EXPECTED_OPTION);
        watcher.poll();
        source.boot = "next-boot";
        source.candidates = List.of();
        var events = watcher.poll();
        assertTrue(events.stream().anyMatch(e -> e.event().equals("OBSERVER_RESET")));
        assertTrue(events.stream().noneMatch(e -> e.event().equals("JVM_TERMINATED")));
        assertEquals(0, watcher.trackedCount());
    }

    @Test void unboundStartupOptionCannotBecomeExpectedEvidence() {
        var source = new Source();
        var watcher = new JvmWatcher(source, 2);
        source.visible(42, 1, Activation.EXPECTED_OPTION);
        source.identities.clear();
        assertEquals(Activation.UNKNOWN, watcher.poll().getFirst().startup());
    }
}
