package io.github.dannyboyil.culprit.api;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.Request;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.FilePayload;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * The built page (web/dist) in a real browser, served by the real server. Uses the installed
 * Chrome, so Playwright downloads no browser.
 */
@Tag("browser")
class PageTest extends ServerTest {

  private static Playwright playwright;
  private static Browser browser;

  private BrowserContext context;
  private Page page;
  private final List<String> pageErrors = new ArrayList<>();

  @BeforeAll
  static void openBrowser() {
    assertTrue(Files.exists(Path.of("web/dist/index.html")), "Build the page first: pnpm build");
    playwright =
        Playwright.create(
            new Playwright.CreateOptions().setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1")));
    browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setChannel("chrome"));
  }

  @AfterAll
  static void closeBrowser() {
    if (playwright != null) {
      playwright.close();
    }
  }

  @BeforeEach
  void openPage() {
    context = browser.newContext();
    page = context.newPage();
    page.onPageError(pageErrors::add);
    // A file blocked by the Content-Security-Policy is reported here, not as a page error.
    page.onConsoleMessage(m -> {
      if (m.text().contains("Content Security Policy")) {
        pageErrors.add(m.text());
      }
    });
    page.navigate("http://localhost:" + port + "/");
  }

  @AfterEach
  void noScriptErrors() {
    context.close();
    assertEquals(List.of(), pageErrors);
  }

  private Locator button(String name) {
    return page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(name));
  }

  private Locator heading(String name) {
    return page.getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setName(name));
  }

  @Test
  void anExampleShowsItsCausesAndHasItsOwnAddress() {
    button("A real bug, a flaky test").click();

    assertThat(heading("6 failed tests, 3 causes")).isInViewport();
    Locator groups = page.getByRole(AriaRole.ARTICLE);
    assertThat(groups).hasCount(3);
    assertThat(groups.nth(0)).containsText("Product bug");
    assertThat(groups.nth(0)).containsText("src/main/java/shop/Inventory.java");
    assertThat(groups.nth(1)).containsText("Environment");
    assertThat(groups.nth(1)).not().containsText("Fix in");
    assertThat(groups.nth(2)).containsText("Flaky test");
    assertThat(page).hasURL(Pattern.compile("\\?example=dev-031$"));

    page.reload();
    assertThat(heading("6 failed tests, 3 causes")).isVisible();
    page.goBack();
    assertThat(groups).hasCount(0);
  }

  @Test
  void anUploadedBuildIsTriagedAndCanBeDrilledInto() {
    page.getByLabel("JUnit XML report")
        .setInputFiles(Path.of("data/scenarios/dev/dev-007/report.xml"));
    page.getByLabel("Diff of the commit")
        .setInputFiles(Path.of("data/scenarios/dev/dev-007/diff.patch"));
    page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Triage").setExact(true))
        .click();

    assertThat(heading("3 failed tests, 1 cause")).isVisible();
    assertThat(page.getByText("The due date is a day early.")).isVisible();
    page.getByText("What the commit changed there").click();
    assertThat(page.getByText("+ return placedOn.plusDays(termsDays - 1);")).isVisible();
    page.getByText("Failed tests", new Page.GetByTextOptions().setExact(true)).click();
    page.getByText(
            "DueDatesTest.dueDateAddsThePaymentTerms", new Page.GetByTextOptions().setExact(true))
        .click();
    assertThat(page.getByText("DueDatesTest.java:").last()).isVisible();
    assertThat(page).hasURL(Pattern.compile("\\?triage=[0-9a-f-]{36}$"));
  }

  @Test
  void aBadReportExplainsItself() {
    page.getByLabel("JUnit XML report")
        .setInputFiles(new FilePayload("report.xml", "text/xml", "<testsuite/>".getBytes()));
    page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Triage").setExact(true))
        .click();

    assertThat(page.getByRole(AriaRole.ALERT)).hasText("No failed or flaky tests in this report");
  }

  @Test
  void textFromABuildIsNeverRunAsMarkup() {
    String report =
        "<testsuite><testcase classname=\"a.B\" name=\"c\"><failure type=\"E\" message=\"m\">"
            + "&lt;img src=x onerror=\"document.title='hacked'\"&gt;</failure></testcase></testsuite>";
    page.getByLabel("JUnit XML report")
        .setInputFiles(new FilePayload("report.xml", "text/xml", report.getBytes()));
    page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Triage").setExact(true))
        .click();
    page.getByText("Failed tests", new Page.GetByTextOptions().setExact(true)).click();
    page.getByText("B.c").click();

    assertThat(page.getByText("<img src=x")).isVisible();
    assertThat(page).hasTitle("Culprit");
  }

  @Test
  void theDemoAsksForACodeAndSendsIt() {
    page.route(
        "**/api/demo",
        route ->
            route.fulfill(
                new Route.FulfillOptions()
                    .setContentType("application/json")
                    .setBody("{\"enabled\":true,\"requestAccessUrl\":\"mailto:me@example.com\"}")));
    page.reload();

    assertThat(page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Request one")))
        .hasAttribute("href", Pattern.compile("^mailto:me@example.com\\?subject="));
    page.getByLabel("JUnit XML report")
        .setInputFiles(Path.of("data/scenarios/dev/dev-007/report.xml"));
    page.getByLabel("Access code").fill("secret1");
    Request upload =
        page.waitForRequest(
            "**/api/triages",
            () ->
                page.getByRole(
                        AriaRole.BUTTON,
                        new Page.GetByRoleOptions().setName("Triage").setExact(true))
                    .click());

    assertEquals("secret1", upload.headers().get("x-access-code"));
    assertThat(heading("3 failed tests, 1 cause")).isVisible();
  }
}
