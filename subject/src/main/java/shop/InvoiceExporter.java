package shop;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;

/** Writes an order's invoice as CSV into the invoice directory. */
public class InvoiceExporter {

  static final String SEPARATOR = ",";

  private final PricingService pricing;
  private final Path directory;
  private final Clock clock;

  public InvoiceExporter(PricingService pricing, Path directory, Clock clock) {
    this.pricing = pricing;
    this.directory = directory;
    this.clock = clock;
  }

  /** The directory from INVOICE_DIR, or the system temp directory. */
  public static Path defaultDirectory() {
    String configured = System.getenv("INVOICE_DIR");
    return Path.of(configured != null ? configured : System.getProperty("java.io.tmpdir"));
  }

  public Path export(Order order) {
    StringBuilder csv = new StringBuilder();
    csv.append(String.join(SEPARATOR, "sku", "qty", "unit_price", "line_total")).append('\n');
    for (LineItem item : order.items()) {
      csv.append(
              String.join(
                  SEPARATOR,
                  item.sku(),
                  String.valueOf(item.quantity()),
                  item.unitPrice().toString(),
                  item.total().toString()))
          .append('\n');
    }
    line(csv, "subtotal", pricing.subtotal(order).toString());
    line(csv, "discount", pricing.discount(order).toString());
    line(csv, "tax", pricing.tax(order).toString());
    line(csv, "total", pricing.total(order).toString());
    line(csv, "date", LocalDate.now(clock).toString());
    Path file = directory.resolve("invoice-" + order.customerId() + "-" + order.placedOn() + ".csv");
    try {
      return Files.writeString(file, csv);
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot write invoice " + file, e);
    }
  }

  private static void line(StringBuilder csv, String label, String value) {
    csv.append(label).append(SEPARATOR).append(value).append('\n');
  }
}
