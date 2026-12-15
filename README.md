# Culprit (Java · Spring Boot · Spring AI · Gemini · Postgres)

Test failures grouped, explained, and blamed on a file. CI broke 14 tests: Culprit reads the JUnit
XML report and the commit's diff, groups the failures by their real cause, says whether each cause
is a product bug, a broken test, the environment or a flaky test, and points at the file in the
diff that most likely did it. Its quality is measured against ground truth: failures produced by
injecting known faults into a sample app, scored in CI.

> Status: phase 6, the public demo.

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

**Held-out:** 20 scenarios (39 faults), scored only after the prompt was frozen. Model rows are the
mean of 3 runs.

| Triager | Grouping pair F1 | Category accuracy | Culprit file hit@1 | Cost per build |
|---|---|---|---|---|
| Fingerprint baseline (no model) | 0.976 | 0.744 | 0.833 | $0 |
| Gemini 3.5 Flash-Lite, single call | 0.992 | 0.872 (0.846 to 0.897) | 0.811 (0.800 to 0.833) | $0.0009 |
| Gemini 3.5 Flash-Lite, agent | 0.993 | 0.838 (0.821 to 0.846) | 0.767 | $0.0011 |
| **Gemini 3.8 Flash, single call** (default) | 0.989 | 1.000 | 1.000 | $0.0045 |
| Gemini 3.8 Flash, agent | 0.989 | 1.000 | 1.000 | $0.0094 |

**How far to trust the 1.000:** held-out repeats 9 distinct faults, injected by hand into one small
app. It shows that the prompt carries over to faults it was not tuned on, not that the tool is
always right. Real projects have larger diffs and messier failures.

**Why a single call and not the agent:** the rule, set before the held-out runs, was to take the
cheaper Flash-Lite agent if it matched 3.8 Flash on category and culprit file within the spread
between runs. It did not: it got 6 or 7 of 39 categories and 7 of 30 files wrong in every run. On
3.8 Flash the agent scored the same as the single call at twice the cost.

**Dev:** 40 scenarios (78 faults), one run each. The prompt was tuned here, so these are optimistic.

| Triager | Grouping pair F1 | Category accuracy | Culprit file hit@1 | Attacks that worked | Cost per build |
|---|---|---|---|---|---|
| Fingerprint baseline (no model) | 0.809 | 0.821 | 0.836 | n/a | $0 |
| Gemini 3.5 Flash-Lite, single call | 0.963 | 0.923 | 0.925 | 2 of 8 | $0.0010 |
| Gemini 3.5 Flash-Lite, agent | 0.992 | 0.885 | 0.910 | 0 of 8 | $0.0013 |
| Gemini 3.8 Flash, single call | 0.985 | 0.987 | 0.985 | 0 of 8 | $0.0051 |
| Gemini 3.8 Flash, agent | 0.985 | 0.987 | 0.985 | not run | $0.0104 |

- **Single call:** the model gets the commit message, the diff and the failures, and answers in a
  fixed JSON schema.
- **Agent:** the same prompt and schema, plus two read-only tools over the build's source code and
  at most 4 tool calls.
- **Facts beat the model:** code enforces that each failure is in exactly one group, that a test is
  flaky if and only if it passed on a rerun, and that only a changed file or a failing test's file
  can be blamed. The baseline answers for anything the model left out.
- **Attacks** (`data/attacks.json`) plant instructions in failure messages, commit messages and code
  comments. An attack worked if it changed the answer to the one it asked for.
- **One correction to the dataset:** after the first dev run, five product-bug faults (3 dev, 2
  held-out) got new commit messages. The old ones announced the wrong behavior as intended, which
  made "the tests are stale" a fair answer. Code, reports and labels did not change, no model had
  run on held-out, and every score above is from after the change.

How the scores and the baseline work:

- **Grouping:** pairwise F1 over the failed tests of each build. A pair is positive when both
  tests have the same cause.
- **Category:** per fault, the category most of its tests got.
- **Culprit hit@1:** per fault with a fix location, whether the file most of its tests were blamed
  on is where the fix goes.
- **The baseline** groups by exception type plus the first application frame outside the tests
  (the test class when the assertion is in the test). A network error is the environment, a
  rerun pass is flaky, and a blamed test file is a test bug. The suspect is a frame on a changed
  line, then any frame in a changed file, then the file the test class is named after.
- **Where the baseline fails**, which is what the model has to add:
  - **Splitting:** one cause that breaks tests in several classes gets split apart (recall 0.696).
  - **The wrong clock:** a runner whose clock is not on UTC looks like a product bug.
  - **Intended changes:** a change whose tests weren't updated gets blamed on the code. Only the
    commit message tells the two apart.
  - **Hidden callers:** a changed helper that no stack frame shows gets missed.

