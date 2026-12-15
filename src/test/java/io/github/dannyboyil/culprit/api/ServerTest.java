package io.github.dannyboyil.culprit.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import io.github.dannyboyil.culprit.report.TestFailure;
import io.github.dannyboyil.culprit.triage.Build;
import io.github.dannyboyil.culprit.triage.Category;
import io.github.dannyboyil.culprit.triage.Group;
import io.github.dannyboyil.culprit.triage.Triage;
import io.github.dannyboyil.culprit.triage.Triager;
import io.github.dannyboyil.culprit.triage.Usage;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * The real server and a real Postgres, with only the model replaced: it blames DueDates.java for
 * everything. One container serves all subclasses.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
abstract class ServerTest {

  static final String SUSPECT = "src/main/java/shop/DueDates.java";

  @ServiceConnection
  static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

  static {
    POSTGRES.start();
  }

  @LocalServerPort int port;
  @MockitoBean Triager triager;
  @Autowired JdbcClient db;

  @BeforeEach
  void aScriptedModelAndAnEmptyDatabase() {
    db.sql("truncate triage cascade").update();
    when(triager.name()).thenReturn("single-test-model");
    when(triager.triage(any()))
        .thenAnswer(call -> {
          Build build = call.getArgument(0);
          List<String> tests = build.failures().stream().map(TestFailure::test).toList();
          return new Triage(
              List.of(
                  new Group(tests, Category.PRODUCT_BUG, SUSPECT, "The due date is a day early.")),
              new Usage(1, 0, 1000, 100, 0));
        });
  }
}
