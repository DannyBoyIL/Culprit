# Decisions

The choices that shape Culprit, why they were made, and what would change them. Newest last. The
point is to come back months later and remember the reasoning without redoing it.

## Java, Spring AI and Gemini (phase 0)

A different language and provider from Tally (TypeScript, Anthropic) and Crosscheck (Python,
OpenAI), on purpose. Java also fits the problem: the input is the JUnit report that Java test suites
already write. **Would change if:** Gemini were not good enough; the model sits behind one interface
(`Triager`), so another provider is a new implementation and a new evaluation.

## Ground truth by injecting faults (phase 1)

The right answer is known because the fault was put there: which tests it breaks, what kind of
cause it is, and where its fix belongs. Labelling real failures by hand would have made the labels
opinions.

- **A combination is kept only if it adds up:** each fault first runs alone, and a scenario with
  several faults must show exactly the union of their failures.
- **Held-out uses other faults, not only other scenarios.** The same faults in new combinations
  would have tested memory of the dev set.
- **The cost:** one small app and 25 hand-written faults. High scores here do not promise the same on
  a large project.
- **What would change it:** real failed builds whose fix is known, added as a third set.

## A baseline without a model first (phase 2)

Fixed rules on exception type and stack frames were built and scored before any model call. They
showed what is worth paying for: the rules lose on causes that span test classes, on tests left
stale by an intended change, and on an environment fault that looks like a bug. They also stay in
the product, as the answer for anything the model leaves out.

## Facts are decided in code (phase 3)

Code, not the model, guarantees that each failure is in exactly one group, that only a test that
passed on a rerun is flaky, and that the suspect is a changed file or a failing test's file. A
planted instruction or an invented file name cannot get past that.

**Limit:** an instruction in the build could still push the model to a wrong but allowed answer. The
prompt tells it to ignore such text, and 8 attacks measure whether it does: none worked on the
default, 2 worked on Flash-Lite's single call.

## Gemini 3.8 Flash in a single call (phase 3)

Two models, each as a single call and as an agent with two tools that read the source code. The rule
was set before the held-out runs: take the cheaper Flash-Lite agent if it matched 3.8 Flash within
the spread between runs. It did not, on category (0.838 against 1.000) or on the culprit file (0.767
against 1.000).

- **No agent:** on 3.8 Flash it scored the same as the single call at about twice the cost. The
  commit, the diff and the failures already hold the answer in this dataset.
- **What would change it:** builds whose cause is not visible in the diff, where reading the source
  has something to add; or the price. Google doubles 3.8 Flash on 2027-01-01, to about one cent per
  build.

## Five commit messages reworded (phase 3)

After the first dev run, five product-bug faults turned out to have commit messages that announced
the wrong behavior as intended. "The tests are stale" was then a fair answer, so the label was wrong,
not the model. The messages were changed before any model saw held-out, and the change is stated with
the results.

## Uploads are stored, and paid for once (phase 4)

Postgres keeps each triage under a random id, so a result has a link. The key for reuse is a hash of
the reports, the diff and the triager's name: the same build is answered from storage, and a new
model answers again. No database connection is held while the model answers. There is no list of
triages, so a build is visible only to someone who has its link.

## The gate: replay on every pull request, live when the answer can change (phase 5)

Same shape as Crosscheck's gate, with one difference in the replay.

- **The raw replies are recorded, not the parsed answers.** A replay therefore runs the parser, the
  checks and the scorer. Replies are found by a hash of the whole request, so a changed prompt has no
  reply and fails until it is measured again.
- **Live** runs only when a pull request touches something that shapes the answer, about $0.25.
- **A fixed floor of 0.95 instead of a tolerance around the last run.** Four live runs gave identical
  scores, so there was no spread to derive a tolerance from. The floor allows about two more mistakes
  than today, and the weaker models fail it.
- **No tolerance** for an attack that works or an unreadable answer.
- **What would change it:** a live gate that fails without a real cause.

## The demo: third app on the same server (phase 6)

- **Same t4g.micro, own compose project and own Postgres**, behind
  [server-edge](https://github.com/DannyBoyIL/server-edge). Measured on the server: 189 MB for the app
  and 50 MB for the database, with 301 MB left for everything else.
- **The JVM is kept small:** a 160 MB heap, the serial collector and the light compiler only. A 128 MB
  heap crashed under ten 5 MB uploads at once.
- **Demo rules as in Tally and Crosscheck:** recorded examples for anyone; an upload needs a personal
  code, 10 a day per code and 20 in total. The counts live in memory, so a restart starts a fresh day.
- **The size of a prompt is capped**, because an upload is chosen by the visitor: a typical build costs
  half a cent, and the largest allowed about 7 cents.
- **What would change it:** slow sites or steady swapping on the server mean moving to a t4g.small.

## Not built on purpose

| What | Why |
|---|---|
| A GitHub or Jenkins plugin | Uploading the report shows the idea; an integration adds sign-in and permissions, not better answers |
| Fixing the code automatically | The output is a suspect to check, and only the suspect is measured |
| Accounts and a history of builds | The demo has one screen; a link per triage is enough |
| Other report formats and languages | JUnit XML is widely written, but only Java builds were measured |
