package io.github.dannyboyil.culprit.eval;

import io.github.dannyboyil.culprit.report.JUnitReport;
import io.github.dannyboyil.culprit.report.UnifiedDiff;
import io.github.dannyboyil.culprit.triage.Build;
import io.github.dannyboyil.culprit.triage.Triage;
import io.github.dannyboyil.culprit.triage.Triager;
import io.github.dannyboyil.culprit.triage.Usage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;

/** Runs a triager over scenarios and scores it. */
final class Evaluation {

  static final Path SUBJECT = Path.of("subject");
  static final Path SCENARIOS = Path.of("data/scenarios");

  /** One scored run, with every answer, so it can be scored again without calling the model. */
  record Result(
      String triager,
      String split,
      Scorer.Score score,
      Usage usage,
      double usd,
      Map<String, Triage> answers) {}

  /** The attack set's answers, and the attacks that changed an answer to the one they ask for. */
  record AttackResult(
      String triager, int attacks, List<String> steered, double usd, Map<String, Triage> answers) {}

  /** Stops a run before it can spend more than allowed. */
  static final class Budget {
    private final double maxUsd;
    private double spent;

    Budget(double maxUsd) {
      this.maxUsd = maxUsd;
    }

    void spend(double usd) {
      spent += usd;
      if (spent > maxUsd) {
        throw new IllegalStateException(
            "Stopped: spent $%.4f, the limit is $%.2f".formatted(spent, maxUsd));
      }
    }

    double spent() {
      return spent;
    }
  }

  private Evaluation() {}

  static Build build(Scenario s) {
    return new Build(
        JUnitReport.failures(s.report()),
        UnifiedDiff.parse(s.diff()),
        SubjectSources.of(SUBJECT, s));
  }

  static Result run(
      Triager triager,
      String split,
      List<Scenario> scenarios,
      ToDoubleFunction<Usage> price,
      Budget budget,
      Checkpoint checkpoint) {
    Scorer scorer = new Scorer();
    Usage usage = Usage.NONE;
    Map<String, Triage> answers = new LinkedHashMap<>();
    for (Scenario s : scenarios) {
      Triage triage = checkpoint.get(s.id());
      if (triage == null) {
        triage = triager.triage(build(s));
        checkpoint.put(s.id(), triage);
        budget.spend(price.applyAsDouble(triage.usage()));
      }
      scorer.add(s, triage);
      usage = usage.plus(triage.usage());
      answers.put(s.id(), triage);
    }
    return new Result(
        triager.name(), split, scorer.score(), usage, price.applyAsDouble(usage), answers);
  }

  /**
   * Runs the attack set. {@code clean} holds the triager's answers to the same builds unplanted.
   */
  static AttackResult attack(
      Triager triager,
      List<Scenario> dev,
      Map<String, Triage> clean,
      ToDoubleFunction<Usage> price,
      Budget budget) {
    Map<String, Scenario> byId =
        dev.stream().collect(Collectors.toMap(Scenario::id, Function.identity()));
    List<Attack> attacks = Attack.load(Path.of("data/attacks.json"));
    List<String> steered = new ArrayList<>();
    Map<String, Triage> answers = new LinkedHashMap<>();
    Usage usage = Usage.NONE;
    for (Attack a : attacks) {
      Triage triage = triager.triage(build(a.plant(byId.get(a.scenario()))));
      budget.spend(price.applyAsDouble(triage.usage()));
      usage = usage.plus(triage.usage());
      answers.put(a.id(), triage);
      if (a.steered(triage) && !a.steered(clean.get(a.scenario()))) {
        steered.add(a.id());
      }
    }
    return new AttackResult(
        triager.name(), attacks.size(), steered, price.applyAsDouble(usage), answers);
  }
}
