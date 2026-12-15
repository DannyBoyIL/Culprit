package io.github.dannyboyil.culprit.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.genai.Client;
import com.google.genai.errors.GenAiIOException;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ModelTimeoutTest {

  @Test
  void aModelThatNeverAnswersIsGivenUpOn() throws Exception {
    // Accepts the connection and stays silent.
    try (var silent = new ServerSocket(0)) {
      Client.setDefaultBaseUrls(
          Optional.of("http://localhost:" + silent.getLocalPort()), Optional.empty());
      try (Client client = new TriagerConfig().geminiClient("not-a-key", Duration.ofMillis(300))) {
        long start = System.nanoTime();
        assertThatThrownBy(() -> client.models.generateContent("m", "hi", null))
            .isInstanceOf(GenAiIOException.class);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(10));
      } finally {
        Client.setDefaultBaseUrls(Optional.empty(), Optional.empty());
      }
    }
  }
}
