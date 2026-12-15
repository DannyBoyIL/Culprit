package io.github.dannyboyil.culprit.datagen;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.dannyboyil.culprit.datagen.FaultCatalog.Fault;
import io.github.dannyboyil.culprit.datagen.Generator.Truth;
import io.github.dannyboyil.culprit.datagen.TestReport.Result;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

/** The frozen dataset says what its labels say, and nothing about the machine that made it. */
class DatasetTest {

  static final Path DATA = Path.of("data");
  static FaultCatalog catalog;

  @BeforeAll
  static void load() throws IOException {
    catalog = FaultCatalog.load(DATA.resolve("faults.json"));
  }

  static Stream<Path> scenarios() throws IOException {
    return Stream.of(FaultCatalog.DEV, FaultCatalog.HELD_OUT)
        .flatMap(split -> {
          try {
            return Files.list(DATA.resolve("scenarios").resolve(split)).sorted();
          } catch (IOException e) {
            throw new IllegalStateException(e);
          }
        });
  }

  static Truth truth(Path scenario) throws IOException {
    return JsonMapper.builder()
        .build()
        .readValue(Files.readString(scenario.resolve("truth.json")), Truth.class);
  }

  @ParameterizedTest
  @MethodSource("scenarios")
  void theLabelsCoverExactlyTheTestsThatFailedOrFlaked(Path scenario) throws IOException {
    Truth truth = truth(scenario);
    Map<String, Result> problems =
        TestReport.problems(
            TestReport.results(TestReport.parse(Files.readString(scenario.resolve("report.xml")))));

    Map<String, TestReport.Outcome> labelled = new TreeMap<>();
    truth.failures().forEach(f -> labelled.put(f.test(), f.outcome()));
    Map<String, TestReport.Outcome> reported = new TreeMap<>();
    problems.forEach((test, r) -> reported.put(test, r.outcome()));
    assertThat(reported).isEqualTo(labelled);
  }

  @ParameterizedTest
  @MethodSource("scenarios")
  void everyFailureHasOneOfTheScenariosFaultsFromItsOwnSplit(Path scenario) throws IOException {
    Truth truth = truth(scenario);
    Set<String> ids = new HashSet<>();
    for (var label : truth.faults()) {
      Fault fault = catalog.byId(label.id());
      assertThat(fault.split()).isEqualTo(truth.split());
      assertThat(label.category()).isEqualTo(fault.category());
      ids.add(label.id());
    }
    assertThat(truth.failures()).allSatisfy(f -> assertThat(ids).contains(f.fault()));
    assertThat(truth.failures().stream().map(Generator.Failure::fault).distinct())
        .as("every fault in the scenario shows up")
        .hasSameSizeAs(ids);
  }

  @ParameterizedTest
  @MethodSource("scenarios")
  void nothingAboutTheGeneratingMachineIsLeft(Path scenario) throws IOException {
    String report = Files.readString(scenario.resolve("report.xml"));
    assertThat(report).doesNotContain("<properties>", "hostname=", "/Users/");
    String user = System.getProperty("user.name");
    if (!user.equals("runner")) {
      assertThat(report).doesNotContain(user);
    }
    assertThat(Files.readString(scenario.resolve("diff.patch")))
        .startsWith("Changes in this build")
        .contains("diff --git");
  }

  @ParameterizedTest
  @ValueSource(strings = {FaultCatalog.DEV, FaultCatalog.HELD_OUT})
  void everyFaultOfASplitIsUsedAndOnlyThere(String split) throws IOException {
    Set<String> used = new HashSet<>();
    try (Stream<Path> dirs = Files.list(DATA.resolve("scenarios").resolve(split))) {
      for (Path dir : dirs.toList()) {
        truth(dir).faults().forEach(f -> used.add(f.id()));
      }
    }
    List<String> pool = catalog.split(split).stream().map(Fault::id).toList();
    assertThat(used).containsExactlyInAnyOrderElementsOf(pool);
  }
}
