package io.github.dannyboyil.culprit.triage;

import io.github.dannyboyil.culprit.report.Frame;
import io.github.dannyboyil.culprit.report.TestFailure;
import io.github.dannyboyil.culprit.report.UnifiedDiff.FileChange;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Turns a build into the model's input. */
final class TriagePrompt {

  static final int MAX_DIFF_CHARS = 60_000;
  static final int MAX_MESSAGE_CHARS = 600;
  static final int MAX_FRAMES = 6;

  private TriagePrompt() {}

  static String load(String name) {
    try (InputStream in = TriagePrompt.class.getResourceAsStream("/prompts/" + name)) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** Files a fix can be in: what the commit changed, and the failing tests themselves. */
  static Set<String> candidateFiles(Build build) {
    Set<String> files = new LinkedHashSet<>();
    build.diff().files().stream().map(FileChange::path).forEach(files::add);
    build.failures().forEach(f -> files.add(testFile(f)));
    return files;
  }

  /** The test's source at Maven's conventional path. */
  static String testFile(TestFailure f) {
    return "src/test/java/" + f.testClass().replaceAll("\\$.*", "").replace('.', '/') + ".java";
  }

  static String user(Build build) {
    StringBuilder failures = new StringBuilder();
    for (int i = 0; i < build.failures().size(); i++) {
      describe(i + 1, build.failures().get(i), failures);
    }
    return section("commit_and_diff", cut(build.diff().text(), MAX_DIFF_CHARS))
        + section("failures", failures.toString())
        + section("candidate_files", String.join("\n", candidateFiles(build)));
  }

  private static void describe(int number, TestFailure f, StringBuilder out) {
    out.append('#').append(number).append(' ').append(f.test());
    if (f.flaky()) {
      out.append(" (passed on rerun)");
    }
    out.append('\n').append(f.type()).append(": ");
    out.append(cut(f.message(), MAX_MESSAGE_CHARS)).append('\n');
    Collection<String> causes = new LinkedHashSet<>(f.causes());
    causes.forEach(c -> out.append("caused by ").append(c).append('\n'));
    List<Frame> frames = FingerprintTriager.appFrames(f).stream().distinct().toList();
    frames.stream()
        .limit(MAX_FRAMES)
        .forEach(fr ->
            out.append("  at ")
                .append(fr.className())
                .append('.')
                .append(fr.method())
                .append('(')
                .append(fr.file())
                .append(':')
                .append(fr.line())
                .append(")\n"));
    out.append('\n');
  }

  /** Wraps build data in a tag that the data itself cannot close. */
  private static String section(String tag, String content) {
    return "<"
        + tag
        + ">\n"
        + content.replace("</" + tag, "< /" + tag).strip()
        + "\n</"
        + tag
        + ">\n\n";
  }

  private static String cut(String s, int max) {
    return s.length() <= max ? s : s.substring(0, max) + "... [cut]";
  }
}
