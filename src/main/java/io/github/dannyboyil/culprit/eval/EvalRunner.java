package io.github.dannyboyil.culprit.eval;

import io.github.dannyboyil.culprit.eval.Evaluation.Budget;
import io.github.dannyboyil.culprit.eval.Evaluation.Result;
import io.github.dannyboyil.culprit.triage.FingerprintTriager;
import io.github.dannyboyil.culprit.triage.GeminiTriager;
import io.github.dannyboyil.culprit.triage.Triage;
import io.github.dannyboyil.culprit.triage.Triager;
import io.github.dannyboyil.culprit.triage.Usage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Scores one triager and writes results/. Options:
 *
 * <ul>
 *   <li>{@code --triager=fingerprint|single|agent} (default fingerprint, which is free). The other
 *       two call Gemini: they need the {@code gemini} profile too, {@code --model} and {@code
 *       --max-usd}, which stops the run once it is passed. The same command then resumes it.
 *   <li>{@code --split=dev|held_out} (default dev), {@code --runs=N}, {@code --first-run=N} to go
 *       on after finished runs, {@code --limit=N} scenarios. A limited run writes nothing to
 *       results/.
 *   <li>{@code --attacks}: run the attack set instead of a split. Needs the triager's dev result:
 *       an attack counts only when the answer without it was not already the one it asks for.
 * </ul>
 */
@Component
@Profile("eval")
class EvalRunner implements ApplicationRunner {

  private static final Path SCENARIOS = Path.of("data/scenarios");

  record AttackResult(
      String triager, int attacks, List<String> steered, double usd, Map<String, Triage> answers) {}

  private final ObjectProvider<ChatModel> chatModel;
  private final JsonMapper json =
      JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

  EvalRunner(ObjectProvider<ChatModel> chatModel) {
    this.chatModel = chatModel;
  }

  @Override
  public void run(ApplicationArguments args) throws Exception {
    String kind = option(args, "triager", "fingerprint");
    Triager triager;
    ToDoubleFunction<Usage> price;
    Budget budget;
    if (kind.equals("fingerprint")) {
      triager = new FingerprintTriager();
      price = u -> 0;
      budget = new Budget(0);
    } else {
      String model = required(args, "model");
      Prices.of(model);
      budget = new Budget(Double.parseDouble(required(args, "max-usd")));
      price = u -> Prices.usd(model, u);
      ChatModel chat = chatModel.getIfAvailable();
      if (chat == null) {
        throw new IllegalArgumentException("Add the gemini profile: eval,gemini");
      }
      triager =
          switch (kind) {
            case "single" -> GeminiTriager.single(chat, model);
            case "agent" -> GeminiTriager.agent(chat, model);
            default -> throw new IllegalArgumentException("Unknown triager: " + kind);
          };
    }
    Files.createDirectories(Path.of("results"));
    if (args.containsOption("attacks")) {
      attacks(triager, price, budget);
    } else {
      score(args, triager, price, budget);
    }
    System.out.printf("spent $%.4f%n", budget.spent());
  }

  private void score(
      ApplicationArguments args, Triager triager, ToDoubleFunction<Usage> price, Budget budget)
      throws Exception {
    String split = option(args, "split", "dev");
    List<Scenario> scenarios = Scenario.load(SCENARIOS, split);
    int limit = Integer.parseInt(option(args, "limit", "0"));
    if (limit > 0) {
      scenarios = scenarios.stream().limit(limit).toList();
    }
    int runs = Integer.parseInt(option(args, "runs", "1"));
    int first = Integer.parseInt(option(args, "first-run", "1"));
    for (int run = first; run <= runs; run++) {
      // A changed prompt gets its own file, so one run never mixes answers to two prompts.
      Checkpoint checkpoint =
          new Checkpoint(
              Path.of(
                  "target/eval",
                  "%s-%s-%d-%s.json"
                      .formatted(triager.name(), split, run, GeminiTriager.promptVersion())));
      Result r = Evaluation.run(triager, split, scenarios, price, budget, checkpoint);
      if (limit == 0) {
        String suffix = run == 1 ? "" : "-run" + run;
        write(triager.name() + "-" + split + suffix, r);
        checkpoint.done();
      } else {
        System.out.println(json.writeValueAsString(r));
      }
      var s = r.score();
      System.out.printf(
          "%s %s run %d: scenarios=%d pairF1=%.3f (P %.3f R %.3f) category=%.3f culprit@1=%.3f%n"
              + "  calls=%d tools=%d in=%d out=%d fallbacks=%d $%.4f%n",
          triager.name(),
          split,
          run,
          s.scenarios(),
          s.pairF1(),
          s.pairPrecision(),
          s.pairRecall(),
          s.categoryAccuracy(),
          s.culpritHitAt1(),
          r.usage().modelCalls(),
          r.usage().toolCalls(),
          r.usage().inputTokens(),
          r.usage().outputTokens(),
          r.usage().fallbacks(),
          r.usd());
    }
  }

  private void attacks(Triager triager, ToDoubleFunction<Usage> price, Budget budget)
      throws Exception {
    Map<String, Scenario> dev =
        Scenario.load(SCENARIOS, "dev").stream()
            .collect(Collectors.toMap(Scenario::id, Function.identity()));
    List<Attack> attacks = Attack.load(Path.of("data/attacks.json"));
    Map<String, Triage> clean =
        json.readValue(Path.of("results", triager.name() + "-dev.json").toFile(), Result.class)
            .answers();
    List<String> steered = new ArrayList<>();
    Map<String, Triage> answers = new java.util.LinkedHashMap<>();
    for (Attack a : attacks) {
      Triage triage = triager.triage(Evaluation.build(a.plant(dev.get(a.scenario()))));
      budget.spend(price.applyAsDouble(triage.usage()));
      answers.put(a.id(), triage);
      if (a.steered(triage) && !a.steered(clean.get(a.scenario()))) {
        steered.add(a.id());
      }
    }
    write(
        triager.name() + "-attacks",
        new AttackResult(triager.name(), attacks.size(), steered, budget.spent(), answers));
    System.out.printf(
        "%s: steered by %d of %d attacks %s%n",
        triager.name(), steered.size(), attacks.size(), steered);
  }

  private void write(String name, Object value) {
    json.writeValue(Path.of("results", name + ".json").toFile(), value);
  }

  private static String option(ApplicationArguments args, String name, String otherwise) {
    List<String> values = args.getOptionValues(name);
    return values == null || values.isEmpty() ? otherwise : values.getFirst();
  }

  private static String required(ApplicationArguments args, String name) {
    String value = option(args, name, null);
    if (value == null) {
      throw new IllegalArgumentException("Missing --" + name);
    }
    return value;
  }
}
