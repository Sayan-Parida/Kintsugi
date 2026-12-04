package dev.kintsugi.fixtures;

import java.io.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FixtureInputTest {
    @Test void boundsAllocationBeforeReadingAnEntireMalformedLine() {
        int[] reads = {0};
        Reader unending = new Reader() {
            public int read(char[] chars, int offset, int length) {
                chars[offset] = 'x'; reads[0]++; return 1;
            }
            public void close() {}
        };
        assertThrows(IOException.class, () -> FixtureInput.line(unending));
        assertEquals(257, reads[0]);
    }
    @Test void preservesValidCommandsAndCrlfWithoutConsumingTheNextRecord() throws Exception {
        var input = new StringReader("CHECK 00000000-0000-4000-8000-000000000001\r\nQUIT\n");
        assertEquals("CHECK 00000000-0000-4000-8000-000000000001", FixtureInput.line(input));
        assertEquals("QUIT", FixtureInput.line(input));
        assertNull(FixtureInput.line(input));
    }
    @Test void rejectsOversizedUnterminatedAndMalformedFraming() {
        for (String value : new String[]{"x".repeat(257) + "\n", "unterminated", "QUIT\rbad"}) {
            assertThrows(IOException.class, () -> FixtureInput.line(new StringReader(value)));
        }
    }
}
