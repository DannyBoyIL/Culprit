package io.github.dannyboyil.culprit.datagen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.dannyboyil.culprit.datagen.TestReport.Outcome;
import org.junit.jupiter.api.Test;

class TestReportTest {

  @Test
  void readsEachTestsOutcomeIncludingFlakes() {
    String xml =
        """
        <testsuites>
          <testsuite name="shop.ATest">
            <testcase classname="shop.ATest" name="passes"/>
            <testcase classname="shop.ATest" name="fails">
              <failure type="org.opentest4j.AssertionFailedError" message="expected: 61.00 but was: 56.48"/>
            </testcase>
            <testcase classname="shop.ATest" name="flakes">
              <flakyError type="shop.PaymentGatewayException" message="unreachable at :57315"/>
            </testcase>
          </testsuite>
        </testsuites>
        """;

    var results = TestReport.results(TestReport.parse(xml));

    assertThat(results.get("shop.ATest#passes").outcome()).isEqualTo(Outcome.PASSED);
    assertThat(results.get("shop.ATest#fails").outcome()).isEqualTo(Outcome.FAILED);
    assertThat(results.get("shop.ATest#flakes").outcome()).isEqualTo(Outcome.FLAKY);
    assertThat(results.get("shop.ATest#flakes").symptom())
        .isEqualTo("shop.PaymentGatewayException: unreachable at :#");
  }

  @Test
  void refusesADoctypeSoAReportCannotReadLocalFiles() {
    String xxe =
        """
        <?xml version="1.0"?>
        <!DOCTYPE testsuites [<!ENTITY secret SYSTEM "file:///etc/passwd">]>
        <testsuites><testsuite name="&secret;"/></testsuites>
        """;

    assertThatThrownBy(() -> TestReport.parse(xxe)).isInstanceOf(IllegalArgumentException.class);
  }
}
