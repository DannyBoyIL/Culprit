package io.github.dannyboyil.culprit.datagen;

import java.nio.file.Path;
import java.util.List;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * {@code ./mvnw spring-boot:run -Dspring-boot.run.profiles=datagen}: regenerates data/ from
 * subject/ and data/faults.json. Needs Docker; takes about 15 minutes.
 */
@Component
@Profile("datagen")
class DatagenRunner implements CommandLineRunner {

  @Override
  public void run(String... args) throws Exception {
    Path data = Path.of("data");
    var catalog = FaultCatalog.load(data.resolve("faults.json"));
    var workspace =
        new Workspace(
            Path.of("subject").toAbsolutePath(), Path.of("target/datagen/shop").toAbsolutePath());
    new Generator(catalog, workspace, data, System.out::println)
        .generate(List.of(FaultCatalog.DEV, FaultCatalog.HELD_OUT));
  }
}
