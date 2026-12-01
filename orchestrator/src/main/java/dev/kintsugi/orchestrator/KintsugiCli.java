package dev.kintsugi.orchestrator;

import java.nio.file.Path;

/** Default read-only CLI path; Spring orchestration remains explicitly available. */
public final class KintsugiCli {
    private KintsugiCli() {}

    public static void main(String[] args) {
        if (Boolean.getBoolean("kintsugi.spring")) {
            KintsugiApplication.main(args);
            return;
        }
        System.exit(execute(args));
    }

    static int execute(String[] args) {
        return new AssessmentCli(Path.of("/proc"), System.getProperty("os.name").equals("Linux"))
                .run(args, System.out);
    }
}
