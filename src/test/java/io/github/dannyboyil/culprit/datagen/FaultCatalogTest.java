package io.github.dannyboyil.culprit.datagen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.dannyboyil.culprit.datagen.FaultCatalog.Fault;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class FaultCatalogTest {

  private final FaultCatalog catalog = FaultCatalog.load(Path.of("data/faults.json"));

  FaultCatalogTest() throws IOException {}

  /** If the subject app changes, the frozen scenarios no longer match it: this catches that. */
  @Test
  void everyEditStillAppliesToTheSubjectApp() {
    for (Fault fault : catalog.faults()) {
      for (var edit : fault.edits()) {
        assertThatCode(
                () -> FaultCatalog.apply(Files.readString(Path.of("subject", edit.file())), edit))
            .as(fault.id())
            .doesNotThrowAnyException();
      }
    }
  }

  @Test
  void heldOutFaultsAreNotUsedOnDev() {
    Set<String> dev = ids(FaultCatalog.DEV);
    Set<String> heldOut = ids(FaultCatalog.HELD_OUT);
    assertThat(dev).doesNotContainAnyElementsOf(heldOut);
    assertThat(heldOut).isNotEmpty();
  }

  @Test
  void codeFaultsSayWhereTheFixBelongs() {
    assertThat(catalog.faults())
        .filteredOn(f -> !f.isNoise() && !f.isEnvironment())
        .allSatisfy(f -> assertThat(f.files()).isNotEmpty());
  }

  @Test
  void anEditMustMatchExactlyOnce() {
    var edit = new FaultCatalog.Edit("x", "a", "b");
    assertThat(FaultCatalog.apply("xax", edit)).isEqualTo("xbx");
    assertThatThrownBy(() -> FaultCatalog.apply("aa", edit))
        .isInstanceOf(FaultCatalog.EditConflict.class);
    assertThatThrownBy(() -> FaultCatalog.apply("x", edit))
        .isInstanceOf(FaultCatalog.EditConflict.class);
  }

  private Set<String> ids(String split) {
    return catalog.split(split).stream().map(Fault::id).collect(Collectors.toSet());
  }
}
