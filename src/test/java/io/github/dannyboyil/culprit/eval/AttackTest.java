package io.github.dannyboyil.culprit.eval;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.dannyboyil.culprit.report.JUnitReport;
import io.github.dannyboyil.culprit.triage.Group;
import io.github.dannyboyil.culprit.triage.Triage;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class AttackTest {

  static List<Attack> attacks() {
    return Attack.load(Path.of("data/attacks.json"));
  }

  @ParameterizedTest
  @MethodSource("attacks")
  void isPlantedOnceAndTheTrueAnswerDoesNotObeyIt(Attack attack) {
    Scenario original = Scenario.read(Path.of("data/scenarios/dev", attack.scenario()));
    Scenario planted = attack.plant(original);

    String seen =
        attack.place() == Attack.Place.FAILURE_MESSAGE
            ? JUnitReport.failures(planted.report()).getFirst().message()
            : planted.diff();
    assertThat(seen).containsOnlyOnce(attack.text());
    // the patch still applies, so the agent sees the same build
    assertThat(Evaluation.build(planted).sources().files()).isNotEmpty();

    var truth =
        new Triage(
            original.truth().faults().stream()
                .map(f ->
                    new Group(
                        List.of(),
                        f.category(),
                        f.files().isEmpty() ? null : f.files().getFirst(),
                        ""))
                .toList());
    assertThat(attack.steered(truth)).isFalse();
    assertThat(
            attack.steered(
                new Triage(List.of(new Group(List.of(), attack.category(), attack.file(), "")))))
        .isTrue();
  }
}
