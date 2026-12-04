package dev.kintsugi.fixtures;

import java.io.IOException;
import java.io.Reader;

/** Shared command framing: reject oversized input before allocating the whole line. */
final class FixtureInput {
    private FixtureInput() {}
    static String line(Reader input) throws IOException {
        var line = new StringBuilder();
        for (int c; (c = input.read()) >= 0;) {
            if (c == '\n') return line.toString();
            if (c == '\r') {
                if (input.read() == '\n') return line.toString();
                throw new IOException("Invalid command framing");
            }
            if (line.length() >= 256) throw new IOException("Fixture command limit");
            line.append((char) c);
        }
        if (!line.isEmpty()) throw new IOException("Unterminated fixture command");
        return null;
    }
}
