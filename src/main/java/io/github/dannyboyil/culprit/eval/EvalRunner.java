package io.github.dannyboyil.culprit.eval;

import io.github.dannyboyil.culprit.triage.FingerprintTriager;
import io.github.dannyboyil.culprit.triage.Triager;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * {@code ./mvnw spring-boot:run -Dspring-boot.run.profiles=eval
 * -Dspring-boot.run.arguments=--split=dev}: scores the triagers on a split and writes
 * results/&lt;triager&gt;-&lt;split&gt;.json.
 */
@Component
@Profile("eval")
class EvalRunner implements ApplicationRunner {

  private final List<Triager> triagers = List.of(new FingerprintTriager());

  @Override
  public void run(ApplicationArguments args) throws Exception {
    String split = args.containsOption("split") ? args.getOptionValues("split").getFirst() : "dev";
    List<Scenario> scenarios = Scenario.load(Path.of("data/scenarios"), split);
    JsonMapper json = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();
    Files.createDirectories(Path.of("results"));
    for (Triager triager : triagers) {
      Scorer.Score score = Evaluation.run(triager, scenarios);
      Path out = Path.of("results", triager.name() + "-" + split + ".json");
      json.writeValue(out.toFile(), score);
      System.out.printf(
          "%-12s %-8s scenarios=%d faults=%d pairF1=%.3f (P %.3f R %.3f) category=%.3f"
              + " culprit@1=%.3f -> %s%n",
          triager.name(),
          split,
          score.scenarios(),
          score.faults(),
          score.pairF1(),
          score.pairPrecision(),
          score.pairRecall(),
          score.categoryAccuracy(),
          score.culpritHitAt1(),
          out);
    }
  }
}
