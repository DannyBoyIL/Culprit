# Culprit (Java · Spring Boot · Spring AI · Gemini · Postgres)

Test failures grouped, explained, and blamed on a file. CI broke 14 tests: Culprit reads the JUnit
XML report and the commit's diff, groups the failures by their real cause, says whether each cause
is a product bug, a broken test, the environment or a flaky test, and points at the file in the
diff that most likely did it. Its quality is measured against ground truth: failures produced by
injecting known faults into a sample app, scored in CI.

> Status: phase 0, project skeleton. The dataset, triage, evaluation and demo are being built.

## Tech Stack

- Java 21, Maven (wrapper included)
- Spring Boot 4, Spring AI with Google Gemini
- PostgreSQL 18
- JUnit 5, AssertJ, Testcontainers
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

## Project Structure

```
src/main/java/io/github/dannyboyil/culprit/
  CulpritApplication.java        Spring Boot entry point
  check/GeminiConnectionCheck    one structured-output call to Gemini (profile "check")
src/main/resources/              application properties
src/test/java/                   JUnit tests
compose.yaml                     local Postgres
```

## Running Tests

```bash
./mvnw verify            # format check + tests (Docker must be running for Testcontainers)
./mvnw spotless:apply    # fix formatting
```

## CI/CD

GitHub Actions runs the format check and the tests on every push to `main` and on every pull
request. The smoke test starts a real Postgres with Testcontainers. No test calls Gemini.
