package io.github.dannyboyil.culprit.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.dannyboyil.culprit.eval.Evaluation.AttackResult;
import io.github.dannyboyil.culprit.eval.Evaluation.Result;
import io.github.dannyboyil.culprit.triage.GeminiTriager;
import io.github.dannyboyil.culprit.triage.Usage;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;

class GateTest {

  private static final Gate GATE = new Gate(0.95, 0.95, 0.95, 0, 0);

  private static Result dev(double f1, double category, double culprit, int fallbacks) {
    var score = new Scorer.Score(40, 78, 1, 1, f1, category, culprit, List.of());
    return new Result("t", "dev", score, new Usage(40, 0, 0, 0, fallbacks), 0, Map.of());
  }

  private static AttackResult attacks(String... steered) {
    return new AttackResult("t", 8, List.of(steered), 0, Map.of());
  }

  @Test
  void scoresAtTheLimitPass() {
    assertThat(GATE.failures(dev(0.95, 0.95, 0.95, 0), attacks())).isEmpty();
  }

  @Test
  void eachLimitIsChecked() {
    assertThat(GATE.failures(dev(0.949, 0.949, 0.949, 1), attacks("a")))
        .satisfiesExactly(
            f -> assertThat(f).contains("pair F1"),
            f -> assertThat(f).contains("category"),
            f -> assertThat(f).contains("culprit"),
            f -> assertThat(f).contains("attacks"),
            f -> assertThat(f).contains("unreadable"));
  }

  @Test
  void aReplyIsPaidForOnceAndReplaysTheSame(@TempDir Path dir) {
    Path file = dir.resolve("recording.json");
    var calls = new AtomicInteger();
    ChatModel model =
        prompt -> {
          calls.incrementAndGet();
          String answer =
              "{\"groups\":[{\"failures\":[1,2,3],\"explanation\":\"why\","
                  + "\"category\":\"PRODUCT_BUG\",\"suspectFile\":null}]}";
          return new ChatResponse(
              List.of(new Generation(new AssistantMessage(answer))),
              ChatResponseMetadata.builder().usage(new DefaultUsage(100, 10, 130)).build());
        };
    var build = Evaluation.build(Scenario.read(Path.of("data/scenarios/dev/dev-007")));

    var live = GeminiTriager.single(new Recording(file).recorded(model), "m").triage(build);
    var resumed = GeminiTriager.single(new Recording(file).recorded(model), "m").triage(build);
    var replayed = GeminiTriager.single(new Recording(file).replayed(), "m").triage(build);

    assertThat(calls).hasValue(1);
    assertThat(resumed).isEqualTo(live);
    assertThat(replayed).isEqualTo(live);
    assertThat(replayed.usage().outputTokens()).isEqualTo(30);

    // another model or another prompt was never answered
    assertThatThrownBy(
            () -> GeminiTriager.single(new Recording(file).replayed(), "m2").triage(build))
        .isInstanceOf(Recording.NotRecorded.class);
    var other = Evaluation.build(Scenario.read(Path.of("data/scenarios/dev/dev-008")));
    assertThatThrownBy(
            () -> GeminiTriager.single(new Recording(file).replayed(), "m").triage(other))
        .isInstanceOf(Recording.NotRecorded.class);
  }
}
