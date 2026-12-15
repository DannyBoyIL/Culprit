package io.github.dannyboyil.culprit.api;

import io.github.dannyboyil.culprit.api.DemoProperties.AccessCode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;

/**
 * What a visitor of the public demo may do. The examples are recorded, so they are open to anyone.
 * An upload asks Gemini, so it needs a personal access code and stays under a daily cap, per code
 * and in total: a public link must never be an open API bill. Counts live in memory, so a restart
 * starts a fresh day.
 */
class DemoPolicy {

  private static final Logger log = LoggerFactory.getLogger(DemoPolicy.class);

  private final DemoProperties rules;
  private final List<AccessCode> codes;
  private final Clock clock;

  private final Map<String, Integer> uploadsThisMinute = new HashMap<>();
  private final Map<String, Integer> callsToday = new HashMap<>();
  private long minute;
  private LocalDate day = LocalDate.EPOCH;

  DemoPolicy(DemoProperties rules, Clock clock) {
    this.rules = rules;
    this.codes = rules.codes();
    this.clock = clock;
  }

  /** The name behind the code. Refuses an unknown code, or too many tries from one address. */
  synchronized String admit(String code, String address) {
    if (!rules.enabled()) {
      return "local";
    }
    long now = clock.instant().getEpochSecond() / 60;
    if (now != minute) {
      minute = now;
      uploadsThisMinute.clear();
    }
    if (uploadsThisMinute.merge(address, 1, Integer::sum) > rules.uploadsPerMinute()) {
      throw new Refused(
          HttpStatus.TOO_MANY_REQUESTS, "Too many uploads in a minute. Wait and try again.");
    }
    if (code == null || code.isBlank()) {
      throw new Refused(
          HttpStatus.FORBIDDEN,
          "Your own builds go to Gemini live, which needs an access code. Try the examples"
              + " instead.");
    }
    return codes.stream()
        .filter(c -> same(c.code(), code.strip()))
        .findFirst()
        .map(AccessCode::name)
        .orElseThrow(() -> new Refused(HttpStatus.FORBIDDEN, "That access code isn't valid."));
  }

  /** Counts one model call against today's caps, or refuses it. */
  synchronized void spend(String name) {
    if (!rules.enabled()) {
      return;
    }
    LocalDate today = LocalDate.ofInstant(clock.instant(), clock.getZone());
    if (!today.equals(day)) {
      day = today;
      callsToday.clear();
    }
    int total = callsToday.values().stream().mapToInt(Integer::intValue).sum();
    if (total >= rules.dailyCap() || callsToday.getOrDefault(name, 0) >= rules.perCodeDailyCap()) {
      throw new Refused(
          HttpStatus.TOO_MANY_REQUESTS,
          "Today's live triages are used up. Try the examples, or come back tomorrow.");
    }
    callsToday.merge(name, 1, Integer::sum);
    log.info("live-triage by {}", name);
  }

  /** Constant-time, so response times say nothing about a code. */
  private static boolean same(String a, String b) {
    return MessageDigest.isEqual(
        a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
  }

  /** The message is shown to the visitor. */
  static final class Refused extends RuntimeException {
    private final HttpStatus status;

    Refused(HttpStatus status, String message) {
      super(message);
      this.status = status;
    }

    HttpStatus status() {
      return status;
    }
  }
}
