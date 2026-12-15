package shop;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class InvoiceExporterTest {

  private final PricingService pricing = new PricingService(new TaxTable());

  @Test
  void writesOneLinePerItemAndTheTotals(@TempDir Path dir) throws IOException {
    Path file = new InvoiceExporter(pricing, dir, Clock.systemUTC()).export(Orders.smallUsOrder());

    assertThat(Files.readAllLines(file))
        .startsWith("sku,qty,unit_price,line_total", "SKU-1,2,19.99,39.98", "SKU-2,3,5.50,16.50")
        .contains("subtotal,56.48", "discount,0.00", "tax,4.52", "total,61.00");
  }

  @Test
  void theInvoiceIsDatedToday(@TempDir Path dir) throws IOException {
    Path file =
        new InvoiceExporter(pricing, dir, Clock.systemDefaultZone()).export(Orders.smallUsOrder());

    assertThat(Files.readAllLines(file)).last().isEqualTo("date," + LocalDate.now(ZoneOffset.UTC));
  }

  @Test
  void writesToTheConfiguredInvoiceDirectory() {
    Path file =
        new InvoiceExporter(pricing, InvoiceExporter.defaultDirectory(), Clock.systemUTC())
            .export(Orders.smallUsOrder());

    assertThat(file).exists();
  }
}
