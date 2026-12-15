package io.github.dannyboyil.culprit.api;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import io.restassured.response.ValidatableResponse;
import org.junit.jupiter.api.Test;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

/** The server with the public demo's rules on, behind a proxy. */
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
@TestPropertySource(
    properties = {
      "culprit.demo.enabled=true",
      "culprit.demo.access-codes=dana:secret1",
      "culprit.demo.per-code-daily-cap=1",
      "culprit.demo.uploads-per-minute=3",
      "culprit.demo.request-access-url=mailto:me@example.com",
      "server.forward-headers-strategy=native"
    })
class DemoApiTest extends ServerTest {

  private ValidatableResponse upload(String test, String code, String address) {
    String report =
        "<testsuite><testcase classname=\"shop.ATest\" name=\"%s\">".formatted(test)
            + "<failure type=\"E\" message=\"m\">trace</failure></testcase></testsuite>";
    var request = given().port(port).multiPart("report", "r.xml", report.getBytes());
    request.header("X-Forwarded-For", address);
    if (code != null) {
      request.header("X-Access-Code", code);
    }
    return request.post("/api/triages").then();
  }

  @Test
  void theExamplesAreOpenAndAnUploadNeedsACode() {
    given().port(port).get("/api/examples").then().statusCode(200).body("", hasSize(4));
    given()
        .port(port)
        .get("/api/demo")
        .then()
        .body("enabled", equalTo(true))
        .body("requestAccessUrl", equalTo("mailto:me@example.com"));

    upload("a", null, "203.0.113.1").statusCode(403).body("detail", containsString("access code"));
    upload("a", "wrong", "203.0.113.1").statusCode(403).body("detail", containsString("valid"));
    verify(triager, never()).triage(any());

    upload("a", "secret1", "203.0.113.1").statusCode(201);
  }

  @Test
  void onlyAModelCallCountsAgainstTheCap() {
    upload("a", "secret1", "203.0.113.1").statusCode(201);
    upload("a", "secret1", "203.0.113.1").statusCode(201);
    upload("b", "secret1", "203.0.113.1").statusCode(429).body("detail", containsString("used up"));
    verify(triager, times(1)).triage(any());
  }

  @Test
  void triesAreCountedPerVisitorNotPerProxyAndTheHeaderCannotBeForged() {
    for (int i = 0; i < 3; i++) {
      // The proxy appends the address it saw; whatever came before it is the visitor's claim.
      upload("a", "guess", "198.51.100." + i + ", 203.0.113.1").statusCode(403);
    }
    upload("a", "guess", "198.51.100.9, 203.0.113.1").statusCode(429);
    upload("a", "guess", "203.0.113.2").statusCode(403);
  }
}
