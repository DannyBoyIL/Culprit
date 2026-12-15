package shop;

/** One product line of an order. */
public record LineItem(String sku, Money unitPrice, int quantity) {

  public LineItem {
    if (quantity <= 0) {
      throw new IllegalArgumentException("Quantity must be positive: " + quantity);
    }
  }

  public Money total() {
    return unitPrice.times(quantity);
  }
}
