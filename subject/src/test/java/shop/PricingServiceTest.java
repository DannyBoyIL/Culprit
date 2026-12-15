package shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static shop.Orders.item;
import static shop.Orders.order;

import org.junit.jupiter.api.Test;

class PricingServiceTest {

  private final PricingService pricing = new PricingService(new TaxTable());

  @Test
  void subtotalSumsTheLines() {
    assertThat(pricing.subtotal(Orders.smallUsOrder())).isEqualTo(Money.of("56.48"));
  }

  @Test
  void noDiscountBelowTheLoyaltyThreshold() {
    assertThat(pricing.discount(Orders.smallUsOrder())).isEqualTo(Money.ZERO);
  }

  @Test
  void loyaltyDiscountStartsAtExactly100() {
    assertThat(pricing.discount(order("US", null, item("SKU-1", "25.00", 4))))
        .isEqualTo(Money.of("10.00"));
  }

  @Test
  void loyaltyDiscountIsTenPercent() {
    assertThat(pricing.discount(order("US", null, item("SKU-1", "60.00", 2))))
        .isEqualTo(Money.of("12.00"));
  }

  @Test
  void couponTakesAFixedAmountOff() {
    assertThat(pricing.discount(order("US", "SAVE5", item("SKU-1", "19.99", 2))))
        .isEqualTo(Money.of("5.00"));
  }

  @Test
  void anUnknownCouponIsRefused() {
    assertThatThrownBy(() -> pricing.discount(order("US", "FREE", item("SKU-1", "1.00", 1))))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("Unknown coupon: FREE");
  }

  @Test
  void taxIsChargedOnTheDiscountedAmount() {
    assertThat(pricing.tax(order("US", null, item("SKU-1", "60.00", 2))))
        .isEqualTo(Money.of("8.64"));
  }

  @Test
  void totalOfASmallUsOrder() {
    assertThat(pricing.total(Orders.smallUsOrder())).isEqualTo(Money.of("61.00"));
  }

  @Test
  void totalOfALargeEuOrderWithACoupon() {
    assertThat(pricing.total(order("EU", "WELCOME10", item("SKU-1", "80.00", 2))))
        .isEqualTo(Money.of("160.80"));
  }
}
