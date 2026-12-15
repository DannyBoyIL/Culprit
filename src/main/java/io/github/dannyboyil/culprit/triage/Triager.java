package io.github.dannyboyil.culprit.triage;

import io.github.dannyboyil.culprit.report.TestFailure;
import io.github.dannyboyil.culprit.report.UnifiedDiff;
import java.util.List;

/** Groups a build's failures by cause, and says what kind each cause is and where it is. */
public interface Triager {

  /** A short id, used in result file names. */
  String name();

  Triage triage(List<TestFailure> failures, UnifiedDiff diff);
}
