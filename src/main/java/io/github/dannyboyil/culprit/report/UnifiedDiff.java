package io.github.dannyboyil.culprit.report;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A {@code git show}-style patch: the commit message, then a unified diff.
 *
 * @param message everything before the first {@code diff --git} line
 * @param text the whole patch as given
 */
public record UnifiedDiff(String message, List<FileChange> files, String text) {

  /**
   * One changed file.
   *
   * @param changedLines line numbers in the new file that were added, or next to which lines were
   *     removed
   */
  public record FileChange(String path, Set<Integer> changedLines) {

    public boolean isTest() {
      return path.startsWith("src/test/") || path.contains("/src/test/");
    }

    /** Whether this is the file a frame's {@code sourcePath} points to, under any source root. */
    public boolean holds(String sourcePath) {
      return path.equals(sourcePath) || path.endsWith("/" + sourcePath);
    }
  }

  private static final Pattern HUNK = Pattern.compile("^@@ -\\d+(?:,\\d+)? \\+(\\d+)(?:,\\d+)? @@");

  public static UnifiedDiff parse(String patch) {
    List<String> lines = patch.lines().toList();
    int start = 0;
    while (start < lines.size() && !lines.get(start).startsWith("diff --git ")) {
      start++;
    }
    String message = String.join("\n", lines.subList(0, start)).strip();
    List<FileChange> files = new ArrayList<>();
    String path = null;
    Set<Integer> changed = null;
    int newLine = 0;
    for (String line : lines.subList(start, lines.size())) {
      if (line.startsWith("diff --git ")) {
        if (path != null) {
          files.add(new FileChange(path, changed));
        }
        path = line.substring(line.lastIndexOf(" b/") + 3);
        changed = new TreeSet<>();
      } else if (line.startsWith("+++ ") || line.startsWith("--- ")) {
        if (line.startsWith("+++ b/")) {
          path = line.substring(6);
        }
      } else if (line.startsWith("@@")) {
        Matcher m = HUNK.matcher(line);
        newLine = m.find() ? Integer.parseInt(m.group(1)) : 0;
      } else if (changed != null && line.startsWith("+")) {
        changed.add(newLine++);
      } else if (changed != null && line.startsWith("-")) {
        changed.add(newLine);
      } else if (changed != null && line.startsWith(" ")) {
        newLine++;
      }
    }
    if (path != null) {
      files.add(new FileChange(path, changed));
    }
    return new UnifiedDiff(message, List.copyOf(files), patch);
  }

  public static UnifiedDiff empty() {
    return new UnifiedDiff("", List.of(), "");
  }

  /** The part of the patch about one changed file, from its first hunk on. */
  public Optional<String> section(String path) {
    for (String part : text.split("(?m)^(?=diff --git )")) {
      int hunks = part.indexOf("\n@@");
      if (hunks >= 0 && part.substring(0, hunks).stripTrailing().endsWith("\n+++ b/" + path)) {
        return Optional.of(part.substring(hunks + 1).stripTrailing());
      }
    }
    return Optional.empty();
  }

  public Optional<FileChange> fileFor(String sourcePath) {
    return files.stream().filter(f -> f.holds(sourcePath)).findFirst();
  }
}
