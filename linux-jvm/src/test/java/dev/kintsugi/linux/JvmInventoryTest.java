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

    @Test void parsesOnlyField22WithoutLosingWhitespaceOrOverflowChecks() {
        for (long ticks : new long[]{0, 1, Long.MAX_VALUE}) {
            String stat = "42 (a ) b) S" + "\t0".repeat(18) + "\r\n" + ticks + " 999";
            assertEquals(ticks, JvmInventory.startTicks(stat));
        }
        assertThrows(IllegalArgumentException.class, () -> JvmInventory.startTicks("42 (java) S" + " 0".repeat(18)));
        assertThrows(NumberFormatException.class, () -> JvmInventory.startTicks("42 (java) S" + " 0".repeat(18) + " 9223372036854775808"));
    }

    @Test void rejectsNonPidDirectoryNames(@org.junit.jupiter.api.io.TempDir java.nio.file.Path proc) throws Exception {
        org.junit.jupiter.api.Assumptions.assumeTrue(System.getProperty("os.name").equals("Linux"));
        java.nio.file.Files.createDirectories(proc.resolve("sys/kernel/random"));
        java.nio.file.Files.writeString(proc.resolve("sys/kernel/random/boot_id"), "boot");
        for (String name : new String[]{"0", "01", "12345678901", "name", "１２", "123"}) {
            var entry = java.nio.file.Files.createDirectory(proc.resolve(name));
            java.nio.file.Files.createSymbolicLink(entry.resolve("exe"), java.nio.file.Path.of("/jdk/bin/java"));
            java.nio.file.Files.writeString(entry.resolve("stat"), "123 (java) S" + " 0".repeat(18) + " 77 0");
        }
        var scan = new JvmInventory(proc).scan(java.time.Duration.ofSeconds(1), 10);
        assertEquals(1, scan.candidates().size());
        assertEquals(123, scan.candidates().getFirst().pid());
    }
}
