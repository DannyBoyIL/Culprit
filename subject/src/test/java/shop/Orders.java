package shop;

import java.time.LocalDate;
import java.util.List;

/** Test fixtures: orders and line items. */
final class Orders {

  static final LocalDate PLACED = LocalDate.of(2026, 11, 2);

  private Orders() {}

  static LineItem item(String sku, String unitPrice, int quantity) {
    return new LineItem(sku, Money.of(unitPrice), quantity);
  }

  static Order order(String region, String coupon, LineItem... items) {
    return new Order("cust-1", region, List.of(items), PLACED, coupon);
  }

  static Order orderOn(String customerId, LocalDate placedOn) {
    return new Order(customerId, "US", List.of(item("SKU-1", "10.00", 1)), placedOn, null);
  }

  /** 19.99 x 2 + 5.50 x 3 = 56.48, below the loyalty threshold. */
  static Order smallUsOrder() {
    return order("US", null, item("SKU-1", "19.99", 2), item("SKU-2", "5.50", 3));
  }
}
