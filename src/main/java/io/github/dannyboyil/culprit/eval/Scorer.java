package io.github.dannyboyil.culprit.eval;

import io.github.dannyboyil.culprit.triage.Category;
import io.github.dannyboyil.culprit.triage.Group;
import io.github.dannyboyil.culprit.triage.Triage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Scores triages against the answer key.
 *
 * <ul>
 *   <li>Grouping: pairwise precision, recall and F1 over the pairs of failed tests in one build,
 *       summed over all builds. A pair is positive when both tests have the same cause.
 *   <li>Category: per fault, the category most of its tests got, against the true one.
 *   <li>Culprit hit@1: per fault with a fix location, whether the file most of its tests were
 *       blamed on is one of the fix files.
 * </ul>
 *
 * A test the triager left out counts as a group of its own with no category and no file.
 */
public final class Scorer {

  public record Miss(String scenario, String fault, String what, String expected, String got) {}

  public record Score(
      int scenarios,
      int faults,
      double pairPrecision,
      double pairRecall,
      double pairF1,
      double categoryAccuracy,
      double culpritHitAt1,
      List<Miss> misses) {}

  private long truePairs, predictedPairs, bothPairs;
  private int faults, categoryHits, blamable, culpritHits, scenarios;
  private final List<Miss> misses = new ArrayList<>();

  public void add(Scenario scenario, Triage triage) {
    scenarios++;
    Map<String, String> fault = scenario.truth().faultByTest();
    Map<String, Group> predicted = new HashMap<>();
    for (Group g : triage.groups()) {
      for (String t : g.tests()) {
        predicted.put(t, g);
      }
    }
    List<String> tests = new ArrayList<>(fault.keySet());
    tests.sort(null);
    for (int i = 0; i < tests.size(); i++) {
      for (int j = i + 1; j < tests.size(); j++) {
        boolean same = fault.get(tests.get(i)).equals(fault.get(tests.get(j)));
        Group a = predicted.get(tests.get(i));
        boolean together = a != null && a == predicted.get(tests.get(j));
        truePairs += same ? 1 : 0;
        predictedPairs += together ? 1 : 0;
        bothPairs += same && together ? 1 : 0;
      }
    }
    for (Scenario.Fault f : scenario.truth().faults()) {
      List<Group> groups =
          tests.stream().filter(t -> fault.get(t).equals(f.id())).map(predicted::get).toList();
      faults++;
      Category category = majority(groups, g -> g == null ? null : g.category());
      if (category == f.category()) {
        categoryHits++;
      } else {
        misses.add(miss(scenario, f, "category", f.category(), category));
      }
      if (!f.files().isEmpty()) {
        blamable++;
        String file = majority(groups, g -> g == null ? null : g.suspectFile());
        if (file != null && f.files().contains(file)) {
          culpritHits++;
        } else {
          misses.add(miss(scenario, f, "culprit", String.join(",", f.files()), file));
        }
      }
    }
  }

  public Score score() {
    double p = ratio(bothPairs, predictedPairs);
    double r = ratio(bothPairs, truePairs);
    double f1 = p + r == 0 ? 0 : 2 * p * r / (p + r);
    return new Score(
        scenarios,
        faults,
        round(p),
        round(r),
        round(f1),
        round(ratio(categoryHits, faults)),
        round(ratio(culpritHits, blamable)),
        List.copyOf(misses));
  }

  private static <T> T majority(List<Group> groups, Function<Group, T> value) {
    Map<T, Long> counts =
        groups.stream()
            .map(value)
            .filter(Objects::nonNull)
            .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
    return counts.entrySet().stream()
        .max(Map.Entry.<T, Long>comparingByValue().thenComparing(e -> e.getKey().toString()))
        .map(Map.Entry::getKey)
        .orElse(null);
  }

  private static Miss miss(Scenario s, Scenario.Fault f, String what, Object expected, Object got) {
    return new Miss(s.id(), f.id(), what, String.valueOf(expected), String.valueOf(got));
  }

  private static double ratio(long a, long b) {
    return b == 0 ? 1.0 : (double) a / b;
  }

  private static double round(double v) {
    return Math.round(v * 1000) / 1000.0;
  }
}
