package shop;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import javax.sql.DataSource;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * The test database: the one in SHOP_DB_URL when CI provides it, otherwise a Postgres container
 * started once per test run.
 */
final class Database {

  private static DataSource dataSource;

  private Database() {}

  static synchronized DataSource dataSource() {
    if (dataSource == null) {
      PGSimpleDataSource ds = new PGSimpleDataSource();
      String url = System.getenv("SHOP_DB_URL");
      if (url != null) {
        ds.setUrl(url);
        ds.setUser(System.getenv().getOrDefault("SHOP_DB_USER", "shop"));
        ds.setPassword(System.getenv().getOrDefault("SHOP_DB_PASSWORD", "shop"));
      } else {
        PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");
        postgres.start();
        ds.setUrl(postgres.getJdbcUrl());
        ds.setUser(postgres.getUsername());
        ds.setPassword(postgres.getPassword());
      }
      new OrderRepository(ds).createSchema();
      dataSource = ds;
    }
    return dataSource;
  }

  static void clean() {
    try (Connection c = dataSource().getConnection();
        Statement s = c.createStatement()) {
      s.execute("TRUNCATE order_items, orders RESTART IDENTITY");
    } catch (SQLException e) {
      throw new IllegalStateException("Cannot clean the test database", e);
    }
  }
}
