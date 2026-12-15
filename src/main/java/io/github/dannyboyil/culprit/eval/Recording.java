package io.github.dannyboyil.culprit.eval;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * The model's raw replies, by a hash of everything that was sent. Replaying them runs all of
 * Culprit's own code for free, and a request that changed in any way has no reply to find. Covers
 * single calls only: tool calls are not kept.
 */
final class Recording {

  record Reply(String text, int inputTokens, int outputTokens, int totalTokens) {}

  /** The request was never sent to the model in this form. */
  static final class NotRecorded extends RuntimeException {
    NotRecorded() {
      super(
          "The prompt, the model or its settings changed since the recording. Run the live gate"
              + " with --accept to record it again.");
    }
  }

  private static final JsonMapper JSON =
      JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

  private final Path file;
  private final Map<String, Reply> replies;

  Recording(Path file) {
    this.file = file;
    this.replies =
        Files.exists(file)
            ? JSON.readValue(file.toFile(), new TypeReference<TreeMap<String, Reply>>() {})
            : new TreeMap<>();
  }

  /** Answers from the recording alone. */
  ChatModel replayed() {
    return prompt -> {
      Reply reply = replies.get(key(prompt));
      if (reply == null) {
        throw new NotRecorded();
      }
      return response(reply);
    };
  }

  /** Answers from the recording when it can, else asks the model and saves the reply at once. */
  ChatModel recorded(ChatModel model) {
    return prompt -> {
      Reply reply = replies.get(key(prompt));
      if (reply == null) {
        ChatResponse response = model.call(prompt);
        var usage = response.getMetadata().getUsage();
        String text =
            response.getResult() == null ? null : response.getResult().getOutput().getText();
        reply =
            new Reply(
                text == null ? "" : text,
                usage.getPromptTokens(),
                usage.getCompletionTokens(),
                usage.getTotalTokens());
        replies.put(key(prompt), reply);
        save();
      }
      return response(reply);
    };
  }

  private void save() {
    try {
      Files.createDirectories(file.toAbsolutePath().getParent());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    JSON.writeValue(file.toFile(), replies);
  }

  private static ChatResponse response(Reply r) {
    return new ChatResponse(
        List.of(new Generation(new AssistantMessage(r.text()))),
        ChatResponseMetadata.builder()
            .usage(new DefaultUsage(r.inputTokens(), r.outputTokens(), r.totalTokens()))
            .build());
  }

  static String key(Prompt prompt) {
    var o = (GoogleGenAiChatOptions) prompt.getOptions();
    StringBuilder all =
        new StringBuilder()
            .append(o.getModel())
            .append('|')
            .append(o.getTemperature())
            .append('|')
            .append(o.getMaxOutputTokens())
            .append('|')
            .append(o.getThinkingLevel())
            .append('|')
            .append(o.getThinkingBudget())
            .append('|')
            .append(o.getResponseMimeType())
            .append('|')
            .append(o.getResponseSchema());
    for (Message m : prompt.getInstructions()) {
      all.append("\n#").append(m.getMessageType()).append('\n').append(m.getText());
    }
    try {
      byte[] hash =
          MessageDigest.getInstance("SHA-256")
              .digest(all.toString().getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(hash);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
