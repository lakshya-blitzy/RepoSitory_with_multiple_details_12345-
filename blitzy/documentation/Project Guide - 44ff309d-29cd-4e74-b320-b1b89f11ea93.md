# 1. Executive Summary

## 1.1 Project Overview

This change documents one previously undocumented class: a class-level Javadoc block on `FailedTestRunner`, the Cucumber/JUnit entry point that replays only the scenarios that failed in the previous run. The harness around it — 25 Java classes across `pages`, `runners`, `step_definitions` and `utilities`, driving 10 Gherkin features through Selenium and Cucumber — is untouched, and no executable line changed. The block serves the engineers who maintain the automation: why a second runner exists, where its rerun list comes from, and why it never starts under `mvn test`.

## 1.2 Completion Status

Nine hours are complete; two remain for runtime validation the harness cannot yet support here.

```mermaid
%%{init: {'theme': 'base', 'themeVariables': {'pie1': '#5B39F3', 'pie2': '#FFFFFF', 'pieStrokeColor': '#B23AF2', 'pieOuterStrokeColor': '#B23AF2'}}}%%
pie title Project Completion — 82% Complete
    "Completed Work (9h)" : 9
    "Remaining Work (2h)" : 2
```

| Metric | Hours |
|---|---|
| Total Hours | 11 |
| Completed Hours (Baseline: Human with agentic-assist) | 9 |
| Remaining Hours | 2 |

Completion covers this change's scope only: 9 ÷ (9 + 2) = 81.8%, reported as 82%.

## 1.3 Key Accomplishments

- A class-level Javadoc block documents `FailedTestRunner` (`src/main/java/com/testinium/runners/FailedTestRunner.java:8-15`), above both annotations, so it attaches as the class comment.
- Each of its five propositions is verified true against the code: the entry point, replay semantics, that list's producer, the shared glue package, and non-participation in `mvn test`.
- The budget held: one file, eight lines added, none removed, every pre-existing line byte-identical.
- No file added, no other path touched — 87 tracked files identical apart from the documented class.
- The module compiles at the pinned Java 8 level: 25 sources, BUILD SUCCESS, the two known warnings only.
- One commit whose parent is the pre-change tree, revertible in a single command; 26 change-structure checks pass, none fails.

## 1.4 Critical Unresolved Issues

**0 of 7** request clauses remain open. Three residual items sit outside them.

| Issue | Impact | Owner | ETA |
|---|---|---|---|
| Runtime suite never exercised (1 item): the Cucumber suite and the replay path of the documented runner have not run here — an invocation stops at startup because `configuration.properties` is absent | The replay behaviour is unverified at runtime; only the code it describes is verified | Test engineer with ERP access | 1.5h once credentials exist |
| No automated gate protects the documentation (1 item): no javadoc, doclint, checkstyle or spotless step exists, so an edit to `src/main/java/com/testinium/runners/CukesRunner.java:12,16` or `pom.xml:26-28` can leave the block stale | Silent drift between the comment and the code | Build owner | With the next build change |
| Causal shorthand accepted in the closing sentence (1 item): it attributes the runner's exclusion from `mvn test` to the Surefire include alone, though the class also matches no Surefire default pattern and compiles into `target/classes` | A maintainer could infer that widening the include would make the runner execute; both stated facts and the conclusion hold | Code owner | On the next edit of the class |

Six further defects pre-date this change and lie outside it by design — a duplicate `cucumber-junit` declaration, no source-encoding property, a Surefire include matching no test, a swallowed configuration `IOException`, a Firefox branch provisioning the Chrome driver, and stale conflict markers in committed build output. Section 6 assesses them.

## 1.5 Access Issues

| System/Resource | Type of Access | Issue Description | Resolution Status | Owner |
|---|---|---|---|---|
| ERP application behind `web.table.url` | Network endpoint and account credentials (six configuration keys, including username and password) | None supplied, so every browser flow — and the replay path the new comment documents — stops before the first step | Open | Application owner |
| `configuration.properties` | Local configuration file read from the process working directory | Not tracked in the repository and absent, so any run fails at `src/main/java/com/testinium/utilities/ConfigurationReader.java:14` | Open | Test engineer |
| Jenkins pipeline | CI execution against this repository | The pipeline clones a different upstream repository (`Jenkins:4`) and runs `mvn clean test`, which would execute zero tests even against this tree | Open | Build owner |
| Chrome and chromedriver | Browser and driver binary | Chrome is installed; the driver is fetched by WebDriverManager on the first real run and therefore needs network access | Available, unexercised | Test engineer |

## 1.6 Recommended Next Steps

