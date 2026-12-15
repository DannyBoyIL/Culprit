package shop;

import java.util.ArrayList;
import java.util.List;

/** Reserves stock, charges the customer and records the order. */
public class CheckoutService {

  public record Receipt(long orderId, Money total, String chargeId) {}

  private final PricingService pricing;
  private final Inventory inventory;
  private final PaymentClient payments;
  private final OrderRepository orders;

  public CheckoutService(
      PricingService pricing, Inventory inventory, PaymentClient payments, OrderRepository orders) {
    this.pricing = pricing;
    this.inventory = inventory;
    this.payments = payments;
    this.orders = orders;
  }

  public Receipt checkout(Order order) {
    List<LineItem> reserved = reserveAll(order);
    Money total = pricing.total(order);
    PaymentClient.Charge charge;
    try {
      charge = payments.charge(order.customerId() + "-" + order.placedOn(), total);
    } catch (PaymentDeclinedException e) {
      releaseAll(reserved);
      order.moveTo(OrderStatus.CANCELLED);
      orders.save(order);
      throw e;
    }
    order.moveTo(OrderStatus.PAID);
    long id = orders.save(order);
    return new Receipt(id, total, charge.id());
  }

  private List<LineItem> reserveAll(Order order) {
    List<LineItem> reserved = new ArrayList<>();
    try {
      for (LineItem item : order.items()) {
        inventory.reserve(item.sku(), item.quantity());
        reserved.add(item);
      }
    } catch (OutOfStockException e) {
      releaseAll(reserved);
      throw e;
    }
    return reserved;
  }

  private void releaseAll(List<LineItem> items) {
    for (LineItem item : items) {
      inventory.release(item.sku(), item.quantity());
    }
  }
}
