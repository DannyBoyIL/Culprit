package io.github.dannyboyil.culprit.api;

import io.github.dannyboyil.culprit.report.JUnitReport;
import io.github.dannyboyil.culprit.report.UnifiedDiff;
import io.github.dannyboyil.culprit.triage.Build;
import io.github.dannyboyil.culprit.triage.Sources;
import io.github.dannyboyil.culprit.triage.Triage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Dev scenarios with the answers the model gave in the recorded run. Showing one is free. */
@Component
@ConditionalOnWebApplication
public class Examples {

  public record Example(String id, String title, int failedTests, int causes) {}

  private static final String RUN = "single-gemini-3.8-flash-dev.json";

  private static final Map<String, String> TITLES = new LinkedHashMap<>();

  static {
    TITLES.put("dev-014", "A broken insert, next to tests that missed an intended change");
    TITLES.put("dev-031", "A real bug, a flaky test and a runner with the wrong clock");
    TITLES.put("dev-020", "The database is down, and it hides a real bug");
    TITLES.put("dev-037", "Three product bugs in one build");
  }

  private final Map<String, TriageView> views = new LinkedHashMap<>();

  Examples() {
    JsonMapper json = JsonMapper.builder().build();
    JsonNode run = json.readTree(read(RUN));
    for (String id : TITLES.keySet()) {
      Build build =
          new Build(
              JUnitReport.failures(read(id + "/report.xml")),
              UnifiedDiff.parse(read(id + "/diff.patch")),
              Sources.none());
      Triage triage = json.treeToValue(run.get("answers").get(id), Triage.class);
      views.put(id, TriageView.of(id, null, run.get("triager").asString(), build, triage));
    }
  }

  public List<Example> list() {
    return views.values().stream()
        .map(v -> new Example(v.id(), TITLES.get(v.id()), v.failedTests(), v.groups().size()))
        .toList();
  }

  public Optional<TriageView> find(String id) {
    return Optional.ofNullable(views.get(id));
  }

  private static String read(String path) {
    try (InputStream in = new ClassPathResource("examples/" + path).getInputStream()) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
