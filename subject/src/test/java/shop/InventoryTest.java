package shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InventoryTest {

  private final Inventory inventory = new Inventory();

  @BeforeEach
  void stock() {
    inventory.add("SKU-1", 10);
  }

  @Test
  void reservingTakesStock() {
    inventory.reserve("SKU-1", 3);
    assertThat(inventory.available("SKU-1")).isEqualTo(7);
  }

  @Test
  void reservingAllTheStockLeavesNone() {
    inventory.reserve("SKU-1", 10);
    assertThat(inventory.available("SKU-1")).isZero();
  }

  @Test
  void reservingMoreThanAvailableFails() {
    assertThatThrownBy(() -> inventory.reserve("SKU-1", 11))
        .isInstanceOf(OutOfStockException.class)
        .hasMessage("Out of stock: SKU-1 (requested 11, available 10)");
  }

  @Test
  void releasingPutsStockBack() {
    inventory.reserve("SKU-1", 4);
    inventory.release("SKU-1", 4);
    assertThat(inventory.available("SKU-1")).isEqualTo(10);
  }

  @Test
  void anUnknownSkuHasNoStock() {
    assertThat(inventory.available("SKU-404")).isZero();
  }
}
