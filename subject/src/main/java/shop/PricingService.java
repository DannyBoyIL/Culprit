package shop;

import java.math.BigDecimal;
import java.util.Map;

/** Subtotal, discounts, tax and total of an order. */
public class PricingService {

  static final Money LOYALTY_THRESHOLD = Money.of("100.00");
  static final BigDecimal LOYALTY_RATE = new BigDecimal("0.10");
  static final Map<String, Money> COUPONS =
      Map.of("SAVE5", Money.of("5.00"), "WELCOME10", Money.of("10.00"));

  private final TaxTable taxTable;

  public PricingService(TaxTable taxTable) {
    this.taxTable = taxTable;
  }

  public Money subtotal(Order order) {
    Money sum = Money.ZERO;
    for (LineItem item : order.items()) {
      sum = sum.plus(item.total());
    }
    return sum;
  }

  /** Loyalty discount on large orders, plus a coupon if the order has one. */
  public Money discount(Order order) {
    Money subtotal = subtotal(order);
    Money discount = Money.ZERO;
    if (subtotal.isAtLeast(LOYALTY_THRESHOLD)) {
      discount = discount.plus(subtotal.times(LOYALTY_RATE));
    }
    if (order.coupon() != null) {
      Money coupon = COUPONS.get(order.coupon());
      if (coupon == null) {
        throw new IllegalArgumentException("Unknown coupon: " + order.coupon());
      }
      discount = discount.plus(coupon);
    }
    return discount;
  }

  public Money tax(Order order) {
    Money taxable = subtotal(order).minus(discount(order));
    return taxable.times(taxTable.rateFor(order.region()));
  }

  public Money total(Order order) {
    return subtotal(order).minus(discount(order)).plus(tax(order));
  }
}
