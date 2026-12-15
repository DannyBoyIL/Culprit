package io.github.dannyboyil.culprit.eval;

import io.github.dannyboyil.culprit.triage.Category;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** One frozen build of the dataset: what the triager sees, and the answer key. */
public record Scenario(String id, String report, String diff, Truth truth) {

  public record Truth(List<Fault> faults, List<Failure> failures) {

    /** The fault behind each failed or flaky test. */
    public Map<String, String> faultByTest() {
      return failures.stream().collect(Collectors.toMap(Failure::test, Failure::fault));
    }

    public Fault fault(String id) {
      return faults.stream().filter(f -> f.id().equals(id)).findFirst().orElseThrow();
    }
  }

  /** {@code files} is where the fix goes; empty for faults outside the code. */
  public record Fault(String id, Category category, List<String> files) {}

  public record Failure(String test, String fault) {}

  private static final JsonMapper JSON =
      JsonMapper.builder().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();

  /** The scenarios of a split ({@code dev} or {@code held_out}), in id order. */
  public static List<Scenario> load(Path scenarios, String split) {
    try (Stream<Path> dirs = Files.list(scenarios.resolve(split))) {
      return dirs.sorted().map(Scenario::read).toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  static Scenario read(Path dir) {
    try {
      return new Scenario(
          dir.getFileName().toString(),
          Files.readString(dir.resolve("report.xml")),
          Files.readString(dir.resolve("diff.patch")),
          JSON.readValue(dir.resolve("truth.json").toFile(), Truth.class));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
