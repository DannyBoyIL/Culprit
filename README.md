# Culprit (Java · Spring Boot · Spring AI · Gemini · Postgres)

Test failures grouped, explained, and blamed on a file. CI broke 14 tests: Culprit reads the JUnit
XML report and the commit's diff, groups the failures by their real cause, says whether each cause
is a product bug, a broken test, the environment or a flaky test, and points at the file in the
diff that most likely did it. Its quality is measured against ground truth: failures produced by
injecting known faults into a sample app, scored in CI.

> Status: phase 2, the deterministic baseline and the evaluation. LLM triage and demo are being
> built.

## Dataset

Ground truth comes from injecting known faults into a sample app, not from labelling by hand.

- **The subject app** (`subject/`): a small Java shop (pricing, tax, inventory, Postgres orders, a
  payment-gateway client, CSV invoices) with 51 JUnit tests, green at baseline.
- **The fault catalog** (`data/faults.json`): 25 faults in four categories (product bug, broken
  test, environment, flaky), plus 5 harmless changes that share the diff with them. Each fault
  says where its fix belongs.
- **Isolation first:** each fault runs alone, which records exactly which tests it breaks and how.
  A scenario combines 1 to 3 faults and is kept only if its run shows exactly the union of those
  failures with the same symptoms, so every failed test has one known cause.
- **Flaky is a fact:** Surefire reruns failed tests; a test that fails and then passes is
  recorded as `flakyError` in the report.
- **Each scenario** (`data/scenarios/<split>/<id>/`) holds `report.xml` (the merged JUnit report,
  scrubbed of paths, user and host), `diff.patch` (the commit message and diff) and `truth.json`
  (the labels).
- **Dev and held-out:** 40 dev scenarios (247 failed or flaky tests) and 20 held-out scenarios
  (90). Held-out scenarios use only faults that never appear on dev: other files, other kinds.

## Results

Scored on the 40 dev scenarios (78 faults). Held-out stays unscored until the final comparison.

| Triager | Grouping pair F1 | Category accuracy | Culprit file hit@1 |
|---|---|---|---|
| Fingerprint baseline (no model) | 0.809 (P 0.966, R 0.696) | 0.821 | 0.836 |

- **Grouping:** pairwise F1 over the failed tests of each build. A pair is positive when both
  tests have the same cause.
- **Category:** per fault, the category most of its tests got.
- **Culprit hit@1:** per fault with a fix location, whether the file most of its tests were blamed
  on is where the fix goes.
- **The baseline** groups by exception type plus the first application frame outside the tests
  (the test class when the assertion is in the test). A network error is the environment, a
  rerun pass is flaky, and a blamed test file is a test bug. The suspect is a frame on a changed
  line, then any frame in a changed file, then the file the test class is named after.
- **Where it fails**, which is what the model has to add:
  - **Splitting:** one cause that breaks tests in several classes gets split apart (recall 0.696).
  - **The wrong clock:** a runner whose clock is not on UTC looks like a product bug.
  - **Intended changes:** a change whose tests weren't updated gets blamed on the code. Only the
    commit message tells the two apart.
  - **Hidden callers:** a changed helper that no stack frame shows gets missed.

## Tech Stack

- Java 21, Maven (wrapper included)
- Spring Boot 4, Spring AI with Google Gemini
- PostgreSQL 18
- JUnit 6, AssertJ, Testcontainers
- Spotless (google-java-format)
- GitHub Actions

## Quick Start

```bash
# 1. Clone repo
git clone git@github.com:DannyBoyIL/Culprit.git
cd Culprit

# 2. Start the local database (needs Docker)
docker compose up -d db

# 3. Start the app (needs Java 21)
./mvnw spring-boot:run

# 4. Check it
curl localhost:8080/actuator/health
```

### Gemini connection check

```bash
# 1. Add your Gemini API key (Google AI Studio)
cp .env.example .env   # then set GEMINI_API_KEY in .env

# 2. List the models the key can call (free)
./mvnw spring-boot:run -Dspring-boot.run.profiles=check

# 3. Set GEMINI_MODEL in .env, then run again: one typed call, a fraction of a cent
./mvnw spring-boot:run -Dspring-boot.run.profiles=check
```

### Score the triagers

```bash
# Free, no model calls. Prints the scores and writes results/<triager>-dev.json with every miss.
./mvnw spring-boot:run -Dspring-boot.run.profiles=eval -Dspring-boot.run.arguments=--split=dev
```

### Rebuild the dataset

```bash
# Needs Docker; about 15 minutes. Rewrites data/scenarios from subject/ and data/faults.json.
./mvnw spring-boot:run -Dspring-boot.run.profiles=datagen
```

## Project Structure

```
src/main/java/io/github/dannyboyil/culprit/
  CulpritApplication.java        Spring Boot entry point
  check/GeminiConnectionCheck    one structured-output call to Gemini (profile "check")
  report/                        JUnit XML and unified-diff parsing (DTDs refused, size-capped)
  triage/                        the Triager interface and the fingerprint baseline
  eval/                          scenario loading, scoring and the eval runner (profile "eval")
  datagen/                       fault injection and dataset generation (profile "datagen")
src/main/resources/              application properties
src/test/java/                   JUnit tests, including the dataset's integrity checks
subject/                         the sample shop app the dataset is made from (own Maven build)
data/faults.json                 the fault catalog
data/scenarios/{dev,held_out}/   frozen scenarios: report.xml, diff.patch, truth.json
results/                         committed scores, one JSON per triager and split
compose.yaml                     local Postgres
```

## Running Tests

```bash
./mvnw verify                    # format check + tests (Docker must be running for Testcontainers)
./mvnw spotless:apply            # fix formatting
cd subject && ./mvnw test        # the subject app's own suite
```

## CI/CD

GitHub Actions runs the format check and the tests on every push to `main` and on every pull
request. The smoke test starts a real Postgres with Testcontainers. The dataset tests check every
label against its frozen report and that every fault still applies to the subject app, whose own
suite also runs. The baseline's dev score must match `results/fingerprint-dev.json` exactly, so
a change that moves it must update the committed result. No test calls Gemini.

## Troubleshooting

- **Subject tests fail on dates late at night:** two subject tests assume the runner's date is
  UTC's date (one of the planted environment faults). Run them with `TZ=UTC`.
