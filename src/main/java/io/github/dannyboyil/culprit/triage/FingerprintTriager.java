package io.github.dannyboyil.culprit.triage;

import io.github.dannyboyil.culprit.report.Frame;
import io.github.dannyboyil.culprit.report.TestFailure;
import io.github.dannyboyil.culprit.report.UnifiedDiff;
import io.github.dannyboyil.culprit.report.UnifiedDiff.FileChange;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The deterministic baseline, with no model. Failures are grouped by a fingerprint: the exception
 * type plus the first application frame outside the tests, or the test class when the failure is an
 * assertion inside the test. Rules then give the category and the suspect file.
 */
public final class FingerprintTriager implements Triager {

  /** Exception types that mean a network service could not be reached. */
  static final Set<String> NETWORK_ERRORS =
      Set.of(
          "java.net.ConnectException",
          "java.net.UnknownHostException",
          "java.net.NoRouteToHostException");

  @Override
  public String name() {
    return "fingerprint";
  }

  @Override
  public Triage triage(List<TestFailure> failures, UnifiedDiff diff) {
    Map<String, List<TestFailure>> byPrint = new LinkedHashMap<>();
    for (TestFailure f : failures) {
      byPrint.computeIfAbsent(fingerprint(f), k -> new ArrayList<>()).add(f);
    }
    List<Group> groups = new ArrayList<>();
    for (List<TestFailure> members : byPrint.values()) {
      groups.add(group(members, diff));
    }
    return new Triage(groups);
  }

  static String fingerprint(TestFailure f) {
    String where =
        firstProductFrame(f).map(fr -> fr.outerClass() + "." + fr.method()).orElse(f.testClass());
    return (f.flaky() ? "flaky " : "") + f.type() + " @ " + where;
  }

  private static Group group(List<TestFailure> members, UnifiedDiff diff) {
    List<String> tests = members.stream().map(TestFailure::test).toList();
    TestFailure first = members.getFirst();
    if (members.stream().anyMatch(TestFailure::flaky)) {
      String testFile = "src/test/java/" + first.testClass().replace('.', '/') + ".java";
      return new Group(tests, Category.FLAKY, testFile, "Failed, then passed on a rerun.");
    }
    if (members.stream().anyMatch(FingerprintTriager::isNetworkError)) {
      return new Group(
          tests, Category.ENVIRONMENT, null, "A service the tests need could not be reached.");
    }
    Optional<FileChange> suspect = suspect(members, diff);
    Category category =
        suspect.map(FileChange::isTest).orElse(false) ? Category.TEST_BUG : Category.PRODUCT_BUG;
    String explanation =
        members.size()
            + " test(s) fail with "
            + simpleName(first.type())
            + firstProductFrame(first)
                .map(fr -> " in " + fr.outerClass() + "." + fr.method())
                .orElse("")
            + ".";
    return new Group(tests, category, suspect.map(FileChange::path).orElse(null), explanation);
  }

  /**
   * The changed file the failures run through: first a frame on a changed line, then any frame in a
   * changed file, then the file the test class is named after ({@code FooTest} tests {@code Foo}).
   */
  static Optional<FileChange> suspect(List<TestFailure> members, UnifiedDiff diff) {
    for (TestFailure f : members) {
      for (Frame fr : appFrames(f)) {
        var file = diff.fileFor(fr.sourcePath());
        if (file.isPresent() && file.get().changedLines().contains(fr.line())) {
          return file;
        }
      }
    }
    for (TestFailure f : members) {
      for (Frame fr : appFrames(f)) {
        var file = diff.fileFor(fr.sourcePath());
        if (file.isPresent()) {
          return file;
        }
      }
    }
    for (TestFailure f : members) {
      String tested = f.testClass().replaceAll("Tests?$", "");
      var file = diff.fileFor(tested.replace('.', '/') + ".java");
      if (file.isPresent()) {
        return file;
      }
    }
    return Optional.empty();
  }

  private static boolean isNetworkError(TestFailure f) {
    return NETWORK_ERRORS.contains(f.type())
        || f.causes().stream().anyMatch(NETWORK_ERRORS::contains);
  }

  private static Optional<Frame> firstProductFrame(TestFailure f) {
    return appFrames(f).stream().filter(fr -> !isTestClass(fr.outerClass(), f)).findFirst();
  }

  /** Frames of the application: those in the test class's top-level package. */
  static List<Frame> appFrames(TestFailure f) {
    String prefix = appPrefix(f.testClass());
    return f.frames().stream().filter(fr -> fr.className().startsWith(prefix)).toList();
  }

  /**
   * {@code shop.FooTest} gives {@code shop.}; {@code com.acme.web.FooTest} gives {@code com.acme.}.
   */
  static String appPrefix(String testClass) {
    String[] parts = testClass.split("\\.");
    int keep = parts.length > 3 ? 2 : Math.max(1, parts.length - 1);
    return String.join(".", List.of(parts).subList(0, keep)) + ".";
  }

  private static boolean isTestClass(String className, TestFailure f) {
    return className.equals(f.testClass()) || className.matches(".*Tests?$");
  }

  private static String simpleName(String type) {
    return type.substring(type.lastIndexOf('.') + 1);
  }
}