1. **[High]** Supply `configuration.properties` and a reachable ERP, then run `CukesRunner` followed by `FailedTestRunner` to confirm only failed locations replay (1.5 hours).
2. **[High]** Give the module a test signal: point the Surefire include at a runner under `src/test` and drop `testFailureIgnore` (Section 6).
3. **[Medium]** Point the Jenkins pipeline at this repository and supply the configuration file as a credential (Section 6).
4. **[Medium]** Fail fast on a missing `configuration.properties` instead of a `NullPointerException` in `Driver.getDriver` (Section 6).
5. **[Low]** Bind a javadoc or doclint step to the build so the documentation is validated rather than trusted (Section 6).

# 2. Project Hours Breakdown

Hours are counted only for the work this change was scoped against: documenting one class, proving the documentation true, and proving the change altered nothing else. Nine hours are complete; two remain, both for runtime validation of the behaviour the documentation describes.

## 2.1 Completed Work Detail

| Component | Hours | Description |
|---|---|---|
| Scope discovery and class selection | 1.0 | Enumerated the 25 Java classes under `src/main/java/com/testinium`, applied the stated selection rule to reach the shortest class, and confirmed it carried no Javadoc and has no consumer anywhere in the tree |
| Class documentation authored and placed | 1.5 | Wrote the eight-line role statement and placed it after the last import, above both annotations, tag-free and in third person present tense, describing the rerun workflow rather than the annotations |
| Change budget and byte-fidelity verification | 1.5 | Verified one file modified, eight lines added, zero removed, a single hunk, every added line inside the comment, and that stripping the block reproduces the pre-change file byte for byte |
| Compile verification in a throwaway copy | 1.0 | Compiled the whole module offline under the pinned Java 8 level in a copy, because `target/**` is tracked, and confirmed the checkout's build output stayed unmodified |
| Documentation truth and hygiene verification | 3.5 | Traced each of the five propositions to the code that implements it, rendered the block to confirm it attaches as the class description, compared the compiled annotation surface, and confirmed malformed variants of the block are rejected |
| Delivery and revertibility | 0.5 | Delivered the change as one commit whose parent is the pre-change tree, with no added, staged or generated residue |
| **Total** | **9.0** | Matches Completed Hours in Section 1.2 |

## 2.2 Remaining Work Detail

| Category | Hours | Priority |
|---|---|---|
| Runtime validation of the replay path — supply `configuration.properties` and a reachable ERP, run `CukesRunner`, then replay with `FailedTestRunner` and confirm only the failed scenario locations execute | 1.5 | High |
| Record the replay evidence beside the documented class so its claim is checkable by the next maintainer | 0.5 | Medium |
| **Total** | **2.0** | Matches Remaining Hours in Section 1.2 and the Remaining Work slice in Section 7 |

Both items are path-to-production validation, not unfinished documentation work: the comment is complete and verified against the code, and what remains is proving the behaviour it describes in a live environment. They are credential-gated by the access issues in Section 1.5.

# 3. Test Results

| Area / Category | Framework | Tests | Passed | Failed | Coverage | What This Proves |
|---|---|---|---|---|---|---|
| Module compilation — all 25 Java sources plus the documented class | Maven 3.9.12 driving javac 1.8.0_514 | 25 source files | 25 | 0 | Not measured — no coverage tool configured | The comment and the whole module parse and compile at the pinned Java 8 level, with only the two known warnings about source encoding and a duplicate `cucumber-junit` declaration |
| Module test gate — `mvn -B -o clean test` | Maven Surefire 3.0.0-M5 | 0 | 0 | 0 | Not applicable — no tests exist | Nothing about behaviour. The gate is green with "No tests to run." because there is no `src/test` tree and the Cucumber runners compile into `target/classes`, where Surefire's test-class scan never looks |
| Change-structure verification — diff, byte profile and baseline comparison | 26 git, shell and Python assertions | 26 | 26 | 0 | Not applicable | The change is one comment-only hunk of eight added lines; every pre-existing line is byte-identical, the file is ASCII with LF endings, the block has one opener and one closer, and its text matches the specified eight lines exactly |

**Not Covered.** Nothing automated exercises the behaviour this documentation describes, and the following are unproven by any test:

