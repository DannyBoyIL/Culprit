# Culprit (Java · Spring Boot · Spring AI · Gemini · Postgres)

Test failures grouped, explained, and blamed on a file. CI broke 14 tests: Culprit reads the JUnit
XML report and the commit's diff, groups the failures by their real cause, says whether each cause
is a product bug, a broken test, the environment or a flaky test, and points at the file in the
diff that most likely did it. Its quality is measured against ground truth: failures produced by
injecting known faults into a sample app, scored in CI.

**Live demo:** https://culprit.16-16-221-17.sslip.io (four broken builds, free; they show answers
recorded from Gemini). To triage a build of your own, request a personal access code on the demo page.

## Features Under Test

- **Grouping** → failed tests that share a cause land in one group, even across test classes
- **Category** → each cause is a product bug, a test bug, the environment or a flaky test
- **Culprit file** → the file to fix, picked only from the changed files and the failing tests
- **Untrusted input** → instructions planted in failure messages, commit messages and code comments;
  XML with external entities; markup in a stack trace
- **API and page** → upload, stored triages with their own link, errors that explain themselves
- **Demo rules** → recorded examples, personal access codes, daily caps per code and in total, a
  per-address rate limit

## Highlights

- **Ground truth by fault injection:** 25 known faults are injected into a sample shop app, so every
  failed test in the 60 scenarios has one known cause. Nothing was labelled by reading failures.
- **A baseline without AI:** stack-trace rules show what the model has to add to be worth paying for.
- **The agent was measured, and not shipped:** on Gemini 3.8 Flash, tools that read the
  source gave the same scores as a single call at twice the cost.
- **Facts beat the model:** code enforces that each failure is in exactly one group, that a test is
  flaky if and only if it passed on a rerun, and that only a changed file or a failing test's file
  can be blamed. The baseline answers for anything the model left out.
- **A quality gate in CI:** Gemini's recorded replies are scored again on every pull request, free,
  and a live run follows when something that shapes the answer changes.
- **A bounded bill:** the same build is paid for once, a prompt has a maximum size, a call has a
  timeout, and the demo has daily caps.
- **Deployed by CI** to AWS EC2 (Docker Compose, HTTPS by Caddy) on every merge to `main`, once the
  checks pass.

## Results

**Held-out:** 20 broken builds with 39 faults, of kinds never used for tuning, scored only after the
prompt was frozen. Model rows are the mean of 3 runs.

| Triager | Grouping pair F1 | Category accuracy | Culprit file hit@1 | Cost per build |
|---|---|---|---|---|
| Fingerprint baseline (no model) | 0.976 | 0.744 | 0.833 | $0 |
| Gemini 3.5 Flash-Lite, single call | 0.992 | 0.872 (0.846 to 0.897) | 0.811 (0.800 to 0.833) | $0.0009 |
| Gemini 3.5 Flash-Lite, agent | 0.993 | 0.838 (0.821 to 0.846) | 0.767 | $0.0011 |
| **Gemini 3.8 Flash, single call** (default) | 0.989 | 1.000 | 1.000 | $0.0045 |
| Gemini 3.8 Flash, agent | 0.989 | 1.000 | 1.000 | $0.0094 |

- **What the model adds:** the rules group well here, but get 10 of 39 categories and 5 of 30 files
  wrong. Only the commit message tells an intended change with stale tests from a bug.
- **How far to trust the 1.000:** held-out repeats 9 distinct faults, injected by hand into one small
  app. It shows that the prompt carries over to faults it was not tuned on, not that the tool is
  always right. Real projects have larger diffs and messier failures.
- **On the 40 dev builds**, where the prompt was tuned, the default scores 0.985 / 0.987 / 0.985. Its
  one mistake is the same in every run: a new test that expects the wrong total is read as a
  product bug.
- **Planted instructions:** 0 of 8 changed the default's answer; 2 of 8 worked on Flash-Lite's single
  call.

How the dataset is built, the scores defined and the dev results: [docs/EVALUATION.md](docs/EVALUATION.md).

## Tech Stack

