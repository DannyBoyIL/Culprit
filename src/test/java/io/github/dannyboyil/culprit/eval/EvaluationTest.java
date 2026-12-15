package io.github.dannyboyil.culprit.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import io.github.dannyboyil.culprit.triage.Build;
import io.github.dannyboyil.culprit.triage.Triage;
import io.github.dannyboyil.culprit.triage.Triager;
import io.github.dannyboyil.culprit.triage.Usage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EvaluationTest {

  @Test
  void sourcesAreTheSubjectWithTheScenariosPatch() throws Exception {
    var sources = Evaluation.build(Scenario.read(Path.of("data/scenarios/dev/dev-007"))).sources();

    String path = "src/main/java/shop/DueDates.java";
    assertThat(sources.read(path).orElseThrow()).contains("termsDays - 1");
    assertThat(Files.readString(Path.of("subject", path))).doesNotContain("termsDays - 1");
  }

  @Test
  void aRunStopsOncePastItsBudget() {
    var budget = new Evaluation.Budget(0.10);
    budget.spend(0.09);

    assertThatThrownBy(() -> budget.spend(0.02)).hasMessageContaining("limit is $0.10");
  }

  @Test
  void aStoppedRunResumesWithoutPayingTwice(@TempDir Path dir) {
    var scenarios = Scenario.load(Path.of("data/scenarios"), "dev").subList(0, 3);
    var calls = new AtomicInteger();
    Triager paid =
        new Triager() {
          @Override
          public String name() {
            return "paid";
          }

          @Override
          public Triage triage(Build build) {
            calls.incrementAndGet();
            return new Triage(List.of(), new Usage(1, 0, 1, 0, 0));
          }
        };
    Path file = dir.resolve("run.json");

    assertThatThrownBy(() ->
            Evaluation.run(
                paid, "dev", scenarios, u -> 1, new Evaluation.Budget(1.5), new Checkpoint(file)))
        .hasMessageContaining("Stopped");
    var result =
        Evaluation.run(
            paid, "dev", scenarios, u -> 1, new Evaluation.Budget(1.5), new Checkpoint(file));

    assertThat(calls).hasValue(3);
    assertThat(result.usage().modelCalls()).isEqualTo(3);
    assertThat(result.answers()).hasSize(3);
  }

  @Test
  void pricesAreRefusedWhenUnknown() {
    var million = new Usage(1, 0, 1_000_000, 1_000_000, 0);

    assertThat(Prices.usd("gemini-3.5-flash-lite", million)).isCloseTo(2.80, within(1e-9));
    assertThatThrownBy(() -> Prices.of("gemini-unknown")).hasMessageContaining("No price");
  }
}
