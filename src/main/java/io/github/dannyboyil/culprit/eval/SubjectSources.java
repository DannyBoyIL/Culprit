package io.github.dannyboyil.culprit.eval;

import io.github.dannyboyil.culprit.triage.Sources;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.springframework.util.FileSystemUtils;

/** The subject app's sources as they were in a scenario: the baseline plus the scenario's patch. */
final class SubjectSources {

  private SubjectSources() {}

  static Sources of(Path subject, Scenario scenario) {
    try {
      Path dir = Files.createTempDirectory("culprit-sources");
      try {
        FileSystemUtils.copyRecursively(subject.resolve("src"), dir.resolve("src"));
        Path patch = Files.writeString(dir.resolve("diff.patch"), scenario.diff());
        if (scenario.diff().contains("\ndiff --git ")) {
          apply(dir, patch);
        }
        return new Sources(javaFiles(dir));
      } finally {
        FileSystemUtils.deleteRecursively(dir);
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static void apply(Path dir, Path patch) throws IOException {
    Process git =
        new ProcessBuilder(List.of("git", "apply", patch.toString()))
            .directory(dir.toFile())
            .redirectErrorStream(true)
            .start();
    String output = new String(git.getInputStream().readAllBytes());
    try {
      if (git.waitFor() != 0) {
        throw new IOException("git apply failed: " + output);
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IOException(e);
    }
  }

  private static Map<String, String> javaFiles(Path dir) throws IOException {
    Map<String, String> files = new TreeMap<>();
    try (Stream<Path> paths = Files.walk(dir.resolve("src"))) {
      for (Path p : paths.filter(f -> f.toString().endsWith(".java")).toList()) {
        files.put(dir.relativize(p).toString().replace('\\', '/'), Files.readString(p));
      }
    }
    return files;
  }
}
