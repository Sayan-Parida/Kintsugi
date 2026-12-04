package dev.kintsugi.orchestrator;

import dev.kintsugi.assurance.CoverageAssessment.*;
import dev.kintsugi.linux.*;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.*;
import java.util.function.LongSupplier;

/** A passive snapshot, never a verifier receipt or a cache of assessment verdicts. */
final class JvmCoverageReport {
    static final int DEFAULT_MAX_JVMS = 256;
    static final int MAX_JVMS = 1024;
    static final long BUDGET_MILLIS = 5000;
    static final List<String> SHIELDS = List.of("java-base64", "java-sql-inj");
    interface Source {
        JvmInventory.Snapshot scan(Duration budget, int limit) throws IOException;
        List<Startup> inspect(JvmInventory.Snapshot snapshot, JvmInventory.Candidate candidate, List<Path> agents);
    }
    record ShieldRow(String shield, String expectedAgent, Activation startup, List<String> reasons) {
        ShieldRow { reasons = List.copyOf(reasons); }
    }
    record JvmRow(long pid, long startTicks, Identity identity, String observedAt, List<ShieldRow> shields) {
        JvmRow { shields = List.copyOf(shields); }
    }
    record Snapshot(String bootId, int maxJvms, List<String> shields, int discoveredJvms, int unreadable,
                    boolean discoveryTruncated, boolean inspectionTruncated, boolean incomplete,
                    List<String> reasons, List<JvmRow> jvms, Map<String,String> guidance) {
        Snapshot {
            shields = List.copyOf(shields); reasons = List.copyOf(reasons); jvms = List.copyOf(jvms);
            guidance = Collections.unmodifiableMap(new TreeMap<>(guidance));
        }
    }

    static final Map<String,String> ACTIONS = Map.ofEntries(
        Map.entry("procfs_unavailable", "Use report on Linux with a readable, authorized procfs view."),
        Map.entry("host_evidence_missing", "Use assess with independently approved policy and fresh opening/closing attestations."),
        Map.entry("behavior_evidence_missing", "Use assess with an authorized shield-specific fixture and dedicated pipes."),
        Map.entry("startup_option_observed", "An option was observed; use fresh assess evidence to establish behavioural coverage."),
        Map.entry("startup_option_absent", "Review the intended JVM launcher; absence alone is not a qualified coverage gap."),
        Map.entry("startup_conflicting_options", "Review different or repeated agents; assess one intended shield per JVM."),
        Map.entry("startup_inaccessible", "Check authorized procfs visibility or whether the process ended; rerun discovery."),
        Map.entry("startup_unknown", "Review ambiguous launcher options; rerun with stable process visibility."),
        Map.entry("startup_identity_unavailable_or_changed", "Process identity could not be stabilized; rediscover before assessment."),
        Map.entry("inventory_truncated", "Snapshot is partial; rerun or raise --max-jvms within the documented limit."),
        Map.entry("inventory_unreadable_processes", "Some processes are unavailable in this procfs view; omitted JVMs are not covered."),
        Map.entry("inspection_budget_exhausted", "Inspection stopped at its time budget; use a smaller authorized procfs view.")
    );

    private final Source source;
    private final LongSupplier nanos;
    JvmCoverageReport(Source source, LongSupplier nanos) { this.source = source; this.nanos = nanos; }

    Snapshot collect(List<String> selected, int limit) throws IOException {
        if (limit < 1 || limit > MAX_JVMS || selected.isEmpty() || selected.size() > 2
                || !SHIELDS.containsAll(selected) || new HashSet<>(selected).size() != selected.size())
            throw new IllegalArgumentException("Unsupported report selection");
        var shields = selected.stream().sorted().toList();
        var agents = shields.stream().map(name -> Path.of("/run/shirudo-java", name + ".jar")).toList();
        long started = nanos.getAsLong();
        var scan = source.scan(Duration.ofSeconds(1), limit);
        int count = Math.min(limit, scan.candidates().size());
        var candidates = new ArrayList<>(scan.candidates().subList(0, count));
        candidates.sort(Comparator.comparingLong(JvmInventory.Candidate::pid));
        boolean discoveryTruncated = scan.truncated() || scan.candidates().size() > limit;
        boolean inspectionTruncated = false;
        boolean inaccessible = false;
        var rows = new ArrayList<JvmRow>(count);
        var globalReasons = new ArrayList<String>();
        var used = new TreeMap<String,String>();
        if (discoveryTruncated) globalReasons.add("inventory_truncated");
        if (scan.unreadable() > 0) globalReasons.add("inventory_unreadable_processes");
        for (var candidate : candidates) {
            if (nanos.getAsLong() - started >= Duration.ofMillis(BUDGET_MILLIS).toNanos()) {
                inspectionTruncated = true;
                globalReasons.add("inspection_budget_exhausted");
                break;
            }
            List<Startup> observations = source.inspect(scan, candidate, agents);
            if (observations.size() != shields.size()) throw new IOException("Incomplete observation batch");
            Identity identity = observations.getFirst().process();
            boolean stable = identity != null && identity.pid() == candidate.pid()
                    && identity.startTicks() == candidate.startTicks() && identity.bootId().equals(scan.bootId());
            for (var observation : observations) {
                if (observation.activation() == Activation.INACCESSIBLE || !Objects.equals(identity, observation.process()))
                    stable = false;
            }
            if (!stable) { identity = null; inaccessible = true; }
            var shieldRows = new ArrayList<ShieldRow>(shields.size());
            for (int i = 0; i < shields.size(); i++) {
                var activation = observations.get(i).activation();
                if (!stable && activation != Activation.INACCESSIBLE) activation = Activation.UNKNOWN;
                var reasons = new ArrayList<>(List.of("host_evidence_missing", "behavior_evidence_missing"));
                reasons.add(switch (activation) {
                    case EXPECTED_OPTION -> "startup_option_observed";
                    case OPTION_ABSENT -> "startup_option_absent";
                    case CONFLICTING_OPTIONS -> "startup_conflicting_options";
                    case INACCESSIBLE -> "startup_inaccessible";
                    case UNKNOWN -> "startup_unknown";
                });
                if (!stable) reasons.add("startup_identity_unavailable_or_changed");
                for (var code : reasons) used.put(code, ACTIONS.get(code));
                shieldRows.add(new ShieldRow(shields.get(i), agents.get(i).toString(), activation, reasons));
            }
            rows.add(new JvmRow(candidate.pid(), candidate.startTicks(), identity,
                    observations.getFirst().at().toString(), shieldRows));
        }
        for (var code : globalReasons) used.put(code, ACTIONS.get(code));
        return new Snapshot(scan.bootId(), limit, shields, count, scan.unreadable(), discoveryTruncated,
                inspectionTruncated, discoveryTruncated || inspectionTruncated || scan.unreadable() > 0 || inaccessible,
                globalReasons, rows, used);
    }
}