- **The Cucumber/Selenium suite and every page-object flow.** It requires a `configuration.properties` file, a reachable ERP and a browser. An invocation here stops during startup — `FileNotFoundException: configuration.properties` at `src/main/java/com/testinium/utilities/ConfigurationReader.java:14`, surfacing as a `NullPointerException` at `src/main/java/com/testinium/utilities/Driver.java:27` — so no scenario, step or page has executed. A human should run `CukesRunner` against a test ERP before relying on any flow.
- **The replay path of `FailedTestRunner` itself.** Neither a failing run nor a replay has been produced here; `target/rerun.txt` exists only because build output is committed, and `mvn clean` deletes it. A human should confirm that a replay executes only the locations the rerun file lists.
- **The claims in the comment.** They are verified by reading the code they describe, not by a test. Editing `src/main/java/com/testinium/runners/CukesRunner.java:12,16` or `pom.xml:26-28` would leave the block stale with nothing to fail.
- **Documentation quality and dependency health.** The build configures no javadoc, doclint, checkstyle, spotless, enforcer, Sonar or dependency scanner, so malformed or outdated documentation, style drift and vulnerable dependencies are all outside any gate.
- **Any browser, API, performance or database surface.** This module serves no route, binds no port and holds no schema; it drives an external ERP through Selenium.

# 4. Runtime Validation & UI Verification

- ✅ **Operational — module build.** All 25 sources compile offline in a copy of the tree under JDK 8, producing 25 class files; the checkout's tracked build output is never touched.
- ✅ **Operational — change integrity.** The delivered class is byte-identical to the pre-change file apart from the eight added comment lines, and the file remains ASCII with LF endings and a single final newline.
- ✅ **Operational — documentation attachment.** The block is positioned so the Javadoc tool renders it as the description of `FailedTestRunner`; before the change the same class rendered no description at all.
- ⚠ **Partial — test gate.** `mvn test` reaches BUILD SUCCESS but executes zero tests; it is compilation evidence only and must not be read as a passing suite.
- ❌ **Not exercised — the Selenium/Cucumber suite.** Every flow behind the 10 Gherkin features is unrunnable here: no `configuration.properties`, no ERP endpoint and no credentials, so the run aborts at `ConfigurationReader.java:14` before any browser starts.
- ❌ **Not exercised — the rerun replay path.** `FailedTestRunner` has never been launched against a populated `target/rerun.txt`, so its replay semantics are verified by reading the code and the Cucumber library behaviour, not by observation.
- ❌ **Not exercised — external integration with the ERP.** The harness's only external dependency, the application at `web.table.url`, was never contacted; no endpoint or account exists in this environment.
- ❌ **Not exercised — CI pipeline.** The committed Jenkins pipeline clones a different upstream repository (`Jenkins:4`), so it has never run this tree.

# 5. Compliance & Quality Review

## 5.1 Compliance Matrix

The change is assessed against documentation, scope-discipline, build-integrity and regression-safety benchmarks. Eleven of twelve pass; the twelfth fails for a structural reason rather than a defect of the documentation — the module has no automated test that could observe it.

| # | Deliverable | Benchmark | Status | Evidence |
|---|---|---|---|---|
| 1 | Class-level documentation on the target class | Documentation completeness | ✅ Pass | Block at `src/main/java/com/testinium/runners/FailedTestRunner.java:8-15`; the only Javadoc among the 25 classes |
| 2 | Accuracy of every documented claim | Documentation truth | ✅ Pass | Five propositions traced to `FailedTestRunner.java:16-19`, `CukesRunner.java:12,16`, `pom.xml:26-28` and `target/rerun.txt` |
| 3 | Attachment and placement | Java documentation convention | ✅ Pass | Closing `*/` at line 15 abuts `@RunWith(Cucumber.class)` at line 16; renders as the class description |
| 4 | Form and register | Java documentation convention | ✅ Pass | One opener, six continuation lines, one closer; no block tags, no headings; third person present tense |
| 5 | Change budget | Scope discipline | ✅ Pass | 1 file modified, 0 created, 0 deleted; 8 lines added, 0 removed or reformatted; one hunk |
| 6 | Continuity of the existing file | Regression safety | ✅ Pass | Stripping lines 8-15 reproduces the pre-change file byte for byte (blob `d6333af2…`) |
| 7 | Untouched surface | Scope discipline | ✅ Pass | Whole-tree diff is exactly one path; 87 tracked files identical at both commits |
| 8 | Text hygiene | Code hygiene | ✅ Pass | ASCII, LF, single final newline, no tabs, no trailing whitespace, no stray terminator, no unicode escape |
| 9 | Build integrity | Build correctness | ✅ Pass | 25 sources compile under the pinned Java 8 level; tracked `target/**` untouched |
| 10 | Behavioural impact | Regression safety | ✅ Pass | Comment text only; annotations, options, class name and empty body unchanged |
| 11 | Secrets in the added text | Secure coding | ✅ Pass | No credential, key, token, host or endpoint in any added line; the file's only literals are its two pre-existing annotation values |
| 12 | Automated coverage of the documented behaviour | Test coverage | ❌ Fail | No test exists and the suite has never run; the claims are verified by reading the code |

## 5.2 AAP & Rule Divergences and Gaps

