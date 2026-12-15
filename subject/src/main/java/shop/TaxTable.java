package shop;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.Properties;

/** Sales-tax rates by region, read from tax-rates.properties. */
public class TaxTable {

  private final Properties rates = new Properties();

  public TaxTable() {
    try (InputStream in = TaxTable.class.getResourceAsStream("/tax-rates.properties")) {
      rates.load(in);
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot read tax rates", e);
    }
  }

  public BigDecimal rateFor(String region) {
    String rate = rates.getProperty(region.toUpperCase(Locale.ROOT));
    if (rate == null) {
      throw new IllegalArgumentException("Unknown tax region: " + region);
    }
    return new BigDecimal(rate);
  }
}
