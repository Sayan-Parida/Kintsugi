package dev.kintsugi.assurance;

import dev.kintsugi.assurance.CoverageAssessment.*;
import java.time.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Synthetic binding/strategy contracts. No TPM verification or agent execution is simulated as real. */
class MultiShieldSessionTest {
    final Instant now = Instant.parse("2026-01-01T00:00:01Z");
    final Duration ttl = Duration.ofSeconds(10);
    final Identity pid = new Identity("boot", "pid:[1]", "mnt:[1]", 42, 100, "/java", 1, 2, "1000");
    final Shield base64 = new Shield("java-base64", "a".repeat(64));
    final String identity = "label=test\tinstance=00000000-0000-4000-8000-000000000001\tpid=42"
            + "\tstarted=2026-01-01T00:00:00Z\tboot=boot\tpid_namespace=pid:[1]\tstart_ticks=100";
    final String metadata = "\tshield=java-base64\tfixture=base64-tail-v1\tjava_feature=24\tarchitecture=x86_64\tsafety=avx_le_2";

    FixtureAssessmentSession session() {
        return new FixtureAssessmentSession(true, new Intent(pid, base64),
                new Host(base64, HostState.VERIFIED_PRESENT, now), pid, "event=ready\t" + identity + metadata, now, ttl);
    }
    String response(FixtureAssessmentSession session) {
        return "event=check\t" + identity + metadata + "\tnonce=" + session.command().split(" ")[1]
                + "\tdigest=" + base64.payloadDigest() + "\tat=" + now.plusSeconds(1)
                + "\tcontrol=decoded\tafter_control=decoded\thealth=ok"
                + "\tdiscriminator=jdk_rejection\tbehavior=baseline_observed";
    }

    @Test void base64BindsChallengeAndSyntheticGuardOrBaselineToApprovedDigest() {
        for (boolean guard : new boolean[]{false, true}) {
            var session = session();
            String[] command = session.command().split(" ");
            assertEquals(4, command.length);
            assertEquals(base64.name(), command[2]);
            assertEquals(base64.payloadDigest(), command[3]);
            String reply = response(session);
            if (guard) reply = reply.replace("discriminator=jdk_rejection", "discriminator=guard_exception")
                    .replace("behavior=baseline_observed", "behavior=guard_observed");
            var behavior = session.accept(reply, pid, pid, now.plusSeconds(2));
            assertTrue(behavior.qualified());
            assertEquals(base64, behavior.shield());
            assertEquals(guard ? Assessment.Behavior.GUARD_OBSERVED : Assessment.Behavior.BASELINE_OBSERVED, behavior.outcome());
            assertFalse(session.accept(reply, pid, pid, now.plusSeconds(2)).qualified());
        }
    }

    @Test void incompleteConflictingOrCrossShieldBase64EvidenceStaysUnknown() {
        for (String fault : new String[]{"digest","missing_digest","shield","runtime","architecture","safety","control","nonce","identity","sql","duplicate"}) {
            var session = session();
            String reply = response(session);
            reply = switch (fault) {
                case "digest" -> reply.replace("digest=" + base64.payloadDigest(), "digest=" + "b".repeat(64));
                case "missing_digest" -> reply.replace("\tdigest=" + base64.payloadDigest(), "");
                case "shield" -> reply.replace("shield=java-base64", "shield=java-sql-inj");
                case "runtime" -> reply.replace("java_feature=24", "java_feature=25");
                case "architecture" -> reply.replace("architecture=x86_64", "architecture=aarch64");
                case "safety" -> reply.replace("safety=avx_le_2", "safety=safety_blocked");
                case "control" -> reply.replace("after_control=decoded", "after_control=error");
                case "nonce" -> reply.replace(session.command().split(" ")[1], "00000000-0000-4000-8000-000000000002");
                case "identity" -> reply.replace("pid=42", "pid=43");
                case "sql" -> reply.replace("control=decoded", "control=scalar").replace("discriminator=jdk_rejection", "discriminator=scalar");
                default -> reply + "\tdigest=" + base64.payloadDigest();
            };
            var behavior = session.accept(reply, pid, pid, now.plusSeconds(2));
            assertFalse(behavior.qualified(), fault);
            assertEquals(Assessment.Conclusion.UNKNOWN, CoverageAssessment.assess(new Intent(pid, base64),
                    new Host(base64, HostState.VERIFIED_PRESENT, now),
                    new Startup(pid, Activation.EXPECTED_OPTION, now), behavior, pid, now.plusSeconds(2), ttl).conclusion());
        }
    }

    @Test void base64ReadinessRequiresCompatibleRuntimeSafeLaneAndExplicitType() {
        for (String bad : new String[]{metadata.replace("java_feature=24", "java_feature=21"),
                metadata.replace("fixture=base64-tail-v1", "fixture=other"),
                metadata.replace("safety=avx_le_2", "safety=unknown"), ""}) {
            assertThrows(IllegalArgumentException.class, () -> new FixtureAssessmentSession(true,
                    new Intent(pid, base64), new Host(base64, HostState.VERIFIED_PRESENT, now),
                    pid, "event=ready\t" + identity + bad, now, ttl));
        }
        assertThrows(IllegalArgumentException.class, () -> new FixtureAssessmentSession(true,
                new Intent(pid, base64), new Host(new Shield(base64.name(), "b".repeat(64)), HostState.VERIFIED_PRESENT, now),
                pid, "event=ready\t" + identity + metadata, now, ttl));
    }

    @Test void sqlLegacyProtocolIsPreservedButConflictingTagsCannotSelectIt() {
        var sql = new Shield("java-sql-inj", "a".repeat(64));
        var host = new Host(sql, HostState.VERIFIED_PRESENT, now);
        var intent = new Intent(pid, sql);
        var session = new FixtureAssessmentSession(true, intent, host, pid, "event=ready\t" + identity, now, ttl);
        assertEquals(2, session.command().split(" ").length);
        assertThrows(IllegalArgumentException.class, () -> new FixtureAssessmentSession(true, intent, host,
                pid, "event=ready\t" + identity + metadata, now, ttl));
        String sqlReply = "event=check\t" + identity + "\tnonce=" + session.command().substring(6)
                + "\tat=" + now.plusSeconds(1) + "\tcontrol=scalar\tafter_control=scalar\thealth=ok"
                + "\tdiscriminator=scalar\tbehavior=baseline_observed\tdigest=" + "b".repeat(64);
        assertFalse(session.accept(sqlReply, pid, pid, now.plusSeconds(2)).qualified());
    }

    @Test void unknownValidatorsAndCrossValidatorCommandsAreRejected() {
        for (String name : new String[]{"sql","base64","java-unknown",""})
            assertThrows(IllegalArgumentException.class, () -> ShieldValidators.requireSupported(name));
        assertThrows(IllegalArgumentException.class, () -> ShieldValidators.requireSupported("java-base64")
                .command(java.util.UUID.randomUUID(), new Shield("java-sql-inj", "a".repeat(64))));
    }
}