Three divergences were found. No user-specified rules accompanied this request, so no rule divergence exists; the request's own constraints — change no executable code, add no files, touch no other file — served as the governing rules and were honoured. None of the three divergences blocks release.

| What the AAP/Rule Required | What Was Delivered Instead | Why It Diverged | Impact | Remediation |
|---|---|---|---|---|
| The change specification recorded the build toolchain as absent and left the compile gate as a check to be skipped for want of a JDK and Maven | The compile gate was executed in a throwaway copy with JDK 8 and Maven 3.9.12: BUILD SUCCESS, 25 sources compiled | The environment provides exactly the toolchain the module pins, and the specification's own compile gate and toolchain decision require the gate wherever one exists | None adverse: the strongest available check ran, and the tracked build output stayed unmodified | None required — the gate is satisfied; the plan's premise was outdated, not the work |
| The gates that measure the change were written for an uncommitted edit: `git status --porcelain -- <file>` and `git diff --numstat -- <file>` against `HEAD`, followed by a revert round trip | One commit (`1a60793`) whose parent is the pre-change tree `c16cae2`; the working tree is clean, so those commands print nothing and the same values require measuring against the parent | The change was delivered as a commit, which the specification permits by confining the commit to the single edit, and the request said the change *may* be discarded, not that it must be | A reader re-running the literal commands sees empty output and could wrongly conclude no change exists; the revert was not performed because nothing was discarded | Measure against the parent commit (`git diff c16cae2..HEAD -- src/main/java/com/testinium/runners/FailedTestRunner.java`), or uncommit if a dirty working tree is wanted |
| The closing sentence had to be written verbatim, with the same wording and line breaks as specified | Exactly that text: it attributes the runner's exclusion from `mvn test` to the Surefire include alone (`FailedTestRunner.java:13`) | The only settlement is a rewording, which both the verbatim-text requirement and the request's prohibition on touching anything else excluded | Both stated facts and the conclusion are correct, but the causal chain is partial | Optional: reword the closing sentence on a future change that is allowed to touch the class; no release action |

**Delivery state versus the gate commands.** The change exists as a single commit rather than as an uncommitted modification, so the specification's working-tree commands are silent against `HEAD`. Measured against the parent commit, every value is exactly as specified: one modified path, `8 0` on the numstat, a single hunk at `@@ -7,0 +8,8 @@`, no added file and no deleted file. Because the commit's parent tree *is* the pre-change tree, `git diff --quiet c16cae2 HEAD^` exits 0 and the change reverts in one command with no residue — the revert was never invoked because the change was retained, which is what the request's "may be discarded" allows. Anyone re-checking the budget should diff against `c16cae2`, not `HEAD`.

**The accepted causal shorthand in the closing sentence.** The block states that Maven Surefire includes only `CukesRunner`, so the runner starts only when launched deliberately. Both facts hold — `pom.xml:26-28` includes `**/CukesRunner*.java`, and nothing in the repository references `FailedTestRunner` except its own declaration — and the conclusion is right. What the sentence omits is that the class is excluded twice over: it also matches none of Surefire's default patterns and compiles into `target/classes`, outside the directory Surefire scans. A maintainer could therefore conclude that adding the class to `<includes>` would make it run. Rewording was outside the change's budget; if a future change touches the class, say that it compiles to `target/classes` and that Surefire runs only `CukesRunner`.

# 6. Risk Assessment

| Risk | Category | Severity | Probability | Mitigation | Status |
|---|---|---|---|---|---|
| The build produces no test signal: Surefire executes zero tests, and `testFailureIgnore` at `pom.xml:25` would mask failures even if it did | Technical | High | High | Point the include at a runner compiled under `src/test` and remove `testFailureIgnore` (~4h) | Open — pre-existing |
| A missing or incomplete `configuration.properties` surfaces as a `NullPointerException` deep in `Driver.getDriver` because `ConfigurationReader` swallows the `IOException` (`ConfigurationReader.java:21-24`) | Operational | High | High | Fail fast at startup with an explicit message naming the absent file and keys (~1h) | Open — pre-existing |
| No ERP endpoint or credentials exist in this environment, so every browser flow and the documented replay path is unverified | Integration | High | High | Supply the six configuration keys and a test endpoint, then run `CukesRunner` and replay with `FailedTestRunner` (1.5h, Section 2.2) | Open — credential-gated |
| Plaintext account credentials are committed in the Gherkin example tables, e.g. `src/main/resources/features/Login.feature:22-28` | Security | Medium | Medium | Move accounts into configuration or secret storage and substitute placeholders in the features (~2h) | Open — pre-existing |
| The Jenkins pipeline clones a different upstream repository (`Jenkins:4`) and runs a gate that executes zero tests, so CI proves nothing about this tree | Operational | Medium | High | Point the pipeline at this repository, supply the configuration as a credential, publish the Cucumber JSON (~2h) | Open — pre-existing |
| Forty-five tracked build-output files under `target/**` are rewritten by any build run inside the checkout, dirtying the tree | Operational | Medium | Medium | Always build in a copy, as Section 9 documents; add a CI step that fails if `target/**` changes (~1h) | Open — pre-existing |
| Cucumber module version skew: `cucumber-java` 7.2.3 against a resolved `cucumber-junit` 7.3.4 from the duplicate declaration at `pom.xml:76-80` | Technical | Medium | Medium | Declare `cucumber-junit` once at the version matching `cucumber-java` (~0.5h) | Open — pre-existing |
| The class documentation can go stale silently: nothing in the build validates it, so a change to `CukesRunner.java:12,16` or `pom.xml:26-28` leaves the comment wrong with no failing gate | Technical | Low | Medium | Bind a javadoc/doclint step to the build and review the two cross-file references whenever they change (~2h) | Open — accepted |

