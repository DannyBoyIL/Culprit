package shop;

import java.time.LocalDate;
import java.util.List;

/** A customer's order. Only the id and the status change after it is created. */
public class Order {

  private Long id;
  private final String customerId;
  private final String region;
  private final List<LineItem> items;
  private final LocalDate placedOn;
  private final String coupon;
  private OrderStatus status = OrderStatus.NEW;

  public Order(
      String customerId, String region, List<LineItem> items, LocalDate placedOn, String coupon) {
    if (items.isEmpty()) {
      throw new IllegalArgumentException("An order needs at least one item");
    }
    this.customerId = customerId;
    this.region = region;
    this.items = List.copyOf(items);
    this.placedOn = placedOn;
    this.coupon = coupon;
  }

  public void moveTo(OrderStatus next) {
    if (!status.canMoveTo(next)) {
      throw new IllegalStateException("Cannot move order from " + status + " to " + next);
    }
    status = next;
  }

  public Long id() {
    return id;
  }

  void assignId(long id) {
    this.id = id;
  }

  public String customerId() {
    return customerId;
  }

  public String region() {
    return region;
  }

  public List<LineItem> items() {
    return items;
  }

  public LocalDate placedOn() {
    return placedOn;
  }

  public String coupon() {
    return coupon;
  }

  public OrderStatus status() {
    return status;
  }

  void restoreStatus(OrderStatus status) {
    this.status = status;
  }
}
