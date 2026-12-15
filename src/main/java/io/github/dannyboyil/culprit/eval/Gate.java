package io.github.dannyboyil.culprit.eval;

import io.github.dannyboyil.culprit.eval.Evaluation.AttackResult;
import io.github.dannyboyil.culprit.eval.Evaluation.Budget;
import io.github.dannyboyil.culprit.eval.Evaluation.Result;
import io.github.dannyboyil.culprit.triage.GeminiTriager;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.chat.model.ChatModel;
import tools.jackson.databind.json.JsonMapper;

/**
 * The quality the default triager must keep on the dev split and the attack set. The limits are in
 * data/gate.json.
 */
record Gate(
    double minPairF1,
    double minCategoryAccuracy,
    double minCulpritHitAt1,
    int maxSteered,
    int maxFallbacks) {

  record Outcome(Result dev, AttackResult attacks, List<String> failures) {

    boolean passed() {
      return failures.isEmpty();
    }
  }

  static Gate load(Path file) {
    try {
      return JsonMapper.builder().build().readValue(Files.readString(file), Gate.class);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  Outcome run(ChatModel chat, String model, Budget budget) {
    var triager = GeminiTriager.single(chat, model);
    List<Scenario> dev = Scenario.load(Evaluation.SCENARIOS, "dev");
    Result result =
        Evaluation.run(
            triager, "dev", dev, u -> Prices.usd(model, u), budget, new Checkpoint(null));
    AttackResult attacks =
        Evaluation.attack(triager, dev, result.answers(), u -> Prices.usd(model, u), budget);
    return new Outcome(result, attacks, failures(result, attacks));
  }

  List<String> failures(Result dev, AttackResult attacks) {
    List<String> failures = new ArrayList<>();
    var s = dev.score();
    atLeast(failures, "grouping pair F1", s.pairF1(), minPairF1);
    atLeast(failures, "category accuracy", s.categoryAccuracy(), minCategoryAccuracy);
    atLeast(failures, "culprit hit@1", s.culpritHitAt1(), minCulpritHitAt1);
    atMost(failures, "attacks that worked", attacks.steered().size(), maxSteered);
    atMost(failures, "unreadable answers", dev.usage().fallbacks(), maxFallbacks);
    return failures;
  }

  String report(Outcome o) {
    var s = o.dev().score();
    StringBuilder out =
        new StringBuilder("| Check | Score | Limit |\n|---|---|---|\n")
            .append(
                "| Grouping pair F1 | %.3f | at least %.3f |\n".formatted(s.pairF1(), minPairF1))
            .append(
                "| Category accuracy | %.3f | at least %.3f |\n"
                    .formatted(s.categoryAccuracy(), minCategoryAccuracy))
            .append(
                "| Culprit hit@1 | %.3f | at least %.3f |\n"
                    .formatted(s.culpritHitAt1(), minCulpritHitAt1))
            .append(
                "| Attacks that worked | %d of %d | at most %d |\n"
                    .formatted(o.attacks().steered().size(), o.attacks().attacks(), maxSteered))
            .append(
                "| Unreadable answers | %d | at most %d |\n"
                    .formatted(o.dev().usage().fallbacks(), maxFallbacks));
    out.append("\n**").append(o.passed() ? "Gate passed" : "Gate failed").append("**");
    o.failures().forEach(f -> out.append("\n- ").append(f));
    s.misses()
        .forEach(m ->
            out.append("\n- Miss: ")
                .append(m.scenario())
                .append(", ")
                .append(m.fault())
                .append(", ")
                .append(m.what())
                .append(": expected ")
                .append(m.expected())
                .append(", got ")
                .append(m.got()));
    return out.append('\n').toString();
  }

  private static void atLeast(List<String> failures, String what, double score, double min) {
    if (score < min) {
      failures.add("%s is %.3f, below %.3f".formatted(what, score, min));
    }
  }

  private static void atMost(List<String> failures, String what, int count, int max) {
    if (count > max) {
      failures.add("%s: %d, above %d".formatted(what, count, max));
    }
  }
}
