package io.github.dannyboyil.culprit.eval;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.dannyboyil.culprit.eval.Scenario.Failure;
import io.github.dannyboyil.culprit.eval.Scenario.Fault;
import io.github.dannyboyil.culprit.eval.Scenario.Truth;
import io.github.dannyboyil.culprit.triage.Category;
import io.github.dannyboyil.culprit.triage.Group;
import io.github.dannyboyil.culprit.triage.Triage;
import java.util.List;
import org.junit.jupiter.api.Test;

class ScorerTest {

  /** Fault a breaks t1..t3 and is fixed in A.java; fault b is the environment and breaks t4. */
  private final Scenario scenario =
      new Scenario(
          "s",
          "",
          "",
          new Truth(
              List.of(
                  new Fault("a", Category.PRODUCT_BUG, List.of("A.java")),
                  new Fault("b", Category.ENVIRONMENT, List.of())),
              List.of(
                  new Failure("t1", "a"),
                  new Failure("t2", "a"),
                  new Failure("t3", "a"),
                  new Failure("t4", "b"))));

  @Test
  void scoresPairsCategoriesAndCulprits() {
    var triage =
        new Triage(
            List.of(
                new Group(List.of("t1", "t2"), Category.PRODUCT_BUG, "A.java", ""),
                new Group(List.of("t3", "t4"), Category.PRODUCT_BUG, "B.java", "")));
    Scorer scorer = new Scorer();
    scorer.add(scenario, triage);
    var score = scorer.score();

    // true pairs t1t2 t1t3 t2t3; predicted t1t2 t3t4; one in both
    assertThat(score.pairPrecision()).isEqualTo(0.5);
    assertThat(score.pairRecall()).isEqualTo(0.333);
    assertThat(score.pairF1()).isEqualTo(0.4);
    // a: two of its three tests say PRODUCT_BUG in A.java; b got PRODUCT_BUG
    assertThat(score.categoryAccuracy()).isEqualTo(0.5);
    assertThat(score.culpritHitAt1()).isEqualTo(1.0);
    assertThat(score.misses())
        .singleElement()
        .isEqualTo(new Scorer.Miss("s", "b", "category", "ENVIRONMENT", "PRODUCT_BUG"));
  }

  @Test
  void aTestLeftOutIsAGroupOfItsOwnWithNoAnswer() {
    var triage =
        new Triage(
            List.of(new Group(List.of("t1", "t2", "t3"), Category.PRODUCT_BUG, "A.java", "")));
    Scorer scorer = new Scorer();
    scorer.add(scenario, triage);
    var score = scorer.score();

    assertThat(score.pairF1()).isEqualTo(1.0);
    assertThat(score.categoryAccuracy()).isEqualTo(0.5);
    assertThat(score.misses()).extracting(Scorer.Miss::got).containsExactly("null");
  }
}
