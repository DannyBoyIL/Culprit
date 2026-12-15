package io.github.dannyboyil.culprit.triage;

import java.util.List;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;

/** The agent's two read-only tools over the sources of one build. */
final class SourceTools {

  static final int MAX_TEST_LINES = 300;
  static final int AROUND = 30;

  record TestSource(int failure) {}

  record CodeAround(String file, int line) {}

  private final Build build;
  private final List<ToolCallback> callbacks;

  SourceTools(Build build) {
    this.build = build;
    this.callbacks =
        List.of(
            FunctionToolCallback.builder("read_test_source", this::testSource)
                .description(
                    "The source of the test class of a failure, given the failure's number.")
                .inputType(TestSource.class)
                .build(),
            FunctionToolCallback.builder("read_code_around", this::codeAround)
                .description(
                    "The lines around a line of a source file, given its path from the project"
                        + " root, e.g. src/main/java/shop/Order.java.")
                .inputType(CodeAround.class)
                .build());
  }

  List<ToolCallback> callbacks() {
    return callbacks;
  }

  /** Runs a tool. A bad call gives the model an error to read, not an exception. */
  String call(String name, String arguments) {
    for (ToolCallback c : callbacks) {
      if (c.getToolDefinition().name().equals(name)) {
        try {
          return c.call(arguments);
        } catch (RuntimeException e) {
          return "Invalid arguments for " + name + ".";
        }
      }
    }
    return "No such tool: " + name;
  }

  String testSource(TestSource in) {
    if (in.failure() < 1 || in.failure() > build.failures().size()) {
      return "No failure number " + in.failure() + ".";
    }
    String path = TriagePrompt.testFile(build.failures().get(in.failure() - 1));
    return numbered(path, 1, MAX_TEST_LINES);
  }

  String codeAround(CodeAround in) {
    return numbered(in.file(), in.line() - AROUND, in.line() + AROUND);
  }

  private String numbered(String path, int from, int to) {
    var source = build.sources().read(path);
    if (source.isEmpty()) {
      return "No such file: " + path;
    }
    List<String> lines = source.get().lines().toList();
    StringBuilder out = new StringBuilder(path).append('\n');
    for (int i = Math.max(1, from); i <= Math.min(to, lines.size()); i++) {
      out.append(i).append(": ").append(lines.get(i - 1)).append('\n');
    }
    return out.toString();
  }
}
