package io.github.dannyboyil.culprit.api;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.dannyboyil.culprit.triage.Triager;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Which triager the server uses. Building the Gemini client calls nothing. */
class TriagerConfigTest {

  @Nested
  @SpringBootTest
  class ByDefault {
    @ServiceConnection static final PostgreSQLContainer POSTGRES = ServerTest.POSTGRES;

    @Test
    void theFreeRulesAnswer(@Autowired Triager triager) {
      assertThat(triager.name()).isEqualTo("fingerprint");
    }
  }

  @Nested
  @SpringBootTest(properties = "spring.ai.google.genai.api-key=not-a-key")
  @ActiveProfiles("gemini")
  class WithTheGeminiProfile {
    @ServiceConnection static final PostgreSQLContainer POSTGRES = ServerTest.POSTGRES;

    @Test
    void theEvaluatedModelAnswers(@Autowired Triager triager) {
      assertThat(triager.name()).isEqualTo("single-gemini-3.8-flash");
    }
  }
}
