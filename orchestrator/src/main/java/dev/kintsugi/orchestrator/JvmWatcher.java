package dev.kintsugi.orchestrator;

import dev.kintsugi.assurance.CoverageAssessment.*;
import dev.kintsugi.linux.JvmInventory;
import java.io.IOException;
import java.time.Instant;
import java.util.*;

/** Bounded, passive state transitions. No attestation or behavioural evidence is retained. */
final class JvmWatcher {
    interface Source {
        JvmInventory.Snapshot scan() throws IOException;
        Startup inspect(JvmInventory.Snapshot snapshot, JvmInventory.Candidate candidate);
        boolean definitelyAbsent(long pid);
        Identity identity(long pid) throws IOException;
    }

    record Event(String event, Instant at, Long pid, Long startTicks, Long previousStartTicks,
                 Activation startup, String detail) {}
    private record State(long pid, long ticks, Identity identity, Activation startup) {}

    private final Source source;
    private final int limit;
    private final Map<Long, State> tracked = new TreeMap<>();
    private String boot;
    private String health;

    JvmWatcher(Source source, int limit) {
        if (limit < 1) throw new IllegalArgumentException("Positive tracking limit required");
        this.source = Objects.requireNonNull(source);
        this.limit = limit;
    }

    int trackedCount() { return tracked.size(); }

    List<Event> poll() {
        var events = new ArrayList<Event>();
        JvmInventory.Snapshot snapshot;
        try {
            snapshot = source.scan();
        } catch (IOException | SecurityException unavailable) {
            health(events, "UNAVAILABLE");
            for (State state : List.copyOf(tracked.values())) lost(events, state);
            return events;
        }
        if (boot != null && !boot.equals(snapshot.bootId())) {
            events.add(event("OBSERVER_RESET", null, null, null, Activation.UNKNOWN, "boot_changed"));
            tracked.clear();
        }
        boot = snapshot.bootId();
        var seen = new HashSet<Long>();
        boolean capacity = false;
        int inspected = 0;
        for (var candidate : snapshot.candidates()) {
            if (inspected++ == limit) { capacity = true; break; }
            long pid = candidate.pid();
            seen.add(pid);
            State previous = tracked.get(pid);
            if (previous == null && tracked.size() == limit) { capacity = true; continue; }
            Startup startup;
            try { startup = source.inspect(snapshot, candidate); }
            catch (SecurityException denied) { startup = new Startup(null, Activation.INACCESSIBLE, Instant.now()); }
            Identity identity = startup.process();
            Activation activation = startup.activation();
            if (identity != null && (!boot.equals(identity.bootId()) || identity.startTicks() != candidate.startTicks()
                    || identity.pid() != pid)) {
                identity = null;
                activation = Activation.UNKNOWN;
            }
            if (identity == null && activation == Activation.EXPECTED_OPTION) activation = Activation.UNKNOWN;
            if (previous != null && previous.ticks() == candidate.startTicks()
                    && previous.startup() == activation && Objects.equals(previous.identity(), identity)) continue;
            var state = new State(pid, candidate.startTicks(), identity, activation);
            String type = null;
            if (previous == null) type = "JVM_DISCOVERED";
            else if (previous.ticks() != state.ticks()) type = "PID_REUSED";
            else if (previous.identity() != null && identity != null && !previous.identity().equals(identity))
                type = "IDENTITY_CHANGED";
            else if (previous.startup() != activation || !Objects.equals(previous.identity(), identity))
                type = "STARTUP_CHANGED";
            tracked.put(pid, state);
            if (type != null) events.add(event(type, pid, state.ticks(),
                    type.equals("PID_REUSED") ? previous.ticks() : null, activation, "startup_observation_only"));
        }
        for (State previous : List.copyOf(tracked.values())) {
            if (seen.contains(previous.pid())) continue;
            // Absence from a scan is not proof of death (permissions, truncation, or exec).
            if (source.definitelyAbsent(previous.pid())) {
                tracked.remove(previous.pid());
                events.add(event("JVM_TERMINATED", previous.pid(), previous.ticks(), null,
                        Activation.UNKNOWN, "proc_entry_absent"));
                continue;
            }
            try {
                Identity now = source.identity(previous.pid());
                if (!boot.equals(now.bootId())) { lost(events, previous); continue; }
                if (now.startTicks() != previous.ticks()) {
                    tracked.remove(previous.pid());
                    events.add(event("PID_REUSED", previous.pid(), now.startTicks(), previous.ticks(),
                            Activation.UNKNOWN, "replacement_not_observed_as_jvm"));
                } else if (previous.identity() != null && !previous.identity().equals(now)) {
                    tracked.put(previous.pid(), new State(previous.pid(), previous.ticks(), now, Activation.INACCESSIBLE));
                    events.add(event("IDENTITY_CHANGED", previous.pid(), previous.ticks(), null,
                            Activation.INACCESSIBLE, "jvm_no_longer_visible_in_scan"));
                } else if (!snapshot.truncated()) lost(events, previous);
            } catch (IOException | IllegalArgumentException | UnsupportedOperationException | SecurityException unavailable) {
                lost(events, previous);
            }
        }
        health(events, (snapshot.truncated() ? "SCAN_TRUNCATED;" : "")
                + (capacity ? "TRACKING_LIMIT;" : "")
                + (snapshot.unreadable() > 0 ? "VISIBILITY_LIMITED;" : ""));
        return events;
    }

    private void lost(List<Event> events, State previous) {
        if (previous.startup() != Activation.INACCESSIBLE) {
            tracked.put(previous.pid(), new State(previous.pid(), previous.ticks(), previous.identity(), Activation.INACCESSIBLE));
            events.add(event("OBSERVATION_LOST", previous.pid(), previous.ticks(), null,
                    Activation.INACCESSIBLE, "identity_or_startup_unavailable"));
        }
    }

    private void health(List<Event> events, String value) {
        String next = value.isEmpty() ? "OK" : value;
        if (!next.equals(health)) {
            health = next;
            events.add(event("WATCH_STATUS", null, null, null, Activation.UNKNOWN, next));
        }
    }

    static Event event(String type, Long pid, Long ticks, Long previous, Activation startup, String detail) {
        return new Event(type, Instant.now(), pid, ticks, previous, startup, detail);
    }
}
