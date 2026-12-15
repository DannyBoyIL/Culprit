package shop;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MoneyTest {

  @Test
  void roundsHalfUpToCents() {
    assertThat(Money.of("2.345")).isEqualTo(Money.of("2.35"));
  }

  @Test
  void addsAndSubtracts() {
    assertThat(Money.of("1.10").plus(Money.of("2.20"))).isEqualTo(Money.of("3.30"));
    assertThat(Money.of("5.00").minus(Money.of("0.01"))).isEqualTo(Money.of("4.99"));
  }

  @Test
  void multipliesByQuantity() {
    assertThat(Money.of("19.99").times(3)).isEqualTo(Money.of("59.97"));
  }

  @Test
  void multipliesByRateAndRounds() {
    assertThat(Money.of("19.99").times(new BigDecimal("0.08"))).isEqualTo(Money.of("1.60"));
  }

  @Test
  void comparesInclusively() {
    assertThat(Money.of("100.00").isAtLeast(Money.of("100.00"))).isTrue();
    assertThat(Money.of("99.99").isAtLeast(Money.of("100.00"))).isFalse();
  }
}
