package io.github.dannyboyil.culprit.check;

import com.google.genai.Client;
import com.google.genai.types.ListModelsConfig;
import com.google.genai.types.Model;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Phase 0 check that the Spring AI Google GenAI module is good enough for Culprit: a typed answer
 * (structured output) from one small call. Without GEMINI_MODEL it only lists the models the key
 * can use, which is free.
 */
@Component
@Profile("check")
class GeminiConnectionCheck implements CommandLineRunner {

  /** The shape the triage step will need later: a category and a reason. */
  record Verdict(Category category, String reason) {}

  enum Category {
    PRODUCT_BUG,
    TEST_BUG,
    ENVIRONMENT,
    FLAKY
  }

  static final String FAILURE =
      """
      Test: OrderServiceTest.totalIncludesTax
      org.opentest4j.AssertionFailedError: expected: <118.00> but was: <100.00>
        at OrderServiceTest.totalIncludesTax(OrderServiceTest.java:42)
      Diff of the commit under test:
      --- a/src/main/java/shop/OrderService.java
      +++ b/src/main/java/shop/OrderService.java
      -    return subtotal.add(subtotal.multiply(taxRate));
      +    return subtotal;
      """;

  private final ChatModel chatModel;
  private final Client client;
  private final String model;

  // A missing GEMINI_API_KEY already stops startup: Spring AI refuses to build the client.
  GeminiConnectionCheck(
      ChatModel chatModel,
      Client client,
      @Value("${spring.ai.google.genai.chat.options.model}") String model) {
    this.chatModel = chatModel;
    this.client = client;
    this.model = model;
  }

  @Override
  public void run(String... args) {
    if (model.isBlank()) {
      listModels();
      System.out.println("\nSet GEMINI_MODEL in .env to one of these and run again.");
      return;
    }
    var response =
        ChatClient.create(chatModel)
            .prompt()
            .system(
                "You triage failing automated tests. Classify the failure and give a one-line"
                    + " reason.")
            .user(FAILURE)
            .call()
            .responseEntity(Verdict.class);
    var verdict = response.entity();
    var usage = response.response().getMetadata().getUsage();
    System.out.printf(
        "%nmodel: %s%ncategory: %s%nreason: %s%ntokens: %d in, %d out%n",
        response.response().getMetadata().getModel(),
        verdict.category(),
        verdict.reason(),
        usage.getPromptTokens(),
        usage.getCompletionTokens());
  }

  private void listModels() {
    System.out.println("Models this key can call (generateContent):");
    for (Model m : client.models.list(ListModelsConfig.builder().build())) {
      boolean generates =
          m.supportedActions().map(a -> a.contains("generateContent")).orElse(false);
      if (generates && m.name().orElse("").contains("gemini")) {
        System.out.println("  " + m.name().orElse("").replace("models/", ""));
      }
    }
  }
}
