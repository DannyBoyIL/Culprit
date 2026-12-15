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
            .readValue(Path.of("results/fingerprint-dev.json").toFile(), Scorer.Score.class);

    var score =
        Evaluation.run(new FingerprintTriager(), Scenario.load(Path.of("data/scenarios"), "dev"));

    assertThat(score).isEqualTo(recorded);
  }
}