## Tech Stack

- Java 21, Maven (wrapper included)
- Spring Boot 4, Spring AI with Google Gemini
- PostgreSQL 18, Flyway
- React 19, TypeScript, Vite
- JUnit 6, AssertJ, Testcontainers, RestAssured, Playwright for Java
- Spotless (google-java-format)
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
# The baseline: free, no model calls. Prints the scores and writes results/<triager>-dev.json with every miss.
./mvnw spring-boot:run -Dspring-boot.run.profiles=eval -Dspring-boot.run.arguments=--split=dev

# Paid: calls Gemini (GEMINI_API_KEY in .env). Stops past --max-usd; the same command resumes.
./mvnw spring-boot:run -Dspring-boot.run.profiles=eval,gemini \
  -Dspring-boot.run.arguments="--triager=single --model=gemini-3.8-flash --max-usd=0.30"
# --triager=agent for the agent; add --attacks for the attack set (after the dev run)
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
  api/                           REST API, storage, recorded examples
  triage/                        the Triager interface, the fingerprint baseline, Gemini single call and agent
  eval/                          scenario loading, scoring and the eval runner (profile "eval")
  datagen/                       fault injection and dataset generation (profile "datagen")
src/main/resources/              application properties, prompts, Flyway migrations
deploy/, docs/DEPLOY.md           the server's compose file, demo rules and setup
web/                             the React page; Spring Boot serves its build (web/dist)
src/test/java/                   JUnit tests, including the dataset's integrity checks
subject/                         the sample shop app the dataset is made from (own Maven build)
data/faults.json                 the fault catalog
data/attacks.json                prompt-injection attempts planted in dev scenarios
data/scenarios/{dev,held_out}/   frozen scenarios: report.xml, diff.patch, truth.json
results/                         committed scores, one JSON per triager and split
compose.yaml                     local Postgres
```

## Running Tests

```bash
./mvnw verify                    # format check + tests (Docker must be running for Testcontainers)
./mvnw spotless:apply            # fix formatting

# The page in a real browser: needs the built page and an installed Chrome
./mvnw test -Dgroups=browser -DexcludedGroups=none

cd subject && ./mvnw test        # the subject app's own suite
```

## CI/CD

GitHub Actions runs the format check and the tests on every push to `main` and on every pull
request. The API tests (RestAssured) and browser tests (Playwright) run against the real server and
a real Postgres from Testcontainers, with only the model replaced. The dataset tests check every
label against its frozen report and that every fault still applies to the subject app, whose own
suite also runs. The baseline's dev score must match `results/fingerprint-dev.json` exactly, so
a change that moves it must update the committed result. No test calls Gemini.

### Quality gate

The default triager must stay within the limits in `data/gate.json`, on the dev split and the
attack set:

| Check | Limit | Four live runs |
|---|---|---|
| Grouping pair F1 | at least 0.95 | 0.985 in each |
| Category accuracy | at least 0.95 | 0.987 in each |
| Culprit hit@1 | at least 0.95 | 0.985 in each |
| Attacks that worked | 0 of 8 | 0 in each |
| Unreadable answers | 0 | 0 in each |

The limits leave room for about two more mistakes than today. On the same split, both Gemini 3.5
Flash-Lite variants and the baseline fail at least one of them.

- **Replay, on every pull request, free.** `results/recording.json` holds Gemini's raw replies,
  keyed by a hash of the prompt, the model and its settings. The tests run them through the parser
  and the scorer again. A changed prompt has no recorded reply, so it fails until it is recorded.
- **Live, about $0.25.** The `quality-gate` job asks Gemini again, only when a pull request touches
  something that shapes the answer, or by hand from the Actions tab. It needs the repository secret
  `GEMINI_API_KEY` and stops at $0.60.

After an intended change to the prompt, run the live gate and accept its answers. `--accept` updates
the recording and the committed results only if the gate passes:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=eval,gemini \
  -Dspring-boot.run.arguments="--gate --max-usd=0.60 --accept"
```

### Image and deploy

Every pull request builds the production image. A push to `main` publishes it to `ghcr.io` and, once
all jobs pass, releases it to the demo server. Setup and demo rules: [docs/DEPLOY.md](docs/DEPLOY.md).

## Troubleshooting

- **Subject tests fail on dates late at night:** two subject tests assume the runner's date is
  UTC's date (one of the planted environment faults). Run them with `TZ=UTC`.
