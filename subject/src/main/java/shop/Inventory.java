package shop;

import java.util.HashMap;
import java.util.Map;

/** Stock per SKU. Reserving takes stock out; releasing puts it back. */
public class Inventory {

  private final Map<String, Integer> stock = new HashMap<>();

  public void add(String sku, int quantity) {
    stock.merge(sku, quantity, Integer::sum);
  }

  public int available(String sku) {
    return stock.getOrDefault(sku, 0);
  }

  public void reserve(String sku, int quantity) {
    int available = available(sku);
    if (quantity > available) {
      throw new OutOfStockException(sku, quantity, available);
    }
    stock.put(sku, available - quantity);
  }

  public void release(String sku, int quantity) {
    stock.put(sku, available(sku) + quantity);
  }
}
