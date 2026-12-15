package shop;

import java.time.Clock;
import java.time.LocalDate;

/** Payment terms: an invoice is due a number of days after the order was placed. */
public class DueDates {

  private final Clock clock;

  public DueDates(Clock clock) {
    this.clock = clock;
  }

  public LocalDate today() {
    return LocalDate.now(clock);
  }

  public LocalDate dueDate(LocalDate placedOn, int termsDays) {
    return placedOn.plusDays(termsDays);
  }

  public boolean isOverdue(LocalDate placedOn, int termsDays) {
    return today().isAfter(dueDate(placedOn, termsDays));
  }
}