# 7. Visual Project Status

Nine of eleven hours are complete, leaving two hours of credential-gated runtime validation.

```mermaid
%%{init: {'theme': 'base', 'themeVariables': {'pie1': '#5B39F3', 'pie2': '#FFFFFF', 'pieStrokeColor': '#B23AF2', 'pieOuterStrokeColor': '#B23AF2'}}}%%
pie title Project Hours Breakdown
    "Completed Work (9h)" : 9
    "Remaining Work (2h)" : 2
```

Remaining work by priority — one high-priority validation task carrying most of the residue, and one medium-priority record-keeping task.

```mermaid
%%{init: {'theme': 'base', 'themeVariables': {'pie1': '#5B39F3', 'pie2': '#FFFFFF', 'pieStrokeColor': '#B23AF2', 'pieOuterStrokeColor': '#B23AF2'}}}%%
pie title Remaining Work by Priority
    "High (1.5h)" : 1.5
    "Medium (0.5h)" : 0.5
```

| Status | Hours | Share |
|---|---|---|
| Completed work | 9 | 82% |
| Remaining work | 2 | 18% |
| **Total** | **11** | **100%** |

# 8. Summary & Recommendations

The project is 82% complete against its own scope: nine of eleven hours are delivered, and the residue is not unfinished documentation but validation the environment cannot yet support. What was delivered is small and exact — one eight-line class-level Javadoc block on `FailedTestRunner`, the runner that replays only the scenarios that failed in the previous run. What makes it usable rather than decorative is that every sentence in it was checked against the code that implements it: the annotations that make it a Cucumber JUnit entry point, the `@target/rerun.txt` path that gives the rerun semantics, the `rerun` plugin in `CukesRunner` that produces that list, the shared glue package, and the Surefire include that keeps the runner out of `mvn test`.

The change was held to a strict budget and verified at that grain. One path is modified, eight lines are added, none is removed, and no line outside the block differs from the pre-change file — stripping the block reproduces the previous bytes exactly. No file was added and no other path was touched; the other 24 Java classes, the 10 Gherkin features, `pom.xml`, `README.md`, `Jenkins` and the 45 tracked files under `target/` are identical. The whole module compiles under the pinned Java 8 level in a copy, so the tracked build output stays as it was, and the change is one commit whose parent is the pre-change tree, revertible in a single command.

What is not proven is runtime behaviour. The module has no automated test at all: `mvn test` is green only because Surefire finds nothing to run, which makes a passing build evidence of compilation and nothing more. The Selenium suite behind the 10 features needs a `configuration.properties`, a reachable ERP and credentials, and none exist here — an invocation stops at `ConfigurationReader.java:14` before any browser opens, so neither the suite nor the replay path the new comment describes has ever executed. Those two hours of validation, in Section 2.2, are the critical path: nothing else gates production readiness for this change.

Success for this deliverable should be measured narrowly. The comment is present, attached, well formed and true; the change altered no behaviour and is trivially reversible; and a maintainer reading `FailedTestRunner` now learns from the source, not from tribal knowledge, how the rerun workflow closes. The broader harness, however, carries risks that pre-date this change and are unchanged by it: a build with no test signal, a configuration loader that hides its own failure, plaintext accounts in committed features, a pipeline that targets a different repository, and a documented claim that can drift. Section 6 prices each of those mitigations, none of which was in this change's scope.

The production readiness verdict is therefore: ready for its stated purpose as a documentation change, with no release blocker of its own, and with one open validation item that a human with ERP access closes in under two hours. Treat the module's green build as compilation evidence until the test signal is restored.

# 9. Development Guide

### Prerequisites

