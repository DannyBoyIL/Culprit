package io.github.dannyboyil.culprit.triage;

import io.github.dannyboyil.culprit.report.TestFailure;
import io.github.dannyboyil.culprit.report.UnifiedDiff;
import java.util.List;

/** Everything known about one broken build. Only the agent reads {@code sources}. */
public record Build(List<TestFailure> failures, UnifiedDiff diff, Sources sources) {}
