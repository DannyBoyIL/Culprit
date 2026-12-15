package shop;

import java.util.Set;

public enum OrderStatus {
  NEW,
  PAID,
  SHIPPED,
  CANCELLED;

  public boolean canMoveTo(OrderStatus next) {
    return switch (this) {
      case NEW -> Set.of(PAID, CANCELLED).contains(next);
      case PAID -> Set.of(SHIPPED, CANCELLED).contains(next);
      case SHIPPED, CANCELLED -> false;
    };
  }
}