- **JDK 8** — the module pins `maven.compiler.source` and `maven.compiler.target` to `8` (`pom.xml:11-14`). A newer JDK will compile it, but the pinned level is what is tested.
- **Maven 3.9+** — the build declares only `maven-surefire-plugin` 3.0.0-M5.
- **Git** — the tree ships committed build output, so every build is run from a copy rather than the checkout.
- **Chrome and chromedriver** — only for running the suite; WebDriverManager 5.1.0 fetches the driver on first use, which needs network access.
- **A reachable ERP instance and an account** — only for running the suite.
- The module is a single Maven project at the repository root, `org.example:testinium-qa:1.0-SNAPSHOT`, with no parent. Java sources live in `src/main/java/com/testinium/{pages,runners,step_definitions,utilities}`; Gherkin lives in `src/main/resources/features`.

### Environment setup

Export the toolchain settings in every shell. Deriving `JAVA_HOME` from the active `javac` keeps the commands portable:

```bash
export JAVA_HOME="$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")"
export LANG=C.UTF-8   # otherwise Maven warns that the build is platform dependent
java -version         # expect 1.8.x for the pinned level
mvn -v                # expect Apache Maven 3.9.x on that JDK
```

`LANG=C.UTF-8` matters because `pom.xml` sets no `project.build.sourceEncoding`, so the platform charset is used.

### Build — always in a copy

Forty-five files under `target/` are tracked, including four `.class` files, the Cucumber reports and `rerun.txt`. Building in the checkout rewrites them and leaves `target/maven-status` behind, so build in a throwaway copy:

```bash
BUILD_DIR="$(mktemp -d)"
git archive HEAD | tar -x -C "$BUILD_DIR"
cd "$BUILD_DIR"
mvn -B -o clean compile
```

Drop `-o` on the first build of a machine whose local Maven repository is not yet populated. Expected output:

```
[INFO] Copying 10 resources from src/main/resources to target/classes
[WARNING] File encoding has not been set, using platform encoding UTF-8, i.e. build is platform dependent!
[INFO] Compiling 25 source files with javac [debug target 8] to target/classes
[INFO] BUILD SUCCESS
```

Two warnings are expected and are properties of the module, not of a change: the missing source encoding, and `'dependencies.dependency…must be unique: io.cucumber:cucumber-junit:jar -> version 7.2.3 vs 7.3.4 @ line 76'`. Confirm the checkout stayed clean with `git status --porcelain -- target` from the repository root — it should print nothing.

### Test gate

```bash
mvn -B -o clean test
```

This reaches BUILD SUCCESS but reports `[INFO] No tests to run.` — there is no `src/test` tree, and the Cucumber runners compile into `target/classes`, where Surefire's test-class scan never looks. Read it as compilation evidence only.

### Run the suite

The harness reads `configuration.properties` from the process working directory and requires six keys:

```properties
browser=chrome
url=<application base URL>
web.table.url=<ERP endpoint>
username=<account>
password=<account password>
EmplTitle=<employee title used by the CRM features>
```

No endpoint or credentials are committed to this repository, so obtain them from the application owner. Then invoke the runner directly — `mvn test` will not start it:

```bash
mvn -B -o -q dependency:build-classpath -Dmdep.outputFile=cp.txt -Dmdep.includeScope=test
java -cp "target/classes:$(cat cp.txt)" org.junit.runner.JUnitCore com.testinium.runners.CukesRunner
```

`CukesRunner` runs the features under `src/main/resources/features` selected by its `@Smoke` tag and writes `html`, `json`, `rerun` and `PrettyReports` output under `target/`.

### Replay the failed scenarios

After a run that fails scenarios, `target/rerun.txt` lists their locations. Replay only those:

```bash
java -cp "target/classes:$(cat cp.txt)" org.junit.runner.JUnitCore com.testinium.runners.FailedTestRunner
```

`FailedTestRunner` reads `@target/rerun.txt` with the same glue package as the full suite. Because it is not in the Surefire include, it starts only when launched this way. If `target/rerun.txt` is missing — `mvn clean` deletes it — run `CukesRunner` first.

### Verify a documentation-only change

```bash
# 1. Budget: one file, additions only, measured against the parent commit
git diff --numstat HEAD^..HEAD

# 2. Every added line is comment text
git diff -U0 HEAD^..HEAD -- src/main/java/com/testinium/runners/FailedTestRunner.java \
  | grep '^+' | grep -v '^+++' | grep -vcE '^\+[[:space:]]*/?\*'      # expect 0

# 3. The block opens and closes exactly once
git diff -U0 HEAD^..HEAD -- src/main/java/com/testinium/runners/FailedTestRunner.java \
  | grep -c '^+[[:space:]]*\*/'                                       # expect 1

# 4. Byte profile: ASCII, no CRLF, final newline kept
python3 -c "d=open('src/main/java/com/testinium/runners/FailedTestRunner.java','rb').read(); print(all(b<128 for b in d), b'\r' in d, d.endswith(b'\n'))"

# 5. The change still compiles (in a copy, per the build section)
```

