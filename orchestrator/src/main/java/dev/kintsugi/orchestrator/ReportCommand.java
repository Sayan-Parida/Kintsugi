package dev.kintsugi.orchestrator;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.StreamWriteFeature;
import com.fasterxml.jackson.core.json.JsonWriteFeature;
import dev.kintsugi.assurance.CoverageAssessment.*;
import dev.kintsugi.linux.*;
import java.io.*;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

final class ReportCommand {
    private ReportCommand() {}
    static int run(Path proc, List<String> shields, int limit, boolean json, PrintStream out) throws IOException {
        var inventory = new JvmInventory(proc);
        var inspector = new JvmStartupInspector(proc);
        var service = new JvmCoverageReport(new JvmCoverageReport.Source() {
            public JvmInventory.Snapshot scan(Duration budget, int max) throws IOException { return inventory.scan(budget, max); }
            public List<Startup> inspect(JvmInventory.Snapshot scan, JvmInventory.Candidate candidate, List<Path> agents) {
                return inspector.inspectBatch(scan, candidate, agents);
            }
        }, System::nanoTime);
        JvmCoverageReport.Snapshot snapshot;
        try { snapshot = service.collect(shields, limit); }
        catch (IOException | SecurityException unavailable) {
            snapshot = new JvmCoverageReport.Snapshot("unavailable", limit, shields.stream().sorted().toList(),
                    0, 0, false, false, true, List.of("procfs_unavailable"), List.of(),
                    Map.of("procfs_unavailable", JvmCoverageReport.ACTIONS.get("procfs_unavailable")));
        }
        if (json) writeJson(snapshot, out); else writeTable(snapshot, out);
        return out.checkError() || snapshot.incomplete() ? 3 : 0;
    }
    private static final class Json {
        static final JsonFactory FACTORY = JsonFactory.builder().disable(StreamWriteFeature.AUTO_CLOSE_TARGET)
                .enable(JsonWriteFeature.ESCAPE_NON_ASCII).build();
    }
    static void writeJson(JvmCoverageReport.Snapshot s, PrintStream out) throws IOException {
        try (var g = Json.FACTORY.createGenerator(out)) {
            g.writeStartObject();
            g.writeNumberField("schema", 1); g.writeStringField("command", "report");
            g.writeBooleanField("startupObservationOnly", true);
            g.writeStringField("bootId", s.bootId());
            strings(g, "selectedShields", s.shields());
            g.writeNumberField("maxJvms", s.maxJvms()); g.writeNumberField("budgetMillis", JvmCoverageReport.BUDGET_MILLIS);
            g.writeNumberField("discoveredJvms", s.discoveredJvms()); g.writeNumberField("reportedJvms", s.jvms().size());
            g.writeNumberField("unreadable", s.unreadable());
            g.writeBooleanField("discoveryTruncated", s.discoveryTruncated());
            g.writeBooleanField("inspectionTruncated", s.inspectionTruncated());
            g.writeBooleanField("incomplete", s.incomplete());
            strings(g, "reasons", s.reasons());
            g.writeArrayFieldStart("jvms");
            for (var row : s.jvms()) {
                g.writeStartObject(); g.writeNumberField("pid", row.pid()); g.writeNumberField("startTicks", row.startTicks());
                g.writeStringField("observedAt", row.observedAt());
                g.writeFieldName("identity");
                if (row.identity() == null) g.writeNull();
                else {
                    Identity p = row.identity();
                    g.writeStartObject();
                    g.writeStringField("bootId", p.bootId()); g.writeNumberField("pid", p.pid());
                    g.writeNumberField("startTicks", p.startTicks());
                    g.writeStringField("pidNamespace", p.pidNamespace()); g.writeStringField("mountNamespace", p.mountNamespace());
                    g.writeStringField("executable", p.executable()); g.writeNumberField("executableDevice", p.executableDevice());
                    g.writeNumberField("executableInode", p.executableInode()); g.writeStringField("uid", p.uid());
                    g.writeEndObject();
                }
                g.writeArrayFieldStart("shields");
                for (var shield : row.shields()) {
                    g.writeStartObject(); g.writeStringField("shield", shield.shield());
                    g.writeStringField("expectedAgent", shield.expectedAgent()); g.writeStringField("startup", shield.startup().name());
                    g.writeStringField("hostVerification", "UNKNOWN"); g.writeStringField("behaviour", "INCONCLUSIVE");
                    g.writeBooleanField("freshBehaviouralProtection", false); g.writeStringField("coverage", "UNKNOWN");
                    strings(g, "reasons", shield.reasons()); g.writeEndObject();
                }
                g.writeEndArray(); g.writeEndObject();
            }
            g.writeEndArray(); g.writeObjectFieldStart("guidance");
            for (var entry : s.guidance().entrySet()) g.writeStringField(entry.getKey(), entry.getValue());
            g.writeEndObject(); g.writeEndObject(); g.writeRaw('\n');
        }
    }
    private static void strings(JsonGenerator g, String key, List<String> values) throws IOException {
        g.writeArrayFieldStart(key);
        for (String value : values) g.writeString(value);
        g.writeEndArray();
    }
    static void writeTable(JvmCoverageReport.Snapshot s, PrintStream out) {
        out.printf("JVM coverage report: %d visible JVMs; incomplete=%s; unreadable=%d; boot=%s%n",
                s.jvms().size(), s.incomplete(), s.unreadable(), safe(s.bootId()));
        out.println("Startup observations only. Fresh host/behaviour evidence unavailable; coverage UNKNOWN.");
        out.printf("%-9s %-13s %-13s %-21s %-8s %s%n", "PID", "START_TICKS", "SHIELD", "STARTUP", "COVERAGE", "REASON_CODES");
        for (var row : s.jvms()) {
            for (var shield : row.shields()) out.printf("%-9d %-13d %-13s %-21s %-8s %s%n",
                    row.pid(), row.startTicks(), shield.shield(), shield.startup(), "UNKNOWN", String.join(",", shield.reasons()));
            Identity p = row.identity();
            if (p == null) out.printf("  identity %d@%d: unavailable or changed%n", row.pid(), row.startTicks());
            else out.printf("  identity %d@%d: pidns=%s mntns=%s exe=%s dev:ino=%d:%d uid=%s observed=%s%n",
                    row.pid(), row.startTicks(), safe(p.pidNamespace()), safe(p.mountNamespace()), safe(p.executable()),
                    p.executableDevice(), p.executableInode(), safe(p.uid().replace('\t', ' ')), safe(row.observedAt()));
        }
        for (String reason : s.reasons()) out.println("Snapshot: " + reason);
        for (var entry : s.guidance().entrySet()) out.printf("%s: %s%n", entry.getKey(), entry.getValue());
    }
    static String safe(String value) {
        var result = new StringBuilder();
        for (int i = 0; i < value.length() && i < 160; i++) {
            char c = value.charAt(i);
            int type = Character.getType(c);
            result.append(Character.isISOControl(c) || type == Character.FORMAT
                    || type == Character.LINE_SEPARATOR || type == Character.PARAGRAPH_SEPARATOR ? '?' : c);
        }
        if (value.length() > 160) result.append("...");
        return result.toString();
    }
}
