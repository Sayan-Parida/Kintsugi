package dev.kintsugi.fixtures;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import static org.junit.jupiter.api.Assertions.*;

class Base64ShieldFixtureTest {
    @Test void safetyGateAndRejectionClassificationFailClosed() {
        assertTrue(Base64ShieldFixture.safeConfiguration("amd64", "2"));
        assertTrue(Base64ShieldFixture.safeConfiguration("x86_64", "0"));
        for (String flag : new String[]{"-1","3","4","invalid"})
            assertFalse(Base64ShieldFixture.safeConfiguration("amd64", flag));
        assertFalse(Base64ShieldFixture.safeConfiguration("aarch64", "2"));
        assertEquals("safety_blocked", Base64ShieldFixture.probe(false));
        // This checks a string classifier, not actual agent execution.
        assertEquals("guard_exception", Base64ShieldFixture.rejection("Rejected Base64 x64 tail-underflow candidate"));
        assertEquals("other_rejection", Base64ShieldFixture.rejection("unknown private error"));
    }

    @Test @Timeout(25) void controlledUnshieldedProcessBindsDigestAndRemainsHealthy() throws Exception {
        String arch = System.getProperty("os.arch");
        org.junit.jupiter.api.Assumptions.assumeTrue(arch.equals("amd64") || arch.equals("x86_64"));
        var builder = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-XX:UseAVX=2", "-XX:-EnableDynamicAgentLoading", "-cp",
                System.getProperty("surefire.test.class.path", System.getProperty("java.class.path")),
                Base64ShieldFixture.class.getName(), "baseline");
        for (String key : List.of("JAVA_TOOL_OPTIONS","JDK_JAVA_OPTIONS","_JAVA_OPTIONS")) builder.environment().remove(key);
        builder.redirectError(ProcessBuilder.Redirect.INHERIT);
        Process child = builder.start();
        try {
            var in = new BufferedReader(new InputStreamReader(child.getInputStream(), StandardCharsets.UTF_8));
            var out = new PrintWriter(child.getOutputStream(), true, StandardCharsets.UTF_8);
            var ready = fields(in.readLine());
            assertEquals("avx_le_2", ready.get("safety"));
            assertEquals("java-base64", ready.get("shield"));
            assertEquals("base64-tail-v1", ready.get("fixture"));
            assertEquals(Long.toString(child.pid()), ready.get("pid"));
            String digest = "a".repeat(64);
            UUID last = null;
            for (int i = 0; i < 3; i++) {
                last = UUID.randomUUID();
                out.println("CHECK " + last + " java-base64 " + digest);
                var reply = fields(in.readLine());
                assertEquals(last.toString(), reply.get("nonce"));
                assertEquals(digest, reply.get("digest"));
                assertEquals(ready.get("instance"), reply.get("instance"));
                assertEquals("jdk_rejection", reply.get("discriminator"));
                assertEquals("baseline_observed", reply.get("behavior"));
                assertEquals("decoded", reply.get("control"));
                assertEquals("decoded", reply.get("after_control"));
                assertEquals("ok", reply.get("health"));
            }
            out.println("CHECK " + last + " java-base64 " + digest);
            assertEquals("nonce_reused_or_limit", fields(in.readLine()).get("reason"));
            out.println("CHECK " + UUID.randomUUID() + " java-sql-inj " + digest);
            assertEquals("expected_bound_CHECK", fields(in.readLine()).get("reason"));
            out.println("QUIT");
            assertEquals("stopped", fields(in.readLine()).get("event"));
            assertEquals(0, child.waitFor());
        } finally {
            child.destroyForcibly();
        }
    }

    private Map<String, String> fields(String line) {
        assertNotNull(line);
        var result = new HashMap<String, String>();
        for (String part : line.split("\t")) {
            String[] pair = part.split("=", 2);
            assertNull(result.put(pair[0], pair[1]));
        }
        return result;
    }
}