For a comment-only change the correct class-file comparison is `javap -p -c` against a build of the parent commit, or a `-g:none` build of both; a plain hash comparison will differ in exactly one `LineNumberTable` byte once a line is inserted.

### Troubleshooting

| Symptom | Cause | Resolution |
|---|---|---|
| `FileNotFoundException: configuration.properties` followed by `NullPointerException` in `Driver.getDriver` | The suite ran without its configuration file; `ConfigurationReader` swallows the error (`ConfigurationReader.java:21-24`) | Create `configuration.properties` with the six keys in the process working directory |
| `[INFO] No tests to run.` | Expected: no `src/test` tree and the runners compile to `target/classes` | Not a failure; launch a runner directly as shown above |
| `File encoding has not been set, using platform encoding …` | `pom.xml` declares no `project.build.sourceEncoding` | Export `LANG=C.UTF-8` before building |
| Build directory dirtied, `target/**` files modified | The build ran inside the checkout, where build output is tracked | Build in a copy (`git archive`), and restore with `git checkout -- target` |
| `git diff --numstat` prints nothing although the change is present | The change is committed, so the working tree matches `HEAD` | Measure against the parent commit: `git diff HEAD^..HEAD` |
| Driver download failure on the first suite run | WebDriverManager fetches chromedriver over the network | Allow network access or pre-populate the driver cache |

# 10. Appendices

Reference material for operating and maintaining the module: commands, network endpoints, file locations, component versions, environment variables, tooling and vocabulary.

## A. Command Reference

| Purpose | Command |
|---|---|
| Derive the toolchain environment | `export JAVA_HOME="$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")"; export LANG=C.UTF-8` |
| Build in a copy (never in the checkout) | `BUILD_DIR="$(mktemp -d)"; git archive HEAD \| tar -x -C "$BUILD_DIR"; cd "$BUILD_DIR"; mvn -B -o clean compile` |
| Run the test gate | `mvn -B -o clean test` |
| Generate the runtime classpath | `mvn -B -o -q dependency:build-classpath -Dmdep.outputFile=cp.txt -Dmdep.includeScope=test` |
| Run the full suite | `java -cp "target/classes:$(cat cp.txt)" org.junit.runner.JUnitCore com.testinium.runners.CukesRunner` |
| Replay failed scenarios | `java -cp "target/classes:$(cat cp.txt)" org.junit.runner.JUnitCore com.testinium.runners.FailedTestRunner` |
| Show the change budget | `git diff --numstat HEAD^..HEAD` |
| Show the change as hunks | `git diff -U0 HEAD^..HEAD -- src/main/java/com/testinium/runners/FailedTestRunner.java` |
| Confirm no other path changed | `git diff --name-only HEAD^..HEAD` |
| Confirm build output untouched | `git status --porcelain -- target` |
| Revert the documentation change | `git revert HEAD` |

## B. Port Reference

This module binds no port, starts no service and holds no schema; it is a Selenium harness that drives an external application. The only network destinations are the two URLs supplied in `configuration.properties`:

| Key | Purpose | Default |
|---|---|---|
| `url` | Application base URL the page objects navigate to | None — must be supplied |
| `web.table.url` | ERP endpoint the table-based features exercise | None — must be supplied |

No port is configured in `pom.xml`, the Jenkins pipeline or the source; nothing needs to be exposed to reach this module.

## C. Key File Locations

| Path | Purpose |
|---|---|
| `pom.xml` | The only build file: Java 8 level, Surefire configuration, eight dependency declarations |
| `src/main/java/com/testinium/runners/FailedTestRunner.java` | The documented class: the Cucumber JUnit entry point that replays `@target/rerun.txt` |
| `src/main/java/com/testinium/runners/CukesRunner.java` | The full suite runner: report plugins, `@Smoke` tag filter, and the `rerun` plugin that writes the replay list |
| `src/main/java/com/testinium/step_definitions/` | Eleven glue classes; ten declare the step annotations the features bind to |
| `src/main/java/com/testinium/pages/` | Ten page objects, including `SessionP`, the first class the suite constructs |
| `src/main/java/com/testinium/utilities/ConfigurationReader.java` | Reads `configuration.properties` from the working directory |
| `src/main/java/com/testinium/utilities/Driver.java` | WebDriver singleton; selects the browser from the `browser` key |
| `src/main/resources/features/` | Ten feature files: Calendar, Contact, Crm, EmployeeFc, Inventory, Login, Logout, Notes, Sales, Session |
| `target/rerun.txt` | Committed replay list, written by a suite run and read by `FailedTestRunner` |
| `target/cucumber-reports.html`, `target/cucumber.json`, `target/cucumber/` | Committed report output from a previous run |
| `Jenkins` | Declarative pipeline: clone, `mvn clean test`, Cucumber report step |

