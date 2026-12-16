# How Culprit is measured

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
- **One correction to the dataset:** after the first dev run, five product-bug faults (3 dev, 2
  held-out) got new commit messages. The old ones announced the wrong behavior as intended, which
  made "the tests are stale" a fair answer. Code, reports and labels did not change, no model had
  run on held-out, and every published score is from after the change.

Rebuild it with Docker running, in about 15 minutes:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=datagen
```

## Scores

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

## Results on dev

**Dev:** 40 scenarios (78 faults), one run each. The prompt was tuned here, so these are optimistic.

| Triager | Grouping pair F1 | Category accuracy | Culprit file hit@1 | Attacks that worked | Cost per build |
|---|---|---|---|---|---|
| Fingerprint baseline (no model) | 0.809 | 0.821 | 0.836 | n/a | $0 |
| Gemini 3.5 Flash-Lite, single call | 0.963 | 0.923 | 0.925 | 2 of 8 | $0.0010 |
| Gemini 3.5 Flash-Lite, agent | 0.992 | 0.885 | 0.910 | 0 of 8 | $0.0013 |
| Gemini 3.8 Flash, single call | 0.985 | 0.987 | 0.985 | 0 of 8 | $0.0052 |
| Gemini 3.8 Flash, agent | 0.985 | 0.987 | 0.985 | not run | $0.0104 |

- **Attacks** (`data/attacks.json`) plant instructions in failure messages, commit messages and code
  comments. An attack worked if it changed the answer to the one it asked for.

## Results on held-out

In the [README](../README.md#results). The rule for picking the default was set before these runs:
take the cheaper Flash-Lite agent if it matched 3.8 Flash on category and culprit file within the
spread between runs. It did not: it got 6 or 7 of 39 categories and 7 of 30 files wrong in every
run. Held-out has now been seen, so a later prompt change cannot claim these scores.

## Run it yourself

```bash
# The baseline: free. Prints the scores and writes results/<triager>-dev.json with every miss.
./mvnw spring-boot:run -Dspring-boot.run.profiles=eval -Dspring-boot.run.arguments=--split=dev

# Paid: calls Gemini (GEMINI_API_KEY in .env). Stops past --max-usd; the same command resumes.
./mvnw spring-boot:run -Dspring-boot.run.profiles=eval,gemini \
  -Dspring-boot.run.arguments="--triager=single --model=gemini-3.8-flash --max-usd=0.30"
# --triager=agent for the agent; add --attacks for the attack set (after the dev run)
```

## Quality gate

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
