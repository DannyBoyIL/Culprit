package io.github.dannyboyil.culprit.triage;

import java.util.List;

/**
 * Failures with one cause.
 *
 * @param tests {@code class#method} of each failure in the group
 * @param suspectFile the changed file the cause is in, or null when none is blamed
 */
public record Group(
    List<String> tests, Category category, String suspectFile, String explanation) {}
