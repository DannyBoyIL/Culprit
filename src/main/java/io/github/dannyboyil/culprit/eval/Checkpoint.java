package io.github.dannyboyil.culprit.eval;

import io.github.dannyboyil.culprit.triage.Triage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Answers already paid for in an unfinished run, so a stopped run goes on where it was. */
final class Checkpoint {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final Path file;
  private final Map<String, Triage> answers;

  /** A checkpoint kept in {@code file}, or in memory only when it is null. */
  Checkpoint(Path file) {
    this.file = file;
    this.answers =
        file != null && Files.exists(file)
            ? JSON.readValue(file.toFile(), new TypeReference<LinkedHashMap<String, Triage>>() {})
            : new LinkedHashMap<>();
  }

  Triage get(String scenario) {
    return answers.get(scenario);
  }

  void put(String scenario, Triage triage) {
    answers.put(scenario, triage);
    if (file != null) {
      try {
        Files.createDirectories(file.getParent());
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
      JSON.writeValue(file.toFile(), answers);
    }
  }

  void done() {
    try {
      if (file != null) {
        Files.deleteIfExists(file);
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
