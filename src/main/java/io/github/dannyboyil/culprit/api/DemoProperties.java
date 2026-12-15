package io.github.dannyboyil.culprit.api;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * The public demo's rules; off for local use.
 *
 * @param accessCodes {@code name:code} pairs, comma-separated
 * @param requestAccessUrl where visitors ask for a code: a mailto link or a form
 */
@ConfigurationProperties("culprit.demo")
record DemoProperties(
    @DefaultValue("false") boolean enabled,
    @DefaultValue("") String accessCodes,
    @DefaultValue("10") int perCodeDailyCap,
    @DefaultValue("20") int dailyCap,
    @DefaultValue("20") int uploadsPerMinute,
    @DefaultValue("") String requestAccessUrl) {

  record AccessCode(String name, String code) {}

  /** A malformed entry stops the app at startup. The message never holds the code itself. */
  List<AccessCode> codes() {
    List<AccessCode> codes = new ArrayList<>();
    for (String entry : accessCodes.split(",")) {
      if (entry.isBlank()) {
        continue;
      }
      int colon = entry.indexOf(':');
      String name = colon < 0 ? "" : entry.substring(0, colon).strip();
      String code = entry.substring(colon + 1).strip();
      if (name.isEmpty() || code.length() < 6) {
        throw new IllegalArgumentException(
            "culprit.demo.access-codes: \"%s\" needs name:code, with a code of 6+ characters"
                .formatted(name.isEmpty() ? "(no name)" : name));
      }
      codes.add(new AccessCode(name, code));
    }
    return codes;
  }
}
