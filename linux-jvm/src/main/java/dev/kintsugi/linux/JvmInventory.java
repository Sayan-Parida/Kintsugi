package dev.kintsugi.linux;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Best-effort discovery within the observer's procfs view. */
public final class JvmInventory {
    public record Candidate(long pid, long startTicks) {
    }

    public record Snapshot(String bootId, List<Candidate> candidates, int unreadable, boolean truncated) {
        public Snapshot {
            candidates = List.copyOf(candidates);
        }
    }

    private final Path proc;

    public JvmInventory(Path proc) {
        this.proc = proc;
    }

    public Snapshot scan(Duration budget) throws IOException {
        return scan(budget, Integer.MAX_VALUE);
    }

    /** Stop collecting candidates at the caller's memory bound; truncation is explicit. */
    public Snapshot scan(Duration budget, int maxCandidates) throws IOException {
        if (maxCandidates < 1) throw new IllegalArgumentException("Candidate limit must be positive");
        long maxNanos = budget.toNanos();
        if (maxNanos <= 0) {
            throw new IllegalArgumentException("Scan budget must be positive");
        }
        long started = System.nanoTime();
        String bootId = Files.readString(proc.resolve("sys/kernel/random/boot_id")).strip();
        List<Candidate> candidates = new ArrayList<>();
        int unreadable = 0;
        boolean truncated = false;

        try (var entries = Files.newDirectoryStream(proc)) {
            for (Path entry : entries) {
                if (System.nanoTime() - started >= maxNanos) {
                    truncated = true;
                    break;
                }
                String name = entry.getFileName().toString();
                if (!processName(name)) {
                    continue;
                }
                try {
                    Path executable = Files.readSymbolicLink(entry.resolve("exe"));
                    if (!executable.getFileName().toString().equals("java")) {
                        continue;
                    }
                    long ticks = startTicks(Files.readString(entry.resolve("stat")));
                    if (executable.equals(Files.readSymbolicLink(entry.resolve("exe")))
                            && ticks == startTicks(Files.readString(entry.resolve("stat")))) {
                        if (candidates.size() == maxCandidates) {
                            truncated = true;
                            break;
                        }
                        candidates.add(new Candidate(Long.parseLong(name), ticks));
                    } else {
                        unreadable++;
                    }
                } catch (NoSuchFileException ignored) {
                    // The process disappeared or has no executable (for example a kernel thread).
                } catch (IOException | IllegalArgumentException unreadableProcess) {
                    unreadable++;
                }
            }
        }
        candidates.sort(Comparator.comparingLong(Candidate::pid));
        return new Snapshot(bootId, candidates, unreadable, truncated);
    }

    private static boolean processName(String name) {
        if (name.isEmpty() || name.length() > 10 || name.charAt(0) < '1' || name.charAt(0) > '9') return false;
        for (int i = 1; i < name.length(); i++) {
            if (name.charAt(i) < '0' || name.charAt(i) > '9') return false;
        }
        return true;
    }

    static long startTicks(String stat) {
        // Skip fields without splitting all of stat; command names can contain ')'.
        int end = stat.lastIndexOf(')');
        if (end < 0) throw new IllegalArgumentException("Missing process name in proc stat");
        int position = end + 1;
        for (int field = 0; field <= 19; field++) {
            while (position < stat.length() && whitespace(stat.charAt(position))) position++;
            int start = position;
            while (position < stat.length() && !whitespace(stat.charAt(position))) position++;
            if (start == position) throw new IllegalArgumentException("Missing start time in proc stat");
            if (field == 19) return Long.parseLong(stat.substring(start, position));
        }
        throw new IllegalArgumentException("Missing start time in proc stat");
    }

    static boolean whitespace(char value) {
        return value == ' ' || (value >= '\t' && value <= '\r');
    }
}
