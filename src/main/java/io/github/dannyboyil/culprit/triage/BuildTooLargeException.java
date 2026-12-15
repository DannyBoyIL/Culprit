package io.github.dannyboyil.culprit.triage;

/** The build would make a prompt above the size limit, which bounds what one triage can cost. */
public final class BuildTooLargeException extends RuntimeException {
  BuildTooLargeException() {
    super("The build is too large to triage; upload fewer failures");
  }
}
