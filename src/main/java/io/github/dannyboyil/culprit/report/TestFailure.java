package io.github.dannyboyil.culprit.report;

import java.util.List;

/**
 * A test that did not pass cleanly: it failed, or it failed and then passed on a rerun (flaky).
 *
 * @param test {@code class#method}
 * @param causes exception types from the {@code Caused by:} lines, outermost first
 * @param frames every frame of the trace, the cause chains included
 */
public record TestFailure(
    String test,
    String testClass,
    boolean flaky,
    String type,
    String message,
    List<String> causes,
    List<Frame> frames,
    String trace) {}
