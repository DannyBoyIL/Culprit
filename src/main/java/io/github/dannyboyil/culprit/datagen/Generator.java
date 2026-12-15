package io.github.dannyboyil.culprit.datagen;

import io.github.dannyboyil.culprit.datagen.FaultCatalog.Edit;
import io.github.dannyboyil.culprit.datagen.FaultCatalog.Fault;
import io.github.dannyboyil.culprit.datagen.TestReport.Outcome;
import io.github.dannyboyil.culprit.datagen.TestReport.Result;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import org.w3c.dom.Document;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Builds the frozen dataset. First each fault runs alone, which says exactly which tests it breaks
 * and how. Then faults are combined into scenarios; a scenario is kept only if its run shows
 * exactly the union of its faults' failures, each with the same symptom, so every failed test has
 * one known cause.
 */
final class Generator {

  /** How many scenarios with 1, 2 and 3 faults each split gets. */
  static final Map<String, int[]> SIZES =
      Map.of(FaultCatalog.DEV, new int[] {12, 18, 10}, FaultCatalog.HELD_OUT, new int[] {6, 9, 5});

  static final Map<String, Long> SEEDS = Map.of(FaultCatalog.DEV, 1L, FaultCatalog.HELD_OUT, 2L);

  /** What a test labelled in the dataset looks like. */
  record Failure(String test, Outcome outcome, String fault) {}

  record FaultLabel(String id, String category, List<String> files, String summary) {}

  record Truth(
      String id,
      String split,
      List<FaultLabel> faults,
      List<String> noise,
      Map<String, String> env,
      List<Failure> failures) {}

  private final FaultCatalog catalog;
  private final Workspace workspace;
  private final Path out;
  private final Consumer<String> log;
  private final JsonMapper json =
      JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();
  private final Map<String, Map<String, Result>> isolation = new TreeMap<>();
  private final Map<String, String> dateShiftedZone;

  Generator(FaultCatalog catalog, Workspace workspace, Path out, Consumer<String> log) {
    this.catalog = catalog;
    this.workspace = workspace;
    this.out = out;
    this.log = log;
    this.dateShiftedZone = Map.of("TZ", dateShiftedZone().getId());
  }

  /** A zone whose date differs from UTC's right now: 14 hours ahead or 12 behind. */
  static ZoneId dateShiftedZone() {
    LocalDate utc = LocalDate.now(ZoneOffset.UTC);
    ZoneId ahead = ZoneId.of("Etc/GMT-14");
    return LocalDate.now(ahead).equals(utc) ? ZoneId.of("Etc/GMT+12") : ahead;
  }

  void generate(List<String> splits) throws IOException {
    workspace.init();
    Map<String, Result> baseline = run(List.of(), Map.of());
    if (!TestReport.problems(baseline).isEmpty()) {
      throw new IllegalStateException("The subject's baseline suite is not green: " + baseline);
    }
    log.accept("baseline: " + baseline.size() + " tests, all green");
    for (Fault noise : catalog.split(FaultCatalog.NOISE)) {
      if (!TestReport.problems(run(noise.edits(), Map.of())).isEmpty()) {
        throw new IllegalStateException("Noise change breaks tests: " + noise.id());
      }
    }
    for (String split : splits) {
      isolate(catalog.split(split));
    }
    Files.createDirectories(out);
    Files.writeString(out.resolve("isolation.json"), json.writeValueAsString(isolationSummary()));
    for (String split : splits) {
      compose(split);
    }
  }

  private void isolate(List<Fault> faults) throws IOException {
    for (Fault fault : faults) {
      Map<String, Result> problems = TestReport.problems(run(fault.edits(), env(fault)));
      Outcome expected = fault.isFlaky() ? Outcome.FLAKY : Outcome.FAILED;
      if (problems.isEmpty()) {
        throw new IllegalStateException("Fault breaks nothing: " + fault.id());
      }
      if (problems.values().stream().anyMatch(r -> r.outcome() != expected)) {
        throw new IllegalStateException(
            "Fault " + fault.id() + " is not " + expected + ": " + problems);
      }
      isolation.put(fault.id(), problems);
      log.accept("isolated " + fault.id() + ": " + problems.size() + " tests");
    }
  }

  private void compose(String split) throws IOException {
    Path splitDir = out.resolve("scenarios").resolve(split);
    Workspace.deleteRecursively(splitDir);
    Random random = new Random(SEEDS.get(split));
    List<Fault> pool = catalog.split(split);
    List<Fault> noise = catalog.split(FaultCatalog.NOISE);
    Set<Set<String>> used = new HashSet<>();
    int number = 0;
    int[] sizes = SIZES.get(split);
    for (int size = 1; size <= sizes.length; size++) {
      for (int n = 0; n < sizes[size - 1]; n++) {
        boolean kept = false;
        for (int attempt = 0; attempt < 400 && !kept; attempt++) {
          List<Fault> faults = pick(pool, size, random);
          Set<String> ids = new HashSet<>(faults.stream().map(Fault::id).toList());
          if (used.contains(ids) || !compatible(faults)) {
            continue;
          }
          List<Fault> extras = pick(noise, 1 + random.nextInt(2), random);
          String id = "%s-%03d".formatted(split.replace("_", "-"), number + 1);
          kept = tryScenario(id, split, faults, extras, random, splitDir);
          if (kept) {
            used.add(ids);
            number++;
          }
        }
        if (!kept) {
          throw new IllegalStateException("No valid " + size + "-fault scenario left in " + split);
        }
      }
    }
    log.accept(split + ": " + number + " scenarios");
  }

