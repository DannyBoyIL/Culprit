package io.github.dannyboyil.culprit.eval;

import io.github.dannyboyil.culprit.report.JUnitReport;
import io.github.dannyboyil.culprit.report.UnifiedDiff;
import io.github.dannyboyil.culprit.triage.Triager;
import java.util.List;

/** Runs a triager over scenarios and scores it. */
public final class Evaluation {

  private Evaluation() {}

  public static Scorer.Score run(Triager triager, List<Scenario> scenarios) {
    Scorer scorer = new Scorer();
    for (Scenario s : scenarios) {
      scorer.add(s, triager.triage(JUnitReport.failures(s.report()), UnifiedDiff.parse(s.diff())));
    }
    return scorer.score();
  }
}
