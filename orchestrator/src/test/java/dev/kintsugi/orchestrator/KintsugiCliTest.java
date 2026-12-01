package dev.kintsugi.orchestrator;

import java.io.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class KintsugiCliTest {
    @Test void directAndSpringEntryPointsUseTheSameParser() {
        var bytes = new ByteArrayOutputStream();
        var original = System.out;
        try {
            System.setOut(new PrintStream(bytes));
            assertEquals(0, KintsugiCli.execute(new String[]{"--help"}));
        } finally {
            System.setOut(original);
        }
        var direct = bytes.toString();
        bytes.reset();
        try (var context = org.springframework.boot.SpringApplication.run(KintsugiApplication.class)) {
            assertEquals(0, context.getBean(AssessmentCli.class).run(new String[]{"--help"}, new PrintStream(bytes)));
        }
        assertEquals(direct, bytes.toString());
    }
}