  private boolean tryScenario(
      String id, String split, List<Fault> faults, List<Fault> extras, Random random, Path splitDir)
      throws IOException {
    List<Edit> edits = new ArrayList<>();
    Map<String, String> env = new TreeMap<>();
    faults.forEach(f -> edits.addAll(f.edits()));
    faults.forEach(f -> env.putAll(env(f)));
    extras.forEach(f -> edits.addAll(f.edits()));
    workspace.reset();
    try {
      workspace.apply(edits);
    } catch (FaultCatalog.EditConflict e) {
      return false;
    }
    List<String> messages = new ArrayList<>();
    faults.stream().map(Fault::message).filter(m -> m != null).forEach(messages::add);
    extras.forEach(f -> messages.add(f.message()));
    Collections.shuffle(messages, random);
    String diff =
        workspace.commit("Changes in this build\n\n- " + String.join("\n- ", messages) + "\n");
    Document report = workspace.runTests(env);
    Map<String, Result> actual = TestReport.problems(TestReport.results(report));

    Map<String, Result> expected = new TreeMap<>();
    Map<String, String> cause = new TreeMap<>();
    for (Fault f : faults) {
      isolation
          .get(f.id())
          .forEach((test, r) -> {
            expected.put(test, r);
            cause.put(test, f.id());
          });
    }
    if (!actual.equals(expected)) {
      log.accept("rejected " + faultIds(faults) + ": the faults interact");
      return false;
    }
    List<Failure> failures = new ArrayList<>();
    expected.forEach((test, r) -> failures.add(new Failure(test, r.outcome(), cause.get(test))));
    Truth truth =
        new Truth(
            id,
            split,
            faults.stream()
                .map(f -> new FaultLabel(f.id(), f.category(), f.files(), f.summary()))
                .toList(),
            extras.stream().map(Fault::id).toList(),
            env,
            failures);
    Path dir = splitDir.resolve(id);
    Files.createDirectories(dir);
    Files.writeString(dir.resolve("report.xml"), sanitize(TestReport.toXml(report)));
    Files.writeString(dir.resolve("diff.patch"), diff);
    Files.writeString(dir.resolve("truth.json"), json.writeValueAsString(truth));
    log.accept(id + " " + faultIds(faults) + ": " + failures.size() + " failed or flaky tests");
    return true;
  }

  /** Faults that share tests, or set the same variable, or put env/flaky trouble in one class. */
  private boolean compatible(List<Fault> faults) {
    for (int i = 0; i < faults.size(); i++) {
      for (int j = i + 1; j < faults.size(); j++) {
        Fault a = faults.get(i), b = faults.get(j);
        Set<String> testsA = isolation.get(a.id()).keySet();
        Set<String> testsB = isolation.get(b.id()).keySet();
        if (!Collections.disjoint(testsA, testsB)) {
          return false;
        }
        if (!Collections.disjoint(a.env().keySet(), b.env().keySet())) {
          return false;
        }
        boolean infra = a.isEnvironment() || b.isEnvironment() || a.isFlaky() || b.isFlaky();
        if (infra && !Collections.disjoint(classes(testsA), classes(testsB))) {
          return false;
        }
      }
    }
    return true;
  }

  private Map<String, Result> run(List<Edit> edits, Map<String, String> env) throws IOException {
    workspace.reset();
    workspace.apply(edits);
    return TestReport.results(workspace.runTests(env));
  }

  private Map<String, String> env(Fault fault) {
    Map<String, String> env = new LinkedHashMap<>();
    fault
        .env()
        .forEach(
            (k, v) -> env.put(k, v.equals("@date-shifted-zone") ? dateShiftedZone.get("TZ") : v));
    return env;
  }

  private static <T> List<T> pick(List<T> pool, int k, Random random) {
    List<T> copy = new ArrayList<>(pool);
    Collections.shuffle(copy, random);
    return copy.subList(0, k);
  }

  private static Set<String> classes(Set<String> tests) {
    Set<String> classes = new HashSet<>();
    tests.forEach(t -> classes.add(t.substring(0, t.indexOf('#'))));
    return classes;
  }

  private static String faultIds(List<Fault> faults) {
    return faults.stream().map(Fault::id).toList().toString();
  }

  private Map<String, List<String>> isolationSummary() {
    Map<String, List<String>> summary = new TreeMap<>();
    isolation.forEach((id, problems) -> summary.put(id, TestReport.keys(problems)));
    return summary;
  }

  /** Removes the paths, user and host of the machine that generated the data. */
  private String sanitize(String xml) throws IOException {
    String host = InetAddress.getLocalHost().getHostName();
    return xml.replace(workspace.dir().toString(), "/workspace/shop")
        .replace(System.getProperty("user.home"), "/home/runner")
        .replace(System.getProperty("user.name"), "runner")
        .replace(host, "runner");
  }
}
