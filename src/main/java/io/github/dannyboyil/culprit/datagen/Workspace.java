package io.github.dannyboyil.culprit.datagen;

import io.github.dannyboyil.culprit.datagen.FaultCatalog.Edit;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.w3c.dom.Document;

/**
 * A git copy of the subject app where faults are applied, committed and tested. Every run starts
 * from the baseline commit.
 */
final class Workspace {

  /** Variables the subject's tests read; cleared so the caller's shell cannot leak into a run. */
  private static final List<String> SUBJECT_ENV = List.of("SHOP_DB_URL", "INVOICE_DIR", "TZ");

  private static final Map<String, String> GIT_IDENTITY =
      Map.of(
          "GIT_AUTHOR_NAME", "Shop Developer",
          "GIT_AUTHOR_EMAIL", "dev@shop.example",
          "GIT_COMMITTER_NAME", "Shop Developer",
          "GIT_COMMITTER_EMAIL", "dev@shop.example",
          "GIT_AUTHOR_DATE", "2026-11-20T10:00:00Z",
          "GIT_COMMITTER_DATE", "2026-11-20T10:00:00Z");

  private final Path subject;
  private final Path dir;

  Workspace(Path subject, Path dir) {
    this.subject = subject;
    this.dir = dir;
  }

  Path dir() {
    return dir;
  }

  void init() throws IOException {
    deleteRecursively(dir);
    try (Stream<Path> files = Files.walk(subject)) {
      for (Path from : files.filter(p -> !p.startsWith(subject.resolve("target"))).toList()) {
        Path to = dir.resolve(subject.relativize(from).toString());
        if (Files.isDirectory(from)) {
          Files.createDirectories(to);
        } else {
          Files.copy(from, to);
          to.toFile().setExecutable(from.toFile().canExecute());
        }
      }
    }
    Files.writeString(dir.resolve(".gitignore"), "target/\n");
    git("init", "-q", "-b", "main");
    git("add", "-A");
    git("commit", "-q", "-m", "Baseline");
    git("tag", "baseline");
  }

  void reset() {
    git("reset", "-q", "--hard", "baseline");
    git("clean", "-q", "-fd");
  }

  void apply(List<Edit> edits) throws IOException {
    for (Edit edit : edits) {
      Path file = dir.resolve(edit.file());
      Files.writeString(file, FaultCatalog.apply(Files.readString(file), edit));
    }
  }

  /** Commits the working tree and returns the commit as a reviewer sees it: message, then diff. */
  String commit(String message) {
    git("add", "-A");
    git("commit", "-q", "-m", message);
    return git("show", "--no-color", "--format=%B", "HEAD");
  }

  /** Runs the suite with Surefire's reruns on, as CI would, and returns the merged report. */
  Document runTests(Map<String, String> env) throws IOException {
    Map<String, String> runEnv = new HashMap<>(env);
    runEnv.putIfAbsent("TZ", "UTC"); // CI runners use UTC; the suite has date-sensitive tests
    run(
        List.of(
            dir.resolve("mvnw").toString(),
            "-q",
            "-B",
            "clean",
            "test",
            "-Dsurefire.rerunFailingTestsCount=2",
            "-Dmaven.test.failure.ignore=true"),
        runEnv);
    return TestReport.merge(dir.resolve("target/surefire-reports"));
  }

  private String git(String... args) {
    List<String> cmd = new java.util.ArrayList<>(List.of("git"));
    cmd.addAll(List.of(args));
    return run(cmd, GIT_IDENTITY);
  }

  private String run(List<String> cmd, Map<String, String> env) {
    try {
      ProcessBuilder pb = new ProcessBuilder(cmd).directory(dir.toFile()).redirectErrorStream(true);
      SUBJECT_ENV.forEach(pb.environment()::remove);
      pb.environment().putAll(env);
      Process p = pb.start();
      String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
      if (p.waitFor() != 0) {
        throw new IllegalStateException("Failed: " + String.join(" ", cmd) + "\n" + out);
      }
      return out;
    } catch (IOException e) {
      throw new IllegalStateException(e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }

  static void deleteRecursively(Path path) throws IOException {
    if (!Files.exists(path)) {
      return;
    }
    try (Stream<Path> files = Files.walk(path)) {
      for (Path p : files.sorted(Comparator.reverseOrder()).toList()) {
        Files.delete(p);
      }
    }
  }
}