## D. Technology Versions

| Component | Version | Declared or observed |
|---|---|---|
| Java | 1.8.0_514 | `pom.xml:11-14` pins `source`/`target` 8 |
| Maven | 3.9.12 | Build runner |
| Selenium | 3.141.59 | `selenium-java` |
| WebDriverManager | 5.1.0 | `webdrivermanager` |
| JavaFaker | 1.0.2 | `javafaker` |
| Cucumber (Java) | 7.2.3 | `cucumber-java` |
| Cucumber (JUnit) | 7.3.4 resolved | Declared twice, 7.2.3 test scope and 7.3.4 compile scope (`pom.xml:59-80`); resolution picks 7.3.4 |
| Cucumber reporting plugin | 7.2.0 | `me.jvt.cucumber:reporting-plugin` |
| JUnit | 4.13.2 | `junit` |
| Maven Surefire | 3.0.0-M5 | The module's only build plugin |
| Chrome / chromedriver | Installed browser; driver fetched on first run | Suite only |
| Python 3.13 with Flask 3.1.3 | Not used | Present in the environment; this module contains no Python and the build reads nothing from it |

## E. Environment Variable Reference

| Name | Source | Read by | Notes |
|---|---|---|---|
| `JAVA_HOME` | Shell | Maven, javac | Must point at a JDK 8 installation for the pinned level |
| `LANG` | Shell | Maven compiler and resources plugins | Set to `C.UTF-8`; otherwise the build warns that it is platform dependent |
| `DEBUG` | Environment | Nothing in this repository | Preset in the environment; no source or build file reads it |
| `FLASK_PORT` | Environment | Nothing in this repository | Preset in the environment; the module contains no Python and serves no HTTP endpoint |
| `TESTING_ENABLED` | Environment | Nothing in this repository | Preset in the environment; no test layer exists to honour it |

Application configuration is file-based rather than environmental. `configuration.properties`, read from the process working directory, must supply `browser`, `url`, `web.table.url`, `username`, `password` and `EmplTitle`; the suite cannot start without it.

## F. Developer Tools Guide

| Tool | Use here |
|---|---|
| `mvn` | Compile, test gate, classpath generation; run builds in a copy because `target/**` is tracked |
| `git` | Budget review (`git diff --numstat HEAD^..HEAD`), revert, and archive-based build copies |
| `javap` | Compare the compiled annotation surface between two builds; the right check for a comment-only change |
| `javadoc` | Render the class documentation to confirm a block attaches as the class description |
| Cucumber JSON report (`target/cucumber.json`) | Machine-readable results consumed by the Jenkins Cucumber report step |
| Cucumber HTML report (`target/cucumber-reports.html`) | Human-readable results from the last suite run |
| PrettyReports (`target/cucumber/`) | Additional HTML report set produced by the reporting plugin |
| Jenkins | Pipeline that clones, runs `mvn clean test` and publishes the Cucumber report; it currently targets a different upstream repository (`Jenkins:4`) |

## G. Glossary

| Term | Meaning in this project |
|---|---|
| **Runner** | A JUnit class annotated `@RunWith(Cucumber.class)` with `@CucumberOptions`; `CukesRunner` runs the suite, `FailedTestRunner` runs the replay |
| **Glue** | The step-definition package, `com/testinium/step_definitions`, that binds Gherkin steps to Java methods |
| **Glue path form** | Cucumber accepts the package with separators (`com/testinium/step_definitions`) as well as dots; both runners use the separator form |
| **Rerun file** | `target/rerun.txt`, written by Cucumber's `rerun` plugin listing `feature:line` locations that failed; an `@`-prefixed `features` value makes a runner read it |
| **Replay** | Re-executing only the locations in the rerun file, which is what `FailedTestRunner` does |
| **Tag filter** | The `tags` option on `@CucumberOptions`; `CukesRunner` filters to `@Smoke`, and `FailedTestRunner` declares none |
| **Feature file** | A Gherkin document under `src/main/resources/features` describing scenarios |
| **Page object** | A class under `src/main/java/com/testinium/pages` wrapping a screen's interactions |
| **Tracked build output** | The committed files under `target/`, including four `.class` files and the Cucumber reports, which any in-place build would rewrite |
| **Doc comment** | A `/** … */` block attached to the declaration that follows it, annotations included; the deliverable of this change |
