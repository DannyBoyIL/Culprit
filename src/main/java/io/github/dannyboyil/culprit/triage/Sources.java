package io.github.dannyboyil.culprit.triage;

import java.util.Map;
import java.util.Optional;

/**
 * The source files of the build, by path from the project root. Reads are map lookups, so a path
 * the model makes up can never reach the disk.
 */
public record Sources(Map<String, String> files) {

  public static Sources none() {
    return new Sources(Map.of());
  }

  public Optional<String> read(String path) {
    return Optional.ofNullable(path == null ? null : files.get(path));
  }
}
