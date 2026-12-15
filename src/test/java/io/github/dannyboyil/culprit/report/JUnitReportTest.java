package io.github.dannyboyil.culprit.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class JUnitReportTest {

  static String report(String scenario) throws Exception {
    return Files.readString(Path.of("data/scenarios/dev", scenario, "report.xml"));
  }

  @Test
  void readsAFailureWithItsFrames() throws Exception {
    var failures = JUnitReport.failures(report("dev-008"));

    assertThat(failures).hasSize(13);
    var first = failures.getFirst();
    assertThat(first.test())
        .isEqualTo("shop.CheckoutServiceTest#chargesTheTotalAndSavesAPaidOrder");
    assertThat(first.flaky()).isFalse();
    assertThat(first.type()).isEqualTo("java.lang.NullPointerException");
    assertThat(first.frames())
        .contains(new Frame("shop.PricingService", "discount", "PricingService.java", 35));
    assertThat(first.frames().getFirst().className())
        .isEqualTo("java.util.ImmutableCollections$MapN");
  }

  @Test
  void readsTheCauseChain() throws Exception {
    var failure = JUnitReport.failures(report("dev-002")).getFirst();

    assertThat(failure.causes())
        .containsExactly("org.postgresql.util.PSQLException", "java.net.ConnectException");
  }

  @Test
  void aTestThatPassedOnARerunIsFlaky() throws Exception {
    var failures = JUnitReport.failures(report("dev-011"));

    assertThat(failures)
        .singleElement()
        .satisfies(f -> {
          assertThat(f.flaky()).isTrue();
          assertThat(f.type()).isEqualTo("shop.PaymentGatewayException");
          assertThat(f.frames()).isNotEmpty();
        });
  }

  @Test
  void refusesADoctype() {
    String xxe =
        "<?xml version=\"1.0\"?><!DOCTYPE r [<!ENTITY x SYSTEM \"file:///etc/passwd\">]>"
            + "<testsuite><testcase classname=\"a.B\" name=\"c\"><failure message=\"&x;\"/>"
            + "</testcase></testsuite>";

    assertThatThrownBy(() -> JUnitReport.failures(xxe))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void refusesAReportAboveTheSizeLimit() {
    String big = "<testsuite>" + " ".repeat(JUnitReport.MAX_BYTES) + "</testsuite>";

    assertThatThrownBy(() -> JUnitReport.failures(big))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("larger");
  }

  @Test
  void aFrameKnowsItsSourcePath() {
    var frame = new Frame("shop.CheckoutServiceTest$Nested", "x", "CheckoutServiceTest.java", 3);

    assertThat(frame.sourcePath()).isEqualTo("shop/CheckoutServiceTest.java");
  }
}
