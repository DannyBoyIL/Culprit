package io.github.dannyboyil.culprit.api;

import io.github.dannyboyil.culprit.triage.FingerprintTriager;
import io.github.dannyboyil.culprit.triage.GeminiTriager;
import io.github.dannyboyil.culprit.triage.Triager;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnWebApplication
class TriagerConfig {

  /** One Gemini call with the {@code gemini} profile; without it the free rules answer. */
  @Bean
  Triager triager(ObjectProvider<ChatModel> chatModel, @Value("${culprit.model}") String model) {
    ChatModel chat = chatModel.getIfAvailable();
    return chat == null ? new FingerprintTriager() : GeminiTriager.single(chat, model);
  }
}
