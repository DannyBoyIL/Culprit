package shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class LineItemTest {

  @Test
  void totalIsUnitPriceTimesQuantity() {
    assertThat(Orders.item("SKU-1", "19.99", 2).total()).isEqualTo(Money.of("39.98"));
  }

  @Test
  void rejectsAZeroQuantity() {
    assertThatThrownBy(() -> Orders.item("SKU-1", "1.00", 0))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Quantity must be positive");
  }
}
