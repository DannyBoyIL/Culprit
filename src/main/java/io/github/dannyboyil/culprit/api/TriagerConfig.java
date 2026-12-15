package io.github.dannyboyil.culprit.api;

import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;
import io.github.dannyboyil.culprit.triage.FingerprintTriager;
import io.github.dannyboyil.culprit.triage.GeminiTriager;
import io.github.dannyboyil.culprit.triage.Triager;
import java.time.Duration;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication
class TriagerConfig {

  /** Spring AI's own client waits forever; here someone is waiting for the answer. */
  @Bean
  @ConditionalOnProperty(name = "spring.ai.model.chat", havingValue = "google-genai")
  Client geminiClient(
      @Value("${spring.ai.google.genai.api-key}") String apiKey,
      @Value("${culprit.model-timeout}") Duration timeout) {
    return Client.builder()
        .apiKey(apiKey)
        .httpOptions(
            HttpOptions.builder()
                .timeout((int) timeout.toMillis())
                // The SDK retries even after the timeout, waiting 1, 2, 4... seconds in between.
                .retryOptions(HttpRetryOptions.builder().attempts(3).build())
                .build())
        .build();
  }

  /** One Gemini call with the {@code gemini} profile; without it the free rules answer. */
  @Bean
  Triager triager(ObjectProvider<ChatModel> chatModel, @Value("${culprit.model}") String model) {
    ChatModel chat = chatModel.getIfAvailable();
    return chat == null ? new FingerprintTriager() : GeminiTriager.single(chat, model);
  }
}
