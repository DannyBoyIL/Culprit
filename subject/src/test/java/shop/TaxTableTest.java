package shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class TaxTableTest {

  private final TaxTable taxTable = new TaxTable();

  @Test
  void knowsTheUsRate() {
    assertThat(taxTable.rateFor("US")).isEqualByComparingTo(new BigDecimal("0.08"));
  }

  @Test
  void acceptsLowerCaseRegionCodes() {
    assertThat(taxTable.rateFor("eu")).isEqualByComparingTo(new BigDecimal("0.20"));
  }

  @Test
  void refusesAnUnknownRegion() {
    assertThatThrownBy(() -> taxTable.rateFor("XX"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("Unknown tax region: XX");
  }
}
