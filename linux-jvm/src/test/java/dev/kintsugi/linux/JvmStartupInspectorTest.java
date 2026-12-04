package dev.kintsugi.linux;

import dev.kintsugi.assurance.CoverageAssessment.Activation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class JvmStartupInspectorTest {
    @TempDir Path proc;

    @Test void missingProcessCannotAcquireStartupEvidence() {
        var snapshot = new JvmInventory.Snapshot("boot", List.of(), 0, false);
        var result = new JvmStartupInspector(proc).inspect(snapshot,
                new JvmInventory.Candidate(12, 99), proc.resolve("agent.jar"));
        assertEquals(Activation.INACCESSIBLE, result.activation());
        assertNull(result.process());
    }

    @Test void optionsAreOnlyClassifiedAsStartupClues() {
        Path agent = Path.of("/run/shirudo-java/java-sql-inj.jar");
        assertEquals(Activation.EXPECTED_OPTION,
                JvmStartupInspector.classify("java\0-javaagent:" + agent + "\0Main", "", agent));
        assertEquals(Activation.EXPECTED_OPTION,
                JvmStartupInspector.classify("java\0Main", "JAVA_TOOL_OPTIONS=-javaagent:" + agent, agent));
        assertEquals(Activation.OPTION_ABSENT, JvmStartupInspector.classify("java\0Main", "", agent));
        assertEquals(Activation.CONFLICTING_OPTIONS,
                JvmStartupInspector.classify("java\0-javaagent:/other.jar", "", agent));
        assertEquals(Activation.UNKNOWN,
                JvmStartupInspector.classify("java", "JAVA_TOOL_OPTIONS='-javaagent:" + agent + "'", agent));
        String both = "java\0-javaagent:/run/shirudo-java/java-sql-inj.jar\0-javaagent:/run/shirudo-java/java-base64.jar";
        for (String name : new String[]{"java-sql-inj", "java-base64"}) {
            assertEquals(Activation.CONFLICTING_OPTIONS,
                    JvmStartupInspector.classify(both, "", Path.of("/run/shirudo-java/" + name + ".jar")));
        }
    }

    @Test void preservesAgentTokenBoundariesDuplicatesAndQuotedEnvironmentRules() {
        Path agent = Path.of("/run/shirudo-java/sql.jar");
        String option = "-javaagent:" + agent;
        assertEquals(Activation.EXPECTED_OPTION, JvmStartupInspector.classify("java\0" + option + "=config\0Main", "", agent));
        assertEquals(Activation.CONFLICTING_OPTIONS, JvmStartupInspector.classify("java\0" + option + "suffix", "", agent));
        assertEquals(Activation.CONFLICTING_OPTIONS, JvmStartupInspector.classify(option, "JAVA_TOOL_OPTIONS=" + option, agent));
        assertEquals(Activation.CONFLICTING_OPTIONS, JvmStartupInspector.classify(option, "_JAVA_OPTIONS=-javaagent:/other.jar", agent));
        assertEquals(Activation.UNKNOWN, JvmStartupInspector.classify(option, "JDK_JAVA_OPTIONS=-Dprivate='value'", agent));
        assertEquals(Activation.OPTION_ABSENT, JvmStartupInspector.classify("java", "UNRELATED='value'\0XJAVA_TOOL_OPTIONS=" + option, agent));
        for (String space : new String[]{" ", "\t", "\r", "\n", "\u000b", "\f"}) {
            assertEquals(Activation.EXPECTED_OPTION, JvmStartupInspector.classify("java", "JAVA_TOOL_OPTIONS=" + space + option + space, agent));
        }
        assertEquals(Activation.OPTION_ABSENT, JvmStartupInspector.classify("java", "JAVA_TOOL_OPTIONS=-Dx=x\u2003" + option, agent));
        assertEquals(Activation.EXPECTED_OPTION, JvmStartupInspector.classify(option,
                "JAVA_TOOL_OPTIONS=-Dkey=value\0".repeat(12000) + "UNRELATED='ignored'\0", agent));
    }

    private JvmStartupInspector realInspector(Path agent) throws Exception {
        java.nio.file.Files.createDirectories(proc.resolve("sys/kernel/random"));
        java.nio.file.Files.writeString(proc.resolve("sys/kernel/random/boot_id"), "boot");
        var base = java.nio.file.Files.createDirectories(proc.resolve("42/ns"));
        java.nio.file.Files.createSymbolicLink(base.resolve("pid"), Path.of("pid:[1]"));
        java.nio.file.Files.createSymbolicLink(base.resolve("mnt"), Path.of("mnt:[2]"));
        var executable = java.nio.file.Files.writeString(proc.resolve("java"), "test executable");
        java.nio.file.Files.createSymbolicLink(proc.resolve("42/exe"), executable);
        java.nio.file.Files.writeString(proc.resolve("42/stat"), "42 (java) S" + " 0".repeat(18) + " 77 0");
        java.nio.file.Files.writeString(proc.resolve("42/status"), "Name: java\nUid: 1000 1000 1000 1000\n");
        java.nio.file.Files.writeString(proc.resolve("42/cmdline"), "java\0-javaagent:" + agent + "\0Main");
        java.nio.file.Files.writeString(proc.resolve("42/environ"), "PRIVATE=value");
        return new JvmStartupInspector(proc);
    }

    @Test void boundedReaderPreservesUtf8AndExactLimitAndRejectsOversize() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeTrue(System.getProperty("os.name").equals("Linux"));
        Path agent = Path.of("/run/shirudo-java/sql.jar");
        var inspector = realInspector(agent);
        var snapshot = new JvmInventory.Snapshot("boot", List.of(), 0, false);
        var candidate = new JvmInventory.Candidate(42, 77);
        String unicode = "UNRELATED=" + "euro-€".repeat(2000);
        java.nio.file.Files.writeString(proc.resolve("42/environ"), unicode);
        var read = JvmStartupInspector.class.getDeclaredMethod("read", Path.class);
        read.setAccessible(true);
        assertEquals(unicode, read.invoke(inspector, proc.resolve("42/environ")));
        assertEquals(Activation.EXPECTED_OPTION, inspector.inspect(snapshot, candidate, agent).activation());
        java.nio.file.Files.writeString(proc.resolve("42/environ"), "UNRELATED=" + "x".repeat(1024 * 1024 - 10));
        assertEquals(Activation.EXPECTED_OPTION, inspector.inspect(snapshot, candidate, agent).activation());
        java.nio.file.Files.writeString(proc.resolve("42/environ"), "x".repeat(1024 * 1024 + 1));
        assertEquals(Activation.INACCESSIBLE, inspector.inspect(snapshot, candidate, agent).activation());
    }

    @Test void rereadsLiveStartupAndIdentityAndClearsScratchBytes() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeTrue(System.getProperty("os.name").equals("Linux"));
        Path agent = Path.of("/run/shirudo-java/sql.jar");
        var inspector = realInspector(agent);
        var snapshot = new JvmInventory.Snapshot("boot", List.of(), 0, false);
        var candidate = new JvmInventory.Candidate(42, 77);
        var first = inspector.inspect(snapshot, candidate, agent);
        java.nio.file.Files.writeString(proc.resolve("42/cmdline"), "java\0Main");
        java.nio.file.Files.writeString(proc.resolve("42/status"), "Uid: 2000 2000 2000 2000\n");
        var next = inspector.inspect(snapshot, candidate, agent);
        assertEquals(Activation.OPTION_ABSENT, next.activation());
        assertNotEquals(first.process(), next.process());
        var buffer = JvmStartupInspector.class.getDeclaredField("readBuffer");
        buffer.setAccessible(true);
        for (byte value : (byte[]) buffer.get(inspector)) assertEquals(0, value);
    }
    @Test void batchSharesIdentityTimeAndClassifiesEachShieldWithoutCaching() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeTrue(System.getProperty("os.name").equals("Linux"));
        Path sql = Path.of("/run/shirudo-java/java-sql-inj.jar");
        Path base64 = Path.of("/run/shirudo-java/java-base64.jar");
        var inspector = realInspector(sql);
        var snapshot = new JvmInventory.Snapshot("boot", List.of(), 0, false);
        var candidate = new JvmInventory.Candidate(42, 77);
        var batch = inspector.inspectBatch(snapshot, candidate, List.of(base64, sql));
        assertEquals(Activation.CONFLICTING_OPTIONS, batch.get(0).activation());
        assertEquals(Activation.EXPECTED_OPTION, batch.get(1).activation());
        assertEquals(batch.get(0).process(), batch.get(1).process());
        assertEquals(batch.get(0).at(), batch.get(1).at());
        java.nio.file.Files.writeString(proc.resolve("42/cmdline"), "java\\0Main");
        var refreshed = inspector.inspectBatch(snapshot, candidate, List.of(base64, sql));
        assertTrue(refreshed.stream().allMatch(x -> x.activation() == Activation.OPTION_ABSENT));
    }

    @Test void batchRejectsReusedDiscoveryIdentityForBothShields() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeTrue(System.getProperty("os.name").equals("Linux"));
        Path sql = Path.of("/run/shirudo-java/java-sql-inj.jar");
        var inspector = realInspector(sql);
        var results = inspector.inspectBatch(new JvmInventory.Snapshot("boot", List.of(), 0, false),
                new JvmInventory.Candidate(42, 76), List.of(sql, Path.of("/run/shirudo-java/java-base64.jar")));
        assertTrue(results.stream().allMatch(x -> x.process() == null && x.activation() == Activation.UNKNOWN));
        assertThrows(IllegalArgumentException.class, () -> inspector.inspectBatch(
                new JvmInventory.Snapshot("boot", List.of(), 0, false), new JvmInventory.Candidate(42, 77), List.of()));
    }

}
