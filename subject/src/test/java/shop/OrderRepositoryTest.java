package shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OrderRepositoryTest {

  private OrderRepository repository;

  @BeforeEach
  void cleanDatabase() {
    repository = new OrderRepository(Database.dataSource());
    Database.clean();
  }

  @Test
  void savesAndFindsAnOrder() {
    long id = repository.save(Orders.smallUsOrder());

    Order found = repository.findById(id).orElseThrow();
    assertThat(found.customerId()).isEqualTo("cust-1");
    assertThat(found.region()).isEqualTo("US");
    assertThat(found.placedOn()).isEqualTo(Orders.PLACED);
    assertThat(found.status()).isEqualTo(OrderStatus.NEW);
  }

  @Test
  void savesTheItemsWithTheirPrices() {
    long id = repository.save(Orders.smallUsOrder());

    assertThat(repository.findById(id).orElseThrow().items())
        .containsExactly(Orders.item("SKU-1", "19.99", 2), Orders.item("SKU-2", "5.50", 3));
  }

  @Test
  void findsACustomersOrdersNewestFirst() {
    repository.save(Orders.orderOn("cust-7", LocalDate.of(2026, 10, 1)));
    repository.save(Orders.orderOn("cust-7", LocalDate.of(2026, 11, 15)));
    repository.save(Orders.orderOn("cust-7", LocalDate.of(2026, 9, 20)));
    repository.save(Orders.orderOn("cust-8", LocalDate.of(2026, 11, 30)));

    assertThat(repository.findByCustomer("cust-7"))
        .extracting(Order::placedOn)
        .containsExactly(
            LocalDate.of(2026, 11, 15), LocalDate.of(2026, 10, 1), LocalDate.of(2026, 9, 20));
  }

  @Test
  void updatesTheStatus() {
    long id = repository.save(Orders.smallUsOrder());

    repository.updateStatus(id, OrderStatus.PAID);

    assertThat(repository.findById(id).orElseThrow().status()).isEqualTo(OrderStatus.PAID);
  }

  @Test
  void updatingAMissingOrderFails() {
    assertThatThrownBy(() -> repository.updateStatus(999, OrderStatus.PAID))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("No order with id 999");
  }

  @Test
  void countsOrdersByStatus() {
    repository.save(Orders.smallUsOrder());
    long paid = repository.save(Orders.smallUsOrder());
    repository.updateStatus(paid, OrderStatus.PAID);

    assertThat(repository.countByStatus(OrderStatus.NEW)).isEqualTo(1);
    assertThat(repository.countByStatus(OrderStatus.PAID)).isEqualTo(1);
  }
}
