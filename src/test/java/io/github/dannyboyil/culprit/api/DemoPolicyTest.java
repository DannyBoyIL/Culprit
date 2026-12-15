package io.github.dannyboyil.culprit.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class DemoPolicyTest {

  private final AtomicReference<Instant> now =
      new AtomicReference<>(Instant.parse("2026-12-15T12:00:00Z"));
  private final InstantSource source = now::get;
  private final Clock clock = source.withZone(ZoneOffset.UTC);

  private DemoPolicy policy(boolean enabled) {
    return new DemoPolicy(rules(enabled, "dana:secret1, noa:secret2"), clock);
  }

  private static DemoProperties rules(boolean enabled, String codes) {
    return new DemoProperties(enabled, codes, 2, 3, 4, "");
  }

  private static void refused(int status, ThrowingCallable call) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(
            DemoPolicy.Refused.class, e -> assertThat(e.status().value()).isEqualTo(status));
  }

  @Test
  void aCodeNamesItsHolder() {
    assertThat(policy(true).admit("secret2", "ip")).isEqualTo("noa");
  }

  @Test
  void withoutAValidCodeNothingIsAllowed() {
    refused(403, () -> policy(true).admit(null, "ip"));
    refused(403, () -> policy(true).admit(" ", "ip"));
    refused(403, () -> policy(true).admit("secret", "ip"));
    refused(403, () -> new DemoPolicy(rules(true, ""), clock).admit("anything", "ip"));
  }

  @Test
  void guessingIsSlowedDownPerAddress() {
    DemoPolicy policy = policy(true);
    for (int i = 0; i < 4; i++) {
      refused(403, () -> policy.admit("guess", "ip"));
    }
    refused(429, () -> policy.admit("secret1", "ip"));
    assertThat(policy.admit("secret1", "other ip")).isEqualTo("dana");

    now.updateAndGet(t -> t.plusSeconds(60));
    assertThat(policy.admit("secret1", "ip")).isEqualTo("dana");
  }

  @Test
  void callsAreCappedPerCodeAndInTotalUntilTheNextDay() {
    DemoPolicy policy = policy(true);
    policy.spend("dana");
    policy.spend("dana");
    refused(429, () -> policy.spend("dana"));
    policy.spend("noa");
    refused(429, () -> policy.spend("noa"));

    now.updateAndGet(t -> t.plus(Duration.ofDays(1)));
    assertThatCode(() -> policy.spend("dana")).doesNotThrowAnyException();
  }

  @Test
  void aLocalServerHasNoRules() {
    DemoPolicy policy = policy(false);
    for (int i = 0; i < 10; i++) {
      policy.spend(policy.admit(null, "ip"));
    }
  }

  @Test
  void aBadCodeListStopsTheAppWithoutNamingTheCode() {
    assertThatThrownBy(() -> new DemoPolicy(rules(true, "dana:abc"), clock))
        .hasMessageContaining("dana")
        .hasMessageNotContaining("abc");
    assertThatThrownBy(() -> new DemoPolicy(rules(true, "justacode"), clock))
        .hasMessageContaining("(no name)")
        .hasMessageNotContaining("justacode");
  }
}
