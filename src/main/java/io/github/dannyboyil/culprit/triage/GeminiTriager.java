package io.github.dannyboyil.culprit.triage;

import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage.ToolResponse;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;

/**
 * Triage by Gemini: in one call, or as an agent that may first read source code with a fixed budget
 * of tool calls. Both use the same prompt, schema and checks, so a difference in score comes from
 * the tools. The tool loop is written out here because the budget and the token count have to cover
 * the whole loop.
 */
public final class GeminiTriager implements Triager {

  public static final int MAX_TOOL_CALLS = 4;
  static final int MAX_OUTPUT_TOKENS = 8192;

  /** About 50,000 tokens, so one call costs at most about 7 cents. */
  static final int MAX_PROMPT_CHARS = 200_000;

  private final ChatModel chatModel;
  private final String model;
  private final boolean agent;

  private GeminiTriager(ChatModel chatModel, String model, boolean agent) {
    this.chatModel = chatModel;
    this.model = model;
    this.agent = agent;
  }

  public static GeminiTriager single(ChatModel chatModel, String model) {
    return new GeminiTriager(chatModel, model, false);
  }

  public static GeminiTriager agent(ChatModel chatModel, String model) {
    return new GeminiTriager(chatModel, model, true);
  }

  /** Changes when the prompts or the response schema do. */
  public static String promptVersion() {
    String all =
        TriagePrompt.load("triage.md") + TriagePrompt.load("agent.md") + AnswerReader.SCHEMA;
    return Integer.toHexString(all.hashCode());
  }

  @Override
  public String name() {
    return (agent ? "agent-" : "single-") + model;
  }

  @Override
  public Triage triage(Build build) {
    if (build.failures().isEmpty()) {
      return new Triage(List.of());
    }
    String system = TriagePrompt.load("triage.md");
    if (agent) {
      system += TriagePrompt.load("agent.md").replace("{max}", String.valueOf(MAX_TOOL_CALLS));
    }
    List<Message> messages = new ArrayList<>();
    messages.add(new SystemMessage(system));
    String user = TriagePrompt.user(build);
    if (user.length() > MAX_PROMPT_CHARS) {
      throw new BuildTooLargeException();
    }
    messages.add(new UserMessage(user));

    SourceTools tools = new SourceTools(build);
    Usage usage = Usage.NONE;
    int toolCalls = 0;
    while (true) {
      boolean mayCallTools = agent && toolCalls < MAX_TOOL_CALLS;
      ChatResponse response =
          chatModel.call(new Prompt(List.copyOf(messages), options(mayCallTools ? tools : null)));
      usage = usage.plus(usageOf(response));
      AssistantMessage reply =
          response.getResult() == null ? null : response.getResult().getOutput();
      if (!mayCallTools || reply == null || !reply.hasToolCalls()) {
        return answer(reply == null ? null : reply.getText(), build, usage);
      }
      messages.add(reply);
      List<ToolResponse> results = new ArrayList<>();
      for (AssistantMessage.ToolCall call : reply.getToolCalls()) {
        String result =
            toolCalls < MAX_TOOL_CALLS
                ? tools.call(call.name(), call.arguments())
                : "Tool budget spent.";
        if (toolCalls < MAX_TOOL_CALLS) {
          toolCalls++;
          usage = usage.plus(new Usage(0, 1, 0, 0, 0));
        }
        results.add(new ToolResponse(call.id(), call.name(), result));
      }
      messages.add(ToolResponseMessage.builder().responses(results).build());
    }
  }

  private static Triage answer(String text, Build build, Usage usage) {
    return AnswerReader.read(text, build)
        .map(groups -> new Triage(groups, usage))
        .orElseGet(() ->
            new Triage(
                new FingerprintTriager().triage(build).groups(),
                usage.plus(new Usage(0, 0, 0, 0, 1))));
  }

  private GoogleGenAiChatOptions options(SourceTools tools) {
    var options =
        GoogleGenAiChatOptions.builder()
            .model(model)
            .temperature(0.0)
            .maxOutputTokens(MAX_OUTPUT_TOKENS)
            .responseMimeType("application/json")
            .responseSchema(AnswerReader.SCHEMA);
    if (tools != null) {
      options.toolCallbacks(tools.callbacks());
    }
    return options.build();
  }

  private static Usage usageOf(ChatResponse response) {
    var u = response.getMetadata().getUsage();
    long in = u.getPromptTokens();
    return new Usage(1, 0, in, Math.max(0, u.getTotalTokens() - in), 0);
  }
}
