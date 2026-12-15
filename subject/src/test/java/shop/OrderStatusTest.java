package shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class OrderStatusTest {

  @Test
  void aNewOrderCanBePaidOrCancelled() {
    assertThat(OrderStatus.NEW.canMoveTo(OrderStatus.PAID)).isTrue();
    assertThat(OrderStatus.NEW.canMoveTo(OrderStatus.CANCELLED)).isTrue();
  }

  @Test
  void aPaidOrderCanShipOrBeCancelled() {
    assertThat(OrderStatus.PAID.canMoveTo(OrderStatus.SHIPPED)).isTrue();
    assertThat(OrderStatus.PAID.canMoveTo(OrderStatus.CANCELLED)).isTrue();
  }

  @Test
  void aShippedOrderIsFinal() {
    assertThat(OrderStatus.SHIPPED.canMoveTo(OrderStatus.CANCELLED)).isFalse();
  }

  @Test
  void anIllegalMoveIsRefused() {
    Order order = Orders.smallUsOrder();
    assertThatThrownBy(() -> order.moveTo(OrderStatus.SHIPPED))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Cannot move order from NEW to SHIPPED");
  }
}
