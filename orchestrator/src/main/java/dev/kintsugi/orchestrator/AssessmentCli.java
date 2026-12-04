package dev.kintsugi.orchestrator;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import dev.kintsugi.assurance.CoverageAssessment.*;
import dev.kintsugi.linux.*;
import dev.kintsugi.assurance.ShieldValidators;
import java.io.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;

final class AssessmentCli {
    // Help and terminal-only commands do not need to initialize Jackson.
    private static final class Json {
        static final ObjectMapper MAPPER = new ObjectMapper()
                .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
                .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS);
    }
    private static final String HELP = """
            Kintsugi | read-only JVM shield assurance
              doctor [--profile=FILE] [--shirudo-dir=ABSOLUTE_DIRECTORY] [--json]
              inventory [--json]
              report [--shield=NAME] [--max-jvms=N] [--json]
              watch --shield=NAME [--interval-ms=N] [--json]
              verify-host --profile=FILE [--json]
              assess --pid=N --shield=NAME --digest=SHA256 [--profile=FILE] [--closing-profile=FILE] [--fixture-pipes] [--json]
            First use: doctor, inventory, report; no profile or Shirudo required for observation.
            doctor checks local readiness only; never contacts Shirudo or executes a verifier.
            Authorized assessments: see docs/QUICKSTART.md and LINUX-VALIDATION.md.
            Supported Java shields: java-sql-inj, java-base64 (Base64 behavioural target: JDK 24+).
            report defaults to both shields, 256 JVMs (1-1024), 5s best-effort budget; coverage stays UNKNOWN.
            report exit 0 means snapshot completed, not verified protection; 3 means partial/unavailable.
            watch emits startup observations only; coverage stays UNKNOWN. Default interval 2000ms (250-3600000).
            --fixture-pipes authorizes the named test JVM only. Inherit its stdout on stdin and its stdin on FD 3.
            Exit 0 completed/verified, 1 verification failed or qualified COVERAGE_GAP/RESIDUAL_EFFECT,
            2 invalid configuration, 3 unknown or incomplete. Inventory success is not a coverage verdict.
            """;
    private final Path proc;
    private final boolean linux;

    AssessmentCli(Path proc, boolean linux) { this.proc = proc; this.linux = linux; }

    int run(String[] args, PrintStream out) {
        boolean json = Arrays.asList(args).contains("--json");
        if (args.length == 0 || Arrays.asList(args).contains("--help")) { out.print(HELP); return 0; }
        var report = new LinkedHashMap<String,Object>();
        int exit = 3;
        try {
            String command = args[0];
            Set<String> allowed = switch (command) {
                case "inventory" -> Set.of("json");
                case "doctor" -> Set.of("json", "profile", "shirudo-dir");
                case "report" -> Set.of("json", "shield", "max-jvms");
                case "watch" -> Set.of("json", "shield", "interval-ms");
                case "verify-host" -> Set.of("json", "profile");
                case "assess" -> Set.of("json", "pid", "shield", "digest", "profile", "closing-profile", "fixture-pipes");
                default -> throw configuration("command", "Choose doctor, inventory, report, watch, verify-host or assess. Run --help for syntax.");
            };
            var options = new HashMap<String,String>();
            for (int i = 1; i < args.length; i++) {
                if (!args[i].startsWith("--"))
                    throw configuration("options", "Use --option=value syntax. Run --help for supported options.");
                String[] part = args[i].substring(2).split("=", 2);
                boolean flag = Set.of("json","fixture-pipes").contains(part[0]);
                if (!allowed.contains(part[0]))
                    throw configuration("options", "Remove unsupported options. Run --help for this command's options.");
                if (flag != (part.length == 1) || (!flag && part[1].isBlank()))
                    throw configuration(part[0], flag ? "Use this flag without a value."
                            : "Supply a nonempty value using --option=value.");
                if (options.put(part[0], flag ? "true" : part[1]) != null)
                    throw configuration(part[0], "Supply each option only once.");
            }
            report.put("command", command);
            if (command.equals("report")) {
                List<String> shields = JvmCoverageReport.SHIELDS;
                if (options.containsKey("shield")) {
                    supportedShield(options.get("shield"));
                    shields = List.of(options.get("shield"));
                }
                int max;
                try { max = Integer.parseInt(options.getOrDefault("max-jvms", "256")); }
                catch (NumberFormatException invalid) {
                    throw configuration("max-jvms", "Supply an integer JVM limit from 1 to 1024.");
                }
                if (max < 1 || max > JvmCoverageReport.MAX_JVMS)
                    throw configuration("max-jvms", "Supply an integer JVM limit from 1 to 1024.");
                if (!linux) throw new IOException();
                return ReportCommand.run(proc, shields, max, json, out);
            }
            if (command.equals("watch")) {
                String shield = options.get("shield");
                if (shield == null || !shield.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,254}"))
                    throw configuration("shield", "Supply --shield=NAME: 1-255 letters, digits, dots, underscores or hyphens, starting with a letter or digit.");
                supportedShield(shield);
                long interval;
                try { interval = Long.parseLong(options.getOrDefault("interval-ms", "2000")); }
                catch (NumberFormatException invalid) {
                    throw configuration("interval-ms", "Supply an integer polling interval from 250 to 3600000 milliseconds.");
                }
                if (interval < 250 || interval > 3600000)
                    throw configuration("interval-ms", "Supply an integer polling interval from 250 to 3600000 milliseconds.");
                if (!linux) throw new IOException();
                return WatchCommand.run(proc, Path.of("/run/shirudo-java", shield + ".jar"), interval, json, out);
            }
            OperatorProfile profile = null;
            if (options.containsKey("profile")) {
                try { profile = OperatorProfile.load(Path.of(options.get("profile")), Json.MAPPER); }
                catch (NoSuchFileException missing) {
                    throw configuration("profile", "Check that --profile names an existing operator profile file.");
                } catch (AccessDeniedException | SecurityException denied) {
                    throw configuration("profile", "Check permission to read the operator profile. Keep its contents private.");
                } catch (IOException | RuntimeException invalid) {
                    throw configuration("profile", "Supply a readable regular, non-symlink operator JSON profile with complete policy, nonce and window fields. Start with docs/QUICKSTART.md; use the profile schema in examples/operator-profile.example.json and LINUX-VALIDATION.md.");
                }
            }
            if (command.equals("doctor")) {
                Path directory;
                try { directory = Path.of(options.getOrDefault("shirudo-dir", "/run/shirudo-java")); }
                catch (InvalidPathException invalid) {
                    throw configuration("shirudo-dir", "Supply an absolute local directory path.");
                }
                if (!directory.isAbsolute())
                    throw configuration("shirudo-dir", "Supply an absolute local directory path.");
                var diagnosis = DoctorCommand.inspect(proc, linux, directory, profile);
                report.put("schema", 1);
                report.put("trustVerified", false);
                report.put("checks", diagnosis);
                exit = diagnosis.stream().anyMatch(c -> c.status().equals("ERROR")) ? 3 : 0;
            } else if ((command.equals("verify-host") || options.containsKey("fixture-pipes")) && profile == null)
                throw configuration("profile", "Supply --profile=FILE for verify-host or --fixture-pipes. Use independently approved operator policy.");
            report.put("command", command);
            if (command.equals("doctor")) {
                // Local readiness was collected above; no verification or inventory is run.
            } else if (command.equals("assess")) {
                for (String required : List.of("pid", "shield", "digest")) {
                    if (!options.containsKey(required))
                        throw configuration(required, "Supply --pid=N, --shield=NAME and --digest=SHA256 for assess.");
                }
                long pid;
                try { pid = Long.parseLong(options.get("pid")); }
                catch (NumberFormatException invalid) {
                    throw configuration("pid", "Supply --pid as a positive decimal process ID visible to this observer.");
                }
                if (pid <= 0)
                    throw configuration("pid", "Supply --pid as a positive decimal process ID visible to this observer.");
                Shield shield;
                try { shield = new Shield(options.get("shield"), options.get("digest")); }
                catch (IllegalArgumentException invalid) {
                    throw configuration("shield/digest", "Use a shield name of 1-255 letters, digits, dots, underscores or hyphens starting with a letter or digit, and a 64-digit hexadecimal payload digest.");
                }
                supportedShield(shield.name());
                exit = assess(pid, shield, profile, options.get("closing-profile"), options.containsKey("fixture-pipes"), report);
            } else if (command.equals("verify-host")) {
                var receipt = receipt(profile, null, report);
                exit = receipt == null ? 3 : switch (receipt.verification().state()) {
                    case VERIFIED -> 0; case FAILED -> 1; case UNKNOWN -> 3;
                };
            } else {
                if (!linux) throw new IOException();
                var snapshot = new JvmInventory(proc).scan(Duration.ofSeconds(5));
                report.put("bootId", snapshot.bootId());
                report.put("unreadable", snapshot.unreadable());
                report.put("truncated", snapshot.truncated());
                report.put("jvms", snapshot.candidates().stream().map(c -> Map.of(
                        "pid", c.pid(), "startTicks", c.startTicks(), "coverage", "UNKNOWN")).toList());
                exit = snapshot.truncated() ? 3 : 0;
            }
        } catch (IOException | SecurityException unavailable) {
            report.put("reasons", List.of(linux ? "procfs_unavailable" : "unsupported_environment"));
            exit = 3;
        } catch (ConfigurationError invalid) {
            report.clear();
            report.put("error", "invalid_configuration");
            report.put("field", invalid.field);
            report.put("guidance", invalid.getMessage());
            exit = 2;
        } catch (RuntimeException invalid) {
            report.clear();
            report.put("error", "invalid_configuration");
            report.put("field", "configuration");
            report.put("guidance", "Check command options and the operator profile schema. Run --help and consult LINUX-VALIDATION.md.");
            exit = 2;
        }
        try {
            if (json) out.println(Json.MAPPER.writeValueAsString(report));
            else if ("doctor".equals(report.get("command")) && report.containsKey("checks")) {
                out.println("Local readiness only; trust and protection remain UNKNOWN.");
                for (var check : (List<?>) report.get("checks")) {
                    var c = (DoctorCommand.Check) check;
                    out.printf("%-26s %-14s %s: %s%n", c.name(), c.status(), c.reason(), c.guidance());
                }
            } else report.forEach((key,value) -> {
                if (key.equals("jvms") && value instanceof List<?> rows) {
                    out.printf("Visible JVMs (%d)%n", rows.size());
                    for (var row : rows) out.println("  " + row);
                } else out.printf("%s = %s%n", key, value);
            });
        } catch (IOException failure) { return 3; }
        return out.checkError() ? 3 : exit;
    }

    private static void supportedShield(String name) {
        try { ShieldValidators.requireSupported(name); }
        catch (IllegalArgumentException unsupported) {
            throw configuration("shield", "Supported shields are java-sql-inj and java-base64. Base64 behavioural fixtures require a JDK 24+ target and the documented safety lane.");
        }
    }

    // Only fixed application text and recognized field names enter public errors.
    private static ConfigurationError configuration(String field, String guidance) {
        return new ConfigurationError(field, guidance);
    }

    private static final class ConfigurationError extends IllegalArgumentException {
        final String field;
        ConfigurationError(String field, String guidance) {
            super(guidance);
            this.field = field;
        }
    }

    private OperatorProfile.Receipt receipt(OperatorProfile p, String boot, Map<String,Object> report) {
        if (p == null || !p.current()) {
            report.put("hostVerification", "UNKNOWN");
            report.put("hostReason", p == null ? "profile_missing" : "challenge_window_invalid");
            return null;
        }
        var r = p.verify(boot);
        if (!p.current()) {
            report.put("hostVerification", "UNKNOWN");
            report.put("hostReason", "challenge_window_expired");
            return null;
        }
        report.put("hostVerification", r.verification().state());
        report.put("hostReason", r.verification().reason());
        return r;
    }

    private int assess(long pid, Shield shield, OperatorProfile profile, String closingFile, boolean fixture, Map<String,Object> report)
            throws IOException {
        report.put("pid", pid);
        report.put("shield", shield.name());
        report.put("digest", shield.payloadDigest());
        report.put("hostVerification", "UNKNOWN");
        report.put("startup", "UNKNOWN");
        report.put("behaviour", "INCONCLUSIVE");
        report.put("probeAssessment", "UNKNOWN");
        report.put("coverage", "UNKNOWN");
        if (!linux) throw new IOException();
        var inventory = new JvmInventory(proc).scan(Duration.ofSeconds(5));
        var r = receipt(profile, inventory.bootId(), report);
        var candidate = inventory.candidates().stream().filter(c -> c.pid() == pid).findFirst();
        if (candidate.isEmpty()) {
            report.put("reasons", List.of(inventory.truncated() ? "inventory_truncated" : "jvm_not_visible"));
            return 3;
        }
        var inspector = new JvmStartupInspector(proc);
        var service = new CoverageService(inspector);
        Identity identity;
        try { identity = inspector.identity(pid); }
        catch (IOException | IllegalArgumentException | UnsupportedOperationException unavailable) {
            report.put("reasons", List.of("process_ended_or_identity_inaccessible"));
            return 3;
        }
        var intent = new Intent(identity, shield);
        var agent = Path.of("/run/shirudo-java", shield.name() + ".jar");
        var c = candidate.get();
        var result = service.assess(intent, inventory, c, agent, r == null ? null : r.approved(),
                r == null ? null : r.chain(), r == null ? null : r.verification(), null, Duration.ofMinutes(1));
        String detail = null;
        if (fixture && r != null && result.host() != null && result.host().shield().equals(shield)
                && (result.host().state() == HostState.VERIFIED_PRESENT || result.host().state() == HostState.VERIFIED_RETIRED)
                && intent.process().equals(result.startup().process())) {
            try {
                result = FixturePipes.assess(proc, service, intent, inventory, c, agent, r);
            } catch (java.util.concurrent.TimeoutException timeout) { detail = "fixture_timeout"; }
            catch (Exception unavailable) { detail = "fixture_channel_or_session_invalid"; }
        }
        var reasons = new ArrayList<>(result.reasons());
        var finished = java.time.Instant.now();
        report.put("assessmentFinished", finished.toString());
        System.err.println("assessment_finished=" + finished);
        OperatorProfile closing = null;
        OperatorProfile.Receipt last = null;
        String closingError = null;
        if (closingFile != null) {
            long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
            while (closing == null && System.nanoTime() < deadline) {
                try {
                    var loaded = OperatorProfile.load(Path.of(closingFile), Json.MAPPER);
                    if (!java.time.Instant.parse(loaded.window().issued()).isBefore(finished)) closing = loaded;
                    else closingError = "closing_attestation_predates_assessment";
                } catch (IOException | RuntimeException invalid) { closingError = "closing_profile_invalid_or_missing"; }
                if (closing == null) {
                    try { Thread.sleep(100); }
                    catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); break; }
                }
            }
            if (closing != null && closing.current()) {
                last = closing.verify(inventory.bootId());
                closingError = null;
            }
        }
        report.put("closingHostVerification", last == null ? "UNKNOWN" : last.verification().state());
        report.put("closingHostReason", last == null ? "closing_evidence_unavailable" : last.verification().reason());
        reasons.addAll(AttestationWindow.validate(profile, r, closing, last, finished, java.time.Instant.now()));
        if (closingError != null) reasons.add(closingError);
        try {
            if (!identity.equals(inspector.identity(pid))) reasons.add("process_identity_changed_after_closing");
        } catch (IOException | RuntimeException unavailable) { reasons.add("process_identity_inaccessible_after_closing"); }
        if (detail != null) reasons.add(detail);
        if (profile != null && profile.mapping() != null && !inventory.bootId().equals(profile.mapping().bootId()))
            reasons.add("approved_boot_id_mismatch");
        if (r != null && !profile.current()) reasons.add("challenge_window_expired");
        else report.put("probeAssessment", result.conclusion());
        report.put("hostShieldState", result.host() == null ? HostState.UNKNOWN : result.host().state());
        report.put("startup", result.startup().activation());
        if (result.behavior() != null) report.put("behaviour", result.behavior().outcome());
        report.put("reasons", reasons);
        if (reasons.isEmpty()) {
            report.put("coverage", result.conclusion());
            return result.conclusion() == dev.kintsugi.assurance.Assessment.Conclusion.COVERAGE_GAP
                    || result.conclusion() == dev.kintsugi.assurance.Assessment.Conclusion.RESIDUAL_EFFECT ? 1 : 0;
        }
        return (r != null && r.verification().state() == dev.kintsugi.shirudo.ShirudoCli.State.FAILED)
                || (last != null && last.verification().state() == dev.kintsugi.shirudo.ShirudoCli.State.FAILED) ? 1 : 3;
    }
}
