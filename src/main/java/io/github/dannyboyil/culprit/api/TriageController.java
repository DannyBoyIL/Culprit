package io.github.dannyboyil.culprit.api;

import jakarta.servlet.http.HttpServletRequest;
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
import org.springframework.web.bind.annotation.RequestHeader;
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
  private final DemoPolicy policy;
  private final DemoProperties demo;

  TriageController(
      TriageService service,
      TriageStore store,
      Examples examples,
      DemoPolicy policy,
      DemoProperties demo) {
    this.service = service;
    this.store = store;
    this.examples = examples;
    this.policy = policy;
    this.demo = demo;
  }

  /** Surefire writes one XML file per test class, so {@code report} may repeat. */
  @PostMapping("/triages")
  ResponseEntity<TriageView> create(
      @RequestParam("report") List<MultipartFile> reports,
      @RequestParam(value = "diff", required = false) MultipartFile diff,
      @RequestHeader(value = "X-Access-Code", required = false) String code,
      HttpServletRequest request)
      throws IOException {
    String visitor = policy.admit(code, request.getRemoteAddr());
    List<String> xml = new ArrayList<>();
    for (MultipartFile report : reports) {
      xml.add(text(report));
    }
    UUID id = service.triage(xml, diff == null ? "" : text(diff), visitor);
    return ResponseEntity.created(URI.create("/api/triages/" + id))
        .body(store.find(id).orElseThrow());
  }

  @GetMapping("/triages/{id}")
  ResponseEntity<TriageView> get(@PathVariable UUID id) {
    return ResponseEntity.of(store.find(id));
  }

  /** What the page has to know about the demo's rules. */
  record DemoView(boolean enabled, String requestAccessUrl) {}

  @GetMapping("/demo")
  DemoView demo() {
    return new DemoView(demo.enabled(), demo.requestAccessUrl());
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
