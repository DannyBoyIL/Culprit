package io.github.dannyboyil.culprit.triage;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.dannyboyil.culprit.report.JUnitReport;
import io.github.dannyboyil.culprit.report.UnifiedDiff;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class FingerprintTriagerTest {

  private final FingerprintTriager triager = new FingerprintTriager();

  private Triage triage(String scenario) throws Exception {
    Path dir = Path.of("data/scenarios/dev", scenario);
    return triager.triage(
        new Build(
            JUnitReport.failures(Files.readString(dir.resolve("report.xml"))),
            UnifiedDiff.parse(Files.readString(dir.resolve("diff.patch"))),
            Sources.none()));
  }

  @Test
  void anUnreachableDatabaseIsOneEnvironmentGroupWithNoSuspect() throws Exception {
    assertThat(triage("dev-002").groups())
        .singleElement()
        .satisfies(g -> {
          assertThat(g.tests()).hasSize(11);
          assertThat(g.category()).isEqualTo(Category.ENVIRONMENT);
          assertThat(g.suspectFile()).isNull();
        });
  }

  @Test
  void aCrashInProductCodeIsBlamedOnTheChangedLine() throws Exception {
    assertThat(triage("dev-008").groups())
        .filteredOn(g -> g.tests().size() > 1)
        .first()
        .satisfies(g -> {
          assertThat(g.category()).isEqualTo(Category.PRODUCT_BUG);
          assertThat(g.suspectFile()).isEqualTo("src/main/java/shop/PricingService.java");
        });
  }

  @Test
  void aFlakyTestIsBlamedOnItsOwnFile() throws Exception {
    assertThat(triage("dev-011").groups())
        .singleElement()
        .satisfies(g -> {
          assertThat(g.category()).isEqualTo(Category.FLAKY);
          assertThat(g.suspectFile()).isEqualTo("src/test/java/shop/PaymentClientTest.java");
        });
  }

  @Test
  void aBrokenNewTestIsATestBug() throws Exception {
    assertThat(triage("dev-001").groups())
        .singleElement()
        .satisfies(g -> {
          assertThat(g.category()).isEqualTo(Category.TEST_BUG);
          assertThat(g.suspectFile()).isEqualTo("src/test/java/shop/PricingServiceTest.java");
        });
  }

  @Test
  void theApplicationPackageComesFromTheTestClass() {
    assertThat(FingerprintTriager.appPrefix("shop.FooTest")).isEqualTo("shop.");
    assertThat(FingerprintTriager.appPrefix("FooTest")).isEqualTo("FooTest.");
    assertThat(FingerprintTriager.appPrefix("com.acme.web.FooTest")).isEqualTo("com.acme.");
  }
}
