package io.github.dannyboyil.culprit.triage;

import io.github.dannyboyil.culprit.report.TestFailure;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads the model's JSON and holds it to what is known for a fact, whatever it claims: each failure
 * lands in exactly one group, rerun passes are flaky, and only candidate files are blamed.
 */
final class AnswerReader {

  /** The response schema sent to Gemini. The explanation comes before the verdict on purpose. */
  static final String SCHEMA =
      """
      {"type":"object","required":["groups"],"properties":{"groups":{"type":"array","items":{
        "type":"object",
        "required":["failures","explanation","category","suspectFile"],
        "propertyOrdering":["failures","explanation","category","suspectFile"],
        "properties":{
          "failures":{"type":"array","items":{"type":"integer"}},
          "explanation":{"type":"string"},
          "category":{"type":"string","enum":["PRODUCT_BUG","TEST_BUG","ENVIRONMENT","FLAKY"]},
          "suspectFile":{"type":"string","nullable":true}}}}}}
      """;

  record Answer(List<AnswerGroup> groups) {}

  record AnswerGroup(
      List<Integer> failures, String explanation, Category category, String suspectFile) {}

  private static final JsonMapper JSON = JsonMapper.builder().build();

  private AnswerReader() {}

  /** Empty when the text is not a usable answer. */
  static Optional<List<Group>> read(String text, Build build) {
    Answer answer;
    try {
      answer = JSON.readValue(unfenced(text), Answer.class);
    } catch (JacksonException e) {
      return Optional.empty();
    }
    if (answer == null || answer.groups() == null) {
      return Optional.empty();
    }
    Set<String> candidates = TriagePrompt.candidateFiles(build);
    Set<Integer> left = new TreeSet<>();
    for (int i = 1; i <= build.failures().size(); i++) {
      left.add(i);
    }
    List<Group> groups = new ArrayList<>();
    List<TestFailure> disputed = new ArrayList<>();
    for (AnswerGroup g : answer.groups()) {
      if (g == null || g.failures() == null || g.category() == null) {
        continue;
      }
      List<TestFailure> members =
          g.failures().stream()
              .filter(n -> n != null && left.remove(n))
              .map(n -> build.failures().get(n - 1))
              .toList();
      String suspect = candidates.contains(g.suspectFile()) ? g.suspectFile() : null;
      String explanation = g.explanation() == null ? "" : g.explanation();
      if (g.category() == Category.FLAKY) {
        // Only a rerun pass proves a test flaky, so this claim is false for the others.
        members.stream().filter(f -> !f.flaky()).forEach(disputed::add);
      } else {
        addGroup(groups, members, false, g.category(), suspect, explanation);
      }
      addGroup(groups, members, true, Category.FLAKY, suspect, explanation);
    }
    if (groups.isEmpty() && disputed.isEmpty()) {
      return Optional.empty();
    }
    left.forEach(n -> disputed.add(build.failures().get(n - 1)));
    if (!disputed.isEmpty()) {
      Build rest = new Build(disputed, build.diff(), build.sources());
      groups.addAll(new FingerprintTriager().triage(rest).groups());
    }
    return Optional.of(groups);
  }

  private static void addGroup(
      List<Group> groups,
      List<TestFailure> members,
      boolean flaky,
      Category category,
      String suspect,
      String explanation) {
    List<String> tests =
        members.stream().filter(f -> f.flaky() == flaky).map(TestFailure::test).toList();
    if (!tests.isEmpty()) {
      groups.add(new Group(tests, category, suspect, explanation));
    }
  }

  private static String unfenced(String text) {
    if (text == null) {
      return "";
    }
    int from = text.indexOf('{');
    int to = text.lastIndexOf('}');
    return from < 0 || to < from ? "" : text.substring(from, to + 1);
  }
}
