package shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static shop.Orders.item;
import static shop.Orders.order;

import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CheckoutServiceTest {

  private final FakeGateway gateway = new FakeGateway();
  private final Inventory inventory = new Inventory();
  private OrderRepository orders;
  private CheckoutService checkout;

  @BeforeEach
  void setUp() {
    orders = new OrderRepository(Database.dataSource());
    Database.clean();
    inventory.add("SKU-1", 10);
    inventory.add("SKU-2", 10);
    checkout =
        new CheckoutService(
            new PricingService(new TaxTable()),
            inventory,
            new PaymentClient(gateway.url(), Duration.ofSeconds(2)),
            orders);
  }

  @AfterEach
  void stopGateway() {
    gateway.close();
  }

  @Test
  void chargesTheTotalAndSavesAPaidOrder() {
    CheckoutService.Receipt receipt = checkout.checkout(Orders.smallUsOrder());

    assertThat(receipt.total()).isEqualTo(Money.of("61.00"));
    assertThat(gateway.requests).singleElement().asString().contains("\"amount\":\"61.00\"");
    assertThat(orders.findById(receipt.orderId()).orElseThrow().status())
        .isEqualTo(OrderStatus.PAID);
  }

  @Test
  void reservesTheStock() {
    checkout.checkout(Orders.smallUsOrder());

    assertThat(inventory.available("SKU-1")).isEqualTo(8);
    assertThat(inventory.available("SKU-2")).isEqualTo(7);
  }

  @Test
  void aDeclinedPaymentReleasesTheStockAndCancelsTheOrder() {
    gateway.mode = FakeGateway.Mode.DECLINE;

    assertThatThrownBy(() -> checkout.checkout(Orders.smallUsOrder()))
        .isInstanceOf(PaymentDeclinedException.class);
    assertThat(inventory.available("SKU-1")).isEqualTo(10);
    assertThat(orders.countByStatus(OrderStatus.CANCELLED)).isEqualTo(1);
  }

  @Test
  void anItemOutOfStockChargesNothing() {
    Order order = order("US", null, item("SKU-1", "19.99", 2), item("SKU-2", "5.50", 11));

    assertThatThrownBy(() -> checkout.checkout(order)).isInstanceOf(OutOfStockException.class);
    assertThat(gateway.requests).isEmpty();
    assertThat(inventory.available("SKU-1")).isEqualTo(10);
  }

  @Test
  void theReceiptCarriesTheChargeId() {
    assertThat(checkout.checkout(Orders.smallUsOrder()).chargeId()).isEqualTo("ch_1");
  }
}
