package io.github.dannyboyil.culprit.eval;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.dannyboyil.culprit.triage.FingerprintTriager;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** The baseline has no randomness, so its dev score must match the committed result exactly. */
class BaselineScoreTest {

  @Test
  void theBaselineScoresWhatResultsSays() {
    var recorded =
        JsonMapper.builder()
            .build()
            .readValue(Path.of("results/fingerprint-dev.json").toFile(), Evaluation.Result.class);

    var result =
        Evaluation.run(
            new FingerprintTriager(),
            "dev",
            Scenario.load(Path.of("data/scenarios"), "dev"),
            usage -> 0,
            new Evaluation.Budget(0),
            new Checkpoint(null));

    assertThat(result).isEqualTo(recorded);
  }
}
