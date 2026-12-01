package dev.kintsugi.orchestrator;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.kintsugi.assurance.CoverageAssessment.*;
import dev.kintsugi.linux.*;
import java.io.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

final class WatchCommand {
    static final int MAX_TRACKED = 1024;
    private WatchCommand() {}

    static int run(Path proc, Path agent, long intervalMillis, boolean json, ObjectMapper mapper, PrintStream out) {
        var inventory = new JvmInventory(proc);
        var inspector = new JvmStartupInspector(proc);
        var watcher = new JvmWatcher(new JvmWatcher.Source() {
            public JvmInventory.Snapshot scan() throws IOException {
                return inventory.scan(Duration.ofSeconds(1), MAX_TRACKED);
            }
            public Startup inspect(JvmInventory.Snapshot snapshot, JvmInventory.Candidate candidate) {
                return inspector.inspect(snapshot, candidate, agent);
            }
            public boolean definitelyAbsent(long pid) {
                try { return Files.notExists(proc.resolve(Long.toString(pid))); }
                catch (SecurityException denied) { return false; }
            }
            public Identity identity(long pid) throws IOException { return inspector.identity(pid); }
        }, MAX_TRACKED);
        var stopping = new AtomicBoolean();
        var finished = new CountDownLatch(1);
        Thread worker = Thread.currentThread();
        Thread hook = new Thread(() -> {
            stopping.set(true);
            worker.interrupt();
            try { finished.await(2, TimeUnit.SECONDS); }
            catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
        }, "kintsugi-watch-stop");
        Runtime.getRuntime().addShutdownHook(hook);
        try {
            emit(JvmWatcher.event("WATCH_STARTED", null, null, null, Activation.UNKNOWN,
                    "poll_ms=" + intervalMillis + ";max_tracked=" + MAX_TRACKED), json, mapper, out, agent);
            while (!stopping.get() && !worker.isInterrupted()) {
                for (var event : watcher.poll()) emit(event, json, mapper, out, agent);
                if (out.checkError()) return 3;
                try { Thread.sleep(intervalMillis); }
                catch (InterruptedException interrupted) { worker.interrupt(); break; }
            }
            emit(JvmWatcher.event("WATCH_STOPPED", null, null, null, Activation.UNKNOWN,
                    "shutdown_requested"), json, mapper, out, agent);
            return out.checkError() ? 3 : 0;
        } catch (IOException unavailable) {
            return 3;
        } finally {
            // Do not join the application thread: it may enter System.exit during shutdown.
            finished.countDown();
            try { Runtime.getRuntime().removeShutdownHook(hook); }
            catch (IllegalStateException shuttingDown) { /* JVM shutdown already owns the hook. */ }
        }
    }

    static void emit(JvmWatcher.Event event, boolean json, ObjectMapper mapper, PrintStream out, Path agent) throws IOException {
        var report = new LinkedHashMap<String, Object>();
        report.put("schema", 1);
        report.put("event", event.event());
        report.put("at", event.at().toString());
        if (event.pid() != null) report.put("pid", event.pid());
        if (event.startTicks() != null) report.put("startTicks", event.startTicks());
        if (event.previousStartTicks() != null) report.put("previousStartTicks", event.previousStartTicks());
        report.put("expectedAgent", agent.toString());
        report.put("startup", event.startup());
        report.put("detail", event.detail());
        report.put("startupObservationOnly", true);
        report.put("hostVerification", "UNKNOWN");
        report.put("behaviour", "INCONCLUSIVE");
        report.put("coverage", "UNKNOWN");
        if (json) out.println(mapper.writeValueAsString(report));
        else out.printf("%s %s%s startup=%s coverage=UNKNOWN behaviour=INCONCLUSIVE expectedAgent=%s %s%n",
                event.at(), event.event(), event.pid() == null ? "" : " pid=" + event.pid() + " startTicks=" + event.startTicks()
                        + (event.previousStartTicks() == null ? "" : " previousStartTicks=" + event.previousStartTicks()),
                event.startup(), agent, event.detail());
        out.flush();
    }
}
