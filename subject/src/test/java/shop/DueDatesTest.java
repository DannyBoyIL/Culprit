package shop;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class DueDatesTest {

  private static DueDates on(String day) {
    return new DueDates(Clock.fixed(Instant.parse(day + "T12:00:00Z"), ZoneOffset.UTC));
  }

  @Test
  void dueDateAddsThePaymentTerms() {
    assertThat(on("2026-11-02").dueDate(Orders.PLACED, 30)).isEqualTo(LocalDate.of(2026, 12, 2));
  }

  @Test
  void anInvoiceIsOverdueTheDayAfterItsDueDate() {
    assertThat(on("2026-12-03").isOverdue(Orders.PLACED, 30)).isTrue();
  }

  @Test
  void anInvoiceIsNotOverdueOnItsDueDate() {
    assertThat(on("2026-12-02").isOverdue(Orders.PLACED, 30)).isFalse();
  }

  @Test
  void anOrderPlacedTodayIsNotOverdue() {
    DueDates dueDates = new DueDates(Clock.systemDefaultZone());
    assertThat(dueDates.isOverdue(LocalDate.now(ZoneOffset.UTC), 0)).isFalse();
  }
}
