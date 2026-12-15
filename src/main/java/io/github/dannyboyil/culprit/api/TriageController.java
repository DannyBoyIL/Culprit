package io.github.dannyboyil.culprit.api;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@ConditionalOnWebApplication
@RequestMapping("/api")
class TriageController {

  private final TriageService service;
  private final TriageStore store;
  private final Examples examples;

  TriageController(TriageService service, TriageStore store, Examples examples) {
    this.service = service;
    this.store = store;
    this.examples = examples;
  }

  /** Surefire writes one XML file per test class, so {@code report} may repeat. */
  @PostMapping("/triages")
  ResponseEntity<TriageView> create(
      @RequestParam("report") List<MultipartFile> reports,
      @RequestParam(value = "diff", required = false) MultipartFile diff)
      throws IOException {
    List<String> xml = new ArrayList<>();
    for (MultipartFile report : reports) {
      xml.add(text(report));
    }
    UUID id = service.triage(xml, diff == null ? "" : text(diff));
    return ResponseEntity.created(URI.create("/api/triages/" + id))
        .body(store.find(id).orElseThrow());
  }

  @GetMapping("/triages/{id}")
  ResponseEntity<TriageView> get(@PathVariable UUID id) {
    return ResponseEntity.of(store.find(id));
  }

  @GetMapping("/examples")
  List<Examples.Example> examples() {
    return examples.list();
  }

  @GetMapping("/examples/{id}")
  ResponseEntity<TriageView> example(@PathVariable String id) {
    return ResponseEntity.of(examples.find(id));
  }

  private static String text(MultipartFile file) throws IOException {
    return new String(file.getBytes(), StandardCharsets.UTF_8);
  }
}
