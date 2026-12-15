package io.github.dannyboyil.culprit.triage;

/** Groups a build's failures by cause, and says what kind each cause is and where the fix goes. */
public interface Triager {

  /** A short id, used in result file names. */
  String name();

  Triage triage(Build build);
}
