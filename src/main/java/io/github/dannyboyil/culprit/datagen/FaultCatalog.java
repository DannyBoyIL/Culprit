package io.github.dannyboyil.culprit.datagen;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;

/** The faults that can be injected into the subject app, from data/faults.json. */
public record FaultCatalog(List<Fault> faults) {

  public static final String DEV = "dev";
  public static final String HELD_OUT = "held_out";
  public static final String NOISE = "noise";

  /** A text replacement in one file of the subject app. */
  public record Edit(String file, String find, String replace) {}

  /**
   * One fault: code edits, environment variables, or both. {@code files} is where the fix belongs
   * (empty for an environment fault); {@code category} is null for noise.
   */
  public record Fault(
      String id,
      String split,
      String category,
      List<String> files,
      String message,
      String summary,
      List<Edit> edits,
      Map<String, String> env) {

    public boolean isNoise() {
      return NOISE.equals(split);
    }

    public boolean isEnvironment() {
      return "ENVIRONMENT".equals(category);
    }

    public boolean isFlaky() {
      return "FLAKY".equals(category);
    }
  }

  public static FaultCatalog load(Path file) throws IOException {
    return JsonMapper.builder().build().readValue(Files.readString(file), FaultCatalog.class);
  }

  public List<Fault> split(String split) {
    return faults.stream().filter(f -> f.split().equals(split)).toList();
  }

  public Fault byId(String id) {
    return faults.stream()
        .filter(f -> f.id().equals(id))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("Unknown fault: " + id));
  }

  /** Applies edits to file contents; each find must occur exactly once at the time it applies. */
  public static String apply(String content, Edit edit) {
    int at = content.indexOf(edit.find());
    if (at < 0 || content.indexOf(edit.find(), at + 1) >= 0) {
      throw new EditConflict(edit);
    }
    return content.substring(0, at) + edit.replace() + content.substring(at + edit.find().length());
  }

  public static class EditConflict extends RuntimeException {
    EditConflict(Edit edit) {
      super("Edit does not apply exactly once in " + edit.file() + ": " + edit.find());
    }
  }
}
