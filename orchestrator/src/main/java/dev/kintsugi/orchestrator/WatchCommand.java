package dev.kintsugi.orchestrator;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.StreamWriteFeature;
import dev.kintsugi.assurance.CoverageAssessment.*;
import dev.kintsugi.linux.*;
import java.io.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

final class WatchCommand {
    static final int MAX_TRACKED = 1024;
    private WatchCommand() {}

    static int run(Path proc, Path agent, long intervalMillis, boolean json, PrintStream out) {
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
                    "poll_ms=" + intervalMillis + ";max_tracked=" + MAX_TRACKED), json, out, agent);
            while (!stopping.get() && !worker.isInterrupted()) {
                for (var event : watcher.poll()) emit(event, json, out, agent);
                if (out.checkError()) return 3;
                try { Thread.sleep(intervalMillis); }
                catch (InterruptedException interrupted) { worker.interrupt(); break; }
            }
            emit(JvmWatcher.event("WATCH_STOPPED", null, null, null, Activation.UNKNOWN,
                    "shutdown_requested"), json, out, agent);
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

    private static final class Json {
        static final JsonFactory FACTORY = JsonFactory.builder()
                .disable(StreamWriteFeature.AUTO_CLOSE_TARGET).build();
    }

    static void emit(JvmWatcher.Event event, boolean json, PrintStream out, Path agent) throws IOException {
        if (json) {
            // Fixed fields need no data binding, reflection, map or cached evidence.
            try (var generator = Json.FACTORY.createGenerator(out)) {
                generator.writeStartObject();
                generator.writeNumberField("schema", 1);
                generator.writeStringField("event", event.event());
                generator.writeStringField("at", event.at().toString());
                if (event.pid() != null) generator.writeNumberField("pid", event.pid());
                if (event.startTicks() != null) generator.writeNumberField("startTicks", event.startTicks());
                if (event.previousStartTicks() != null) generator.writeNumberField("previousStartTicks", event.previousStartTicks());
                generator.writeStringField("expectedAgent", agent.toString());
                generator.writeStringField("startup", event.startup().name());
                generator.writeStringField("detail", event.detail());
                generator.writeBooleanField("startupObservationOnly", true);
                generator.writeStringField("hostVerification", "UNKNOWN");
                generator.writeStringField("behaviour", "INCONCLUSIVE");
                generator.writeStringField("coverage", "UNKNOWN");
                generator.writeEndObject();
                generator.writeRaw('\n');
            }
        } else out.printf("%s %s%s startup=%s coverage=UNKNOWN behaviour=INCONCLUSIVE expectedAgent=%s %s%n",
                event.at(), event.event(), event.pid() == null ? "" : " pid=" + event.pid() + " startTicks=" + event.startTicks()
                        + (event.previousStartTicks() == null ? "" : " previousStartTicks=" + event.previousStartTicks()),
                event.startup(), agent, event.detail());
        out.flush();
    }
}
