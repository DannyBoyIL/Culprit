package io.github.dannyboyil.culprit.report;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class UnifiedDiffTest {

  @Test
  void readsTheMessageAndTheChangedLines() throws Exception {
    var diff =
        UnifiedDiff.parse(Files.readString(Path.of("data/scenarios/dev/dev-007/diff.patch")));

    assertThat(diff.message()).startsWith("Changes in this build").contains("due-date");
    assertThat(diff.files())
        .extracting(UnifiedDiff.FileChange::path)
        .containsExactly("src/main/java/shop/DueDates.java", "src/main/java/shop/Inventory.java");
    assertThat(diff.files().get(0).changedLines()).containsExactly(20);
    assertThat(diff.files().get(1).changedLines()).containsExactly(11);
  }

  @Test
  void findsTheFileOfAFrame() {
    var diff =
        UnifiedDiff.parse(
            """
            diff --git a/src/test/java/shop/FooTest.java b/src/test/java/shop/FooTest.java
            --- a/src/test/java/shop/FooTest.java
            +++ b/src/test/java/shop/FooTest.java
            @@ -1,2 +1,2 @@
             a
            -b
            +c
            """);

    var file = diff.fileFor("shop/FooTest.java").orElseThrow();
    assertThat(file.isTest()).isTrue();
    assertThat(file.changedLines()).containsExactly(2);
    assertThat(diff.fileFor("shop/Foo.java")).isEmpty();
  }
}
