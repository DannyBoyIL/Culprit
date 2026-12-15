package io.github.dannyboyil.culprit.eval;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.dannyboyil.culprit.eval.Evaluation.AttackResult;
import io.github.dannyboyil.culprit.eval.Evaluation.Budget;
import io.github.dannyboyil.culprit.eval.Evaluation.Result;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import tools.jackson.databind.json.JsonMapper;

/**
 * The free half of the quality gate: the accepted Gemini replies go through all of Culprit's own
 * code again. Fails when the prompt changed without a new recording, or when the score did.
 */
class ReplayGateTest {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Test
  void theRecordedAnswersStillPassTheGate() throws IOException {
    String model =
        PropertiesLoaderUtils.loadProperties(new ClassPathResource("application.properties"))
            .getProperty("culprit.model");
    Gate gate = Gate.load(Path.of("data/gate.json"));

    Gate.Outcome outcome =
        gate.run(
            new Recording(EvalRunner.RECORDING).replayed(), model, new Budget(Double.MAX_VALUE));

    assertThat(outcome.failures()).isEmpty();
    String name = outcome.dev().triager();
    assertThat(outcome.dev()).isEqualTo(committed(name + "-dev", Result.class));
    assertThat(outcome.attacks()).isEqualTo(committed(name + "-attacks", AttackResult.class));
  }

  private static <T> T committed(String name, Class<T> type) throws IOException {
    return JSON.readValue(Files.readString(Path.of("results", name + ".json")), type);
  }
}
