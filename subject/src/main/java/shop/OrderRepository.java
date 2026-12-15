package shop;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;

/** Orders and their items in Postgres, with plain JDBC. */
public class OrderRepository {

  private final DataSource dataSource;

  public OrderRepository(DataSource dataSource) {
    this.dataSource = dataSource;
  }

  public void createSchema() {
    try (InputStream in = OrderRepository.class.getResourceAsStream("/schema.sql");
        Connection c = dataSource.getConnection();
        Statement s = c.createStatement()) {
      s.execute(new String(in.readAllBytes(), StandardCharsets.UTF_8));
    } catch (IOException | SQLException e) {
      throw new IllegalStateException("Cannot create schema", e);
    }
  }

  public long save(Order order) {
    String insertOrder =
        "INSERT INTO orders (customer_id, region, placed_on, coupon, status)"
            + " VALUES (?, ?, ?, ?, ?)";
    String insertItem =
        "INSERT INTO order_items (order_id, sku, unit_price, quantity) VALUES (?, ?, ?, ?)";
    try (Connection c = dataSource.getConnection()) {
      c.setAutoCommit(false);
      long id;
      try (PreparedStatement ps = c.prepareStatement(insertOrder, Statement.RETURN_GENERATED_KEYS)) {
        ps.setString(1, order.customerId());
        ps.setString(2, order.region());
        ps.setDate(3, Date.valueOf(order.placedOn()));
        ps.setString(4, order.coupon());
        ps.setString(5, order.status().name());
        ps.executeUpdate();
        try (ResultSet keys = ps.getGeneratedKeys()) {
          keys.next();
          id = keys.getLong(1);
        }
      }
      try (PreparedStatement ps = c.prepareStatement(insertItem)) {
        for (LineItem item : order.items()) {
          ps.setLong(1, id);
          ps.setString(2, item.sku());
          ps.setBigDecimal(3, item.unitPrice().amount());
          ps.setInt(4, item.quantity());
          ps.addBatch();
        }
        ps.executeBatch();
      }
      c.commit();
      order.assignId(id);
      return id;
    } catch (SQLException e) {
      throw new IllegalStateException("Cannot save order for " + order.customerId(), e);
    }
  }

  public Optional<Order> findById(long id) {
    List<Order> found = query("SELECT * FROM orders WHERE id = ?", id);
    return found.stream().findFirst();
  }

  /** The customer's orders, newest first. */
  public List<Order> findByCustomer(String customerId) {
    return query(
        "SELECT * FROM orders WHERE customer_id = ? ORDER BY placed_on DESC, id DESC", customerId);
  }

  public void updateStatus(long id, OrderStatus status) {
    try (Connection c = dataSource.getConnection();
        PreparedStatement ps = c.prepareStatement("UPDATE orders SET status = ? WHERE id = ?")) {
      ps.setString(1, status.name());
      ps.setLong(2, id);
      if (ps.executeUpdate() != 1) {
        throw new IllegalArgumentException("No order with id " + id);
      }
    } catch (SQLException e) {
      throw new IllegalStateException("Cannot update order " + id, e);
    }
  }

  public int countByStatus(OrderStatus status) {
    try (Connection c = dataSource.getConnection();
        PreparedStatement ps = c.prepareStatement("SELECT count(*) FROM orders WHERE status = ?")) {
      ps.setString(1, status.name());
      try (ResultSet rs = ps.executeQuery()) {
        rs.next();
        return rs.getInt(1);
      }
    } catch (SQLException e) {
      throw new IllegalStateException("Cannot count orders", e);
    }
  }

  private List<Order> query(String sql, Object param) {
    try (Connection c = dataSource.getConnection();
        PreparedStatement ps = c.prepareStatement(sql)) {
      ps.setObject(1, param);
      List<Order> orders = new ArrayList<>();
      try (ResultSet rs = ps.executeQuery()) {
        while (rs.next()) {
          orders.add(toOrder(c, rs));
        }
      }
      return orders;
    } catch (SQLException e) {
      throw new IllegalStateException("Cannot read orders", e);
    }
  }

  private Order toOrder(Connection c, ResultSet rs) throws SQLException {
    long id = rs.getLong("id");
    List<LineItem> items = new ArrayList<>();
    try (PreparedStatement ps =
        c.prepareStatement(
            "SELECT sku, unit_price, quantity FROM order_items WHERE order_id = ?")) {
      ps.setLong(1, id);
      try (ResultSet it = ps.executeQuery()) {
        while (it.next()) {
          items.add(
              new LineItem(
                  it.getString("sku"),
                  new Money(it.getBigDecimal("unit_price")),
                  it.getInt("quantity")));
        }
      }
    }
    Order order =
        new Order(
            rs.getString("customer_id"),
            rs.getString("region"),
            items,
            rs.getDate("placed_on").toLocalDate(),
            rs.getString("coupon"));
    order.assignId(id);
    order.restoreStatus(OrderStatus.valueOf(rs.getString("status")));
    return order;
  }
}
