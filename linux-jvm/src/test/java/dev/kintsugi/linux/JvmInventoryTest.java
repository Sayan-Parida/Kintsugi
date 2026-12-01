package dev.kintsugi.linux;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JvmInventoryTest {
    @Test
    void readsField22WithSpacesAndParenthesesInCommandName() {
        String stat = "123 (my java ) launcher) S" + " 0".repeat(18) + " 47582 0";
        assertEquals(47582, JvmInventory.startTicks(stat));
    }

    @Test
    void rejectsMissingStartTime() {
        assertThrows(IllegalArgumentException.class, () -> JvmInventory.startTicks("123 (java) S"));
    }

    @Test void candidateLimitMakesIncompleteDiscoveryExplicit(@org.junit.jupiter.api.io.TempDir java.nio.file.Path proc) throws Exception {
        org.junit.jupiter.api.Assumptions.assumeTrue(System.getProperty("os.name").equals("Linux"));
        java.nio.file.Files.createDirectories(proc.resolve("sys/kernel/random"));
        java.nio.file.Files.writeString(proc.resolve("sys/kernel/random/boot_id"), "boot");
        for (int pid = 1; pid <= 3; pid++) {
            var entry = java.nio.file.Files.createDirectory(proc.resolve(Integer.toString(pid)));
            java.nio.file.Files.createSymbolicLink(entry.resolve("exe"), java.nio.file.Path.of("/jdk/bin/java"));
            java.nio.file.Files.writeString(entry.resolve("stat"), pid + " (java) S" + " 0".repeat(18) + " 77 0");
        }
        var scan = new JvmInventory(proc).scan(java.time.Duration.ofSeconds(1), 2);
        assertEquals(2, scan.candidates().size());
        org.junit.jupiter.api.Assertions.assertTrue(scan.truncated());
    }
}