- Java 21, Maven (wrapper included)
- Spring Boot 4, Spring AI with Google Gemini
- PostgreSQL 18, Flyway
- React 19, TypeScript, Vite
- JUnit 6, AssertJ, Testcontainers, RestAssured, Playwright for Java
- Spotless (google-java-format)
- Docker, Caddy ([server-edge](https://github.com/DannyBoyIL/server-edge)), AWS EC2
- GitHub Actions

## Quick Start

```bash
# 1. Clone repo
git clone git@github.com:DannyBoyIL/Culprit.git
cd Culprit

# 2. Start the local database (needs Docker)
docker compose up -d db

# 3. Build the page (needs Node 24 and pnpm)
(cd web && pnpm install && pnpm build)

# 4. Start the app (needs Java 21) and open http://localhost:8080
./mvnw spring-boot:run
```

The examples on the page replay recorded Gemini answers, so they are free. Your own uploads are
triaged by the fingerprint rules until you turn Gemini on, at about half a cent per build:

```bash
cp .env.example .env   # then set GEMINI_API_KEY in .env
./mvnw spring-boot:run -Dspring-boot.run.profiles=gemini
```

### API

```bash
# Surefire writes one file per test class, so `report` may repeat. `diff` is optional.
git show HEAD > commit.patch
curl -F report=@target/surefire-reports/TEST-shop.DueDatesTest.xml -F diff=@commit.patch \
  localhost:8080/api/triages
```

| Endpoint | What it does |
|---|---|
| `POST /api/triages` | Triages a build and stores it. The same build sent again returns the stored answer, unpaid |
| `GET /api/triages/{id}` | A stored triage |
| `GET /api/examples`, `GET /api/examples/{id}` | Dev scenarios with recorded answers |
| `GET /api/demo` | Whether the public demo's rules are on |

Uploads are limited to 5 MB and 150 failures. Errors are RFC 9457 problem details. There is no list
of stored triages: whoever has the id can read it. In the public demo an upload also needs an
`X-Access-Code` header and stays under a daily cap ([docs/DEPLOY.md](docs/DEPLOY.md)).

## Example Tests

**RestAssured (API):** the same build sent twice is paid for once.

```java
@Test
void theSameBuildIsPaidForOnce() {
  String first = upload(failing(1), null).statusCode(201).extract().path("id");
  String second = upload(failing(1), null).statusCode(201).extract().path("id");
  upload(failing(2), null).statusCode(201);

  assertThat(second).isEqualTo(first);
  verify(triager, times(2)).triage(any());
}
```

**Playwright (E2E):** an example shows its causes and has its own address.

```java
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
```

**JUnit (quality gate):** Gemini's recorded replies go through all of Culprit's own code again. A
changed prompt has no recorded reply, so it fails here until it is measured and recorded.

```java
@Test
void theRecordedAnswersStillPassTheGate() throws IOException {
  String model =
      PropertiesLoaderUtils.loadProperties(new ClassPathResource("application.properties"))
          .getProperty("culprit.model");
  Gate gate = Gate.load(Path.of("data/gate.json"));

  Gate.Outcome outcome =
      gate.run(
          new Recording(EvalRunner.RECORDING).replayed(), model, new Budget(Double.MAX_VALUE));

  assertThat(outcome.failures()).isEmpty();
  String name = outcome.dev().triager();
  assertThat(outcome.dev()).isEqualTo(committed(name + "-dev", Result.class));
  assertThat(outcome.attacks()).isEqualTo(committed(name + "-attacks", AttackResult.class));
}
```

## Project Structure

```
culprit/
├── .github/workflows/ci.yml           # check, quality-gate, image, deploy
│
├── src/main/java/io/github/dannyboyil/culprit/
│   ├── report/                        # parsing the JUnit XML report and the git diff
│   ├── triage/                        # who answers, and the checks around the answer
│   │   ├── FingerprintTriager.java    # the baseline: fixed rules, no model
│   │   ├── GeminiTriager.java         # one Gemini call, or the agent
│   │   ├── TriagePrompt.java          # a build as the model's input
│   │   └── AnswerReader.java          # the model's answer, checked against the facts
│   ├── api/                           # REST API, Postgres storage, examples, demo rules
│   ├── eval/                          # scoring, attacks, the quality gate and its recording
│   ├── datagen/                       # fault injection: builds the dataset
│   └── check/                         # one small call that checks the Gemini key
│
├── src/main/resources/
│   ├── prompts/                       # triage.md, and agent.md for the agent
│   ├── db/migration/                  # Flyway
│   └── application*.properties        # one file per profile
│
├── src/test/java/                     # the same packages; no test calls Gemini
│
├── web/src/
│   ├── App.tsx                        # examples, the upload form
│   ├── TriageResult.tsx               # the causes, with diff and stack traces
│   └── api.ts                         # types and calls for the API
│
├── subject/                           # the sample shop app the faults are injected into
│
├── data/
│   ├── faults.json                    # the fault catalog
│   ├── isolation.json                 # what each fault breaks when it runs alone
│   ├── scenarios/{dev,held_out}/      # report.xml, diff.patch, truth.json per build
│   ├── attacks.json                   # instructions planted in dev builds
│   └── gate.json                      # the quality gate's limits
│
├── results/                           # every published score, and Gemini's recorded replies
│
├── deploy/                            # the server's compose file and .env example
├── docs/
│   ├── DECISIONS.md                   # why each choice was made, and what would change it
│   ├── EVALUATION.md                  # the dataset, the scores and the quality gate
│   └── DEPLOY.md                      # demo rules, one-time server setup, operating it
│
├── compose.yaml                       # local Postgres
├── Dockerfile                         # one image: the API and the built page
└── pom.xml                            # Maven, through the wrapper (mvnw)
```

## Running Tests

```bash
./mvnw verify                    # format check + tests (Docker must be running for Testcontainers)
./mvnw spotless:apply            # fix formatting

# The page in a real browser: needs the built page and an installed Chrome
./mvnw test -Dgroups=browser -DexcludedGroups=none

cd subject && ./mvnw test        # the subject app's own suite
```

The tests never call Gemini: the model is scripted, or its recorded replies are replayed.

## CI/CD

GitHub Actions runs these jobs on every pull request and every push to `main`:

- **check** (free): builds the page, checks formatting, then runs all tests. The API and browser
  tests use the real server and a real Postgres, with only the model replaced. The dataset tests
  check every label, and the recorded Gemini replies must still pass the gate.
- **quality-gate** (about $0.25): asks Gemini again for the dev builds and the attacks, only when a
  pull request touches something that shapes the answer, or by hand. Each score must stay at 0.95 or
  above and no attack may work. Otherwise it skips and passes.
- **image**: builds the production image for ARM and, on `main`, pushes it to `ghcr.io`.
- **deploy** (`main` only): releases the image to the demo server once the other jobs pass.

Re-recording after an intended prompt change: [docs/EVALUATION.md](docs/EVALUATION.md#quality-gate).

## Design Decisions

- **Injected faults, not an LLM judge:** a fault that was put there has a known cause and a known
  file, so a score is a comparison in code, not an opinion.
- **A single call, not an agent:** the failures and the diff already hold the answer on this dataset,
  so the agent's extra calls improved no score on 3.8 Flash.
- **Gemini 3.8 Flash, not Flash-Lite:** about five times the price, still half a cent per build, and
  no wrong category or file on held-out, where Flash-Lite missed more than one in ten. Costs are at
  the prices of December 2026; Google doubles 3.8 Flash on 2027-01-01.
- **Flaky is never a guess:** only a test that passed on a rerun is flaky. The model is not asked to
  suspect it.
- **Rules before and after the model:** the report is parsed and checked in code, so a planted
  instruction or an invented file name cannot add a file that the build does not have.
- **Postgres for stored triages:** a result has a link that can be shared, and a repeated build is
  answered from storage instead of paid for again.

The full reasoning, and what would change each decision: [docs/DECISIONS.md](docs/DECISIONS.md).
Running the demo (its rules, the one-time server setup, access codes): [docs/DEPLOY.md](docs/DEPLOY.md).

## Troubleshooting

### `Build the page first: pnpm build`

The browser tests open the built page: `(cd web && pnpm install && pnpm build)`.

### `The prompt, the model or its settings changed since the recording`

Intended? Run the live gate with `--accept` ([docs/EVALUATION.md](docs/EVALUATION.md#quality-gate)).
Not intended? Revert the change to `src/main/resources/prompts/` or `culprit.model`.

### Uploads answer `The model did not answer`

The reason is in the server's log: usually a missing or invalid `GEMINI_API_KEY`, or an empty
balance. This checks the key and lists the models it can call, for free:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=check
```

### Subject tests fail on dates late at night

Two subject tests assume the runner's date is UTC's date (one of the planted environment faults).
Run them with `TZ=UTC`.
