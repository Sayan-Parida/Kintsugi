package dev.kintsugi.orchestrator;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Local metadata/readability checks only. Never runs commands, contacts peers or reads quote contents. */
final class DoctorCommand {
    record Check(String name, String status, String reason, String guidance) {}
    private DoctorCommand() {}

    static List<Check> inspect(Path proc, boolean linux, Path shields, OperatorProfile profile) {
        var checks = new ArrayList<Check>();
        checks.add(new Check("java", Runtime.version().feature() == 21 ? "OK" : "WARNING",
                Runtime.version().feature() == 21 ? "java_21" : "runtime_differs_from_launcher",
                "Running Java " + Runtime.version().feature() + "; the packaged launcher requires Java 21. Select with JAVA_HOME; target requirements differ."));
        checks.add(new Check("platform", linux ? "OK" : "ERROR",
                linux ? "linux" : "linux_required", "Use Linux or Ubuntu WSL for procfs observation."));
        boolean readable = linux && readable(proc.resolve("sys/kernel/random/boot_id"))
                && readable(proc.resolve("self/stat")) && readable(proc.resolve("self/status"))
                && readable(proc.resolve("self/cmdline")) && readable(proc.resolve("self/environ"))
                && Files.isSymbolicLink(proc.resolve("self/exe"))
                && Files.isSymbolicLink(proc.resolve("self/ns/pid"))
                && Files.isSymbolicLink(proc.resolve("self/ns/mnt"));
        checks.add(new Check("procfs_self", readable ? "OK" : "ERROR",
                readable ? "self_readable" : "procfs_self_inaccessible",
                "Run in the target PID/mount namespace as an authorized observer. Do not relax procfs permissions."));
        checks.add(new Check("procfs_other_jvms", "WARNING", "visibility_not_proven",
                "Self access does not prove access to other users or namespaces. Run inventory/report; inaccessible evidence stays UNKNOWN."));
        for (String shield : JvmCoverageReport.SHIELDS) {
            boolean present = regularReadable(shields.resolve(shield + ".jar"));
            checks.add(new Check(shield, present ? "OK" : "NOT_CONFIGURED",
                    present ? "local_artifact_readable" : "local_artifact_unavailable",
                    "Local file availability only, not signature, load or protection verification. Shirudo is optional for inventory/report/watch."));
        }
        if (profile == null) {
            checks.add(new Check("verifier_configuration", "NOT_CONFIGURED", "profile_not_supplied",
                    "Optional for observation. For verification obtain an independently approved fresh profile, then use --profile=FILE."));
        } else {
            boolean executable = Files.isRegularFile(Path.of(profile.verifier())) && Files.isExecutable(Path.of(profile.verifier()));
            checks.add(new Check("verifier_configuration", executable ? "OK" : "ERROR",
                    executable ? "local_executable_present" : "verifier_executable_unavailable",
                    "Schema and local executable availability only. An operator must review forced-command restrictions and trust provenance; doctor never executes the verifier."));
            boolean evidence = regularReadable(Path.of(profile.evidence()));
            checks.add(new Check("evidence_file", evidence ? "OK" : "ERROR",
                    evidence ? "file_readable_not_verified" : "evidence_file_unavailable",
                    "Obtain fresh nonce-bound evidence through the authorized operator workflow. No quote contents were read."));
            boolean current = profile.current();
            checks.add(new Check("challenge_window", current ? "OK" : "ERROR",
                    current ? "window_current_not_verified" : "challenge_window_invalid",
                    "Request a new operator challenge and evidence; never refresh timestamps on old evidence."));
        }
        return List.copyOf(checks);
    }

    private static boolean readable(Path file) {
        try (var in = Files.newInputStream(file)) { return in.read() >= 0; }
        catch (IOException | SecurityException unavailable) { return false; }
    }
    private static boolean regularReadable(Path file) {
        return Files.isRegularFile(file) && Files.isReadable(file);
    }
}
