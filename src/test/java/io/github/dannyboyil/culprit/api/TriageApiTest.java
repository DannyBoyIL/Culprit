package io.github.dannyboyil.culprit.api;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import io.restassured.builder.RequestSpecBuilder;
import io.restassured.response.ValidatableResponse;
import io.restassured.specification.RequestSpecification;
import java.io.File;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TriageApiTest extends ServerTest {

  private static final File REPORT = new File("data/scenarios/dev/dev-007/report.xml");
  private static final File DIFF = new File("data/scenarios/dev/dev-007/diff.patch");

  private RequestSpecification api;

  @BeforeEach
  void pointAtTheServer() {
    api = new RequestSpecBuilder().setPort(port).setBasePath("/api").build();
  }

  private ValidatableResponse upload(String report, String diff) {
    var request = given(api).multiPart("report", "report.xml", report.getBytes());
    if (diff != null) {
      request.multiPart("diff", "commit.patch", diff.getBytes());
    }
    return request.post("/triages").then();
  }

  private static String failing(int tests) {
    var xml = new StringBuilder("<testsuite>");
    for (int i = 0; i < tests; i++) {
      xml.append("<testcase classname=\"shop.ATest\" name=\"t").append(i).append("\">");
      xml.append("<failure type=\"E\" message=\"m\">trace</failure></testcase>");
    }
    return xml.append("</testsuite>").toString();
  }

  @Test
  void anUploadIsTriagedAndCanBeReadBackFromItsLocation() {
    var created =
        given(api).multiPart("report", REPORT).multiPart("diff", DIFF).post("/triages").then();

    created
        .statusCode(201)
        .body("triagedBy", equalTo("single-test-model"))
        .body("usedFallback", equalTo(false))
        .body("commitMessage", startsWith("Changes in this build"))
        .body("failedTests", equalTo(3))
        .body("createdAt", notNullValue())
        .body("groups", hasSize(1))
        .body("groups[0].category", equalTo("PRODUCT_BUG"))
        .body("groups[0].suspectFile", equalTo(SUSPECT))
        .body("groups[0].suspectDiff", startsWith("@@"))
        .body(
            "groups[0].suspectDiff", containsString("+    return placedOn.plusDays(termsDays - 1)"))
        .body("groups[0].suspectDiff", not(containsString("Inventory")))
        .body("groups[0].failures", hasSize(3))
        .body("groups[0].failures.trace", everyItem(containsString("DueDatesTest.java")));

    String location = created.extract().header("Location");
    String again = given().port(port).get(location).then().statusCode(200).extract().asString();
    assertThat(again).isEqualTo(created.extract().asString());
  }

  @Test
  void theSameBuildIsPaidForOnce() {
    String first = upload(failing(1), null).statusCode(201).extract().path("id");
    String second = upload(failing(1), null).statusCode(201).extract().path("id");
    upload(failing(2), null).statusCode(201);

    assertThat(second).isEqualTo(first);
    verify(triager, times(2)).triage(any());
  }

  @Test
  void aReportPerTestClassIsOneBuild() {
    given(api)
        .multiPart("report", "TEST-a.xml", failing(2).getBytes())
        .multiPart("report", "TEST-b.xml", failing(1).replace("ATest", "BTest").getBytes())
        .post("/triages")
        .then()
        .statusCode(201)
        .body("failedTests", equalTo(3));
  }

  @Test
  void anUploadThatCannotBeTriagedIsRefusedBeforeTheModelIsAsked() {
    upload("not xml", null).statusCode(422).body("detail", containsString("JUnit XML"));
    upload("<!DOCTYPE a [<!ENTITY x SYSTEM \"file:///etc/passwd\">]><a>&x;</a>", null)
        .statusCode(422)
        .body("detail", not(containsString("root:")));
    upload("<testsuite/>", null).statusCode(422).body("detail", containsString("No failed"));
    upload(failing(151), null).statusCode(422).body("detail", containsString("limit is 150"));
    upload(failing(1), "hello").statusCode(422).body("detail", containsString("git show"));
    given(api).multiPart("diff", DIFF).post("/triages").then().statusCode(400);

    verify(triager, never()).triage(any());
  }

  @Test
  void anUploadAboveTheLimitIsRefused() {
    upload(" ".repeat(6 * 1024 * 1024), null)
        .statusCode(413)
        .body("detail", containsString("5 MB"));
  }

  @Test
  void whenTheModelIsDownTheReasonStaysInTheLogAndNothingIsStored() {
    doThrow(new IllegalStateException("key AIza-secret")).when(triager).triage(any());

    upload(failing(1), null)
        .statusCode(502)
        .body("detail", containsString("Try again"))
        .body("detail", not(containsString("secret")));
    assertThat(db.sql("select count(*) from triage").query(Long.class).single()).isZero();
  }

  @Test
  void aNulInThePatchCanStillBeStored() {
    upload(failing(1), "m\n\ndiff --git a/x b/x\n--- a/x\n+++ b/x\n@@ -1 +1 @@\n-a\0\n+b\n")
        .statusCode(201);
  }

  @Test
  void unknownIdsAreNotFound() {
    given(api).get("/triages/" + UUID.randomUUID()).then().statusCode(404);
    given(api).get("/triages/not-a-uuid").then().statusCode(400);
    given(api).get("/examples/dev-001").then().statusCode(404);
  }

  @Test
  void examplesAreListed() {
    given(api)
        .get("/examples")
        .then()
        .statusCode(200)
        .body("id", contains("dev-014", "dev-031", "dev-020", "dev-037"))
        .body("[0].failedTests", equalTo(13))
        .body("[0].causes", equalTo(2));
  }

  @ParameterizedTest
  @ValueSource(strings = {"dev-014", "dev-031", "dev-020", "dev-037"})
  void anExampleShowsTheRecordedAnswerWithoutAskingTheModel(String id) {
    given(api)
        .get("/examples/" + id)
        .then()
        .statusCode(200)
        .body("id", equalTo(id))
        .body("createdAt", nullValue())
        .body("triagedBy", equalTo("single-gemini-3.8-flash"))
        .body("groups.explanation", everyItem(notNullValue()));

    verify(triager, never()).triage(any());
  }

  @Test
  void responsesCarryTheSecurityHeaders() {
    given(api)
        .get("/examples")
        .then()
        .header("Content-Security-Policy", containsString("default-src 'none'"))
        .header("X-Content-Type-Options", equalTo("nosniff"))
        .header("Referrer-Policy", equalTo("no-referrer"));
    given(api).get("/demo").then().body("enabled", equalTo(false));
  }
}
