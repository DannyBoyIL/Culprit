package io.github.dannyboyil.culprit.api;

import io.github.dannyboyil.culprit.report.TestFailure;
import io.github.dannyboyil.culprit.report.UnifiedDiff;
import io.github.dannyboyil.culprit.triage.Build;
import io.github.dannyboyil.culprit.triage.Category;
import io.github.dannyboyil.culprit.triage.Triage;
import io.github.dannyboyil.culprit.triage.Usage;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A triaged build as the API returns it.
 *
 * @param id a UUID for a stored triage, or the example's id
 * @param createdAt null for an example
 * @param triagedBy the model that answered, or {@code fingerprint} for the rules alone
 * @param usedFallback the model's answer could not be read, so the rules answered
 */
public record TriageView(
    String id,
    Instant createdAt,
    String triagedBy,
    boolean usedFallback,
    String commitMessage,
    int failedTests,
    List<GroupView> groups) {

  static final int MAX_TRACE_CHARS = 4_000;

  /** {@code suspectDiff} is what the commit changed in the suspect file, or null. */
  public record GroupView(
      Category category,
      String suspectFile,
      String suspectDiff,
      String explanation,
      List<FailureView> failures) {}

  public record FailureView(
      String test, boolean flaky, String type, String message, String trace) {}

  static TriageView of(String id, Instant createdAt, String triagedBy, Build build, Triage triage) {
    // A parameterized test can report the same name twice, so each name holds a queue.
    Map<String, List<TestFailure>> byTest = new HashMap<>();
    build.failures().forEach(f -> byTest.computeIfAbsent(f.test(), k -> new ArrayList<>()).add(f));
    List<GroupView> groups =
        triage.groups().stream()
            .map(g ->
                new GroupView(
                    g.category(),
                    g.suspectFile(),
                    suspectDiff(build.diff(), g.suspectFile()),
                    g.explanation(),
                    g.tests().stream().map(t -> failure(byTest.get(t).removeFirst())).toList()))
            .toList();
    return new TriageView(
        id,
        createdAt,
        triagedBy,
        fellBack(triage.usage()),
        build.diff().message(),
        build.failures().size(),
        groups);
  }

  static boolean fellBack(Usage usage) {
    return usage.fallbacks() > 0;
  }

  static String suspectDiff(UnifiedDiff diff, String file) {
    return file == null ? null : diff.section(file).orElse(null);
  }

  private static FailureView failure(TestFailure f) {
    String trace = f.trace().strip();
    if (trace.length() > MAX_TRACE_CHARS) {
      trace = trace.substring(0, MAX_TRACE_CHARS) + "\n... [cut]";
    }
    return new FailureView(f.test(), f.flaky(), f.type(), f.message(), trace);
  }
}
