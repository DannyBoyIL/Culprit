package io.github.dannyboyil.culprit.eval;

import io.github.dannyboyil.culprit.triage.Usage;
import java.util.Map;

/** Gemini list prices in USD per million tokens, from the pricing page on 2026-12-14. */
final class Prices {

  record Price(double input, double output) {}

  private static final Map<String, Price> PRICES =
      Map.of(
          "gemini-3.1-flash-lite", new Price(0.25, 1.50),
          "gemini-3.5-flash-lite", new Price(0.30, 2.50),
          // Until 2026-12-31; then 1.50 and 7.50.
          "gemini-3.8-flash", new Price(0.75, 3.75),
          "gemini-4-hydrogen", new Price(1.50, 7.50));

  private Prices() {}

  static Price of(String model) {
    Price price = PRICES.get(model);
    if (price == null) {
      throw new IllegalArgumentException("No price for " + model + "; add it to Prices first");
    }
    return price;
  }

  static double usd(String model, Usage usage) {
    Price p = of(model);
    return (usage.inputTokens() * p.input() + usage.outputTokens() * p.output()) / 1_000_000;
  }
}
