package io.github.dannyboyil.culprit.triage;

/**
 * What a triage cost.
 *
 * @param outputTokens includes thinking tokens, which are billed as output
 * @param fallbacks answers that could not be read, so the baseline's answer was used
 */
public record Usage(
    int modelCalls, int toolCalls, long inputTokens, long outputTokens, int fallbacks) {

  public static final Usage NONE = new Usage(0, 0, 0, 0, 0);

  public Usage plus(Usage o) {
    return new Usage(
        modelCalls + o.modelCalls,
        toolCalls + o.toolCalls,
        inputTokens + o.inputTokens,
        outputTokens + o.outputTokens,
        fallbacks + o.fallbacks);
  }
}
