package dev.javasprint;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class RunController {

    record RunRequest(String code, String stdin) {}

    record RunResult(boolean compiled, String stdout, String stderr, boolean timedOut) {}

    record Out(int code, String out, String err, boolean timedOut) {}

    private static final String BIN = Path.of(System.getProperty("java.home"), "bin").toString();
    private static final int MAX_CHARS = 20000;

    @PostMapping("/run")
    public RunResult run(@RequestBody RunRequest req) throws Exception {
        if (req.code() == null || req.code().length() > 50000) {
            return new RunResult(false, "", "Invalid source", false);
        }
        Path dir = Files.createTempDirectory("javasprint");
        try {
            Files.writeString(dir.resolve("Main.java"), req.code());
            Out compile = exec(dir, "", 15, BIN + "/javac", "-J-Xmx128m", "-J-XX:+UseSerialGC", "Main.java");
            if (compile.code() != 0) {
                return new RunResult(false, "", compile.err(), compile.timedOut());
            }
            Out run = exec(dir, req.stdin(), 5, BIN + "/java", "-Xmx64m", "-XX:+UseSerialGC", "-Xss512k", "-cp", ".", "Main");
            return new RunResult(true, run.out(), run.err(), run.timedOut());
        } finally {
            delete(dir);
        }
    }

    private Out exec(Path dir, String stdin, int seconds, String... cmd) throws Exception {
        Path in = dir.resolve("in.txt");
        Path out = dir.resolve("out.txt");
        Path err = dir.resolve("err.txt");
        Files.writeString(in, stdin == null ? "" : stdin);
        ProcessBuilder pb = new ProcessBuilder(cmd).directory(dir.toFile());
        pb.environment().clear();
        pb.redirectInput(in.toFile()).redirectOutput(out.toFile()).redirectError(err.toFile());
        Process p = pb.start();
        boolean done = p.waitFor(seconds, TimeUnit.SECONDS);
        if (!done) {
            p.destroyForcibly();
        }
        return new Out(done ? p.exitValue() : -1, read(out), read(err), !done);
    }

    private String read(Path file) throws IOException {
        String s = Files.readString(file);
        return s.length() > MAX_CHARS ? s.substring(0, MAX_CHARS) : s;
    }

    private void delete(Path dir) throws IOException {
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        }
    }
}
