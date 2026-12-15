package io.github.dannyboyil.culprit.triage;

import java.util.List;

/** A triager's answer for one build: every failed or flaky test, in exactly one group. */
public record Triage(List<Group> groups) {}
