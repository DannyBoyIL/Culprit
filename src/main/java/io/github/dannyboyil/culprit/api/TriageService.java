package io.github.dannyboyil.culprit.api;

import io.github.dannyboyil.culprit.report.JUnitReport;
import io.github.dannyboyil.culprit.report.TestFailure;
import io.github.dannyboyil.culprit.report.UnifiedDiff;
import io.github.dannyboyil.culprit.triage.Build;
import io.github.dannyboyil.culprit.triage.BuildTooLargeException;
import io.github.dannyboyil.culprit.triage.Sources;
import io.github.dannyboyil.culprit.triage.Triage;
import io.github.dannyboyil.culprit.triage.Triager;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.stereotype.Service;

/** Checks an uploaded build, triages it once, and stores the answer. */
@Service
@ConditionalOnWebApplication
public class TriageService {

  static final int MAX_FAILURES = 150;

  private static final Logger log = LoggerFactory.getLogger(TriageService.class);

  private final Triager triager;
  private final TriageStore store;
  private final DemoPolicy policy;

  TriageService(Triager triager, TriageStore store, DemoPolicy policy) {
    this.triager = triager;
    this.store = store;
    this.policy = policy;
  }

  /** Not transactional on purpose: no database connection is held while the model answers. */
  public UUID triage(List<String> reports, String patch, String visitor) {
    List<TestFailure> failures = new ArrayList<>();
    for (String report : reports) {
      try {
        failures.addAll(JUnitReport.failures(report));
      } catch (IllegalArgumentException e) {
        throw new BadInputException(e.getMessage());
      }
    }
    if (failures.isEmpty()) {
      throw new BadInputException("No failed or flaky tests in this report");
    }
    if (failures.size() > MAX_FAILURES) {
      throw new BadInputException(
          "The report has %d failures; the limit is %d".formatted(failures.size(), MAX_FAILURES));
    }
    // Postgres text cannot hold NUL, which a patch of a binary file may contain.
    UnifiedDiff diff = UnifiedDiff.parse(patch.replace("\0", ""));
    if (!patch.isBlank() && diff.files().isEmpty()) {
      throw new BadInputException("The diff is not a git diff; create it with: git show HEAD");
    }
    String hash = hash(reports, patch);
    return store
        .idFor(hash)
        .orElseGet(() -> {
          policy.spend(visitor);
          Build build = new Build(failures, diff, Sources.none());
          Triage triage = ask(build);
          var view = TriageView.of(null, null, triager.name(), build, triage);
          return store.save(hash, view, diff.text(), triage.usage());
        });
  }

  private Triage ask(Build build) {
    try {
      return triager.triage(build);
    } catch (BuildTooLargeException e) {
      throw new BadInputException(e.getMessage());
    } catch (RuntimeException e) {
      log.error("The triager failed", e);
      throw new TriagerDownException();
    }
  }

  private String hash(List<String> reports, String patch) {
    try {
      MessageDigest sha = MessageDigest.getInstance("SHA-256");
      List<String> parts = new ArrayList<>(reports.stream().sorted().toList());
      parts.add(patch);
      parts.add(triager.name());
      for (String part : parts) {
        byte[] bytes = part.getBytes(StandardCharsets.UTF_8);
        sha.update((bytes.length + ":").getBytes(StandardCharsets.UTF_8));
        sha.update(bytes);
      }
      return HexFormat.of().formatHex(sha.digest());
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  /** The upload cannot be triaged; the message is shown to the user. */
  static final class BadInputException extends RuntimeException {
    BadInputException(String message) {
      super(message);
    }
  }

  static final class TriagerDownException extends RuntimeException {}
}
