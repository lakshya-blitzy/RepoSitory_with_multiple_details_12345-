# Technical Specification

# 1. Introduction

## 1.1 Executive Summary

**What the system is.** `testinium-qa` (`org.example:testinium-qa:1.0-SNAPSHOT`, `pom.xml:7-9`) is a single-module Maven project containing a Java 8 acceptance-test suite. It drives an Odoo-based ERP web application — called "Testinium" in the feature files, "Upgenix" in the login step text and in the Jenkins clone URL, and "Odoo" in the dashboard title assertion — through a real browser session using Cucumber 7 BDD scenarios on top of Selenium 3.141.59. Every line of executable test code lives under `src/main/java/com/testinium` (`pages`, `runners`, `step_definitions`, `utilities`) and every Gherkin document under `src/main/resources/features`. The project contains no `src/test` tree and produces no application artifact of its own; its output is test execution and its reports.

**Core business problem.** The ERP under test exposes independent functional modules — CRM, Sales, Inventory, Contacts, Calendar, Notes, Employees, and the login/logout session — and each is exercised by two distinct account personas (`PosManager`, `SalesManager`). Verifying that a change in one module has not broken another, for both personas, is repetitive manual browser work that does not scale with release cadence. This project converts those checks into 34 declarative Gherkin scenarios (10 feature files) that a machine replays: it logs in with real credentials, clicks the same controls a business user would, and asserts on the visible outcome. Scenarios carry Jira issue keys as tags (`@UPGN-286` … `@UPGN-292`, `@UPGN-340` … `@UPGN-344`), so an execution maps back to tracked requirements.

**Second, explicit purpose: a template.** `README.md:40-41` positions the repository as "a collection of sample `Testinium-QA` projects and libraries that demonstrate how to use the tool and develop automation script using the Cucumber BDD framework with Java as programming language." The README therefore documents prerequisites, a canned runner configuration (`README.md:68-93`) and a worked login feature (`README.md:95-149`) alongside the actual suite. Both purposes are visible in the code and are documented here rather than chosen between.

**Key stakeholders and users.**

| Stakeholder | Relationship to the system | Evidence |
|---|---|---|
| QA and test-automation engineers | Author feature files and step definitions, run suites locally, triage failures from the HTML/JSON reports | `src/main/java/com/testinium/step_definitions/`, `src/main/resources/features/`, README prerequisites (`README.md:45-53`) |
| PosManager and SalesManager business roles | The personas whose ERP workflows the scenarios replay; the account groups whose data the suites authenticate with | `@PosManager` / `@SalesManager` tags, `Background: As a Posmanager…` lines in 6 feature files, credential tables in `Login.feature` |
| Delivery and CI owners | Run the suite unattended from Jenkins and publish the Cucumber report | `Jenkins` (3 stages: clone, `mvn clean test`, `cucumber` report step) |
| Product and issue owners | Trace executed scenarios back to tracked work items | 12 `@UPGN-…` issue tags across `Login.feature`, `Logout.feature`, `EmployeeFc.feature` |
| Newcomers learning BDD/Selenium | Use the suite as a worked reference implementation | `README.md:40-43`, `README.md:95-165` |

**Expected business impact and value proposition.**

- *Repeatable, persona-aware regression.* A single command replays 34 scenarios across two account types and eight modules, replacing a manual click-through checklist (`src/main/resources/features/*.feature`).
- *Failure evidence is produced automatically.* `Hooks.teardownScenario` attaches a PNG screenshot to any failed scenario before quitting the browser (`src/main/java/com/testinium/step_definitions/Hooks.java:11-18`), so triage starts from the failing screen rather than from a log.
- *Four report formats per run.* The runner declares HTML, JSON, rerun and PrettyReports outputs (`src/main/java/com/testinium/runners/CukesRunner.java:9-14`), and the JSON is what Jenkins consumes.
- *Precise failure re-execution.* Failed scenario locations are written to `target/rerun.txt` and replayed by a dedicated runner (`src/main/java/com/testinium/runners/FailedTestRunner.java:11`).
- *Low internal footprint.* The whole system is 1,643 lines of Java across 25 files plus 10 feature files, with five third-party libraries; there is no server, database or service to operate.

The value proposition is bounded by two facts documented in later sections: the default runner selects only `@Smoke`, which currently exists on one feature file, and the build is configured with `testFailureIgnore=true` (`pom.xml:25`), so a green Jenkins build is not by itself evidence that the ERP passed.


## 1.2 System Overview

### 1.2.1 Project Context

**Business context and market positioning.** The system is an internal quality-assurance harness, not a shipped product. Its subject under test is a browser-accessible Odoo-family ERP; the evidence is consistent across three naming layers: the feature titles read `Feature: Testinium app <module>` (`src/main/resources/features/*.feature`), the login step is `Given User is on the upgenix login page` (`src/main/java/com/testinium/step_definitions/LoginSD.java:19`), the successful-login assertion expects the browser title `"Odoo"` (`LoginSD.java:44`), and an expected validation message is French — `"Veuillez renseigner ce champ."` (`Login.feature`, `@UPGN-288`) — indicating a French-locale ERP instance. Two repository identities are in circulation and disagree: `README.md:59` instructs `git clone https://github.com/BalamiRR/Testinium-QA.git`, while the pipeline in `Jenkins:3` clones `https://github.com/BalamiRR/Upgenix-QA.git`. Both are recorded here; the checkout itself carries `artifactId` `testinium-qa` (`pom.xml:8`).

The README states the repository's positioning directly: it "contains a collection of sample `Testinium-QA` projects and libraries that demonstrate how to use the tool and develop automation script using the Cucumber BDD framework with Java as programming language" (`README.md:40-41`). The suite is therefore both a working regression harness for the ERP and a reference implementation of the BDD/Selenium pattern.

**Current system limitations.** This harness *is* the system being specified, so its limitations are the subject's own. Each item below is observed in the repository, not inferred:

| Area | Limitation | Location |
|---|---|---|
| Configuration | The six properties the code reads (`browser`, `web.table.url`, `url`, `username`, `password`, `EmplTitle`) come from `configuration.properties` in the process working directory; that file is absent from the repository, and a missing file only prints a stack trace, leaving every lookup `null` | `ConfigurationReader.java:11-25`; `Driver.java:27`; `Session.java:14-17`; `EmployeeStage.java:24,31` |
| Build wiring | No `src/test/java` tree exists and the POM declares no alternative test source root, so Surefire's `<include>**/CukesRunner*.java</include>` has no compiled test classes to match — the committed `target/` contains `classes/` but no `test-classes/` | `pom.xml:26-28`; `target/classes/` |
| Failure signalling | `testFailureIgnore=true` makes the build succeed regardless of test outcome | `pom.xml:25` |
| Default coverage | The runner is fixed to `tags = "@Smoke"`, and `@Smoke` appears on exactly one feature file, so a default run reaches the 4 CRM scenarios only | `CukesRunner.java:18`; `Crm.feature:1` |
| Browser support | Only `chrome` and `firefox` are switch cases, the `firefox` branch still calls `WebDriverManager.chromedriver().setup()`, and there is no `default` case, so any other `browser` value yields a `null` driver | `Driver.java:29-42` |
| Wait strategy | Browser synchronisation mixes 9 `WebDriverWait` instances (2–20 s) with 17 raw `Thread.sleep` calls, 8 of them in one step-definition class | `step_definitions/` (Calendar 2, Contacts 5, Crm 1, EmployeeStage 8, Notes 1) |
| Dependency hygiene | `io.cucumber:cucumber-junit` is declared twice (7.2.3 test-scoped and 7.3.4 unscoped), and `javafaker:1.0.2` is declared but never imported | `pom.xml:59-65,76-80,47-52` |
| Secret handling | Working credentials for both personas are committed in plaintext Gherkin `Examples` tables | `Login.feature`, `Logout.feature` |
| Artifact hygiene | Build output is committed, and the JSON/HTML reports in `target/` contain unresolved merge-conflict markers (`<<<<<<< HEAD`, `=======`, `>>>>>>> feature/Contact`) | `target/cucumber.json`, `target/cucumber-reports.html`, `target/cucumber/cucumber-html-reports/` |
| Naming | Two duplicated Gherkin feature titles (`Testinium app Inventory feature` in `Contact.feature:1` and `Inventory.feature:1`; `Testinium app login feature` in `Login.feature:2` and `Notes.feature:1`) and a placeholder title `Feature: .... app Sales feature` | `src/main/resources/features/` |

**Integration with the enterprise landscape.** The system's touchpoints are narrow and are all visible in the repository:

- **Source control** — a Git repository on GitHub, cloned by the pipeline as its first stage (`Jenkins:2-4`).
- **Continuous integration** — a scripted Jenkins pipeline in the extension-less root file `Jenkins`: `stage('Clone code')`, `stage('Run tests')` invoking `mvn clean test` through `sh` on Unix and `bat` on Windows, then `stage('Generate report')` calling the Jenkins `cucumber` step with `fileIncludePattern: '**/*.json'` and `sortingMethod: 'ALPHABETICAL'` (`Jenkins:1-17`).
- **Issue tracking** — Jira is integrated by convention only: 12 scenarios are tagged with issue keys (`@UPGN-286` … `@UPGN-292`, `@UPGN-340` … `@UPGN-344`), and `README.md:163-165` shows a screenshot of a Jira test execution. No HTTP client, Jira library or API call exists anywhere in the Java sources, so results are attached to Jira manually rather than pushed.
- **Target application** — reached over HTTP at the URL in `web.table.url` (or `url` in `EmployeeStage.java`), in a real browser.
- **Driver provisioning** — `WebDriverManager` resolves and downloads the browser driver binary at runtime (`Driver.java:31`), so no driver binary is vendored.

### 1.2.2 High-Level Description

**Primary system capabilities.**

| Capability | What it does | Evidence |
|---|---|---|
| Declarative scenario execution | Runs 34 Gherkin scenarios / outlines over 10 feature files covering 8 ERP modules plus session bootstrap; 158 step lines reduce to 90 distinct step texts, all 90 bound | `src/main/resources/features/`; `src/main/java/com/testinium/step_definitions/` |
| Business-module regression | Exercises CRM pipelines, sales customers, inventory products, contacts, calendar events, notes, employee records, and login/logout | `Crm.feature`, `Sales.feature`, `Inventory.feature`, `Contact.feature`, `Calendar.feature`, `Notes.feature`, `EmployeeFc.feature`, `Login.feature`, `Logout.feature` |
| Persona-based authentication | Logs in as `PosManager` or `SalesManager` accounts, either explicitly with `Examples` data or implicitly through the shared `User login to test other features` step that reads credentials from configuration | `Login.feature`, `Logout.feature`, `Session.java:13-18` |
| Tag-driven suite selection | Suite level (`@Smoke`, `@Login`, `@LogOut`, `@Calendar`), account group (`@PosManager`, `@SalesManager`) and issue (`@UPGN-…`) tags drive what runs | `CukesRunner.java:18`; all feature files |
| Failure capture | Attaches a PNG screenshot to a failed scenario and then closes the driver | `Hooks.java:11-18` |
| Multi-format reporting | Emits `target/cucumber-reports.html`, `target/cucumber.json`, `target/rerun.txt` and the PrettyReports site under `target/cucumber` | `CukesRunner.java:9-14`; `target/` |
| Failed-scenario replay | A second runner reads `@target/rerun.txt` and re-executes only the failed locations | `FailedTestRunner.java:9-12`; `target/rerun.txt` |
| Driver lifecycle management | Lazily creates one browser per thread, reuses it across steps within a scenario, and quits it afterwards with 10 s implicit wait and maximised window | `Driver.java:21-55` |

**Major system components.**

| Component | Contents and responsibility |
|---|---|
| Feature specifications | 10 `.feature` files under `src/main/resources/features`, one per ERP module plus `Session.feature` (bootstrap) — the readable contract of expected behaviour |
| Step definitions (glue) | 11 classes in `com.testinium.step_definitions` holding 92 step bindings over 5,911 lines total of Java across the project's 25 files; `Hooks` supplies the `@After` teardown; `Session` supplies the shared login step |
| Page objects | 10 classes in `com.testinium.pages` exposing 131 `@FindBy`-annotated elements, initialised with `PageFactory.initElements(Driver.getDriver(), this)` in each constructor |
| Driver and configuration utilities | `Driver` (thread-local singleton browser factory), `ConfigurationReader` (static `Properties` loader for `configuration.properties`) |
| Runners | `CukesRunner` (`@RunWith(Cucumber.class)`, `@Smoke` filter, four plugins) and `FailedTestRunner` (`features = "@target/rerun.txt"`) |
| Build definition | `pom.xml` — Java 8 compiler settings, `maven-surefire-plugin` 3.0.0-M5 with `parallel=methods`, `useUnlimitedThreads=true`, `testFailureIgnore=true`, and the `CukesRunner` include filter |
| CI pipeline | `Jenkins` — clone, run, report |
| Documentation and media | `README.md`, `image/Jenkins-Cucumber-Reports.png`, `image/Jira-Test-Exectuion.png` |

**Core technical approach.** Behaviour-Driven Development on Cucumber with JUnit 4 as the execution entry point, structured as Page Object Model, driven through a single browser per scenario thread:

- Gherkin text in `features` is bound by package (`glue = "com/testinium/step_definitions"`), and step-definition classes delegate every interaction to page objects rather than locating elements inline.
- Page objects are instantiated as fields on the step-definition class, so `PageFactory` binds locators to the driver that `Driver.getDriver()` hands back — an `InheritableThreadLocal<WebDriver>`, which is what makes Surefire's `parallel=methods` configuration possible (`Driver.java:17`, `pom.xml:22-23`).
- Assertions come from JUnit 4 `Assert` plus Selenium `ExpectedConditions`; the suite contains no assertion library beyond those.
- Reporting is chained: Cucumber's own HTML and JSON plugins, the rerun plugin, and the `me.jvt.cucumber.report.PrettyReports` plugin that renders the human-facing site (`CukesRunner.java:9-14`).
- The runner is the only class Surefire is told to include, so the intended entry point is unambiguous even though the test sources live under `src/main`:

```java
@RunWith(Cucumber.class)
@CucumberOptions(plugin = {"html:target/cucumber-reports.html", "json:target/cucumber.json", ...},
                 features = "src/main/resources/features", glue = "com/testinium/step_definitions", tags = "@Smoke")
```

```mermaid
flowchart TD
    subgraph Inputs["Inputs"]
        FEAT[10 .feature files<br/>34 scenarios]
        PROP[configuration.properties<br/>browser, url, credentials]
    end
    subgraph Execution["Execution"]
        CUKES[CukesRunner<br/>tags = @Smoke]
        FAILED[FailedTestRunner<br/>@target/rerun.txt]
        GLUE[Step definitions<br/>11 classes, 92 bindings]
        HOOK[Hooks<br/>@After screenshot]
    end
    subgraph Interaction["Interaction"]
        PAGES[Page objects<br/>10 classes, 131 locators]
        DRIVER[Driver<br/>InheritableThreadLocal]
        WDM[WebDriverManager]
    end
    SUT[Odoo / Upgenix ERP<br/>under test]
    subgraph Reports["Reports"]
        HTML[target/cucumber-reports.html]
        JSON[target/cucumber.json]
        RERUN[target/rerun.txt]
        PRETTY[target/cucumber PrettyReports]
    end
    JENKINS[Jenkins pipeline<br/>mvn clean test + cucumber step]

    FEAT --> CUKES
    FEAT --> FAILED
    PROP --> DRIVER
    PROP --> GLUE
    CUKES --> GLUE
    FAILED --> GLUE
    GLUE --> PAGES
    GLUE --> HOOK
    PAGES --> DRIVER
    DRIVER --> WDM
    WDM --> SUT
    DRIVER --> SUT
    HOOK --> SUT
    CUKES --> HTML
    CUKES --> JSON
    CUKES --> RERUN
    CUKES --> PRETTY
    RERUN --> FAILED
    JENKINS --> CUKES
    JSON --> JENKINS
```

### 1.2.3 Success Criteria

No objective, threshold, SLA or baseline figure is recorded anywhere in the repository — there is no metrics document, no dashboard definition and no timing assertion. The measures below are therefore split into what the system *actually measures today* (observable, with the current baseline stated) and the factors that must hold for a run to mean anything. Any target column marked "none recorded" means precisely that: the reader must supply it.

**Measurable objectives and current baselines.**

| Measure | How the system produces it | Baseline in this checkout |
|---|---|---|
| Scenario inventory per module | Count of `Scenario` / `Scenario Outline` entries | 34 across 10 feature files; 8 modules plus session bootstrap |
| Step-binding completeness | Mapping Gherkin step text to `@Given/@When/@Then/@And` bindings | 90 distinct step texts, all 90 bound; 92 bindings, 2 unreferenced |
| UI surface under automation | Count of `@FindBy` elements in page objects | 131 locators over 10 page classes |
| Requirement traceability | Count of Jira issue tags | 12 issue keys referenced by scenarios |
| Per-run outcome | Cucumber status per scenario in the JSON/HTML reports | 19 passed / 2 failed / 3 skipped in the last committed `target/cucumber.json` (two features: CRM and Contact) |
| Failure evidence per run | PNG attachment recorded by `Hooks` | One screenshot per failed scenario |
| Report availability | Presence of the four declared outputs after a run | All four present under `target/` |

**Critical success factors.**

1. *The configuration file must exist and be correct.* Without `configuration.properties` in the working directory, `browser` is `null`, no `switch` case matches, and `Driver.getDriver()` returns `null`; `ConfigurationReader` only logs the `IOException` (`ConfigurationReader.java:21-24`, `Driver.java:29-44`).
2. *The ERP must be reachable and seeded.* Every scenario depends on a live instance at the configured URL with the `PosManager`/`SalesManager` accounts in the `Examples` tables, and several scenarios assert on data they create (a pipeline, a product, a contact, an employee).
3. *The suite selector must be chosen deliberately.* `tags = "@Smoke"` in `CukesRunner.java:18` limits a default run to `Crm.feature`; the other nine features only execute if the tag expression is changed or a different runner is used.
4. *A green build must not be read as a passing suite.* `testFailureIgnore=true` (`pom.xml:25`) decouples build status from test outcome, so pass/fail must be read from the Cucumber reports, not from the pipeline result.
5. *The driver must match the configured browser.* The `firefox` branch provisions Chrome's driver (`Driver.java:37`), so Firefox cannot be treated as supported without a code change.
6. *Locators must keep pace with the ERP.* All assertions at the UI level run through the 131 `@FindBy` locators; an ERP upgrade that changes a control identifier breaks scenarios with no compile-time signal.

**Key performance indicators.** The framework emits the raw material for the indicators below; none has a stated target in the repository.

| KPI | Definition | Where it is observed | Target |
|---|---|---|---|
| Scenario pass rate | Passed scenarios ÷ executed scenarios, per run and per tag | `target/cucumber.json`, `target/cucumber-reports.html`, PrettyReports site | None recorded |
| Module coverage | Modules with at least one executed scenario in the run | Cucumber tag/feature overview pages | None recorded; 8 modules are authored, 1 (`@Smoke` → CRM) is executed by default |
| Failure concentration | Failed scenarios grouped by feature and by `@UPGN-…` issue | `target/cucumber/cucumber-html-reports/overview-failures.html` | None recorded |
| Rerun backlog | Failed scenario locations awaiting replay | `target/rerun.txt` (last committed content: `file:src/main/resources/features/Crm.feature:9:24`) | None recorded |
| Step-definition health | Undefined step count reported by Cucumber | Cucumber run output | Effectively 0 today; no gate enforces it |


## 1.3 Scope

### 1.3.1 In-Scope

**Core features and functionalities (must-have capabilities).**

| Capability | What it must do | Anchored in |
|---|---|---|
| Business-module regression | Replay a business user's click-path through each ERP module and assert the resulting screen state | `src/main/resources/features/`, `src/main/java/com/testinium/step_definitions/` |
| Authentication coverage | Verify valid login, invalid credentials, empty-field validation, masked password entry and Enter-key submission, for both account personas | `Login.feature` (`@UPGN-286` … `@UPGN-290`), `LoginSD.java:19-68` |
| Session termination | Verify logout returns the user to the login screen and that browser-back does not restore the session | `Logout.feature` (`@UPGN-291`, `@UPGN-292`), `LogOutSD.java:16-33` |
| Failure evidence | Capture a PNG of the failing screen and attach it to the scenario result | `Hooks.java:11-18` |
| Report production | Produce HTML, JSON, rerun-list and PrettyReports outputs on every run | `CukesRunner.java:9-14` |
| Targeted re-execution | Re-run only the scenarios that failed in the previous run | `FailedTestRunner.java:9-12` |
| Configuration over code | Select browser and target URL without recompiling | `Driver.java:27-42`, `ConfigurationReader.java:27-29` |
| Unattended CI execution | Run from Jenkins and publish the Cucumber JSON to the Jenkins `cucumber` step | `Jenkins:1-17` |

**Primary user workflows.** Every workflow begins at the login screen and drives the ERP UI; the table shows what each feature file proves and whether the default runner reaches it.

| Module (feature file) | Scenario count | Workflows exercised | Reached by default `@Smoke` run? |
|---|---|---|---|
| CRM (`Crm.feature`) | 4 | Create pipeline, edit opportunity revenue/probability, drag-and-drop pipeline stage, register and print a customer | Yes — the only tagged `@Smoke` feature |
| Login (`Login.feature`) | 5 outlines | Valid login (13 SalesManager + 6 PosManager examples), invalid credentials, empty-field message, masked password, Enter key | No |
| Logout (`Logout.feature`) | 2 outlines | Log out to login screen; browser-back blocked after logout | No |
| Inventory (`Inventory.feature`) | 4 | Reach Product create form, create product, blank-name validation, product listing and title | No |
| Contact (`Contact.feature`) | 4 | Create contact, delete from two entry points, edit contact, print due payments | No |
| Calendar (`Calendar.feature`) | 4 | Day/week/month views, create event on a time box, edit an event | No |
| Notes (`Notes.feature`) | 3 | Create note, edit note, move note from New to Today stage | No |
| Sales (`Sales.feature`) | 3 | Reach Customer create form, blank-name validation, search created customer | No |
| Employees (`EmployeeFc.feature`) | 4 | Switch Employees/Challenges/Departments stages, create employee, listing, edit | No |
| Session (`Session.feature`) | 1 | Bootstrap scenario that only performs the shared configuration-driven login | No |

**Essential integrations.**

| Integration | Form it takes | Evidence |
|---|---|---|
| Target ERP under test | HTTP + browser UI only; no API, SQL or message-level integration exists in the code | `Driver.java:32`, `LoginSD.java:22-23` |
| Browser and driver supply | `WebDriverManager` resolves the driver binary at runtime; Chrome is the implemented default path | `Driver.java:30-40` |
| Jenkins | Scripted pipeline that clones the repository, runs `mvn clean test` (`sh`/`bat`) and aggregates `**/*.json` into a Cucumber report | `Jenkins:1-17` |
| Jira | Tag naming convention only (`@UPGN-…`); results reach Jira through manual attachment, not an API call | `Login.feature`, `Logout.feature`, `EmployeeFc.feature`, `README.md:163-165` |
| Git hosting | Repository root at `README.md:59` (Testinium-QA) and `Jenkins:3` (Upgenix-QA) | `README.md`, `Jenkins` |

**Key technical requirements.**

| Requirement | Value observed | Location |
|---|---|---|
| Language and runtime | Java 8 (`maven.compiler.source`/`target` = 8); README requires JDK 1.8+ | `pom.xml:11-14`, `README.md:47` |
| Build tool and coordinates | Maven; `org.example:testinium-qa:1.0-SNAPSHOT`, jar packaging by default | `pom.xml:7-9` |
| Test framework | Cucumber 7 (`cucumber-java` 7.2.3, `cucumber-junit` 7.2.3 test-scoped and 7.3.4 declared again), JUnit 4.13.2, `reporting-plugin` 7.2.0 | `pom.xml:53-80` |
| Browser automation | `selenium-java` 3.141.59, `webdrivermanager` 5.1.0 | `pom.xml:36-46` |
| Suite execution config | Surefire 3.0.0-M5, `parallel=methods`, `useUnlimitedThreads=true`, `testFailureIgnore=true`, include `**/CukesRunner*.java` | `pom.xml:17-30` |
| Required external properties | `browser`, `web.table.url`, `url`, `username`, `password`, `EmplTitle` — all read from `configuration.properties` in the working directory, which is not committed | `ConfigurationReader.java:14`, `Driver.java:27`, `Session.java:14-17`, `EmployeeStage.java:24,31` |
| Driver synchronisation baseline | 10 s implicit wait, maximised window; explicit waits from 2 s to 20 s; 17 `Thread.sleep` calls | `Driver.java:33-34`, `step_definitions/` |
| Report outputs | `target/cucumber-reports.html`, `target/cucumber.json`, `target/rerun.txt`, `target/cucumber/` | `CukesRunner.java:10-13` |

*Sizing note: the project holds 25 Java files totalling 1,643 lines (10 page objects, 11 step-definition classes, 2 runners, 2 utilities) plus 10 feature files.*

**Implementation boundaries — system boundaries.** The boundary is the browser session. The system starts at the login page, ends at `Driver.closeDriver()`, owns no data store, deploys no service, and asserts nothing outside what the ERP renders — no database row, no API response, no log line. Everything downstream of the ERP's HTTP responses is outside the boundary. The system boundary is also *declarative*: Gherkin text plus locators must stay in step with the ERP's DOM, and nothing in the build detects a locator that has quietly stopped matching.

**User groups covered.** Only two of the five user types the ERP supports are exercised: the suites authenticate as `PosManager` and `SalesManager` (the `@PosManager`/`@SalesManager` tag pairs and `Examples` tables in `Login.feature` and `Logout.feature`). `Login.feature` states the limitation itself: "We have 5 types of users but will test only 2 user: PosManager, SalesManager". Roles are not distinguished by permission model; they are distinguished only by which account row a scenario uses.

**Geographic and market coverage.** No geographic, market or localisation dimension is expressed anywhere in the repository. The single localisation signal is behavioural: `@UPGN-288` expects the French browser validation string `"Veuillez renseigner ce champ."`, so the instance under test must serve a French-language UI for that assertion to hold.

**Data domains included.** CRM opportunities/pipelines, Sales customers and orders, Inventory products, Contacts, Calendar events, Notes (with New/Today stages), Employee records and department/challenge stages, and login sessions. Several scenarios create records rather than only reading them — a pipeline (`Crm.feature`), a product (`Inventory.feature`), a contact (`Contact.feature`), an employee (`EmployeeFc.feature`), a note (`Notes.feature`), a customer (`Sales.feature`) and a calendar event (`Calendar.feature`) — so the target instance's data is mutated by a run.

### 1.3.2 Out-of-Scope

**Explicitly excluded capabilities.** None of the following exists in the repository; each was ruled out by searching all sources, not by absence of a file name:

| Excluded capability | Evidence it is absent |
|---|---|
| Unit, component or integration tests of the ERP itself | No `src/test` tree; assertions exist only inside step definitions driving a browser |
| API, contract or database-level verification | No HTTP client, REST-assured, JDBC or repository access anywhere in the Java sources; only Selenium `WebDriver` calls |
| Performance, load, stress or soak testing | No JMeter/Gatling configuration and no timing assertions; the only durations are wait timeouts |
| Security, penetration, accessibility or visual-regression testing | No scanner, axe/WAVE, or screenshot-diff step exists; screenshots are captured for failure evidence only |
| Cross-browser and cross-device matrix | Only `chrome` and `firefox` switch cases exist, the `firefox` branch provisions Chrome's driver, no Safari/Edge/mobile entry, and no desired-capabilities or profile configuration |
| Headless or remote/grid execution | No `ChromeOptions`, `--headless`, `RemoteWebDriver` or grid URL setting |
| Parallel execution infrastructure | `parallel=methods` with `useUnlimitedThreads=true` is configured, but no thread count is enforced (the `threadCount` element is commented out) and no grid or per-thread browser allocation beyond the thread-local driver is provisioned |
| Test data management | No fixtures, no seeding, no cleanup or teardown of created ERP records, no external data files; test values are literal `Examples` rows |
| CI environment provisioning | No Dockerfile, image definition, toolchain pinning or environment matrix; the pipeline assumes a pre-provisioned agent with JDK, Maven and a browser |
| Report distribution | No publishing step beyond the Jenkins `cucumber` call; no dashboard, trend store or notification |
| Application packaging or release of the harness | The module produces no runnable artifact and has no `<packaging>` override; it is not published to a repository |

**Integration points not covered.**

- *Jira write-back.* Issue keys are tags; no Jira REST call, transition or attachment upload occurs in code, so mapping results to the tracked issues is manual.
- *Test-management systems and reporting portals.* Nothing beyond the four Cucumber output formats and the Jenkins report step.
- *Defect or alerting channels.* No email, Slack, webhook or ticket-creation code.
- *ERP-side interfaces.* No ERP API, database, message queue or SSO/identity-provider integration; authentication is form-based UI login only.
- *Artifact and metrics storage.* Reports land in `target/`, which is build-script-ignored in normal practice yet is committed here; nothing archives or retains them across runs.

**Unsupported use cases.**

- Running the suite without `configuration.properties` present and populated — the configuration object resolves to `null` and the driver factory returns `null`.
- Executing the full authored suite in one default run — `tags = "@Smoke"` restricts it to CRM until the tag expression is changed.
- Treating a successful `mvn clean test` build as proof of passing tests — `testFailureIgnore=true` prevents test failure from failing the build.
- Driving a browser other than Chrome — Firefox is nominally a case but provisions the wrong driver, and every other value falls through the `switch` with no `default` branch.
- Asserting on behaviour that the ERP does not expose visually — no non-UI surface is reachable.
- Executing the rerun runner as part of the default build — Surefire includes only `**/CukesRunner*.java`, so `FailedTestRunner` runs only when invoked explicitly.

**Future-phase considerations.** The repository records no roadmap. The following are the gaps its own artifacts point to, offered as candidates rather than commitments: externalising the six configuration properties (and removing committed credentials), resolving the `src/main` vs `src/test` source-root mismatch so Surefire discovers the runner, selecting suites through `cucumber.filter.tags` instead of a hard-coded runner tag, completing the Firefox driver branch, replacing the 17 `Thread.sleep` calls with explicit waits, extending account coverage to the remaining user types the ERP supports, removing committed `target/` artifacts (including the conflict-marked reports and duplicated `cucumber-junit` / unused `javafaker` declarations), and automating the Jira attachment step that today relies on the screenshots shown in `README.md:163-165`.


## 1.4 References

- `pom.xml` — module coordinates (`org.example:testinium-qa:1.0-SNAPSHOT`), Java 8 compiler settings, the eight declared dependencies with versions, and the Surefire configuration (`parallel=methods`, `useUnlimitedThreads=true`, commented `threadCount`, `testFailureIgnore=true`, `**/CukesRunner*.java` include).
- `README.md` — self-positioning as a sample BDD/Selenium collection, stated toolchain and prerequisites, clone URL `Testinium-QA.git`, canned runner configuration, worked login feature, Jira screenshot reference, and the report commands containing an en dash.
- `Jenkins` — three-stage pipeline: clone `Upgenix-QA.git`, `mvn clean test` via `sh`/`bat`, `cucumber` report step with `fileIncludePattern: '**/*.json'` and alphabetical sorting.
- `src/main/resources/features/` — the 10 Gherkin specifications: 34 scenarios/outlines, the module inventory, persona `Background` lines, and the tag vocabulary (`@Smoke`, `@Login`, `@LogOut`, `@Calendar`, `@PosManager`, `@SalesManager`, 12 `@UPGN-…` keys).
- `src/main/resources/features/Login.feature` — five login outlines, plaintext credential `Examples` tables, the French validation string for `@UPGN-288`, and the statement that only two of five user types are tested.
- `src/main/resources/features/Logout.feature` — logout and browser-back scenarios with persona-specific credential tables.
- `src/main/resources/features/Crm.feature` — the sole `@Smoke`-tagged feature and its four pipeline/customer scenarios.
- `src/main/resources/features/Contact.feature`, `Inventory.feature`, `Calendar.feature`, `Notes.feature`, `Sales.feature`, `EmployeeFc.feature`, `Session.feature` — module workflows, record-creating scenarios, duplicated feature titles, the placeholder `Feature: .... app Sales feature`, and the commented-out contact step.
- `src/main/java/com/testinium/runners/CukesRunner.java` — Cucumber runner: four plugins, `features`/`glue` paths, and `tags = "@Smoke"`.
- `src/main/java/com/testinium/runners/FailedTestRunner.java` — replay runner reading `features = "@target/rerun.txt"`.
- `src/main/java/com/testinium/utilities/Driver.java` — thread-local `InheritableThreadLocal<WebDriver>` singleton, `chrome`/`firefox` switch with the mis-provisioned Firefox branch and missing `default`, 10 s implicit wait, maximised window, `closeDriver()`.
- `src/main/java/com/testinium/utilities/ConfigurationReader.java` — static `Properties` load of `configuration.properties` from the working directory and the stack-trace-only failure path.
- `src/main/java/com/testinium/step_definitions/` — 11 glue classes with 92 step bindings, zero undefined step texts, 17 `Thread.sleep` calls, and the wait-timeout spread (2–20 s).
- `src/main/java/com/testinium/step_definitions/Hooks.java` — `@After` failure-screenshot attachment and unconditional driver close.
- `src/main/java/com/testinium/step_definitions/LoginSD.java`, `LogOutSD.java`, `Session.java`, `EmployeeStage.java` — login/assertion behaviour (title `"Odoo"`), logout checks, the configuration-driven shared login step, and the `url`/`EmplTitle` property keys.
- `src/main/java/com/testinium/pages/` — 10 page objects holding 131 `@FindBy` elements, all initialised through `PageFactory.initElements(Driver.getDriver(), this)`.
- `target/` — committed build output: no `test-classes/`, only a partial `classes/` set plus report artifacts.
- `target/cucumber.json` — last-run JSON with 19 passed / 2 failed / 3 skipped statuses across CRM and Contact, wrapped in unresolved merge-conflict markers.
- `target/cucumber-reports.html`, `target/cucumber/cucumber-html-reports/` — HTML and PrettyReports outputs, both also containing conflict markers.
- `target/rerun.txt` — last failed scenario location `file:src/main/resources/features/Crm.feature:9:24`.
- `image/Jenkins-Cucumber-Reports.png`, `image/Jira-Test-Exectuion.png` — the report and Jira-execution screenshots embedded by the README (the second filename is misspelled in the repository).


# 2. Product Requirements

## 2.1 Feature Catalog

The product specified here is the `testinium-qa` acceptance-test harness itself (`org.example:testinium-qa:1.0-SNAPSHOT`, `pom.xml:7-9`). Its requirements fall into two families: **verification features**, which assert the behaviour of the Odoo-family ERP under test module by module, and **platform features**, which determine how a run is selected, executed, evidenced and published. Every feature below is derived from code or Gherkin that exists at baseline commit `c16cae2`; nothing is proposed on the author's initiative.

### Catalog conventions

**Identifier scheme.** Features carry `F-XXX` identifiers and their requirements `F-XXX-RQ-YYY`. Scenarios are cited by feature file and, where the repository supplies one, by the Jira issue key already used as a tag (`@UPGN-286` … `@UPGN-292`, `@UPGN-340` … `@UPGN-344` — 12 keys in total). Requirement versions are tracked in section 2.6.

**Priority definitions.**

| Priority | Meaning in this product |
|---|---|
| Critical | Every other feature depends on it; without it the suite cannot start or cannot authenticate. |
| High | A core ERP module or a capability the delivery pipeline relies on to produce a trustworthy result. |
| Medium | A module or capability that adds coverage or convenience without gating the pipeline. |
| Low | Not used — no requirement in the repository justifies it. |

**Status definitions and the rule applied.** Status is assigned by one test only, so it is reproducible: *Completed* means every requirement of the feature has an assertion that can fail when the ERP behaves differently, and no failure for that feature is recorded in the committed reports. *In Development* means at least one requirement lacks such an assertion, is bound to a step that does not exercise the stated behaviour, or has a recorded failure in `target/cucumber.json`. *Proposed* means the requirement is recorded but has no scenario; *Approved* means recorded and accepted but not yet bound. Under this rule 6 features are Completed and 9 are In Development at HEAD; none is proposed as a feature.

**Catalog overview.**

| ID | Feature | Category | Priority · Status |
|---|---|---|---|
| F-001 | Login and Credential Validation | Authentication and Session | Critical · In Development |
| F-002 | Logout and Session Invalidation | Authentication and Session | High · Completed |
| F-003 | Shared Authenticated Session Bootstrap | Authentication and Session | Critical · Completed |
| F-004 | CRM Pipeline Management | ERP Module Regression | High · In Development |
| F-005 | Sales Customer Management | ERP Module Regression | High · In Development |
| F-006 | Inventory Product Management | ERP Module Regression | High · In Development |
| F-007 | Contact Management | ERP Module Regression | Medium · In Development |
| F-008 | Calendar Event Management | ERP Module Regression | Medium · Completed |
| F-009 | Notes Management | ERP Module Regression | Medium · Completed |
| F-010 | Employee Management | ERP Module Regression | Medium · In Development |
| F-011 | Tag-Driven Suite Selection and Execution | Test Execution and Selection | High · In Development |
| F-012 | Failure Evidence and Multi-Format Reporting | Observability and Reporting | High · Completed |
| F-013 | Failed-Scenario Replay | Test Execution and Selection | Medium · Completed |
| F-014 | Externalized Runtime Configuration and Browser Lifecycle | Configuration and Environment | Critical · In Development |
| F-015 | Continuous Integration Execution | Delivery and CI | High · In Development |

**Scenario distribution across the 34 authored scenarios.** F-001 5, F-002 2, F-003 1, F-004 4, F-005 3, F-006 4, F-007 4, F-008 4, F-009 3, F-010 4 — the platform features contribute no Gherkin of their own and are exercised by whatever suite runs.

### 2.1.1 F-001 Login and Credential Validation

| Attribute | Value |
|---|---|
| ID / Name | F-001 · Login and Credential Validation |
| Category / Priority | Authentication and Session · Critical |
| Status | In Development — F-001-RQ-005 is bound to a button click (`LoginSD.java:65-68`), so the keyboard path is never exercised |
| Gherkin source | `src/main/resources/features/Login.feature` — 5 Scenario Outlines, tags `@Login`, `@UPGN-286` … `@UPGN-290` |
| Implementation | `step_definitions/LoginSD.java` (69 lines), `pages/LoginP.java` (7 locators) |

**Overview.** Opens the configured ERP URL and verifies five credential behaviours: successful login for two personas, rejection of invalid credentials, the browser's empty-field validation message, password masking, and submission by Enter key.

**Business value.** Authentication is the gate to every other module; the two personas (`PosManager`, `SalesManager`) represent the roles whose data separation the ERP must enforce. `Login.feature:12` records the decision to test only these two of the five user types the ERP supports.

**User benefits.** A QA engineer gets persona-level evidence that a release has not broken sign-in, with the failing screen captured automatically; a product owner sees each result mapped to a Jira key.

**Technical context.** Steps enter strings into `inputEmail`/`inputPassword` (`@FindBy(name="login")`, `@FindBy(name="password")`) and click `//button[.='Log in']`; success is asserted twice — visibility of `#oe_main_menu_navbar` and browser title equal to `"Odoo"` (`LoginSD.java:41-47`) — while the empty-field check reads the DOM `validationMessage` attribute of the `login` input (`LoginSD.java:54-58`) and masking is asserted via `type == "password"` (`LoginSD.java:60-63`).

| Dependency type | Dependency | Evidence |
|---|---|---|
| Prerequisite feature | F-014 (URL and browser must resolve before the login page opens) | `LoginSD.java:22-23`, `Driver.java:27` |
| System dependency | Cucumber 7 glue, JUnit 4 `Assert`, Selenium `WebDriverWait` (3 s) | `LoginSD.java:6-12,17`; `pom.xml:53-75` |
| External dependency | Live ERP instance with 13 SalesManager and 6 PosManager accounts listed in the `Examples` tables | `Login.feature:20-54` |
| Integration requirement | `@Login` and `@UPGN-…` tags must remain for tag-selected execution and issue traceability | `Login.feature:1,13,58,85,105,122` |

### 2.1.2 F-002 Logout and Session Invalidation

| Attribute | Value |
|---|---|
| ID / Name | F-002 · Logout and Session Invalidation |
| Category / Priority | Authentication and Session · High |
| Status | Completed — both scenarios assert on observable state |
| Gherkin source | `src/main/resources/features/Logout.feature` — 2 Scenario Outlines, tags `@LogOut`, `@UPGN-291`, `@UPGN-292` |
| Implementation | `step_definitions/LogOutSD.java` (35 lines), `pages/LogOutP.java` (3 locators) |

**Overview.** After a successful login, the user menu is opened and the `Log out` action selected; the suite then asserts the login page title and, in the second scenario, that the browser back button does not restore the authenticated view.

**Business value.** Proves that a terminated session cannot be resumed from browser history — a security-relevant ERP behaviour that manual smoke checks routinely miss.

**User benefits.** One command produces logout evidence for both personas across three accounts each (`Logout.feature:21-33`).

**Technical context.** `popUpButton` (`.o_user_menu`) is clicked, then `logOutButton` (`//a[.='Log out']`); the post-logout title must equal `"Login | Best solution for startups"` (`LogOutSD.java:23-28`), and after `navigate().back()` the warning dialog `div.o_dialog_warning.modal-body` must be displayed (`LogOutSD.java:30-34`).

| Dependency type | Dependency | Evidence |
|---|---|---|
| Prerequisite feature | F-001 (a session must exist to be terminated) | `Logout.feature:15-18` |
| System dependency | F-012 for screenshot evidence on failure; 3 s `WebDriverWait` | `LogOutSD.java:13,18`; `Hooks.java:11-18` |
| External dependency | ERP instance exposing the user menu and the logout confirmation dialog | `LogOutP.java:14-21` |
| Integration requirement | None beyond the browser; no API call is made | `LogOutSD.java:1-8` |

### 2.1.3 F-003 Shared Authenticated Session Bootstrap

| Attribute | Value |
|---|---|
| ID / Name | F-003 · Shared Authenticated Session Bootstrap |
| Category / Priority | Authentication and Session · Critical |
| Status | Completed — precondition helper; correctness is proven by the assertions of the features that use it |
| Gherkin source | `src/main/resources/features/Session.feature` (1 scenario) plus the `Given User login to test other features` line in 6 further feature files |
| Implementation | `step_definitions/Session.java` (19 lines), `pages/SessionP.java` (3 locators) |

**Overview.** A single step opens the configured URL, types the configured username and password and clicks `Log in`, giving every module feature an authenticated starting point without repeating credential tables.

**Business value.** Removes duplicated login code and centralises the credential used for module regression, so a credential rotation is a one-line configuration change.

**User benefits.** Feature authors write business steps only; the 7 usages across `Crm`, `Contact`, `Inventory`, `Notes`, `Sales`, `Calendar` and `EmployeeFc` feature files inherit the session.

**Technical context.** Reads `web.table.url`, `username` and `password` from `configuration.properties` through `ConfigurationReader` and performs no assertion; the step is used 7 times, more than any other step in the suite.

| Dependency type | Dependency | Evidence |
|---|---|---|
| Prerequisite feature | F-014 (`web.table.url`, `username`, `password` properties) | `Session.java:14-17` |
| System dependency | `SessionP` locators `id=login`, `id=password`, `//button[.='Log in']`; driver already created by the field initialiser | `SessionP.java:14-21`; `Driver.java:21-45` |
| External dependency | One ERP account valid for both personas' modules | `Session.java:15-16` |
| Integration requirement | `EmployeeP.login()` duplicates this capability with hard-coded credentials, so the bootstrap is not the only authentication path | `EmployeeP.java:59-69` |

### 2.1.4 F-004 CRM Pipeline Management

| Attribute | Value |
|---|---|
| ID / Name | F-004 · CRM Pipeline Management |
| Category / Priority | ERP Module Regression · High |
| Status | In Development — 2 of 4 scenarios failed in the last recorded run and the print scenario asserts nothing |
| Gherkin source | `src/main/resources/features/Crm.feature` — 4 scenarios, tag `@Smoke` (the only tag the default runner selects) |
| Implementation | `step_definitions/Crm.java` (154 lines), `pages/CrmP.java` (28 locators) |

**Overview.** Creates an opportunity in the CRM pipeline, checks the pipeline's total expected revenue, edits opportunity name/revenue/probability and verifies the edited value, drags a pipeline card to the next stage, and registers a customer before printing their profile.

**Business value.** CRM pipeline state drives revenue forecasting; the feature proves that opportunity creation, staged movement (drag and drop) and revenue arithmetic work end to end for a PosManager.

**User benefits.** Any regression that breaks pipeline arithmetic or drag-and-drop staging fails a scenario instead of being discovered in a forecast review.

**Technical context.** Uses the kanban `createButton` (`button[@accesskey='c']`), an autocomplete customer picker, and `close_dialog` to save; expected revenue is asserted as `Integer.parseInt(totalPrice.getText()) + 8 == 89` (`Crm.java:46-56`), opportunity editing targets `o_field_input_125`/`o_field_input_127` (`CrmP.java:52-56`), and the drag is performed with `Actions.clickAndHold().moveToElement().release()` between `div[data-id='1']` and `div[data-id='2']` (`Crm.java:106-119`).

| Dependency type | Dependency | Evidence |
|---|---|---|
| Prerequisite feature | F-003 (authenticated session) | `Crm.feature:7` |
| System dependency | Selenium `Actions` for drag and drop; `@Smoke` tag for default selection | `Crm.java:9-10,108`; `Crm.feature:1` |
| External dependency | ERP instance pre-seeded with at least one customer (`&CC`) and the pipeline stages used as drag endpoints | `CrmP.java:25-26,64-71` |
| Integration requirement | Its `@Smoke` tag couples this feature to the Jenkins pipeline's only executed suite | `CukesRunner.java:18`; `Jenkins:9-15` |

### 2.1.5 F-005 Sales Customer Management

| Attribute | Value |
|---|---|
| ID / Name | F-005 · Sales Customer Management |
| Category / Priority | ERP Module Regression · High |
| Status | In Development — two of three scenarios end without an assertion, so a broken search or a missing warning cannot fail the run |
| Gherkin source | `src/main/resources/features/Sales.feature` — 3 scenarios, no tags |
| Implementation | `step_definitions/Sales.java` (99 lines), `pages/SalesP.java` (20 locators) |

**Overview.** Navigates Sales → Customers, creates a customer named `Lucas` with a postal address and a newly created state/country pair, saves it, then searches for the customer; separate scenarios cover the blank-name validation and the customer-name search.

**Business value.** Customer master data is the prerequisite for every sales order; the feature proves the create-and-find path a sales user depends on, including inline creation of a missing state record.

**User benefits.** A UI change to the customer form or kanban search surfaces as a failed scenario rather than as a data-entry incident.

**Technical context.** Title comparison `"Customers - " + getTitle()` against `"Customers - Odoo"` (`Sales.java:31-37`); inline state creation fills `stateName`/`stateCode` then selects a country (`Sales.java:46-52`); the search (`o_searchview_input`) and warning (`o_notification_manager`) steps only print values (`Sales.java:66-96`).

| Dependency type | Dependency | Evidence |
|---|---|---|
| Prerequisite feature | F-003 | `Sales.feature:10` |
| System dependency | Index-based locators (`o_field_input_470` … `518`) that assume Odoo's generated field ordering | `SalesP.java:26-48` |
| External dependency | ERP instance permitting state/country creation for the logged-in user | `Sales.java:46-52` |
| Integration requirement | None; no assertion output is published beyond the scenario status | `Sales.java:87-96` |

### 2.1.6 F-006 Inventory Product Management

| Attribute | Value |
|---|---|
| ID / Name | F-006 · Inventory Product Management |
| Category / Priority | ERP Module Regression · High |
| Status | In Development — the validation, listing and creation checks call `isDisplayed()` without asserting the result, so they cannot fail |
| Gherkin source | `src/main/resources/features/Inventory.feature` — 4 scenarios, no tags |
| Implementation | `step_definitions/Inventory.java` (63 lines), `pages/InventoryP.java` (8 locators) |

**Overview.** Reaches Inventory → Products → Create, creates a product named `IBM`, saves it, verifies the product appears in the listing, and verifies that saving with an empty name produces the ERP's `The following fields are invalid:` notification.

**Business value.** Product records carry cost and sale prices and barcodes; the mandatory-name rule protects catalogue integrity, so both the happy path and the rejection path are required regression coverage.

**User benefits.** Inventory data errors are caught before they reach purchasing or sales documents.

**Technical context.** Title comparison in `user_see_the_products` discards its boolean (`Inventory.java:26-29`); the error, product-list and created-product checks are unasserted `isDisplayed()` calls (`Inventory.java:42-60`); the product name field is `id=o_field_input_479` and the listing check looks for a hard-coded `span[.='EY']` (`InventoryP.java:29-36`).

| Dependency type | Dependency | Evidence |
|---|---|---|
| Prerequisite feature | F-003 | `Inventory.feature:9` |
| System dependency | Waits of 20 s around the products view | `Inventory.java:13,22,38` |
| External dependency | ERP instance with an existing product whose kanban title is `EY` for the listing assertion to be meaningful | `InventoryP.java:32-33` |
| Integration requirement | Shares no page object with other modules except through the driver | `InventoryP.java:1-12` |

### 2.1.7 F-007 Contact Management

| Attribute | Value |
|---|---|
| ID / Name | F-007 · Contact Management |
| Category / Priority | ERP Module Regression · Medium |
| Status | In Development — edit and print scenarios end in unasserted clicks and the delete assertion compares an action-menu label to `"Deleted"` |
| Gherkin source | `src/main/resources/features/Contact.feature` — 4 scenarios, no tags; the feature title duplicates `Inventory.feature` |
| Implementation | `step_definitions/Contacts.java` (105 lines), `pages/ContactsP.java` (16 locators) |

**Overview.** Opens the Contacts module, creates a contact with name, street, phone and email, deletes a contact from the list view through the Action menu, edits the first kanban contact, and prints due payments from the contact form.

**Business value.** Contacts are shared master data reused by sales, CRM and accounting documents; create/edit/delete coverage protects the record lifecycle that other modules read.

**User benefits.** Field-level regressions in the address block or the print menu appear as scenario failures with an attached screenshot.

**Technical context.** Five `Thread.sleep(3000)` calls pace the module and list transitions (`Contacts.java:19,25,57,64,98`); deletion reads `deleteInput.getText()` (`//a[@data-index='3']`) and compares it to `"Deleted"` (`Contacts.java:72-77`); the print dropdown is a class-based `open` selector (`ContactsP.java:56-61`).

| Dependency type | Dependency | Evidence |
|---|---|---|
| Prerequisite feature | F-003 (session) and the module step `User is at Contact dashboard` | `Contact.feature:5-6` |
| System dependency | 20 s explicit waits plus fixed sleeps; index-based checkbox `(//div[@class='o_checkbox']/input)[12]` | `Contacts.java:15,19`; `ContactsP.java:38-39` |
| External dependency | At least twelve contacts in the list for the checkbox index to exist | `ContactsP.java:38-39` |
| Integration requirement | Its only recorded execution came from a branch whose scenario carried a `@Dash` tag absent from the current file | `target/cucumber.json` |

### 2.1.8 F-008 Calendar Event Management

| Attribute | Value |
|---|---|
| ID / Name | F-008 · Calendar Event Management |
| Category / Priority | ERP Module Regression · Medium |
| Status | Completed — every scenario asserts on a title, a formatted date label or event text |
| Gherkin source | `src/main/resources/features/Calendar.feature` — 4 scenarios, feature tag `@Calendar` |
| Implementation | `step_definitions/Calendar.java` (204 lines, the largest glue class), `pages/CalendarP.java` (21 locators) |

**Overview.** Switches the calendar between Day, Week and Month views, verifies the view label for the current date and month, creates an event in a daily time box and edits the created event's text.

**Business value.** The feature file states why the module matters: team members plan a shared agenda, so conflicting or invisible events are a business risk (`Calendar.feature:5-8`).

**User benefits.** The most assertion-dense feature in the suite returns three independent checks per run — view label, event creation text and post-edit persistence.

**Technical context.** Builds the expected label from the calendar DOM (`data-month`, `data-year`, `ui-state-highlight`) through a 12-branch month `switch`, producing `Meetings (<Month> <day>, <year>)` for the day view and `Meetings (<Month> <year>)` for the month view (`Calendar.java:49-158`); asserts the page title `Meetings - Odoo` (`Calendar.java:41-47`); event creation asserts the rendered note equals the input string (`Calendar.java:166-175`).

| Dependency type | Dependency | Evidence |
|---|---|---|
| Prerequisite feature | F-003 | `Calendar.feature:9` |
| System dependency | `@Calendar` tag for selective execution; two 3 s sleeps around label reads | `Calendar.feature:1`; `Calendar.java:99,155` |
| External dependency | ERP calendar rendering the current period, with the marketing/meetings view as default | `CalendarP.java:13-14,37-38` |
| Integration requirement | `dateBox` uses a hard-coded table-cell index `(//td[@class='fc-widget-content'])[29]`, coupling the feature to the widget layout | `CalendarP.java:40-41` |

### 2.1.9 F-009 Notes Management

| Attribute | Value |
|---|---|
| ID / Name | F-009 · Notes Management |
| Category / Priority | ERP Module Regression · Medium |
| Status | Completed — creation and stage movement assert message text and column content |
| Gherkin source | `src/main/resources/features/Notes.feature` — 3 scenarios, no tags; the feature title duplicates `Login.feature` |
| Implementation | `step_definitions/Notes.java` (88 lines), `pages/NotesP.java` (10 locators) |

**Overview.** Creates a note with a tag and a rich-text description, edits an existing note's description, and moves a note card from the New column to the Today column.

**Business value.** Notes are the ERP's lightweight activity tracker; the New → Today drag models the workflow that turns an idea into scheduled work.

**User benefits.** The kanban drag interaction — the most fragile UI pattern in the suite — is covered by an assertion on the destination column's text.

**Technical context.** Asserts the flash message `Note created` (`Notes.java:49-54`), re-opens the Notes module and asserts its link is displayed after an edit (`Notes.java:69-74`), and drags `div[data-id='1193']` onto `div[data-id='1194']` with `Actions`, then asserts the target text equals `Today` (`Notes.java:76-88`). The edit path reuses `InventoryP.saveBtn` rather than a Notes locator (`Notes.java:16,65`).

| Dependency type | Dependency | Evidence |
|---|---|---|
| Prerequisite feature | F-003 | `Notes.feature:8` |
| System dependency | An existing note titled `BDD Approach Framework with Cucumber` must be present for the edit scenario | `NotesP.java:35-36` |
| External dependency | ERP Notes kanban with a `New` and a `Today` stage whose record ids are 1193/1194 | `NotesP.java:38-42` |
| Integration requirement | Cross-module reuse of `InventoryP` couples Notes to the Inventory page object | `Notes.java:6,16` |

### 2.1.10 F-010 Employee Management

| Attribute | Value |
|---|---|
| ID / Name | F-010 · Employee Management |
| Category / Priority | ERP Module Regression · Medium |
| Status | In Development — the edit verification step only re-opens the Employees module, so a wrong edit still passes |
| Gherkin source | `src/main/resources/features/EmployeeFc.feature` — 4 scenarios, feature tag `@UPGN-344`, scenario tags `@UPGN-340` … `@UPGN-343` |
| Implementation | `step_definitions/EmployeeStage.java` (112 lines, 8 sleeps), `pages/EmployeeP.java` (15 locators) |

**Overview.** Moves through the Employees → Challenges → Departments stages asserting each page title, creates employees by name, asserts the `Employee created` message and the listing, then edits an employee's name.

**Business value.** Employee records feed departments and appraisal badges; the module also proves that Odoo's side-menu stage navigation preserves state, which is a common breakage point in ERP upgrades.

**User benefits.** Issues `@UPGN-340` through `@UPGN-344` each map to a verifiable scenario, so status reporting per issue needs no manual interpretation.

**Technical context.** Titles asserted as `Employees - Odoo` and `Departments - Odoo`, with a 7 s sleep before the departments assertion (`EmployeeStage.java:28-56`); the created message is asserted as displayed (`EmployeeStage.java:76-82`); the edit step logs in through `EmployeeP.login()` with hard-coded `posmanager50@info.com` / `posmanager` and sets the name to `Sterling` (`EmployeeP.java:59-63`; `EmployeeStage.java:91-105`).

| Dependency type | Dependency | Evidence |
|---|---|---|
| Prerequisite feature | F-014 (`url` property) and the duplicated credential path in `EmployeeP` rather than F-003 | `EmployeeStage.java:24,60,93` |
| System dependency | `EmplTitle` property for the title wait; `o_field_input_678` for the edited name | `EmployeeStage.java:31`; `EmployeeP.java:56-57` |
| External dependency | ERP instance where `posmanager50@info.com` exists and may create employees | `EmployeeP.java:59-63` |
| Integration requirement | Issue-key tags make this the only feature whose scenarios are individually traceable to Jira | `EmployeeFc.feature:1,7,15,25,35` |

### 2.1.11 F-011 Tag-Driven Suite Selection and Execution

| Attribute | Value |
|---|---|
| ID / Name | F-011 · Tag-Driven Suite Selection and Execution |
| Category / Priority | Test Execution and Selection · High |
| Status | In Development — Surefire includes `**/CukesRunner*.java` but no test-classes are produced, so the default `mvn clean test` compiles no runner |
| Gherkin source | Not a Gherkin feature; governs which scenarios run |
| Implementation | `runners/CukesRunner.java` (25 lines), `pom.xml:17-30`, tag vocabulary in the feature files |

**Overview.** A single JUnit-Cucumber runner declares the feature directory, the glue package, the tag filter and the report plugins, and is the only class Surefire is told to include.

**Business value.** One entry point per suite means a reviewer can tell from the runner which scenarios a pipeline run will exercise, and rerouting a run to another suite is a one-line change.

**User benefits.** A tester selects `@Smoke`, `@Login`, `@LogOut` or `@Calendar` to run a slice of the suite without editing Gherkin.

**Technical context.** `@RunWith(Cucumber.class)` with `features = "src/main/resources/features"`, `glue = "com/testinium/step_definitions"`, `dryRun = false` and `tags = "@Smoke"` (`CukesRunner.java:7-20`); Surefire is configured `parallel=methods`, `useUnlimitedThreads=true`, `testFailureIgnore=true` (`pom.xml:22-25`). Five of ten feature files carry no tag at all, so they are unreachable by any tag expression.

| Dependency type | Dependency | Evidence |
|---|---|---|
| Prerequisite feature | F-014 (glue and page objects need a driver and configuration) | `Driver.java:21-45` |
| System dependency | Maven Surefire 3.0.0-M5, Cucumber 7.2.3/7.3.4, JUnit 4.13.2 | `pom.xml:17-30,53-80` |
| External dependency | A Maven and JDK 8 toolchain, as listed in the README prerequisites | `README.md:45-53` |
| Integration requirement | `@Smoke` in the runner must match a tag in a feature file; today only `Crm.feature:1` qualifies | `CukesRunner.java:18`; `Crm.feature:1` |

### 2.1.12 F-012 Failure Evidence and Multi-Format Reporting

| Attribute | Value |
|---|---|
| ID / Name | F-012 · Failure Evidence and Multi-Format Reporting |
| Category / Priority | Observability and Reporting · High |
| Status | Completed — all four outputs and the screenshot hook exist and have produced artifacts |
| Gherkin source | Not a Gherkin feature; applies to every scenario |
| Implementation | `step_definitions/Hooks.java` (20 lines), `CukesRunner.java:9-14`, `Jenkins:15-17`, `target/` |

**Overview.** After every scenario the hook checks the outcome, attaches a PNG of the failing screen, and quits the browser; the runner emits an HTML report, a JSON report, a rerun list and a PrettyReports site, and Jenkins aggregates the JSON into its Cucumber view.

**Business value.** Failure triage starts from the failing screen instead of a stack trace, and the JSON artifact is the machine-readable record the pipeline publishes.

**User benefits.** A reviewer can open one HTML report, or four different consumers can read the same run; screenshots remove the need to reproduce failures locally before understanding them.

**Technical context.** `@After teardownScenario(Scenario scenario)` captures `TakesScreenshot` bytes only when `scenario.isFailed()`, names the attachment after the scenario, and always calls `Driver.closeDriver()` (`Hooks.java:11-18`); plugins write `target/cucumber-reports.html`, `target/cucumber.json`, `target/rerun.txt` and `target/cucumber` (`CukesRunner.java:9-14`); the Jenkins step consumes `**/*.json` with alphabetical sorting (`Jenkins:15-17`).

| Dependency type | Dependency | Evidence |
|---|---|---|
| Prerequisite feature | F-014 (a live driver is needed to capture a screenshot) | `Hooks.java:14` |
| System dependency | `me.jvt.cucumber:reporting-plugin` 7.2.0, Cucumber HTML/JSON/rerun plugins | `pom.xml:66-70`; `CukesRunner.java:10-13` |
| External dependency | Jenkins Cucumber plugin for the published view | `Jenkins:15-17` |
| Integration requirement | The JSON format is the contract with Jenkins; changing plugins silently changes what the pipeline renders | `Jenkins:16` |

### 2.1.13 F-013 Failed-Scenario Replay

| Attribute | Value |
|---|---|
| ID / Name | F-013 · Failed-Scenario Replay |
| Category / Priority | Test Execution and Selection · Medium |
| Status | Completed — runner and rerun output exist; the last run's location is recorded in `target/rerun.txt` |
| Gherkin source | Not a Gherkin feature; consumes the rerun list produced by any previous run |
| Implementation | `runners/FailedTestRunner.java` (15 lines), `target/rerun.txt` |

**Overview.** A second runner points its `features` attribute at `@target/rerun.txt` so that only the scenarios that failed last time are re-executed.

**Business value.** Shortens the loop between a failed nightly run and a fix verification, and keeps the evidence trail attached to the same scenario locations.

**User benefits.** A tester re-runs the broken subset instead of the whole suite; the committed rerun file shows the outstanding failure (`file:src/main/resources/features/Crm.feature:9:24`).

**Technical context.** `@CucumberOptions(glue = "com/testinium/step_definitions", features = "@target/rerun.txt")` with no tag filter and no plugins of its own (`FailedTestRunner.java:9-12`); it is outside the Surefire include pattern, so it runs only when invoked explicitly.

| Dependency type | Dependency | Evidence |
|---|---|---|
| Prerequisite feature | F-011 (a prior run must have written the rerun file) and F-012 (the `rerun` plugin creates it) | `CukesRunner.java:12`; `target/rerun.txt` |
| System dependency | Cucumber's `file:` rerun format resolved relative to the working directory | `target/rerun.txt` |
| External dependency | None | `FailedTestRunner.java:1-5` |
| Integration requirement | Not part of the Jenkins pipeline, which invokes `mvn clean test` only | `Jenkins:9-14` |

### 2.1.14 F-014 Externalized Runtime Configuration and Browser Lifecycle

| Attribute | Value |
|---|---|
| ID / Name | F-014 · Externalized Runtime Configuration and Browser Lifecycle |
| Category / Priority | Configuration and Environment · Critical |
| Status | In Development — the properties file is not in the repository and the `firefox` branch provisions Chrome's driver |
| Gherkin source | Not a Gherkin feature; every scenario depends on it |
| Implementation | `utilities/ConfigurationReader.java` (29 lines), `utilities/Driver.java` (57 lines) |

**Overview.** Loads a `configuration.properties` file from the working directory once per JVM and exposes typed-free lookups; creates exactly one browser per thread on first use, maximises it, applies a 10 s implicit wait and quits it on teardown.

**Business value.** Environment choices (URL, browser, credentials, expected title) live outside compiled code, so the same artifact can target another instance or browser without a rebuild.

**User benefits.** A tester changes `browser=chrome` to `firefox` or repoints `web.table.url` without touching Java; parallel Surefire threads each get an isolated browser because the driver is thread-scoped.

**Technical context.** `InheritableThreadLocal<WebDriver>` with a private constructor and a `closeDriver()` that quits and removes the thread's driver (`Driver.java:13-55`); `WebDriverManager.chromedriver().setup()` is called in both the `chrome` and the `firefox` branch, and there is no `default` case (`Driver.java:29-42`); the properties are loaded in a static block that only prints the `IOException` when the file is missing (`ConfigurationReader.java:11-25`). Six keys are consumed: `browser`, `web.table.url`, `url`, `username`, `password`, `EmplTitle`.

| Dependency type | Dependency | Evidence |
|---|---|---|
| Prerequisite feature | None — this is the root of the dependency graph | `Driver.java:21-45` |
| System dependency | `webdrivermanager` 5.1.0, `selenium-java` 3.141.59, a locally installed browser binary | `pom.xml:36-46`; `Driver.java:30-41` |
| External dependency | `configuration.properties` in the process working directory — absent from the repository | `ConfigurationReader.java:14`; `git ls-files` |
| Integration requirement | Property names are an interface shared with step definitions; renaming a key silently yields `null` | `LoginSD.java:22`; `Session.java:14-17`; `EmployeeStage.java:24,31` |

### 2.1.15 F-015 Continuous Integration Execution

| Attribute | Value |
|---|---|
| ID / Name | F-015 · Continuous Integration Execution |
| Category / Priority | Delivery and CI · High |
| Status | In Development — `testFailureIgnore=true` decouples build status from test outcome, so a green pipeline is not a passing suite |
| Gherkin source | Not a Gherkin feature; runs the suite unattended |
| Implementation | `Jenkins` (17 lines, scripted pipeline), `image/Jenkins-Cucumber-Reports.png`, `image/Jira-Test-Exectuion.png` |

**Overview.** A three-stage Jenkins pipeline clones the repository, runs `mvn clean test` through `sh` on Unix or `bat` on Windows, then builds the Cucumber report from every JSON file in the workspace.

**Business value.** Turns the suite into a repeatable delivery gate whose result can be read by people who never run Maven locally, and publishes the same reports the README screenshots show.

**User benefits.** Nightly or per-commit feedback with a browsable history in Jenkins; QA no longer has to run the suite on a workstation to see whether the ERP is healthy.

**Technical context.** `node { }` with `stage('Clone code')` (git clone of `Upgenix-QA.git`), `stage('Run tests')` (`isUnix()` branch), and `stage('Generate report')` calling `cucumber` with `fileIncludePattern: '**/*.json'`, `sortingMethod: 'ALPHABETICAL'` and every count parameter set to `-1` (`Jenkins:1-17`).

| Dependency type | Dependency | Evidence |
|---|---|---|
| Prerequisite feature | F-011 (a runnable entry point), F-012 (JSON the report step consumes) | `Jenkins:9-17` |
| System dependency | Jenkins with the Cucumber plugin; a pre-provisioned agent with JDK 8, Maven and a browser | `Jenkins:15-17`; `README.md:45-53` |
| External dependency | GitHub repository reachable by the agent — cloned from `Upgenix-QA.git`, while the README points at `Testinium-QA.git` | `Jenkins:3`; `README.md:59` |
| Integration requirement | Jira is not integrated by code; results reach it manually, as the README screenshot illustrates | `README.md:163-165` |


## 2.2 Functional Requirements Tables

Each requirement below is testable as written: its acceptance criteria describe an observable outcome that the current code either produces or demonstrably fails to produce. Where the code deviates from the stated requirement, the deviation is recorded in the acceptance criteria or in the technical table rather than silently corrected. Columns are limited to four per table; the third and fourth columns group the technical and validation attributes named in the requirement standard.

Priority uses MoSCoW (Must-Have / Should-Have / Could-Have); complexity uses High / Medium / Low.

### 2.2.1 F-001 Login and Credential Validation — Requirements

| Requirement ID | Description | Acceptance criteria | Priority · Complexity |
|---|---|---|---|
| F-001-RQ-001 | Open the ERP login page at the configured URL | After the Given step, inputs `name=login` and `name=password` are present and accept text; no assertion is made, so the observable signal is the absence of a `NoSuchElementException` in the following step | Must-Have · Low |
| F-001-RQ-002 | Authenticate a valid persona account and reach the dashboard | After `User clicks the login button` with a row from the `@SalesManager` or `@PosManager` table, `#oe_main_menu_navbar` is visible and `driver.getTitle()` equals `Odoo` | Must-Have · Medium |
| F-001-RQ-003 | Reject invalid credentials | After submitting a wrong username, a wrong password, or both, the element with class `alert` is displayed | Must-Have · Low |
| F-001-RQ-004 | Show the browser validation message when a credential field is empty | The scenario enters the password value into the *username* field, leaving the password empty, and asserts the `validationMessage` of the `login` field equals `Veuillez renseigner ce champ.` — the assertion reads the filled field, so the check does not observe the empty one (`LoginSD.java:54-58`, `Login.feature:87-89`) | Must-Have · Low |
| F-001-RQ-005 | Submit the login form with the keyboard Enter key | Entering both credentials and pressing Enter authenticates and shows the dashboard. Not implemented: `User clicks the enter button` calls `loginP.button.click()`, so no key event is sent (`LoginSD.java:65-68`) | Should-Have · Low |
| F-001-RQ-006 | Mask the password as it is typed | After typing a password, the password input's `type` attribute equals `password` (`LoginSD.java:60-63`) | Should-Have · Low |
| F-001-RQ-007 | Navigate to the reset-password page from the login form | Stated only as comment `#4- User land on the ‘reset password’ page` (`Login.feature:102`) with a locator `//a[.='Reset Password']` (`LoginP.java:22-23`); no scenario or binding exists — status Proposed | Could-Have · Low |

| Requirement ID | Inputs, output and performance criteria | Data requirements | Business, data-validation, security and compliance rules |
|---|---|---|---|
| F-001-RQ-001 | Input: `web.table.url` from configuration. Output: rendered login form in the browser. Performance: navigation bounded only by the 10 s implicit wait (`Driver.java:34`); no page-load timeout is declared | URL string; no data fixture is created | Rule: the URL is never hard-coded. Security: the URL comes from an uncommitted file. Validation: a missing property yields `null` and a `NullPointerException`-free no-op navigation |
| F-001-RQ-002 | Input: 19 example rows (13 `@SalesManager`, 6 `@PosManager`). Output: JUnit assertion result plus attached screenshot on failure. Performance: 3 s `WebDriverWait` for the dashboard element (`LoginSD.java:17`) | Plaintext usernames and passwords committed in `Login.feature:20-54` | Rule: two of the ERP's five user types are covered. Validation: exact title match `Odoo`. Security: shared test credentials are readable in source control; no secret store is used. Compliance: none recorded |
| F-001-RQ-003 | Input: 10 invalid example rows including malformed usernames (`salesm27aners@info.com`) and invalid passwords. Output: visibility assertion on `alert` | No fixture data | Rule: both "valid user + wrong password" and "wrong user + valid password" must fail. Validation: existence of the alert element only — message text is not checked |
| F-001-RQ-004 | Input: the password value typed into the username field. Output: `assertEquals` of the DOM `validationMessage` | French locale required for the expected string | Rule: HTML5 client-side validation is what is asserted, not a server response. Validation: reads the wrong field, so the requirement is not reliably verified |
| F-001-RQ-005 | Input: two credentials. Output: dashboard assertion. Performance: not exercised | None | Rule: keyboard submission must be distinguishable from button submission. Validation: absent — the duplicate binding makes the scenario indistinguishable from F-001-RQ-002 |
| F-001-RQ-006 | Input: one password per persona. Output: `type` attribute comparison | None | Rule: masking must be the default rendering. Validation: attribute equality, independent of the value typed |
| F-001-RQ-007 | Input: click on `Reset Password`. Output: reset page. Not implemented | None | Rule: recorded in the feature file as a numbered item; left as a comment when the suite was authored |

### 2.2.2 F-002 Logout and Session Invalidation — Requirements

| Requirement ID | Description | Acceptance criteria | Priority · Complexity |
|---|---|---|---|
| F-002-RQ-001 | Log out from an authenticated session | With the user menu `.o_user_menu` visible, clicking `//a[.='Log out']` leaves the page title equal to `Login | Best solution for startups` (`LogOutSD.java:23-28`) | Must-Have · Low |
| F-002-RQ-002 | Prevent the browser back button from restoring the session | After logout, `navigate().back()` displays the warning element `div.o_dialog_warning.modal-body` (`LogOutSD.java:30-34`) | Must-Have · Medium |
| F-002-RQ-003 | Exercise logout for both personas | Both outlines supply three accounts per persona (`Logout.feature:21-33`) and each row reaches the login title assertion | Should-Have · Low |

| Requirement ID | Inputs, output and performance criteria | Data requirements | Business, data-validation, security and compliance rules |
|---|---|---|---|
| F-002-RQ-001 | Input: account row, then two clicks. Output: title equality assertion. Performance: 3 s wait on the menu, implicit 10 s thereafter | Six credential rows, plaintext | Rule: logout is reachable from the dashboard without navigation. Security: the check that the session ends is the point of the requirement. Compliance: none recorded |
| F-002-RQ-002 | Input: `navigate().back()`. Output: warning dialog visibility. Performance: default page-load timeout only | None | Rule: browser history must not re-authenticate. Validation: dialog visibility; the message text is not asserted |
| F-002-RQ-003 | Input: `@SalesManager` / `@PosManager` example tables. Output: per-row scenario status | Credentials shared with F-001 | Rule: role parity for session termination. Validation: identical assertions for both personas |

### 2.2.3 F-003 Shared Authenticated Session Bootstrap — Requirements

| Requirement ID | Description | Acceptance criteria | Priority · Complexity |
|---|---|---|---|
| F-003-RQ-001 | Provide one reusable step that authenticates from configuration | The step `User login to test other features` opens `web.table.url`, types `username` and `password`, and clicks `//button[.='Log in']` (`Session.java:12-18`); success is proven by the next business step, not by the step itself | Must-Have · Low |
| F-003-RQ-002 | Remove duplicated credential tables from module features | The step text is bound exactly once and used in 7 feature files (`Crm`, `Contact`, `Inventory`, `Notes`, `Sales`, `Calendar`, `EmployeeFc`), none of which contains a credential `Examples` table | Should-Have · Low |

| Requirement ID | Inputs, output and performance criteria | Data requirements | Business, data-validation, security and compliance rules |
|---|---|---|---|
| F-003-RQ-001 | Input: three configuration properties. Output: authenticated browser state. Performance: implicit 10 s plus the page's own load time; no explicit wait | One account valid for all module features | Rule: module features must never embed credentials. Security: credentials move from Gherkin into an uncommitted properties file — a partial improvement that is defeated by `EmployeeP.login()` |
| F-003-RQ-002 | Input: none. Output: single binding serving 7 feature files | None | Rule: one authentication path for module regression. Validation: two other authentication paths exist (`LoginSD` and `EmployeeP.login()`), so the rule holds only for module features |

### 2.2.4 F-004 CRM Pipeline Management — Requirements

| Requirement ID | Description | Acceptance criteria | Priority · Complexity |
|---|---|---|---|
| F-004-RQ-001 | Create an opportunity in the CRM pipeline | From the CRM dashboard, the create dialog accepts an opportunity title, a customer picked from the autocomplete, and an expected revenue, then `close_dialog` saves it (`Crm.java:34-44`) | Must-Have · High |
| F-004-RQ-002 | Compute the pipeline total from the new opportunity | `Integer.parseInt(totalPrice.getText()) + 8` equals `89` (`Crm.java:46-56`); the comparison failed in the last recorded run with `expected:<8> but was:<89>` | Must-Have · High |
| F-004-RQ-003 | Edit opportunity name, expected revenue and probability | Editing through `accesskey='a'`, writing the three values and saving through `accesskey='s'` results in the kanban card showing the new name; the recorded run failed with `NoSuchElementException` on `//input[@id='o_field_input_125']` | Must-Have · High |
| F-004-RQ-004 | Move a pipeline card between stages by drag and drop | `Actions.clickAndHold(div[data-id='1'])…moveToElement(div[data-id='2'])…release()` leaves the second stage's card text equal to `test` (`Crm.java:106-130`) | Should-Have · High |
| F-004-RQ-005 | Register a customer and print their profile | The customer create dialog saves a new name, the search field accepts a query, and the print menu's due-payment entry can be clicked (`Crm.java:132-153`); no assertion follows the print action, so the requirement cannot fail | Should-Have · Medium |

| Requirement ID | Inputs, output and performance criteria | Data requirements | Business, validation, security and compliance rules |
|---|---|---|---|
| F-004-RQ-001 | Input: title `test` + Enter, customer `&CC`, revenue `8`, third priority link. Output: new kanban card. Performance: 2 s explicit waits (`Crm.java:18`), several 2 s pauses during the drag | Requires a pre-existing customer named `&CC` and four configured stages | Rule: opportunity creation must round-trip through the UI. Security: standard ERP login; no elevation. Compliance: none recorded |
| F-004-RQ-002 | Input: the card's total text. Output: integer assertion. Performance: none asserted | Pipeline containing the card at `data-id='1'` | Rule: the assertion hard-codes `89`, so it only holds for a pipeline whose other opportunities total 81. Data validation: `Integer.parseInt` will throw on a formatted total |
| F-004-RQ-003 | Input: opportunity/revenue/probability strings from the outline. Output: card title assertion. Performance: 2 s waits | Field ids are Odoo-generated and change between instances | Rule: edits persist. Validation: only the title is re-read; revenue and probability are not verified. Maintenance risk: id-based locators |
| F-004-RQ-004 | Input: two drag endpoints. Output: destination card text assertion. Performance: 2 s pauses plus a 2 s sleep | Two adjacent stages must exist | Rule: stage transition by drag must persist. Validation: card text only, not the stage's monetary total |
| F-004-RQ-005 | Input: customer name `Test`, search term `aa`, then print → due payments. Output: clicks only. Performance: 2 s waits | A customer record matching the search term | Rule: a printed artefact is produced. Validation: absent — no assertion detects a missing print action |

### 2.2.5 F-005 Sales Customer Management — Requirements

| Requirement ID | Description | Acceptance criteria | Priority · Complexity |
|---|---|---|---|
| F-005-RQ-001 | Reach the Customers kanban from the Sales dashboard | Clicking `Sales` then the Customers menu item leaves the title equal to `Customers - Odoo`; the check compares a title composed from `getTitle()` with a literal (`Sales.java:25-38`) | Must-Have · Low |
| F-005-RQ-002 | Create a customer with address, state and country | The create form accepts a name and address, an inline "Create and Edit…" state with name `Albania` and code `78`, and a country selection, then saves (`Sales.java:40-63`) | Must-Have · High |
| F-005-RQ-003 | Find a created customer through the kanban search bar | Typing a name into `o_searchview_input` and pressing Enter leaves a kanban card whose title equals the name; currently the step prints `actualName`/`expectedName` and asserts nothing (`Sales.java:66-78`) | Must-Have · Medium |
| F-005-RQ-004 | Reject a customer saved with an empty name | Saving with no name displays the notification `The following fields are invalid:`; currently the step prints both values without asserting (`Sales.java:87-96`) | Should-Have · Low |

| Requirement ID | Inputs, output and performance criteria | Data requirements | Business, validation, security and compliance rules |
|---|---|---|---|
| F-005-RQ-001 | Input: two menu clicks. Output: title equality. Performance: 4 s explicit waits (`Sales.java:17`) | None | Rule: navigation must reach the customer list. Validation: the literal is derived from the live title, so the assertion passes whenever the prefix is `Customers - ` — a weak check |
| F-005-RQ-002 | Input: name `Lucas`, address `1 boulevard auguste rodin 75000`, state `Albania`/`78`, one country. Output: saved record. Performance: 4 s waits around each control | Requires permission to create states and countries | Rule: a missing state must be creatable inline. Data validation: none — arbitrary strings are accepted. Security: creates reference data inside the instance under test |
| F-005-RQ-003 | Input: search term. Output: intended card-title comparison. Performance: 4 s waits | A customer created earlier in the run or pre-existing | Rule: the search must return the new record. Validation: absent — a broken search yields a green scenario |
| F-005-RQ-004 | Input: save with empty name. Output: intended notification comparison. Performance: 4 s waits | None | Rule: the required-field rule must be enforced. Validation: absent — `warning` text is printed, not compared |

### 2.2.6 F-006 Inventory Product Management — Requirements

| Requirement ID | Description | Acceptance criteria | Priority · Complexity |
|---|---|---|---|
| F-006-RQ-001 | Reach the product create form through Inventory → Products → Create | The products view opens and the kanban "new" control is clickable (`Inventory.java:15-34`) | Must-Have · Low |
| F-006-RQ-002 | Create a product with a name and save it | Typing `IBM` into `id=o_field_input_479` and saving leaves a form whose required-name field is displayed (`Inventory.java:36-60`) | Must-Have · Medium |
| F-006-RQ-003 | Reject a product saved without a name | Saving an empty product form displays the `o_notification_manager` element; the current step calls `isDisplayed()` without asserting the result (`Inventory.java:42-45`) | Must-Have · Low |
| F-006-RQ-004 | List the created product in the Products module | Re-entering Products shows the product; the check looks for a hard-coded `span[.='EY']` and does not assert (`Inventory.java:52-55`, `InventoryP.java:32-33`) | Should-Have · Medium |

| Requirement ID | Inputs, output and performance criteria | Data requirements | Business, validation, security and compliance rules |
|---|---|---|---|
| F-006-RQ-001 | Input: two menu clicks. Output: products list view. Performance: 20 s explicit waits (`Inventory.java:13`) | None | Rule: the module must be reachable from the dashboard. Validation: the "User see the products" step evaluates a title comparison and discards it (`Inventory.java:26-29`) |
| F-006-RQ-002 | Input: product name `IBM`. Output: saved product form. Performance: 20 s wait on the save control | No price, barcode or picture is set despite the feature's stated intent | Rule: name is the only mandatory field exercised. Data validation: none |
| F-006-RQ-003 | Input: save with empty name. Output: intended error assertion. Performance: 20 s wait | None | Rule: mandatory-field enforcement. Validation: absent; the boolean result is discarded |
| F-006-RQ-004 | Input: re-open Products. Output: intended listing assertion. Performance: 20 s waits | An existing product titled `EY` | Rule: created records must appear in the list. Validation: absent, and the locator is data-dependent |

### 2.2.7 F-007 Contact Management — Requirements

| Requirement ID | Description | Acceptance criteria | Priority · Complexity |
|---|---|---|---|
| F-007-RQ-001 | Create a contact with name, street, phone and email | After filling the four inputs and saving, the module link is re-clickable and the save confirmation `Ok` is clicked (`Contacts.java:23-52`) | Must-Have · Medium |
| F-007-RQ-002 | Delete a contact from the list view through the Action menu | Selecting the list view, choosing the twelfth contact and the Action menu's delete entry leaves the record deleted; the assertion compares the *menu label* to `Deleted` (`Contacts.java:54-77`) | Must-Have · Medium |
| F-007-RQ-003 | Edit an existing contact | Opening the first kanban contact, pressing `editBtn` and saving changes leaves the updated values in the record; the step currently ends by re-opening the module (`Contacts.java:85-88`) | Should-Have · Medium |
| F-007-RQ-004 | Print due payments for a contact | The print dropdown opens and the due-payments entry is clicked (`Contacts.java:95-104`); no assertion follows, so a broken print action cannot fail the scenario | Could-Have · Low |

| Requirement ID | Inputs, output and performance criteria | Data requirements | Business, validation, security and compliance rules |
|---|---|---|---|
| F-007-RQ-001 | Input: name `&Dustin`, street `Haussman`, phone `+99999999999`, email `abcd@info.com`. Output: created record. Performance: five 3 s sleeps (`Contacts.java:19,25,57,64,98`) | One example row | Rule: the address block must be persisted. Data validation: none; the `&` prefix in the name is deliberate for ordering. Security: personal-style data is synthetic. Compliance: none recorded |
| F-007-RQ-002 | Input: checkbox index, action dropdown, delete entry. Output: intended deletion assertion. Performance: 3 s sleeps; 20 s explicit waits | At least twelve contacts in the list | Rule: deletion is possible from the list view. Validation: `assertEquals(deleteInput.getText(), "Deleted")` compares an action label, so it cannot prove deletion |
| F-007-RQ-003 | Input: first kanban card, edit button, four fields. Output: intended update assertion. Performance: 20 s waits | One existing contact | Rule: edits are limited to the fields shown. Validation: absent |
| F-007-RQ-004 | Input: print dropdown, due-payment entry. Output: intended downloaded file. Performance: 3 s sleep before the menu | An existing contact and at least one due payment | Rule: printing must produce a document. Validation: absent — no file presence or content is checked |

### 2.2.8 F-008 Calendar Event Management — Requirements

| Requirement ID | Description | Acceptance criteria | Priority · Complexity |
|---|---|---|---|
| F-008-RQ-001 | Switch between Day, Week and Month views | Clicking each of `//button[.='Day']`, `'Week'`, `'Month'` leaves the calendar container displayed and the title equal to `Meetings - Odoo` (`Calendar.java:17-47`) | Must-Have · Low |
| F-008-RQ-002 | Show the correct period label for the selected view | The day view's breadcrumb equals `Meetings (<Month> <day>, <year>)` and the month view's equals `Meetings (<Month> <year>)`, both derived from the calendar DOM's `data-month`, `data-year` and highlight cell (`Calendar.java:49-158`) | Must-Have · High |
| F-008-RQ-003 | Create an event by clicking a daily time box | Clicking a time cell opens the event dialog, and entering a summary and pressing create leaves the rendered event text equal to the summary typed (`Calendar.java:160-175`) | Must-Have · Medium |
| F-008-RQ-004 | Edit a created event and save | Selecting the created event, pressing edit, replacing the text with `Hello My Friends` and saving persists the change (`Calendar.java:177-201`) | Should-Have · Medium |

| Requirement ID | Inputs, output and performance criteria | Data requirements | Business, validation, security and compliance rules |
|---|---|---|---|
| F-008-RQ-001 | Input: three view buttons. Output: title assertion. Performance: 2 s waits, 3 s sleep | Calendar module visible on the dashboard | Rule: all three views must remain functional. Validation: title only; view content is not compared |
| F-008-RQ-002 | Input: `data-month`, `data-year`, highlighted day cell. Output: formatted-string equality. Performance: 3 s sleeps before each label read | Localised month names in English must be rendered | Rule: the label must reflect the selected period. Data validation: month index converted with a 12-branch `switch`, so a locale change breaks the expectation |
| F-008-RQ-003 | Input: event summary `Test` / `Test test`. Output: rendered note text equality | A time cell at index 29 must exist in the rendered grid | Rule: an event can be created from the time grid. Validation: summary text only; attendees, times and duration are not checked |
| F-008-RQ-004 | Input: replacement text. Output: save action. Performance: 2 s waits | The event created by RQ-003 | Rule: an event is editable after creation. Validation: `tagsCheckbox.isSelected()` result is discarded, so tag changes are not proven |

### 2.2.9 F-009 Notes Management — Requirements

| Requirement ID | Description | Acceptance criteria | Priority · Complexity |
|---|---|---|---|
| F-009-RQ-001 | Create a note with a tag and a description | After entering tag `New Tag`, a rich-text description and saving, the flash message `Note created` is displayed (`Notes.java:27-54`) | Must-Have · Medium |
| F-009-RQ-002 | Edit an existing note's description | Clearing the description, typing a new value and saving leaves the Notes module reachable and displayed (`Notes.java:56-74`) | Should-Have · Medium |
| F-009-RQ-003 | Move a note from the New stage to the Today stage | Dragging the New column's card onto the Today column leaves the destination column's text equal to `Today` (`Notes.java:76-88`) | Should-Have · High |

| Requirement ID | Inputs, output and performance criteria | Data requirements | Business, validation, security and compliance rules |
|---|---|---|---|
| F-009-RQ-001 | Input: tag `New Tag`, description text. Output: flash-message equality. Performance: 2 s sleep plus 20 s waits (`Notes.java:19,23`) | The tag list must accept a new tag | Rule: a note requires a tag and a body. Validation: message text only; the stored description is not re-read |
| F-009-RQ-002 | Input: a new description; reuses `InventoryP.saveBtn`. Output: module link displayed. Performance: 20 s waits | A note titled `BDD Approach Framework with Cucumber` must exist for the edit entry point (`NotesP.java:35-36`) | Rule: edits persist. Validation: weak — the assertion checks the module link, not the edited text |
| F-009-RQ-003 | Input: card at `data-id='1193'`, column at `data-id='1194'`. Output: column-text equality. Performance: two 2 s pauses during the drag | Both stages must exist with those record ids | Rule: stage movement must survive a drag. Validation: column header text only, not the moved card |

### 2.2.10 F-010 Employee Management — Requirements

| Requirement ID | Description | Acceptance criteria | Priority · Complexity |
|---|---|---|---|
| F-010-RQ-001 | Navigate the Employees, Challenges and Departments stages | Clicking each stage leaves titles `Employees - Odoo` and `Departments - Odoo` asserted, with a 7 s pause before the departments assertion (`EmployeeStage.java:28-56`) | Must-Have · Medium |
| F-010-RQ-002 | Create an employee and confirm the creation message | Saving a new employee name displays the element `//p[.='Employee created']` (`EmployeeStage.java:66-82`) | Must-Have · Medium |
| F-010-RQ-003 | List the created employee in the Employees module | Re-opening Employees leaves the title `Employees - Odoo` (`EmployeeStage.java:84-89`) | Should-Have · Low |
| F-010-RQ-004 | Edit an employee's name | Opening the first employee, pressing edit, replacing the name with `Sterling` and saving persists it; the verification step only re-opens Employees and asserts nothing (`EmployeeStage.java:91-110`) | Must-Have · Medium |

| Requirement ID | Inputs, output and performance criteria | Data requirements | Business, validation, security and compliance rules |
|---|---|---|---|
| F-010-RQ-001 | Input: stage links. Output: title assertions. Performance: 3 s waits, one 7 s sleep, `EmplTitle` property wait | Employee module enabled on the instance | Rule: side-menu navigation must not lose context. Validation: titles only |
| F-010-RQ-002 | Input: names `Cristiano Ronaldo`, `Lionel Messi`. Output: message visibility assertion. Performance: 3 s waits, 3 s sleeps | Permission to create employees | Rule: a created employee must be acknowledged. Validation: visibility only; the name is not re-read |
| F-010-RQ-003 | Input: Employees link. Output: title assertion. Performance: 3 s waits | The employee created by RQ-002 | Rule: new records must appear in the list. Validation: the assertion checks the page title, not the employee row |
| F-010-RQ-004 | Input: name `Sterling`; hard-coded credentials `posmanager50@info.com`/`posmanager` (`EmployeeP.java:59-63`). Output: intended persistence check | That account must exist | Rule: employee data is editable. Validation: absent at the verification step. Security: credentials are hard-coded in a page object |

### 2.2.11 F-011 Tag-Driven Suite Selection and Execution — Requirements

| Requirement ID | Description | Acceptance criteria | Priority · Complexity |
|---|---|---|---|
| F-011-RQ-001 | Declare features, glue and plugins in one runner class | `CukesRunner` carries `@RunWith(Cucumber.class)` and a `@CucumberOptions` with the four plugins, `features`, `glue` and `dryRun = false` (`CukesRunner.java:7-20`) | Must-Have · Low |
| F-011-RQ-002 | Select the executed suite by tag | Setting `tags` restricts execution accordingly; with `@Smoke` only `Crm.feature`'s 4 scenarios are selected (`CukesRunner.java:18`) | Must-Have · Medium |
| F-011-RQ-003 | Run the suite through Maven | `mvn clean test` executes the runner. Not met today: Surefire includes `**/CukesRunner*.java` but the sources live under `src/main/java`, no `test-classes` output exists, and `testFailureIgnore=true` hides the difference (`pom.xml:17-30`) | Must-Have · High |
| F-011-RQ-004 | Execute scenarios in parallel without driver collisions | `parallel=methods` with `useUnlimitedThreads=true` is configured and the driver is thread-scoped, so each thread holds its own browser; no thread cap is enforced (`pom.xml:22-24`, `Driver.java:17`) | Should-Have · High |

| Requirement ID | Inputs, output and performance criteria | Data requirements | Business, validation, security and compliance rules |
|---|---|---|---|
| F-011-RQ-001 | Input: paths and plugin strings. Output: Cucumber runtime configuration | Feature directory and glue package must exist | Rule: a single entry point per suite. Validation: a wrong glue path yields undefined steps at run time, with no build-time check |
| F-011-RQ-002 | Input: tag expression. Output: selected scenario set. Performance: unaffected | Five of ten feature files carry no tag, so they are only reachable by changing `features` | Rule: suite selection must not require Gherkin edits. Validation: no assertion protects the tag from becoming stale (@LogOut is used in the README example but not in the runner) |
| F-011-RQ-003 | Input: Maven invocation. Output: Surefire execution of the runner. Performance: unbounded thread count | A JDK 8 and Maven installation | Rule: the build must run the suite. Validation: absent — the build succeeds regardless of outcome |
| F-011-RQ-004 | Input: Surefire thread policy. Output: one browser per test thread. Performance: thread count uncapped; the `threadCount` element is commented out | Memory per browser instance | Rule: parallelism must not share a driver. Security: not applicable. Compliance: none recorded |

### 2.2.12 F-012 Failure Evidence and Multi-Format Reporting — Requirements

| Requirement ID | Description | Acceptance criteria | Priority · Complexity |
|---|---|---|---|
| F-012-RQ-001 | Attach a screenshot to every failed scenario | When `scenario.isFailed()`, a PNG byte array is attached under the scenario name (`Hooks.java:12-16`) | Must-Have · Medium |
| F-012-RQ-002 | Emit four report outputs per run | `target/cucumber-reports.html`, `target/cucumber.json`, `target/rerun.txt` and the PrettyReports site under `target/cucumber` are produced (`CukesRunner.java:9-14`) | Must-Have · Low |
| F-012-RQ-003 | Publish the JSON result to Jenkins | The pipeline's `cucumber` step aggregates `**/*.json` with alphabetical sorting, so the Jenkins view shows features, tags, steps and failures | Must-Have · Medium |
| F-012-RQ-004 | Release the browser after every scenario | `Driver.closeDriver()` runs unconditionally in the `@After` hook, quitting and clearing the thread-local driver (`Hooks.java:17`) | Should-Have · Low |

| Requirement ID | Inputs, output and performance criteria | Data requirements | Business, validation, security and compliance rules |
|---|---|---|---|
| F-012-RQ-001 | Input: failing scenario. Output: `image/png` attachment. Performance: a screenshot per failure; no size cap | A live browser must still exist at teardown | Rule: evidence is captured before the browser closes. Validation: attachment only on failure. Compliance: screenshots may contain personal ERP data — none is excluded |
| F-012-RQ-002 | Input: plugin list. Output: four artefacts. Performance: report writing adds to run time; no target stated | Writable `target/` directory | Rule: every run leaves machine- and human-readable evidence. Validation: presence of the four paths. Data hygiene: committed reports contain unresolved merge-conflict markers |
| F-012-RQ-003 | Input: JSON files in the workspace. Output: Jenkins Cucumber view. Performance: aggregation after the test stage | Jenkins Cucumber plugin installed | Rule: the pipeline must publish results. Validation: `fileIncludePattern` is broad, so unrelated JSON in the workspace is also consumed |
| F-012-RQ-004 | Input: end of scenario. Output: closed browser. Performance: avoids leaked processes across long runs | None | Rule: teardown must always run, including on failure. Validation: guaranteed by the `@After` hook, not by the scenario body |

### 2.2.13 F-013 Failed-Scenario Replay — Requirements

| Requirement ID | Description | Acceptance criteria | Priority · Complexity |
|---|---|---|---|
| F-013-RQ-001 | Record the location of each failed scenario | After a failing run, `target/rerun.txt` lists each failed scenario as `file:<feature path>:<lines>`; the committed content is `file:src/main/resources/features/Crm.feature:9:24` | Must-Have · Low |
| F-013-RQ-002 | Re-execute only the recorded scenarios | `FailedTestRunner` with `features = "@target/rerun.txt"` runs exactly the listed scenarios and nothing else (`FailedTestRunner.java:9-12`) | Must-Have · Low |

| Requirement ID | Inputs, output and performance criteria | Data requirements | Business, validation, security and compliance rules |
|---|---|---|---|
| F-013-RQ-001 | Input: `rerun` plugin output path. Output: line-oriented location list. Performance: negligible | Populated by a prior run; empty when everything passed | Rule: the file is overwritten per run. Validation: positions are re-resolved against the current feature file, so edited Gherkin invalidates them |
| F-013-RQ-002 | Input: rerun file path. Output: subset execution. Performance: proportional to the failed subset | Rerun file must exist | Rule: replay must reuse the same glue and page objects. Validation: without a `tags` or plugin override it produces no report; it is excluded from the Surefire include pattern |

### 2.2.14 F-014 Externalized Runtime Configuration and Browser Lifecycle — Requirements

| Requirement ID | Description | Acceptance criteria | Priority · Complexity |
|---|---|---|---|
| F-014-RQ-001 | Load runtime settings from `configuration.properties` | `ConfigurationReader` loads the file once from the working directory and `getProperty` returns the six consumed keys; a missing file only prints the exception (`ConfigurationReader.java:11-29`) | Must-Have · Medium |
| F-014-RQ-002 | Select Chrome as the implemented browser | With `browser=chrome`, `WebDriverManager.chromedriver().setup()` runs, the window is maximised and a 10 s implicit wait is applied (`Driver.java:29-35`) | Must-Have · Low |
| F-014-RQ-003 | Support Firefox through the same property | With `browser=firefox` a Firefox session is created. Not met: the branch still calls `WebDriverManager.chromedriver().setup()` (`Driver.java:36-41`), and there is no `default` case for any other value | Should-Have · Low |
| F-014-RQ-004 | Reuse one browser per thread across a scenario | `getDriver()` returns the existing thread-local instance and only creates one when it is `null` (`Driver.java:21-45`) | Must-Have · Medium |
| F-014-RQ-005 | Render a deterministic failure when configuration is absent | A missing properties file, or an unsupported `browser` value, must fail with a clear message. Not met: lookups return `null` and the switch falls through | Should-Have · Low |

| Requirement ID | Inputs, output and performance criteria | Data requirements | Business, validation, security and compliance rules |
|---|---|---|---|
| F-014-RQ-001 | Input: `configuration.properties`. Output: `String` lookups. Performance: static load once per JVM | Six keys: `browser`, `web.table.url`, `url`, `username`, `password`, `EmplTitle` | Rule: environment values live outside code. Security: credentials belong in this untracked file; `EmployeeP` and the Gherkin tables defeat the rule. Validation: no key-presence check |
| F-014-RQ-002 | Input: `browser=chrome`. Output: `ChromeDriver` instance. Performance: maximise plus 10 s implicit wait per session | A compatible Chrome binary | Rule: driver binaries are not vendored; WebDriverManager resolves them. Validation: exact-match switch on a lower-case value |
| F-014-RQ-003 | Input: `browser=firefox`. Output: expected `FirefoxDriver`. Performance: same waits as Chrome | A Firefox binary | Rule: browser choice is configuration-only. Validation: absent — the defect is only visible in the log of a Firefox attempt |
| F-014-RQ-004 | Input: repeated `getDriver()` calls. Output: the same instance. Performance: one browser launch per scenario thread | None | Rule: one browser per thread, never shared across threads. Security: a private constructor prevents ad-hoc drivers |
| F-014-RQ-005 | Input: absent file or unknown browser. Output: expected diagnostic failure. Performance: not applicable | None | Rule: misconfiguration must be obvious. Validation: current behaviour converts it into a downstream `NullPointerException` |

### 2.2.15 F-015 Continuous Integration Execution — Requirements

| Requirement ID | Description | Acceptance criteria | Priority · Complexity |
|---|---|---|---|
| F-015-RQ-001 | Clone the repository as the first pipeline stage | `stage('Clone code')` performs `git '<url>'` (`Jenkins:2-4`) | Must-Have · Low |
| F-015-RQ-002 | Run the suite on Unix and Windows agents | `stage('Run tests')` executes `sh "mvn clean test"` when `isUnix()` and `bat "mvn clean test"` otherwise (`Jenkins:6-14`) | Must-Have · Low |
| F-015-RQ-003 | Publish a Cucumber report after the run | `stage('Generate report')` invokes `cucumber` with `fileIncludePattern: '**/*.json'`, `sortingMethod: 'ALPHABETICAL'` and all count filters `-1` (`Jenkins:15-17`) | Must-Have · Low |
| F-015-RQ-004 | Fail the pipeline when the suite fails | Not met: `testFailureIgnore=true` makes the Maven build succeed regardless of scenario outcome (`pom.xml:25`), so the pipeline reports success on a failing suite | Should-Have · Low |

| Requirement ID | Inputs, output and performance criteria | Data requirements | Business, validation, security and compliance rules |
|---|---|---|---|
| F-015-RQ-001 | Input: Git URL. Output: workspace checkout. Performance: clone time only | Read access to the repository named in the pipeline | Rule: the pipeline builds what is committed. Note: the pipeline clones `Upgenix-QA.git` while the README names `Testinium-QA.git` |
| F-015-RQ-002 | Input: OS detection. Output: Maven exit code. Performance: whole-suite duration; no timeout is declared in the pipeline | JDK 8, Maven and a browser on the agent | Rule: one command on every platform. Validation: exit code only, which RQ-004 makes non-authoritative |
| F-015-RQ-003 | Input: JSON artefacts. Output: Jenkins report pages. Performance: aggregation only | At least one JSON file produced by F-012 | Rule: results are published where reviewers work. Validation: the numeric filters are disabled, so every count the plugin sees is reported |
| F-015-RQ-004 | Input: test outcomes. Output: expected non-zero build result. Performance: not applicable | None | Rule: a green build must mean a passing suite. Validation: absent; the Cucumber report, not the build status, is the only trustworthy signal |


## 2.3 Feature Relationships

The relationships below are the ones the code actually creates: a call from one component to another, a shared class, or a tag that makes one feature's execution conditional on another's presence. No relationship is inferred from module proximity alone.

### 2.3.1 Feature Dependency Map

**Figure 2.3-1 — Feature dependency map at baseline commit `c16cae2`.** Solid arrows are hard prerequisites (the dependent feature cannot produce a result without the source feature); the annotated edges are the two soft couplings described beneath the figure.

```mermaid
flowchart TD
    F014["F-014 Configuration and<br/>browser lifecycle"]
    F011["F-011 Tag-driven suite<br/>selection and execution"]
    F001["F-001 Login and<br/>credential validation"]
    F002["F-002 Logout and<br/>session invalidation"]
    F003["F-003 Session bootstrap"]
    MOD["F-004 to F-010<br/>seven module features"]
    F012["F-012 Failure evidence and<br/>reporting"]
    F013["F-013 Failed-scenario replay"]
    F015["F-015 CI execution"]

    F014 --> F001
    F014 --> F003
    F014 --> F011
    F011 --> F001
    F011 --> F003
    F011 --> MOD
    F001 --> F002
    F003 --> MOD
    F001 --> F012
    F002 --> F012
    MOD --> F012
    F012 --> F013
    F015 --> F011
    F012 --> F015
    F011 -. "@Smoke couples the pipeline<br/>to CRM only" .-> F015
```

**Hard prerequisites.** F-014 is the root of the graph: without a resolved `browser` and `web.table.url`, `Driver.getDriver()` returns `null` and no feature can start (`Driver.java:21-45`, `ConfigurationReader.java:14`). F-011 selects the set that runs, so every verification feature is conditional on it at execution time even though its code compiles independently. F-003 supplies the authenticated state that all seven module features inherit through `Given User login to test other features`, which appears in `Crm`, `Contact`, `Inventory`, `Notes`, `Sales`, `Calendar` and `EmployeeFc` feature files. F-012 observes every other feature through the `@After` hook, so it depends on each of them at teardown rather than at start.

**Soft couplings.**

| Coupling | Nature | Evidence |
|---|---|---|
| F-011 → F-015 via `@Smoke` | The pipeline runs whatever the runner's tag selects; today that is one feature file, so CI coverage equals CRM coverage | `CukesRunner.java:18`, `Crm.feature:1`, `Jenkins:9-14` |
| F-010 → F-014 via a second credential path | Employee scenarios authenticate with hard-coded credentials in `EmployeeP.login()` instead of F-003, so rotating the configured account does not affect them | `EmployeeP.java:59-69` |
| F-009 → F-006 via a shared page object | The Notes edit step clicks `InventoryP.saveBtn`, so a change to the Inventory save locator alters Notes behaviour | `Notes.java:16,65` |
| F-013 → F-012 via the rerun plugin | Replay is only possible because the reporting configuration writes `target/rerun.txt` | `CukesRunner.java:12`, `FailedTestRunner.java:11` |

### 2.3.2 Integration Points

| Integration | Direction | Mechanism | Evidence |
|---|---|---|---|
| ERP application under test | Outbound, one-way | Browser UI only, over HTTP; no API, JDBC or message call exists anywhere in the Java sources | `Driver.java:32`; `LoginSD.java:22-23` |
| Browser driver binaries | Outbound, at run time | `WebDriverManager.chromedriver().setup()` resolves and downloads a matching driver | `Driver.java:31,37` |
| Configuration file | Inbound, at class-load | `FileInputStream("configuration.properties")` from the process working directory | `ConfigurationReader.java:14` |
| Git hosting | Inbound to CI | `git '<url>'` as the first pipeline stage | `Jenkins:3` |
| Jenkins Cucumber plugin | Outbound from CI | `cucumber` step over `**/*.json` | `Jenkins:15-17` |
| Jira | None in code | Issue keys live only as tags; results are attached manually | `Login.feature:13`; `README.md:163-165` |

### 2.3.3 Shared Components

| Component | Provided by | Consumed by | Evidence |
|---|---|---|---|
| `Driver` singleton | `utilities/Driver.java` | Every page object constructor and every glue class that builds a wait | `LoginP.java:10`; `Crm.java:18`; `Calendar.java:15` |
| `ConfigurationReader` | `utilities/ConfigurationReader.java` | `Driver`, `LoginSD`, `Session`, `EmployeeStage` | `Driver.java:27`; `Session.java:14-17` |
| `Hooks` teardown | `step_definitions/Hooks.java` | All scenarios of all features (glue package scope) | `CukesRunner.java:16`; `Hooks.java:11-18` |
| `SessionP` + `Session` login step | `pages/SessionP.java`, `step_definitions/Session.java` | 7 module feature files | `Crm.feature:7`; `Notes.feature:8` |
| `InventoryP.saveBtn` | `pages/InventoryP.java` | `Inventory.java` and `Notes.java` | `InventoryP.java:23-24`; `Notes.java:65` |
| `EmployeeP.login()` | `pages/EmployeeP.java` | `EmployeeStage` only | `EmployeeStage.java:25,61,94` |
| `@FindBy` locator sets | 10 page classes, 131 elements | Their matching glue classes only — no page object is shared across modules except `InventoryP`'s save button | `pages/` |

### 2.3.4 Common Services and Their Gaps

**Figure 2.3-2 — Runtime call chain of a single scenario.** It shows where the shared services sit between Gherkin and the ERP.

```mermaid
flowchart LR
    GH["Gherkin step text"] --> GLUE["Step definition<br/>com.testinium.step_definitions"]
    GLUE --> PAGE["Page object<br/>com.testinium.pages"]
    GLUE --> CFG["ConfigurationReader"]
    GLUE --> WAIT["Per-class WebDriverWait<br/>2 s to 20 s"]
    PAGE --> DRV["Driver.getDriver<br/>InheritableThreadLocal"]
    DRV --> CFG
    DRV --> WDM["WebDriverManager"]
    WDM --> ERP["ERP under test"]
    GLUE --> HOOK["Hooks @After"]
    HOOK --> SHOT["Screenshot on failure"]
    HOOK --> DRV
    RUN["CukesRunner"] --> GLUE
    RUN --> REP["HTML, JSON, rerun,<br/>PrettyReports"]
```

**What is genuinely shared.** Four services: the driver singleton, the configuration reader, the `@After` teardown, and the session-bootstrap step. They are the only classes referenced from more than one module.

**What is duplicated instead of shared.**

| Duplication | Instances | Consequence | Evidence |
|---|---|---|---|
| Browser wait construction | Each glue class builds its own `WebDriverWait` with a timeout of 2, 3, 4, or 20 s | Ten different synchronisation policies in one suite; a timeout change is a ten-file edit | `Calendar.java:15`; `LoginSD.java:17`; `Sales.java:17`; `Crm.java:18`; `Contacts.java:15`; `Inventory.java:13`; `Notes.java:19`; `EmployeeStage.java:14` |
| Fixed delays | 17 `Thread.sleep` calls across five glue classes (EmployeeStage 8, Contacts 5, Calendar 2, Crm 1, Notes 1) | Run time grows linearly with scenarios and hides real timing defects | `step_definitions/` |
| Login implementations | Three paths: `LoginSD` (Gherkin credentials), `Session` (configuration), `EmployeeP.login()` (hard-coded) | Credential rotation is a three-place change and one path cannot be rotated at all | `LoginSD.java:26-39`; `Session.java:14-17`; `EmployeeP.java:59-63` |
| Near-identical step phrasing | `User clicks the save button` (Inventory) and `User clicks save button` (Notes, Contact) are separate bindings; `User clicks create button` and `User clicks the create button` likewise | Two similar requirements need two step definitions, and a wording change silently unbinds a scenario | `Inventory.java:31-40`; `Notes.java:44-48`; `Contacts.java:23-27` |
| Base abstraction | None — no shared base page or base step class exists | Every class repeats field declaration, page-factory initialisation and wait setup | `pages/`; `step_definitions/` |


## 2.4 Implementation Considerations

### 2.4.1 Technical Constraints and Performance Requirements

Wait budgets below are the values the code actually applies: a 10 s implicit wait on every element lookup (`Driver.java:34`), per-class `WebDriverWait` timeouts of 2, 3, 4 or 20 s, and 17 unconditional `Thread.sleep` calls totalling 53 s per full pass (Calendar 6 s, Contacts 15 s, Crm 2 s, EmployeeStage 28 s, Notes 2 s).

| Feature | Technical constraint | Performance requirement or observed budget | Evidence |
|---|---|---|---|
| F-001 Login | Requires HTML5 form validation with a French locale for the empty-field assertion; reads a DOM attribute rather than page text | 3 s wait for the dashboard; 10 s implicit wait per lookup; 48 executable example rows mean 48 browser sessions | `LoginSD.java:17,54-58`; `Login.feature:20-142` |
| F-002 Logout | Depends on the ERP rendering a browser-back warning dialog | 3 s wait on the user menu; two assertions per scenario, 12 example rows | `LogOutSD.java:13,18`; `Logout.feature:21-59` |
| F-003 Session bootstrap | Single step with no assertion and no retry | One navigation plus one form submit per scenario instance (71 of the 87 instances depend on it) | `Session.java:12-18` |
| F-004 CRM | Drag and drop requires a rendered kanban; the revenue assertion assumes an exact pipeline total | 2 s waits, 4 s of drag pauses plus a 2 s sleep; 2 of 4 scenarios failed at baseline | `Crm.java:18,107-119`; `target/cucumber.json` |
| F-005 Sales | Creates reference data (state/country) as a side effect; two scenarios assert nothing | 4 s waits on each control; 3 scenarios, 1 executable instance each | `Sales.java:17,31-37,66-96` |
| F-006 Inventory | Depends on a product titled `EY` existing for the listing check | 20 s waits on the products view and save control | `Inventory.java:13,22,38`; `InventoryP.java:32-33` |
| F-007 Contact | Requires at least twelve contacts for the checkbox index; five fixed sleeps | 15 s of unconditional sleep per scenario plus 20 s waits on the form | `Contacts.java:15,19,25,57,64,98`; `ContactsP.java:38-39` |
| F-008 Calendar | Depends on English month names and a rendered grid with at least 29 time cells | 2 s waits, two 3 s sleeps; the label assertion reads three DOM attributes | `Calendar.java:15,99,155`; `CalendarP.java:31-41` |
| F-009 Notes | Requires an existing note titled `BDD Approach Framework with Cucumber`; drag endpoints are hard-coded record ids | 2 s sleep plus 20 s waits | `NotesP.java:35-42`; `Notes.java:19,79` |
| F-010 Employees | Requires the `posmanager50@info.com` account; one stage transition needs a 7 s wait | 28 s of fixed sleeps across four scenarios, plus 3 s waits | `EmployeeP.java:59-63`; `EmployeeStage.java:48,62,68,95,97,100,103` |
| F-011 Suite selection | Source root is `src/main/java` while Surefire matches test classes; no `test-classes` are produced | Unbounded thread count; no runtime cap declared | `pom.xml:17-30,22-24` |
| F-012 Evidence and reporting | Screenshot requires a live driver at teardown; four artefacts written per run | One PNG per failure; report writing after the suite completes | `Hooks.java:12-17`; `CukesRunner.java:9-14` |
| F-013 Replay | Rerun positions are line-based and invalidated by Gherkin edits | Proportional to the failed subset; no report output of its own | `FailedTestRunner.java:9-12`; `target/rerun.txt` |
| F-014 Configuration and browser | Six properties must exist in the working directory; only `chrome` is provisioned correctly | One browser launch per scenario instance (87 for a full pass), 10 s implicit wait each | `Driver.java:29-42`; `ConfigurationReader.java:14` |
| F-015 CI execution | Agent must hold JDK 8, Maven and a browser; `testFailureIgnore=true` decouples status from outcome | Suite duration is the pipeline's critical path; no timeout declared | `Jenkins:6-17`; `pom.xml:25` |

### 2.4.2 Scalability Considerations

| Dimension | Observed behaviour | Constraint on scaling | Evidence |
|---|---|---|---|
| Scenario volume | 34 authored scenarios expand to 87 executable instances because of `Examples` tables (48 of them from Login alone) | Each instance launches and quits its own browser; run time grows linearly with examples | `Login.feature:20-142`; `Hooks.java:17`; `Driver.java:21-45` |
| Parallelism | `parallel=methods` with `useUnlimitedThreads=true`; the driver is thread-scoped so browsers do not collide | Thread count is uncapped, so a large suite would launch as many browsers as cores allow, with per-browser memory and one ERP session per thread; the commented `threadCount` shows the cap was considered and disabled | `pom.xml:22-24`; `Driver.java:17` |
| Test data | Scenarios create records (pipeline, product, contact, employee, note, customer, event) with fixed names such as `Lucas`, `IBM`, `test` | No cleanup and no unique naming, so repeated runs accumulate records and the search/first-card locators drift toward stale data | `Sales.java:44`; `Inventory.java:49`; `Crm.java:36`; `Contacts.java:81` |
| Module coverage | Tag-driven selection covers whole features; five feature files carry no tag | Adding a suite tag requires editing every feature file, because selection is a hard-coded runner attribute rather than a filter expression | `CukesRunner.java:18`; `Contact.feature`, `Inventory.feature`, `Notes.feature`, `Sales.feature`, `Session.feature` |
| Locator resilience | 131 locators, many expressed as generated ids (`o_field_input_125`, `_470`…`_518`, `_678`) or absolute XPaths | Every ERP upgrade that renumbers fields breaks scenarios without a compile error; the recorded `NoSuchElementException` on `o_field_input_125` is an instance | `CrmP.java:52-56`; `SalesP.java:26-48`; `EmployeeP.java:56-57`; `target/cucumber.json` |

### 2.4.3 Security Implications

| Area | Observation | Risk and required control | Evidence |
|---|---|---|---|
| Credential storage | 40 plaintext username/password pairs in Gherkin `Examples` tables for two personas; `posmanager50@info.com` hard-coded in a page object | Working ERP accounts are readable by anyone with repository access; controls are removal from source and rotation | `Login.feature:20-142`; `Logout.feature:21-59`; `EmployeeP.java:59-63` |
| Session security testing | Logout and browser-back behaviour are asserted | This is the only security-adjacent behaviour covered; no authorisation, privilege-escalation or injection check exists | `LogOutSD.java:23-34` |
| Test-data footprint | Scenarios create contacts with phone/email-shaped values and screenshots of ERP pages | Screenshots attached to failures may capture real business data if the instance holds it; no masking is applied | `Hooks.java:12-16`; `Contacts.java:41-45` |
| Environment targeting | The URL comes from an uncommitted properties file, so runs can point at any instance | Without a guard, a misconfigured run mutates production-like data; the suite writes records by design | `ConfigurationReader.java:14`; `Sales.java:40-63` |
| Driver supply chain | `WebDriverManager` downloads a driver binary at run time | Binary provenance depends on the download source at each run; no version pin or checksum exists | `Driver.java:31,37` |
| Compliance | No compliance requirement is recorded anywhere in the repository | Nothing to assert; the committed third-party account credentials remain the practical exposure | `README.md`; `pom.xml` |

### 2.4.4 Maintenance Requirements

| Area | Requirement | Trigger | Evidence |
|---|---|---|---|
| Locator upkeep | Each page object must be re-validated against the ERP UI before a release is trusted | Any ERP version change; 131 locators, many id-based | `pages/`; `CrmP.java:52-56` |
| Credential upkeep | Two personas' account tables and the hard-coded employee account must stay valid | Account rotation or expiry; three separate places today | `Login.feature`; `Logout.feature`; `EmployeeP.java:59-63` |
| Configuration upkeep | `configuration.properties` must ship with six keys for any environment | Every new environment or workstation | `ConfigurationReader.java:14`; `Session.java:14-17`; `EmployeeStage.java:24,31` |
| Tag upkeep | Runner tags and feature tags must stay in step; five features have no tag | Any change to which suite the pipeline runs | `CukesRunner.java:18`; feature files |
| Report hygiene | Committed `target/` artefacts must be regenerated or removed; they currently carry merge-conflict markers | Any merge, or before publishing reports | `target/cucumber.json`, `target/cucumber-reports.html`, `target/cucumber/` |
| Dependency upkeep | Duplicate `cucumber-junit` declarations (7.2.3 test-scoped, 7.3.4 unscoped) and unused `javafaker` 1.0.2 must be reconciled | Any dependency bump; Selenium 3.141.59 predates the Selenium 4 line | `pom.xml:47-52,59-80` |
| Gherkin hygiene | Duplicate feature titles (`Testinium app Inventory feature` in two files, `Testinium app login feature` in two files) and placeholder titles (`Feature: .... app Sales feature`, `Feature: Default`) obscure reports | Any report review; Jenkins groups by feature name | `Contact.feature:1`; `Inventory.feature:1`; `Login.feature:2`; `Notes.feature:1`; `Sales.feature:1`; `Session.feature:1` |
| Step-phrase discipline | Near-duplicate step texts must be consolidated before adding coverage, or bindings multiply | Any new scenario touching save/create flows | `Inventory.java:36-40`; `Notes.java:44-48`; `Contacts.java:23-27` |


## 2.5 Traceability Matrix

### 2.5.1 Feature-to-Implementation Traceability

| Feature and requirement range | Gherkin coverage (instances) | Issue tags | Implementation artifacts |
|---|---|---|---|
| F-001 · RQ-001–RQ-007 | `Login.feature` — 5 outlines, 48 instances; RQ-001 is the `Background`, RQ-002 28 rows, RQ-003 10 rows, RQ-004 2 rows, RQ-005 6 rows, RQ-006 2 rows, RQ-007 no scenario | `@UPGN-286` … `@UPGN-290`; RQ-001 and RQ-007 untagged | `LoginSD.java` (69 lines), `LoginP.java` (7 locators) |
| F-002 · RQ-001–RQ-003 | `Logout.feature` — 2 outlines, 12 instances (6 each) | `@UPGN-291`, `@UPGN-292` | `LogOutSD.java` (35), `LogOutP.java` (3) |
| F-003 · RQ-001–RQ-002 | `Session.feature` — 1 scenario, plus the same step in 7 module feature files | none | `Session.java` (19), `SessionP.java` (3) |
| F-004 · RQ-001–RQ-005 | `Crm.feature` — 4 scenarios, 4 instances | `@Smoke` (feature level) | `Crm.java` (154), `CrmP.java` (28) |
| F-005 · RQ-001–RQ-004 | `Sales.feature` — 3 scenarios, 3 instances | none | `Sales.java` (99), `SalesP.java` (20) |
| F-006 · RQ-001–RQ-004 | `Inventory.feature` — 4 scenarios, 4 instances | none | `Inventory.java` (63), `InventoryP.java` (8) |
| F-007 · RQ-001–RQ-004 | `Contact.feature` — 4 scenarios, 4 instances | none in the current file | `Contacts.java` (105), `ContactsP.java` (16) |
| F-008 · RQ-001–RQ-004 | `Calendar.feature` — 4 scenarios, 4 instances | `@Calendar` (feature level) | `Calendar.java` (204), `CalendarP.java` (21) |
| F-009 · RQ-001–RQ-003 | `Notes.feature` — 3 scenarios, 3 instances | none | `Notes.java` (88), `NotesP.java` (10) |
| F-010 · RQ-001–RQ-004 | `EmployeeFc.feature` — 4 scenarios, 4 instances | `@UPGN-344` (feature), `@UPGN-340` … `@UPGN-343` (scenarios) | `EmployeeStage.java` (112), `EmployeeP.java` (15) |
| F-011 · RQ-001–RQ-004 | No Gherkin of its own; selects the scenarios above | `@Smoke` is the only tag the runner honours | `CukesRunner.java` (25), `pom.xml:17-30` |
| F-012 · RQ-001–RQ-004 | No Gherkin of its own; applies to all 87 instances | none | `Hooks.java` (20), `CukesRunner.java:9-14`, `Jenkins:15-17` |
| F-013 · RQ-001–RQ-002 | No Gherkin of its own; consumes `target/rerun.txt` | none | `FailedTestRunner.java` (15), `target/rerun.txt` |
| F-014 · RQ-001–RQ-005 | No Gherkin of its own; precondition of every instance | none | `Driver.java` (57), `ConfigurationReader.java` (29) |
| F-015 · RQ-001–RQ-004 | No Gherkin of its own; invokes F-011 | none | `Jenkins` (17 lines) |

### 2.5.2 Verification Status at Baseline

Observed status comes only from the committed `target/cucumber.json`, which records two runs: the `HEAD` side holds the `@Smoke` CRM run, and the `feature/Contact` side holds one Contact scenario. No committed artefact records a run of `Login`, `Logout`, `Session`, `Inventory`, `Calendar`, `Notes`, `Sales` or `EmployeeFc`, so their status is "authored, unverified by any recorded execution".

| Feature | Requirements with a result-producing assertion | Requirement gaps | Recorded execution evidence |
|---|---|---|---|
| F-001 | RQ-002 (title plus navbar), RQ-003 (alert displayed), RQ-006 (masking) | RQ-004 reads the wrong field; RQ-005 bound to a click; RQ-007 proposed only | None |
| F-002 | RQ-001–RQ-003 | none | None |
| F-003 | RQ-001 via downstream assertions; RQ-002 structural | none | Login background passed in the CRM run |
| F-004 | RQ-001, RQ-004 (drag), partially RQ-002/RQ-003 | RQ-005 asserts nothing; RQ-002 and RQ-003 failed | 2 passed, 2 failed, 3 skipped (`target/cucumber.json`) |
| F-005 | RQ-001 only, and weakly | RQ-003 and RQ-004 print instead of asserting | None |
| F-006 | none — every check discards its boolean | RQ-002, RQ-003, RQ-004 unasserted | None |
| F-007 | RQ-002 only, and against an action label | RQ-003 and RQ-004 unasserted | Print scenario passed on the `feature/Contact` side |
| F-008 | RQ-001–RQ-004 | partial: event tag selection not asserted | None |
| F-009 | RQ-001, RQ-003; RQ-002 weakly | RQ-002 asserts the module link, not the edit | None |
| F-010 | RQ-001, RQ-002; RQ-003 by title only | RQ-004 unasserted at verification | None |
| F-011 | RQ-001, RQ-002 by configuration | RQ-003 not met (no test classes); RQ-004 uncapped | Runner executed for the CRM run |
| F-012 | RQ-002, RQ-003, RQ-004 | RQ-001 untested for failure path in recorded data | Four artefacts present under `target/` |
| F-013 | RQ-001 (file content), RQ-002 (configuration) | none | `target/rerun.txt` holds `Crm.feature:9:24` |
| F-014 | RQ-002, RQ-004 structurally | RQ-001 unverified (file absent), RQ-003 and RQ-005 not met | Chrome session recorded (`chrome=105.0.5195.102`) |
| F-015 | RQ-001–RQ-003 by definition | RQ-004 not met | No pipeline run artefact committed |

### 2.5.3 Coverage Gaps and Count Reconciliation

**Correction to an earlier figure in this section.** §2.2.1 states that F-001-RQ-002 draws on "19 example rows (13 `@SalesManager`, 6 `@PosManager`)". The feature file actually holds 13 `@SalesManager` and **15** `@PosManager` rows (`Login.feature:23-35,40-54`), so the requirement is exercised by **28** example rows. §1.3 of this specification repeats the lower figure; the file is the authority. This changes the executable-instance arithmetic below.

**Authored scenarios versus executed instances.** The 34 authored scenarios expand to **87 executable instances** once `Examples` rows are counted: Login 48, Logout 12, CRM 4, Contact 4, Inventory 4, Calendar 4, Employees 4, Sales 3, Notes 3, Session 1. Each instance launches and quits its own browser.

| Gap | Detail | Consequence |
|---|---|---|
| Untagged features | 5 of 10 feature files carry no tag; `Calendar` is tagged only at feature level | A tag-filtered run cannot reach half the suite |
| Unasserted requirements | F-001-RQ-005, F-004-RQ-005, F-005-RQ-003, F-005-RQ-004, F-006-RQ-002–RQ-004, F-007-RQ-003, F-007-RQ-004, F-010-RQ-004 | These requirements cannot fail, so a green scenario is not evidence |
| Unbound bindings | `User clicks and goes directly to the profile` (Contacts) and `User is on upgenix login page` (EmployeeStage) have no Gherkin usage | Dead code that inflates the binding count to 92 against 90 used step texts |
| Recorded failures | CRM total-price assertion (`expected:<8> but was:<89>`) and CRM edit (`NoSuchElementException` on `o_field_input_125`) | Two requirements are known-broken at baseline, not merely unverified |
| Missing execution record | 8 of 10 feature files have no run artefact | Pass/fail claims for those modules would be unsupported |

### 2.5.4 Related Diagrams and Specifications

- **Figure 2.3-1** (feature dependency map) shows which features gate which; **Figure 2.3-2** (runtime call chain) shows the path a step takes from Gherkin to the ERP and out to the reports.
- **§1.2 System Overview** describes the component inventory (10 page objects, 11 glue classes, 2 runners, 2 utilities) and the technology stack these requirements assume.
- **§1.3 Scope** records the capability boundary — browser-UI verification only, no API, database, load or security testing — which is why no requirement in this section addresses those areas.
- **§1.1 Executive Summary** states the default-run and `testFailureIgnore` caveats that F-011-RQ-002, F-011-RQ-003 and F-015-RQ-004 quantify here.
- **§2.4.1** holds the wait budgets and fixed-delay inventory referenced by the performance criteria of every requirement table.


## 2.6 Assumptions, Constraints and Requirement Versioning

### 2.6.1 Assumptions

| ID | Assumption | Basis in the repository | Invalidated if |
|---|---|---|---|
| A-001 | A reachable Odoo-family ERP instance serves the modules and exposes the titles the suite asserts (`Odoo`, `Customers - Odoo`, `Employees - Odoo`, `Departments - Odoo`, `Meetings - Odoo`) | `LoginSD.java:44`; `Sales.java:31`; `EmployeeStage.java:32,52`; `Calendar.java:44` | The ERP serves different titles or another product family |
| A-002 | The ERP UI is French-locale, so the browser emits `Veuillez renseigner ce champ.` | `Login.feature:89` | The instance is switched to another language, or Chrome is not the browser emitting the message |
| A-003 | The six configuration properties are provided in the working directory at run time, though not committed | `ConfigurationReader.java:14`; `Driver.java:27`; `Session.java:14-17`; `EmployeeStage.java:24,31` | The file is missing, in which case every lookup returns `null` |
| A-004 | The two personas exist and are authorised for every action the scenarios take, including creating a state, a country selection, an employee and reference contacts | `Login.feature:20-54`; `Sales.java:46-52`; `EmployeeP.java:59-63` | Permissions are tightened, or the accounts rotate |
| A-005 | Data created by earlier runs persists: customer `&CC`, a product titled `EY`, a note titled `BDD Approach Framework with Cucumber`, at least twelve contacts, pipeline cards at `data-id` 1 and 2, note stages at `data-id` 1193/1194 | `CrmP.java:25-26,64-71`; `InventoryP.java:32-33`; `NotesP.java:35-42`; `ContactsP.java:38-39` | A clean instance is provisioned; six scenarios then fail on missing fixtures |
| A-006 | Odoo's generated field ids (`o_field_input_125`, `_470`…`_518`, `_678`, `_46`, `_59`) stay stable for the instance version in use | `CrmP.java:52-56`; `SalesP.java:26-48`; `EmployeeP.java:56-57`; `CalendarP.java:61,67` | The ERP is upgraded or a different field order is rendered — the baseline CRM failure is exactly this |
| A-007 | Chrome is the browser actually used; Firefox is not exercised | `Driver.java:36-41` provisions Chrome's driver in the Firefox branch | A Firefox run is attempted; it fails at driver/browser mismatch |
| A-008 | Report artefacts, not the build status, are the authoritative result of a run | `pom.xml:25` sets `testFailureIgnore=true` | The flag is removed and the pipeline gates on exit code |
| A-009 | Jira linkage is manual: issue keys are tags, and results are attached outside the codebase | `Login.feature:13`; `README.md:163-165` | An API integration is added |

### 2.6.2 Constraints

| ID | Constraint | Type | Evidence |
|---|---|---|---|
| C-001 | Java 8 language level; Selenium 3.141.59 API only (no Selenium 4 features, no relative locators) | Technology | `pom.xml:11-14,36-40` |
| C-002 | Test code and Gherkin live under `src/main`; there is no `src/test` tree, and Surefire's `**/CukesRunner*.java` include matches no test class | Build structure | `pom.xml:26-28`; `target/` has `classes/` but no `test-classes/` |
| C-003 | `cucumber-junit` is declared twice (7.2.3 test-scoped, 7.3.4 unscoped); one version resolves per coordinate | Dependency | `pom.xml:59-65,76-80` |
| C-004 | Verification is browser-UI only; no HTTP client, JDBC, REST or messaging code exists | Architectural | `step_definitions/`; `pages/` |
| C-005 | Feature files are resolved from `src/main/resources/features` by literal path, not from the classpath | Configuration | `CukesRunner.java:15`; `target/classes/features/` exists but is unused |
| C-006 | Scenario failures never fail the Maven build | Build policy | `pom.xml:25` |
| C-007 | Environment values come from an untracked `configuration.properties`; no default values exist in code | Configuration | `ConfigurationReader.java:11-29` |
| C-008 | Synchronisation is a mix of a 10 s implicit wait, per-class explicit waits (2–20 s) and 17 fixed sleeps totalling 53 s | Performance | `Driver.java:34`; `step_definitions/` |
| C-009 | Two personas' credentials are committed in plaintext and one account is hard-coded in a page object; no compliance regime is recorded | Security | `Login.feature`; `EmployeeP.java:59-63` |
| C-010 | No headless mode, remote grid, capability profile or browser-version pin exists | Environment | `Driver.java:29-42` |
| C-011 | The build requires a pre-installed Maven and JDK; the repository ships no Maven wrapper and no dependency-lock file | Toolchain | repository root (`.gitattributes`, `pom.xml` only) |
| C-012 | Committed build output (`target/`) includes reports carrying unresolved merge-conflict markers | Artefact hygiene | `target/cucumber.json`; `target/cucumber-reports.html` |

### 2.6.3 Requirement Versioning

Requirements are versioned as a set against a repository baseline. An identifier is never reused: a changed requirement keeps its `F-XXX-RQ-YYY` and its recorded acceptance criteria are revised in place, with the change noted here. Adding coverage for a new ERP behaviour creates a new identifier.

| Version | Baseline | Content of the version | Derivation source |
|---|---|---|---|
| 1.0 | Commit `c16cae2`, branch `main`, 2025-10-01 | 15 features, 59 requirements (`F-001` 7, `F-002` 3, `F-003` 2, `F-004` 5, `F-005` 4, `F-006` 4, `F-007` 4, `F-008` 4, `F-009` 3, `F-010` 4, `F-011` 4, `F-012` 4, `F-013` 2, `F-014` 5, `F-015` 4) | Reverse-documented from `src/`, `pom.xml`, `Jenkins`, `README.md` and `target/` |

Any future revision must state which requirement identifiers changed, the new acceptance criteria and the commit against which the change was verified. A requirement whose acceptance criteria still pass unchanged is not renumbered.


## 2.7 References

- `pom.xml` — module coordinates, Java 8 compiler level, the eight dependency declarations (Selenium 3.141.59, WebDriverManager 5.1.0, JavaFaker 1.0.2, Cucumber Java 7.2.3, Cucumber JUnit 7.2.3/7.3.4, reporting-plugin 7.2.0, JUnit 4.13.2) and the Surefire configuration that underpins F-011 (`parallel=methods`, `useUnlimitedThreads=true`, `testFailureIgnore=true`, `**/CukesRunner*.java`).
- `README.md` — stated prerequisites, the canned runner example, the worked login feature, the clone URL, and the Jenkins/Jira screenshot references establishing F-015 and the manual Jira linkage.
- `Jenkins` — the three-stage pipeline (`Clone code`, `Run tests`, `Generate report`) with `sh`/`bat` branching and the `cucumber` step parameters cited in F-015.
- `.gitattributes` — repository-level HTML linguist attribute; the only other root configuration file.
- `src/main/resources/features/Login.feature` — five login outlines, `@UPGN-286` … `@UPGN-290`, the 28 valid-credential rows (13 SalesManager, 15 PosManager), the French validation string and the comment-only reset-password item.
- `src/main/resources/features/Logout.feature` — `@UPGN-291`, `@UPGN-292` and the persona credential tables behind F-002.
- `src/main/resources/features/Session.feature` — the single bootstrap scenario behind F-003.
- `src/main/resources/features/Crm.feature` — the `@Smoke` tag and four CRM scenarios, the only suite the default runner selects.
- `src/main/resources/features/Sales.feature` — three customer scenarios, including the two that end without an assertion.
- `src/main/resources/features/Inventory.feature` — four product scenarios with the unasserted `isDisplayed()` checks.
- `src/main/resources/features/Contact.feature` — four contact scenarios, the duplicated "Inventory" feature title and the commented-out step.
- `src/main/resources/features/Calendar.feature` — `@Calendar`, four calendar scenarios and the day/week/month expectations.
- `src/main/resources/features/Notes.feature` — three note scenarios and the New → Today drag requirement.
- `src/main/resources/features/EmployeeFc.feature` — `@UPGN-340` … `@UPGN-344` across four employee scenarios.
- `src/main/resources/features/` — the whole feature inventory: 34 scenarios, 87 executable instances, tag vocabulary (`@Smoke`, `@Login`, `@LogOut`, `@Calendar`, `@PosManager`, `@SalesManager`, 12 issue keys).
- `src/main/java/com/testinium/runners/CukesRunner.java` — plugins, `features`/`glue` paths, `dryRun = false` and `tags = "@Smoke"`, the basis of F-011 and F-012.
- `src/main/java/com/testinium/runners/FailedTestRunner.java` — `features = "@target/rerun.txt"`, the basis of F-013.
- `src/main/java/com/testinium/utilities/Driver.java` — thread-local driver singleton, `chrome`/`firefox` switch with the mis-provisioned Firefox branch and missing `default`, 10 s implicit wait, `closeDriver()`, the basis of F-014.
- `src/main/java/com/testinium/utilities/ConfigurationReader.java` — static `configuration.properties` load from the working directory and the stack-trace-only failure path.
- `src/main/java/com/testinium/step_definitions/LoginSD.java` — login steps, dashboard title assertion, alert and masking checks, and the Enter-key binding that makes F-001-RQ-005 unverified.
- `src/main/java/com/testinium/step_definitions/LogOutSD.java` — logout clicks, post-logout title assertion and browser-back warning check.
- `src/main/java/com/testinium/step_definitions/Session.java` — the shared configuration-driven login step used by 7 feature files.
- `src/main/java/com/testinium/step_definitions/Crm.java` — pipeline creation, revenue arithmetic assertion, id-based edit, drag and drop, customer registration and print path.
- `src/main/java/com/testinium/step_definitions/Sales.java` — customer creation, the title comparison and the two print-only verification steps.
- `src/main/java/com/testinium/step_definitions/Inventory.java` — product creation and the discarded `isDisplayed()` results.
- `src/main/java/com/testinium/step_definitions/Contacts.java` — contact create/delete/edit/print steps, five fixed sleeps and the delete assertion on an action label.
- `src/main/java/com/testinium/step_definitions/Calendar.java` — view switching, the 12-branch month mapping used to build the expected period label, event creation and edit.
- `src/main/java/com/testinium/step_definitions/Notes.java` — note creation, edit path reusing `InventoryP.saveBtn`, and the New → Today drag assertion.
- `src/main/java/com/testinium/step_definitions/EmployeeStage.java` — stage-navigation title assertions, employee creation message, listing and edit steps with 8 fixed sleeps.
- `src/main/java/com/testinium/step_definitions/Hooks.java` — the `@After` failure-screenshot attachment and unconditional driver close that constitute F-012-RQ-001 and F-012-RQ-004.
- `src/main/java/com/testinium/pages/LoginP.java` — `name=login`, `name=password`, `//button[.='Log in']`, `#oe_main_menu_navbar`, `alert`, and the unused `Reset Password` locator.
- `src/main/java/com/testinium/pages/LogOutP.java` — `.o_user_menu`, `//a[.='Log out']` and the browser-back warning selector.
- `src/main/java/com/testinium/pages/SessionP.java` — the `id=login` / `id=password` locators used by the bootstrap step.
- `src/main/java/com/testinium/pages/CrmP.java` — 28 CRM locators including the id-based edit fields and drag endpoints.
- `src/main/java/com/testinium/pages/SalesP.java` — 20 sales locators, predominantly generated `o_field_input_*` ids.
- `src/main/java/com/testinium/pages/InventoryP.java` — 8 inventory locators including the `EY` listing selector and the save button reused by Notes.
- `src/main/java/com/testinium/pages/ContactsP.java` — 16 contact locators including the indexed checkbox and the print dropdown.
- `src/main/java/com/testinium/pages/CalendarP.java` — 21 calendar locators including the date attributes and the hard-coded time-cell index.
- `src/main/java/com/testinium/pages/NotesP.java` — 10 notes locators including the `data-id` stage endpoints and the referenced note title.
- `src/main/java/com/testinium/pages/EmployeeP.java` — 15 employee locators plus `login()` with hard-coded `posmanager50@info.com` credentials.
- `target/cucumber.json` — the only recorded execution evidence: CRM `@Smoke` run (2 passed, 2 failed, 3 skipped steps) and one Contact scenario, both wrapped in unresolved merge-conflict markers.
- `target/rerun.txt` — the outstanding failed location `file:src/main/resources/features/Crm.feature:9:24`.
- `target/cucumber-reports.html`, `target/cucumber/cucumber-html-reports/` — HTML and PrettyReports outputs, also carrying conflict markers, used as evidence for F-012-RQ-002.
- `image/Jenkins-Cucumber-Reports.png`, `image/Jira-Test-Exectuion.png` — the report and Jira-execution screenshots the README embeds (second filename misspelled in the repository).


# 3. Technology Stack

## 3.1 Programming Languages

The checkout contains exactly three authored languages: **Java 8** for every line of executable logic (25 files, 1,643 lines under `src/main/java/com/testinium/`), **Gherkin** for the 10 acceptance specifications under `src/main/resources/features/`, and **Groovy** for the 17-line scripted Jenkins pipeline in the root file `Jenkins`. XML (the Maven descriptor), Markdown (`README.md`) and a single git-attributes line complete the inventory. No compiled language other than Java exists in the repository, so the reference-baseline entries for Python, TypeScript/JavaScript, Swift, Kotlin and Objective-C have no counterpart here; §3.2 records the same finding for the frameworks and libraries those languages would bring.

### 3.1.1 Language Inventory by Component

| Component or platform | Language | Version or target | Evidence |
|---|---|---|---|
| Page objects, step definitions, utilities, runners | Java | 8 (`maven.compiler.source` = `maven.compiler.target` = `8`) | `pom.xml:11-14`; `src/main/java/com/testinium/{pages,runners,step_definitions,utilities}` |
| Acceptance specifications | Gherkin (Cucumber-JVM 7 dialect, English keywords) | Parsed by `cucumber-java` 7.2.3 | `src/main/resources/features/*.feature` (10 files) |
| Build definition | XML (Maven POM, modelVersion 4.0.0) | Schema `maven-4.0.0.xsd` | `pom.xml:1-5` |
| CI orchestration | Groovy (Jenkins scripted Pipeline DSL, `node {}` / `stage()`) | No Groovy or Jenkins version pinned in the repository | `Jenkins:1-17` |
| Generated report artefacts | HTML, JSON, plain text | Emitted by Cucumber 7 built-in plugins and PrettyReports | `CukesRunner.java:9-14`; `target/` |

The Java sources stay at a deliberately low language level: a repository-wide scan finds no lambda, no stream, no enhanced `for` loop and no `var`. The most recent language features in use are the Java 7 diamond operator (`new InheritableThreadLocal<>()`, `Driver.java:17`) and the Java 7 string `switch` (`Driver.java:29`). Concurrency is not expressed in the code at all beyond the thread-local driver holder; parallelism is delegated entirely to the build (§3.6.2).

Two JavaScript-shaped artefacts must not be mistaken for application languages: `target/cucumber/cucumber-html-reports/js/` holds jQuery, Chart.js, Bootstrap and tablesorter assets that the reporting plugin copies into its generated site, and `.gitattributes:1` disables GitHub Linguist's `.html` detection (`*.html linguist-detectable=false`) for the same generated output. Neither is authored source.

### 3.1.2 Selection Criteria

| Language | Why it is in this stack | Evidence |
|---|---|---|
| Java 8 | Every core library declares a Java 8 floor, so 8 is the lowest common denominator that satisfies Selenium 3.141.59, Cucumber-JVM 7, WebDriverManager 5.1.0 and reporting-plugin 7.2.0 simultaneously (§3.2.2) | `pom.xml:11-14`; `README.md:47` ("JDK 1.8+") |
| Gherkin | The suite is positioned as a BDD reference implementation, and requirement traceability is carried as scenario text tagged with Jira keys (`@UPGN-286` … `@UPGN-344`) | `README.md:38-43`, `README.md:95-149`; `src/main/resources/features/` |
| Groovy | Present only because Jenkins Pipeline is written in it; no Groovy executes on a developer workstation or during a test run | `Jenkins:1-17` |
| XML / Markdown | Build descriptor and documentation; no behaviour depends on them | `pom.xml`; `README.md` |

Language choice here was not open: the dependencies pin the JDK level, and the Cucumber runner's `glue` package and `features` path pin the Gherkin Java binding. The only stack-level language decision visible in the repository is the JDK 8 target, expressed as two POM properties rather than a pinned compiler-plugin version (§3.6.1).

### 3.1.3 Language Constraints and Dependencies

| Constraint | Consequence | Evidence |
|---|---|---|
| JDK 8 is the build floor, but only `source`/`target` are set — `maven.compiler.release` is not | Building on a JDK newer than 8 permits calls to APIs absent from JDK 8, producing class files that still claim version 8 | `pom.xml:11-14`; no compiler plugin declaration in `pom.xml:15-32` |
| Java 8 excludes records, sealed types, pattern matching and modules | Suite code cannot adopt modern Java constructs without raising the compiler target; the JDK 8 line is also where Selenium 3 stops being the supported generation | language scan over `src/main/java`; §3.2.2 |
| Gherkin keywords are English and step text binds to glue by exact string match | Any reword of a step in a `.feature` file breaks its binding until the matching `@Given/@When/@Then` annotation is renamed | `CukesRunner.java:16` (`glue`); `LoginSD.java:19-26` |
| Assertions compare against browser-localized text | The French validation message `"Veuillez renseigner ce champ."` and English month names built in `Calendar.java:59,115` make the browser locale part of the language contract | `Login.feature` (`@UPGN-288`); `Calendar.java:59,115` |
| Groovy/Jenkins versions are unpinned in the repository | Pipeline behaviour depends on the agent's installed Jenkins, Groovy and plugin versions (§3.4.2, §3.6.3) | `Jenkins:1-17` |
| No second compiled language or compiler plugin exists | There is no polyglot build: no Kotlin, Scala, Groovy, TypeScript or JavaScript compiler is declared, so all extension work stays in Java 8 | `pom.xml:15-32` |


## 3.2 Frameworks & Libraries

Five external open-source frameworks and libraries carry the whole suite, and a sixth layer is the JDK 8 standard library itself. Nothing else is declared: the POM lists eight dependency entries resolving to seven distinct coordinates, and there is no assertion library, logging facade, HTTP client, mocking framework, JSON parser, dependency-injection container or cloud SDK anywhere in the repository.

### 3.2.1 Core Frameworks and Versions

| Framework or library | Declared version | Responsibility in this suite | Evidence |
|---|---|---|---|
| Cucumber-JVM — `cucumber-java` | 7.2.3 | Gherkin parsing, step-annotation binding (`io.cucumber.java.en.*`), `Scenario` object for attachments, plugin lifecycle | `pom.xml:53-58`; 92 annotations across 11 glue classes; `Hooks.java:4,12-16` |
| Cucumber-JVM — `cucumber-junit` | 7.2.3 (test scope) **and** 7.3.4 (unscoped) | JUnit 4 integration: `@RunWith(Cucumber.class)` and `@CucumberOptions` | `pom.xml:59-65,76-80`; `CukesRunner.java:3-20`; `FailedTestRunner.java:3-12` |
| Selenium WebDriver — `selenium-java` | 3.141.59 | Browser automation: `WebDriver`, `By`, `WebElement`, `PageFactory`/`@FindBy`, `WebDriverWait`/`ExpectedConditions`, `Actions`, `Keys`, `TakesScreenshot`/`OutputType`, `ChromeDriver`, `FirefoxDriver` | `pom.xml:35-40`; imports across `pages/`, `step_definitions/`, `utilities/` |
| JUnit 4 — `junit` | 4.13.2 | Execution entry point (`@RunWith`), assertion vocabulary (28 `Assert.*` call sites), per-scenario teardown hook (`@After`) | `pom.xml:71-75`; `Hooks.java:5,11`; `LoginSD.java:9,46,51,57,62` |
| WebDriverManager | 5.1.0 | Resolves and downloads the matching browser driver binary at run time, so no driver is vendored | `pom.xml:41-46`; `Driver.java:3,31,37` |
| PrettyReports — `me.jvt.cucumber:reporting-plugin` | 7.2.0 | Renders the navigable HTML report site under `target/cucumber`, referenced by fully qualified class name in the plugin array | `pom.xml:66-70`; `CukesRunner.java:13` |
| JDK 8 standard library | Bound to the JDK installed on the machine | Configuration loading (`java.util.Properties`, `java.io.FileInputStream`), thread-scoped driver storage (`InheritableThreadLocal`), wait units (`TimeUnit`), `List` for multi-element locators | `ConfigurationReader.java:3-17`; `Driver.java:8,17`; `SalesP.java:48` |

The Cucumber versions resolve as one artifact per coordinate: Maven keeps a single `cucumber-junit`, so the effective JUnit integration comes from one 7.x release while `cucumber-java` stays at 7.2.3. The suite therefore runs on a mixed 7.2.3/7.3.x Cucumber set inside the same major line, and because `pom.xml` declares no `<dependencyManagement>`, the versions of the transitive `cucumber-core`/`gherkin` artifacts are implicit rather than pinned.

The architectural pattern those libraries express is Page Object Model with `PageFactory`: each of the 10 page classes initialises its 131 `@FindBy` fields in its constructor, and the glue layer only calls page-object members.

```java
public LoginP(){
    PageFactory.initElements(Driver.getDriver(), this);
}
```

```mermaid
flowchart TD
    subgraph SpecLayer["Specification layer"]
        GH["Gherkin .feature files<br/>10 files, 34 scenarios"]
    end
    subgraph ExecLayer["Execution layer"]
        CUK["cucumber-java 7.2.3<br/>92 step bindings"]
        CJU["cucumber-junit 7.3.4<br/>JUnit 4 integration"]
        JUN["junit 4.13.2<br/>runner + assertions"]
    end
    subgraph DriverLayer["Browser driver layer"]
        SEL["selenium-java 3.141.59<br/>WebDriver API"]
        WDM["webdrivermanager 5.1.0<br/>binary provisioning"]
    end
    subgraph ReportLayer["Reporting layer"]
        PLUG["Cucumber html / json / rerun plugins"]
        PRETTY["reporting-plugin 7.2.0<br/>PrettyReports site"]
    end
    JVM["JDK 8 runtime"]
    BROWSER["Chrome or Firefox<br/>installed on host"]
    ERP["Odoo / Upgenix ERP<br/>under test"]

    GH --> CUK
    CUK --> CJU
    CJU --> JUN
    CUK --> SEL
    SEL --> WDM
    SEL --> BROWSER
    WDM --> BROWSER
    BROWSER --> ERP
    CUK --> PLUG
    CUK --> PRETTY
    JUN --> JVM
    CUK --> JVM
    SEL --> JVM
```

### 3.2.2 Compatibility Requirements

| Component | Upstream requirement | Status in this build |
|---|---|---|
| `selenium-java` 3.141.59 | Java 8 or newer; last release of the Selenium 3 line (published 2018-11-14), documented as legacy; speaks both the legacy JSON Wire Protocol and W3C WebDriver, choosing by handshake | Satisfied by the Java 8 target in `pom.xml:11-14`; the suite cannot move to a Selenium release that dropped Java 8 without raising the JDK |
| `webdrivermanager` 5.1.0 | Java 8; declares Selenium as a `provided` dependency and contains explicit Selenium 3 / Selenium 4 compatibility branching | Compatible with the pinned Selenium 3.141.59 and does not upgrade it; the Selenium 3 pairing is supported by the library's compatibility code, not by an upstream test matrix |
| `cucumber-java` 7.2.3 | Java 8 compile target; Cucumber-JVM raises its baseline to Java 17 only from v8 | Satisfied; the project is one major version below that break |
| `cucumber-junit` 7.3.4 (effective) | Java 8; declares `junit:junit` 4.13.2, i.e. the JUnit 4 integration only | Satisfied; JUnit 5's `cucumber-junit-platform-engine` is not used, so the suite cannot adopt JUnit 5 without switching the runner artifact |
| `reporting-plugin` 7.2.0 | Java 8 toolchain; requires Cucumber-JVM major version 7 and the `io.cucumber` artifact family (with the pre-7 `info.cukes` artifacts it fails with "Unrecognized plugin") | Satisfied — the suite is on Cucumber 7.2.3/7.3.4 |
| `maven-surefire-plugin` 3.0.0-M5 | Maven 3.0 and JDK 7 minimum (3.0.0-M6 onwards requires Maven 3.2.5 / JDK 8) | Satisfied by any JDK 8 + Maven 3 agent, including the Jenkins agent |
| `junit` 4.13.2 | Java 5 or newer; final JUnit 4 release (2021-02-13); JUnit 4 is in maintenance mode | Satisfied, and it is the version `cucumber-junit` 7.3.4 itself expects |

Three compatibility consequences follow from that table and shape the rest of the stack:

1. **The dependency graph is not pinned, only the leaves are.** Without `<dependencyManagement>` or a Cucumber BOM, the transitive `cucumber-core`, `gherkin` and `selenium-*` versions are whatever Maven derives from the nearest declared leaves, and the duplicate `cucumber-junit` declaration makes the intended version ambiguous by inspection.
2. **Browser and driver versions move independently of the build.** Selenium 3.141.59 is a 2018 artifact while Chrome and Firefox auto-update on the host; `WebDriverManager` closes that gap at run time by resolving a driver matching the installed browser (`Driver.java:31`), which is why the suite can run at all against the browser version recorded in the committed report (`chrome=105.0.5195.102`).
3. **The stack has no forward upgrade path that keeps Java 8.** Newer Selenium releases require Java 11 or newer, and Cucumber-JVM 8 requires Java 17, so any modernisation of either library forces a JDK upgrade first.

### 3.2.3 Supporting Libraries and Justification for Each Major Choice

| Choice | Justification grounded in the repository | What would break without it |
|---|---|---|
| Cucumber-JVM as the driver of execution | The specifications already exist as Gherkin with Jira-issue tags, and both runners are `@RunWith(Cucumber.class)` with `features`/`glue` paths; Cucumber is the only component that can read `src/main/resources/features` | No scenario would execute and no report would be produced |
| Selenium WebDriver rather than an HTTP or API client | The subject under test is a browser-only Odoo UI: elements are located by generated ids and XPath (`o_field_input_125`, `//button[.='Log in']`), and 6 `Actions` calls perform drag-and-drop between kanban cards | No HTTP client or Jira/REST library is declared anywhere, so UI automation is the only integration mechanism present |
| JUnit 4 rather than JUnit 5 | `cucumber-junit` 7.x is the JUnit 4 integration; the suite depends on `@RunWith`, and `Assert` supplies all 28 assertions | The runners would not start under Surefire as configured |
| WebDriverManager | No driver binary, no `webdriver.chrome.driver` system property and no `ChromeOptions` exist in the repository; the only provisioning call is `WebDriverManager.chromedriver().setup()` | The browser could not be launched without manual driver installation, and the README's "browser driver … class path is set" prerequisite would be mandatory rather than optional |
| PrettyReports (`reporting-plugin`) | It is the only component producing the multi-page, history-friendly HTML site the README's Jenkins screenshots show; it is invoked as a plugin string, so it needs no compile-time API | Reports would degrade to the single-page `target/cucumber-reports.html` and the raw JSON |
| `javafaker` 1.0.2 | Declared in `pom.xml:47-52` but imported by no source file — test data is literal in the feature files and step definitions | Nothing: it is dead weight and a supply-chain surface with no compensating value (§3.3.3) |
| No logging, mocking, HTTP, JSON or DI library | Zero imports and zero POM entries for SLF4J/Log4j/Logback, Mockito, RestAssured/Apache HttpClient, Jackson/Gson or Spring; diagnostics are `System.out.println` (`ConfigurationReader.java:22`) | Nothing needs replacing today, but the absence explains why failures are diagnosed from Cucumber's own output and screenshots rather than application logs |

Reference-baseline components that would live in this sub-section — Flask, Langchain, React/TypeScript, TailwindCSS, React Native, Swift, Kotlin, Objective-C and ElectronJS — appear in no POM entry and no source file; §3.4 and §3.6 record the same absence for the cloud, container and CI items of that baseline.


## 3.3 Open Source Dependencies

The project declares eight dependency entries that resolve to seven distinct Maven coordinates, plus one build plugin, all fetched from Maven Central at build time — `pom.xml` declares no `<repositories>`, `<pluginRepositories>`, `<dependencyManagement>`, `<profiles>` or `<parent>`, so nothing overrides the default central registry. The repository ships no Maven wrapper (`mvnw`, `.mvn/`), no lock file and no licence inventory (no `LICENSE`, `NOTICE` or third-party attribution file is tracked), so every version below is resolved afresh by the machine's own Maven on each build.

### 3.3.1 Declared Dependencies, Registries and Versions

| Coordinate | Version | Scope | Role and usage evidence |
|---|---|---|---|
| `org.seleniumhq.selenium:selenium-java` | 3.141.59 | compile (default) | Browser automation; `ChromeDriver`/`FirefoxDriver` instantiated in `Driver.java:32,38`; aggregate artifact that supplies the driver bindings without separate declarations |
| `io.github.bonigarcia:webdrivermanager` | 5.1.0 | compile (default) | Driver-binary resolution; sole call sites `Driver.java:31,37` |
| `com.github.javafaker:javafaker` | 1.0.2 | compile (default) | **No imports anywhere** — declared but unused (`pom.xml:47-52`) |
| `io.cucumber:cucumber-java` | 7.2.3 | compile (default) | Step annotations and `Scenario`; 92 `@Given/@When/@Then/@And` bindings |
| `io.cucumber:cucumber-junit` | 7.2.3 | `test` | Superseded by the 7.3.4 declaration below |
| `me.jvt.cucumber:reporting-plugin` | 7.2.0 | compile (default) | PrettyReports HTML site; used as the plugin string `me.jvt.cucumber.report.PrettyReports:target/cucumber` (`CukesRunner.java:13`) |
| `junit:junit` | 4.13.2 | compile (default) | `@RunWith`, `@After`, 28 `Assert.*` calls |
| `io.cucumber:cucumber-junit` | 7.3.4 | compile (default) | Second declaration of the same coordinate, no scope; the JUnit 4 entry point that actually drives both runners |

Registry and resolution notes:

- All eight entries resolve from **Maven Central**; no `<repositories>` element exists, and the five POM comments that link to `mvnrepository.com` document provenance only.
- Because `io.cucumber:cucumber-junit` appears twice, Maven keeps exactly one version per coordinate; the 7.3.4 declaration removes the 7.2.3 entry's `test` scope, so the JUnit integration lands on the main classpath while `cucumber-java` stays at 7.2.3 (§3.2.1).
- Transitives are unpinned: the aggregate `selenium-java` artifact pulls the Selenium driver modules (why `ChromeDriver` and `FirefoxDriver` compile without extra declarations), `cucumber-java` pulls Cucumber core and Gherkin, `cucumber-junit` expects `junit` 4.13.2, and `reporting-plugin` 7.2.0 imports `io.cucumber:cucumber-bom:7.2.0` for `cucumber-core` and `gherkin` at runtime.

### 3.3.2 Build Plugins and Default Lifecycle Surface

Only one build plugin is declared: `org.apache.maven.plugins:maven-surefire-plugin:3.0.0-M5` (`pom.xml:17-30`). Every other plugin in the lifecycle is inherited from the Maven super-POM with no version of its own, which the committed build output evidences: `target/classes/features/*.feature` shows the resources plugin copying Gherkin into the classpath, `target/classes/com/testinium/**/*.class` shows the compiler plugin running, and `mvn clean test` in the pipeline (`Jenkins:8,10`) shows the clean and test bindings. Because the compiler plugin's version is inherited while Java 8 is expressed as `maven.compiler.source`/`target` properties only (`pom.xml:11-14`), the compiler that actually runs depends on the Maven installation, not on the repository.

### 3.3.3 Dependency Hygiene Findings

| Finding | Impact | Evidence |
|---|---|---|
| `io.cucumber:cucumber-junit` declared twice (7.2.3 test-scoped, 7.3.4 unscoped) | The intended version is ambiguous on inspection; minor-version skew between `cucumber-java` 7.2.3 and the effective `cucumber-junit` 7.3.x is left to Maven's resolution | `pom.xml:59-65,76-80` |
| `javafaker` 1.0.2 declared, never imported | Unused third-party surface in the build and an unnecessary transitive tree; test data is literal in the feature files | `pom.xml:47-52`; repository-wide import scan |
| Selenium pinned to 3.141.59, the last Selenium 3 release (2018-11-14) and a documented legacy line | No further patch releases, dual-protocol behaviour, and no path to newer Selenium without raising the JDK (§3.2.2) | `pom.xml:35-40` |
| No version centralisation (no parent POM, `<dependencyManagement>` or version properties per dependency) | Every bump is a manual edit of a literal version; transitive versions are implicit | `pom.xml:1-82` |
| `WebDriverManager` downloads a driver binary at run time with no version pin or checksum | Binary provenance depends on the download source of each run, and the agent needs outbound network access | `Driver.java:31,37` |
| JUnit pinned to 4.13.2, the final JUnit 4 release; JUnit 4 is in maintenance mode | No JUnit 5 features, now or later, without replacing the runner artifact | `pom.xml:71-75` |
| No dependency or licence scanning anywhere in build or pipeline | Vulnerabilities and licence obligations of the seven coordinates are unaudited; the pipeline has only clone, test and report stages | `Jenkins:1-17`; `pom.xml:15-32` |
| Compiled output committed to version control | Four `.class` files and full report output are tracked, so stale binaries accompany the sources | `target/classes/**/*.class`; `target/cucumber*` |


## 3.4 Third-Party Services

Four third-party systems are involved in a run, and only one of them is called by the suite's own code path: the ERP under test, the driver-binary download that `WebDriverManager` performs, the Git remote the pipeline clones, and the Jenkins job that consumes the JSON reports. No authentication provider, cloud API, monitoring backend, test-management service or AI service is integrated anywhere in the repository.

### 3.4.1 External APIs and Integrations

| Service or system | Direction and mechanism | Configuration surface | Evidence |
|---|---|---|---|
| Odoo / Upgenix ERP under test | Outbound, through a real browser only: page loads and UI interactions performed by WebDriver. No REST, SOAP, GraphQL or SDK call exists in the sources | `web.table.url` (login/navigation) and `url` (employee-stage navigation) read from `configuration.properties` | `LoginSD.java:22-24`; `Session.java:14`; `EmployeeStage.java:18,24,60,93`; absent HTTP-client imports repository-wide |
| Browser driver distribution | Outbound HTTPS download performed by `WebDriverManager` before each browser launch; the library chooses the download location, and no repository, proxy, version or checksum is configured here | None — the provisioning call takes no arguments | `Driver.java:31,37` |
| GitHub (source control) | Inbound clone by the pipeline; the remote is hard-coded | `git 'https://github.com/BalamiRR/Upgenix-QA.git'` in the pipeline versus `git clone https://github.com/BalamiRR/Testinium-QA.git` in the README — two different repository names for the same checkout | `Jenkins:2-4`; `README.md:59` |
| Jenkins (Cucumber reports plugin) | Inbound: the `cucumber` pipeline step reads the Cucumber JSON written into the workspace and publishes HTML reports on the build page | Step arguments `fileIncludePattern: '**/*.json'`, `sortingMethod: 'ALPHABETICAL'`, all threshold numbers `-1`; provided by the plugin with id `cucumber-reports` | `Jenkins:14-16` |
| Jira | No integration — referenced by convention through 12 `@UPGN-…` scenario tags and a README screenshot only | None | `Login.feature`, `Logout.feature`, `EmployeeFc.feature`; `README.md:163-165` |

### 3.4.2 Authentication Services

There is no authentication service in the stack: the repository declares no Auth0, OAuth, OIDC, SAML, LDAP or token client, and no credential-provider chain. Authentication is exercised as a UI behaviour against the ERP's own login form, and credentials arrive from exactly two places:

| Credential path | Source | Evidence |
|---|---|---|
| Explicit persona logins | Plaintext `Examples` tables in Gherkin (SalesManager and PosManager accounts) | `Login.feature`; `Logout.feature` |
| Shared login step | `username` and `password` keys from `configuration.properties` | `Session.java:15-16` |
| Hard-coded employee account | Literal `posmanager50@info.com` / `posmanager` inside a page object | `EmployeeP.java:59-63` |

Session state is whatever the browser holds; no cookie, `localStorage` or token API is touched by the suite, and the only session-security assertion is the browser-back check in `LogOutSD.java:23-34`. The practical security consequences are that working ERP credentials are readable by anyone with repository access, that there is no secret manager or environment isolation, and that screenshots captured on failure (`Hooks.java:14-15`) may include authenticated pages.

### 3.4.3 Monitoring, Observability and Test Management Tools

| Capability | Status in this stack | Evidence |
|---|---|---|
| Application logging / APM / metrics | Absent — no SLF4J, Log4j, Logback, Micrometer, OpenTelemetry or agent configuration; the only diagnostic print is `System.out.println` in the configuration loader | `ConfigurationReader.java:22`; repository-wide import scan |
| Result reporting | Present, entirely file-based: Cucumber JSON, HTML, rerun list and the PrettyReports site; Jenkins renders those JSON files | `CukesRunner.java:9-14`; `Jenkins:14-16` |
| Failure evidence | One PNG per failed scenario attached to the Cucumber scenario | `Hooks.java:12-16` |
| Dashboard / trend surface | Jenkins build page through the Cucumber reports plugin; the repository stores a screenshot of it | `Jenkins:14-16`; `image/Jenkins-Cucumber-Reports.png` |
| Test-management tool | Absent — no Jira, Xray, Zephyr, TestRail, Testinium or ALM client, and no credentials for one | repository-wide import scan; `README.md:163-165` |
| Build status as a quality signal | Not usable as one: the Surefire configuration ignores test failures, so a green build says nothing about scenario outcomes | `pom.xml:25`; §2.4.1 (F-015) |

### 3.4.4 Cloud Services and Other Third-Party Platforms

No cloud SDK, object-storage client, managed-database driver, serverless runtime or AI service appears in the POM or the sources — there is no AWS, Azure, GCP, S3, MongoDB Atlas, Auth0, OpenAI or Langchain dependency to point at. The only cloud touchpoints are indirect and outside the suite's code: GitHub hosts the repository the pipeline clones (`Jenkins:3`), and the ERP instance under test is reached wherever its URL points (`web.table.url`), which the repository neither fixes nor restricts. The reference-baseline items AWS, Docker, Terraform, GitHub Actions, Auth0, MongoDB and Langchain are therefore recorded as not applicable to this system; §3.5 and §3.6 document each absence against the manifest and the source tree.

Integration requirements implied by the four real services, in operational terms: outbound HTTPS from the test host to the ERP and to the driver-download location, an installed browser whose version `WebDriverManager` can satisfy, read access to the Git remote from the Jenkins agent, and a Jenkins installation carrying the Cucumber reports plugin so the `cucumber` step in `Jenkins:14-16` resolves.


## 3.5 Databases & Storage

This system has no database, no schema, no migration, no ORM, no cache subsystem and no storage service. Its persistence surface is four-part: one externally supplied properties file read at startup, the report artefacts it writes into `target/`, the business records it creates inside the ERP under test, and the browser's own session state.

### 3.5.1 Primary and Secondary Databases

| Store category | Present | Evidence |
|---|---|---|
| Relational database (any vendor) | No | No JDBC driver, `DataSource`, connection string, dialect or SQL statement appears in `pom.xml` or in any of the 25 Java files |
| Document or key-value database (e.g. MongoDB) | No | No MongoDB, Redis, Cassandra or similar driver declared or imported |
| Embedded database (H2, SQLite, Derby) | No | Absent from the dependency list and the imports |
| ORM, migration or schema tool (Hibernate, Flyway, Liquibase) | No | No mapping annotations, no `persistence.xml`, no migration scripts |
| Cache server | No | No cache client or configuration |
| Seed data or fixtures | No | No SQL scripts, CSV, Excel or JSON fixtures exist under `src/main/resources`, whose entire content is the 10 Gherkin files |

The only database in the picture belongs to the subject under test — the Odoo-family ERP's own store — and it is reached exclusively through the browser UI by way of the 131 `@FindBy` locators. The suite holds no connection, credentials or schema knowledge for it, so there is no primary or secondary database to specify for this repository.

### 3.5.2 Data Persistence Strategies

| Strategy | Mechanism | Location and lifecycle | Evidence |
|---|---|---|---|
| Runtime configuration | `java.util.Properties` loaded from `configuration.properties` in the process working directory by a static initializer | External to the repository (not tracked); read once per JVM, lost at exit; supplies the six keys `browser`, `web.table.url`, `url`, `username`, `password`, `EmplTitle` | `ConfigurationReader.java:9-25`; `Driver.java:27`; `Session.java:14-16`; `EmployeeStage.java:18,24,31` |
| Result artefacts | Cucumber `html:`, `json:` and `rerun:` plugins plus the PrettyReports plugin | `target/cucumber-reports.html`, `target/cucumber.json`, `target/rerun.txt`, `target/cucumber/` site; overwritten per run, deleted by `mvn clean`, and committed to Git in this checkout | `CukesRunner.java:9-14`; `target/` |
| Compiled specification copy | Maven resources plugin copying the Gherkin tree onto the classpath | `target/classes/features/*.feature` — derived, regenerated on every build | `target/classes/features/` |
| Business records in the system under test | Scenarios create records through the UI and leave them there: pipelines, a product named `IBM`, contacts, employees, the customer `Lucas`, notes, calendar events | Persistent inside the ERP, never cleaned up, accumulating across runs with fixed names | `Crm.java:36`; `Inventory.java:49`; `Sales.java:44`; `Contacts.java:81`; `Notes.java:35` |
| Failure evidence | Screenshot bytes obtained via `TakesScreenshot` and attached to the Cucumber `Scenario` | Embedded in the JSON/HTML output produced by the run rather than written as separate image files | `Hooks.java:12-16` |
| Browser session state | Cookies and storage managed implicitly by Chrome or Firefox | Per scenario instance; destroyed by `Driver.closeDriver()` (`quit()` + `remove()`) | `Driver.java:50-55`; `Hooks.java:17` |

### 3.5.3 Caching Solutions

| Layer | Cache present | Detail |
|---|---|---|
| Application-level cache | No | No Caffeine, Ehcache, Guava cache or equivalent dependency, and no in-memory map used as a store beyond the driver holder |
| Per-run object cache | Yes, implicitly | `private static InheritableThreadLocal<WebDriver>` (`Driver.java:17`) holds one browser per thread and is reused by every step of the scenario, then removed in `closeDriver()`; this is the only reused state the code keeps |
| Driver-binary cache | Yes, library-managed | `WebDriverManager` keeps downloaded driver binaries in its own local cache and reuses them on later runs; the repository configures neither the cache location nor a pinned version (`Driver.java:31`) |
| Build or CI cache | No | The pipeline has no cache stage and the POM no repository manager or cache configuration | 
| Report cache | No | Each run overwrites the four artefacts; no history is kept beyond what the committed `target/` happens to retain |

### 3.5.4 Storage Services

No storage service is used: there is no object store, shared network file system, artifact repository or database-as-a-service in the POM or the pipeline, and `pom.xml` declares no `distributionManagement`, so nothing is published anywhere. All artefacts are local to the machine that ran the tests — the developer workstation or the Jenkins workspace — which makes the Jenkins job's own retention the only durable history of results. The consequences worth recording are that `target/rerun.txt` is a line-referenced, single-run file consumed by `FailedTestRunner` (`FailedTestRunner.java:11`), that the reports committed under `target/` are a stale snapshot and even carry unresolved merge-conflict markers, and that report artefacts can contain screenshots of ERP pages holding business data.


## 3.6 Development & Deployment

The development and delivery path is deliberately minimal: a developer runs the Cucumber runner from an IDE or invokes Maven locally, and a Jenkins job does the same on an agent and publishes the resulting JSON. There is no container image, no infrastructure-as-code definition, no GitHub Actions workflow and no deployable artefact.

### 3.6.1 Development Tools and Build System

| Tool | Version requirement | Role | Evidence |
|---|---|---|---|
| JDK | 1.8 or newer (build compiles to Java 8 bytecode) | Compiles and runs the suite; the runtime floor of every library (§3.2.2) | `README.md:47`; `pom.xml:11-14` |
| Apache Maven | 3.0 minimum (Surefire 3.0.0-M5's declared requirement) | Single-module build and lifecycle driver; no wrapper is committed, so Maven must be installed | `pom.xml:15-32`; absence of `mvnw`/`.mvn` |
| IntelliJ IDEA | Not pinned | Primary IDE; the README requires its Maven and Cucumber plugins to resolve features and glue from the IDE | `README.md:49-52` |
| Browser | Chrome (implicitly the supported browser) or Firefox | Executes the UI interactions; must be installed on the machine | `Driver.java:29-42` |
| Browser driver | Resolved at run time | Historically a manual prerequisite ("browser driver … class path is set"); in practice supplied by `WebDriverManager` | `README.md:53`; `Driver.java:31,37` |
| Git | Not pinned | Checkout of the source tree, performed by the pipeline and by developers | `Jenkins:3`; `README.md:59-64` |
| Jenkins | Not pinned, with the Cucumber reports plugin installed | Continuous integration (§3.6.3) | `Jenkins:1-17` |

The build itself is a single Maven module — `org.example:testinium-qa:1.0-SNAPSHOT`, modelVersion 4.0.0, no parent and no explicit `<packaging>` (jar by default) — so it inherits the standard lifecycle and produces no publishable artefact. Java 8 is expressed only through the `maven.compiler.source` and `maven.compiler.target` properties; the compiler, resources and jar plugins are inherited unversioned from the Maven super-POM, and the sole declared build plugin is `maven-surefire-plugin` 3.0.0-M5.

```xml
<maven.compiler.source>8</maven.compiler.source>
<maven.compiler.target>8</maven.compiler.target>
```

Documented invocation paths:

| Path | Command | Source |
|---|---|---|
| Full build plus suite invocation | `mvn clean test` | `Jenkins:6-12` |
| HTML report via a property override | `mvn test -Dcucumber.options="–plugin html:target/cucumber-reports.html"` | `README.md:157` (the flag is preceded by an en dash in the README rather than `--`, so the command as printed will not parse) |
| Rerun report via a property override | `mvn test -Dcucumber.options="–plugin rerun:target/rerun.txt"` | `README.md:161` (same en-dash defect) |
| Runner direct from the IDE | Execute `CukesRunner` (`@Smoke` tag filter) or `FailedTestRunner` (`@target/rerun.txt`) | `README.md:68-93`; `CukesRunner.java:7-20`; `FailedTestRunner.java:8-12` |

### 3.6.2 Execution, Artefacts and Browser Provisioning

Surefire is configured with `parallel=methods`, `useUnlimitedThreads=true` (the `threadCount` cap is commented out), `testFailureIgnore=true`, and an include of `**/CukesRunner*.java`. Because all suite classes compile from `src/main/java` into `target/classes` and the checkout contains no `test-classes` directory, that include matches nothing Surefire can load; the wiring consequence for the "Run tests" stage is recorded in §2.4.1 (F-011) and §3.6.3 below.

| Artefact | Produced by | Consumed by |
|---|---|---|
| `target/cucumber-reports.html` | Cucumber `html:` plugin | Humans opening the single-page report |
| `target/cucumber.json` | Cucumber `json:` plugin | The Jenkins `cucumber` step via `fileIncludePattern: '**/*.json'` |
| `target/rerun.txt` | Cucumber `rerun:` plugin | `FailedTestRunner` through `features = "@target/rerun.txt"` |
| `target/cucumber/` (multi-page site) | PrettyReports (`me.jvt.cucumber.report.PrettyReports`) | Humans reviewing overview, feature, step and tag pages |
| PNG screenshots | `Hooks` on failure, attached to the `Scenario` | Embedded in the JSON/HTML output above |

Browser provisioning is per scenario, not per run: `Driver.getDriver()` lazily builds one browser per thread, maximises the window, applies a 10-second implicit wait, and `Hooks` quits it after every scenario (`Driver.java:21-45`, `Hooks.java:17`). Only `ChromeDriver` and `FirefoxDriver` are constructed, no `ChromeOptions`/`FirefoxOptions` are set, and there is no headless mode, remote `WebDriver` or Grid configuration anywhere — so the executing host must provide a graphical session with a real browser installed.

### 3.6.3 Containerization, Infrastructure as Code and CI/CD

| Concern | Status | Evidence |
|---|---|---|
| Containerization | None — no `Dockerfile`, `.dockerignore`, compose file or Kubernetes manifest is tracked | `git ls-files` census of the repository |
| Infrastructure as Code | None — no Terraform, CloudFormation, Pulumi, Ansible or Chef content | repository file census |
| GitHub Actions | None — no `.github/workflows/` directory | repository file census |
| Other hosted CI | None — no `.gitlab-ci.yml`, Azure Pipelines, CircleCI, Travis or Jenkinsfile at a CI convention path | repository file census |
| Pipeline definition | One scripted Jenkins pipeline in the extension-less root file `Jenkins` (17 lines): `stage('Clone code')` → `stage('Run tests')` → `stage('Generate report')` | `Jenkins:1-17` |
| Agent requirements | JDK 8, Maven 3.0+, a Chrome (or Firefox) installation, outbound HTTPS for the driver download and the ERP URL, the Cucumber reports plugin, and Git access to the remote | `Jenkins:3,8,10,14-16`; `Driver.java:31` |
| Artefact archiving / retention | None — no `archiveArtifacts`, no `junit` step, no workspace cleanup, no timeout, no notification step; reports exist only in the workspace and on the build page | `Jenkins:1-17` |
| Test-outcome gating | None — `testFailureIgnore=true` decouples build result from scenario result, and the test stage may execute nothing at all when Surefire finds no matching test classes | `pom.xml:25-28`; §2.4.1 (F-011) |
| Deployment | Not applicable — the deliverable is report output, not a runnable service; version `1.0-SNAPSHOT` is never published and no `distributionManagement` is declared | `pom.xml:7-9` |

```mermaid
flowchart LR
    SCM["GitHub remote<br/>BalamiRR/Upgenix-QA.git"]
    subgraph Agent["Jenkins agent: node block"]
        CLONE["stage: Clone code"]
        RUN["stage: Run tests<br/>mvn clean test"]
        PUB["stage: Generate report<br/>cucumber step"]
        CLONE --> RUN
        RUN --> PUB
    end
    OUT["Workspace artefacts<br/>target/classes, cucumber-reports.html,<br/>cucumber.json, rerun.txt, cucumber/"]
    PAGE["Jenkins build page<br/>Cucumber reports"]
    SCM --> CLONE
    RUN --> OUT
    OUT --> PUB
    PUB --> PAGE
```

The reference-baseline deployment items — AWS as cloud platform, Docker, Terraform and GitHub Actions — are all absent from this repository for the same reason: the system is a browser-driven test harness whose only runtime dependency is an installed JVM, Maven, browser and reachable ERP, so it has nothing to containerise, provision or deploy. Reaching parity with that baseline would mean adding a headless-capable browser layer first, since nothing in `Driver.java` can run without a display.


## 3.7 References

- `pom.xml` — the complete declared stack: coordinates `org.example:testinium-qa:1.0-SNAPSHOT`, Java 8 compiler properties, the single Surefire 3.0.0-M5 plugin with its parallel/failure-ignore/include configuration, all eight dependency entries with versions and scopes, and the absence of any parent, repositories, dependency management, profiles or packaging element.
- `Jenkins` — the scripted Jenkins pipeline: clone remote, `sh`/`bat "mvn clean test"`, and the `cucumber` report step with `fileIncludePattern: '**/*.json'` and `sortingMethod: 'ALPHABETICAL'`.
- `README.md` — positioning as a Cucumber BDD reference implementation, the JDK 1.8+/Maven/IntelliJ/plugin/browser-driver prerequisites, the `CukesRunner` sample, the two `-Dcucumber.options` report commands (with their en-dash defect), and the Jira and Jenkins screenshots.
- `.gitattributes` — the single `*.html linguist-detectable=false` rule that excludes generated HTML from language statistics.
- `src/main/java/com/testinium/utilities/Driver.java` — browser provisioning through `WebDriverManager.chromedriver().setup()`, direct `ChromeDriver`/`FirefoxDriver` construction, the `browser` configuration key, the `InheritableThreadLocal<WebDriver>` holder, the 10-second implicit wait, and the `quit()`/`remove()` teardown.
- `src/main/java/com/testinium/utilities/ConfigurationReader.java` — `java.util.Properties` + `FileInputStream("configuration.properties")` loading from the working directory and the `System.out.println` fallback when the file is missing.
- `src/main/java/com/testinium/runners/CukesRunner.java` — the four plugin entries (`html:`, `json:`, `rerun:`, `me.jvt.cucumber.report.PrettyReports:`), the `features`/`glue` paths, and the `@Smoke` tag filter.
- `src/main/java/com/testinium/runners/FailedTestRunner.java` — the rerun runner reading `@target/rerun.txt`.
- `src/main/java/com/testinium/step_definitions/Hooks.java` — the `@After` screenshot attachment (`TakesScreenshot`, `OutputType.BYTES`, `scenario.attach`) and driver closure.
- `src/main/java/com/testinium/step_definitions/LoginSD.java` — the Selenium and JUnit API in use (`WebDriverWait`, `ExpectedConditions`, `By`, `Assert`) and the `web.table.url` lookup.
- `src/main/java/com/testinium/step_definitions/Session.java` — the shared login step reading `web.table.url`, `username` and `password` from configuration.
- `src/main/java/com/testinium/step_definitions/EmployeeStage.java` — the `url` and `EmplTitle` configuration keys.
- `src/main/java/com/testinium/step_definitions/{Crm,Notes,Contacts,Inventory,Sales,Calendar,LogOutSD}.java` — `Actions` drag-and-drop, `Keys`, the literal test data written into the ERP, and the localized/locale-sensitive assertions.
- `src/main/java/com/testinium/pages/LoginP.java` — `PageFactory.initElements(Driver.getDriver(), this)` and the `@FindBy` locator style.
- `src/main/java/com/testinium/pages/{CrmP,SalesP,EmployeeP}.java` — generated-id/XPath locators, the `List<WebElement>` locator, and the hard-coded `posmanager50@info.com` account.
- `src/main/java/com/testinium/pages/` — the 10 page classes holding the 131 `@FindBy` fields.
- `src/main/java/com/testinium/` — the 25-file, 1,643-line Java source tree whose imports were inventoried for the dependency and language findings.
- `src/main/resources/features/` — the 10 Gherkin files that make up the declarative input layer.
- `src/main/resources/features/{Login,Logout,EmployeeFc}.feature` — plaintext credential `Examples` tables, the French validation message, and the `@UPGN-…` Jira tags.
- `target/` — the committed build output: `classes/`, `cucumber-reports.html`, `cucumber.json`, `rerun.txt` and the `cucumber/` PrettyReports site, including the recorded `chrome=105.0.5195.102` capability.
- `target/classes/features/` — evidence that the Maven resources plugin copies the Gherkin tree onto the classpath.
- `target/cucumber/cucumber-html-reports/js/` — the vendored jQuery/Chart.js/Bootstrap assets that are report output, not application JavaScript.
- `image/Jenkins-Cucumber-Reports.png` — the stored screenshot of the Jenkins Cucumber reports dashboard.
- `image/Jira-Test-Exectuion.png` — the stored screenshot showing manual Jira test execution, the only Jira linkage in the repository.
- [web] Selenium — *Upgrade to Selenium 4* and *Migrating from Selenium 3* (`selenium.dev/documentation`) — confirmed the Java 8 floor, the dual OSS/W3C protocol behaviour of Selenium 3, and Selenium 4's W3C-only default.
- [web] Selenium — *Downloads* and *Legacy documentation* (`selenium.dev/downloads`, `selenium.dev/documentation/legacy`) — confirmed 3.141.59 is the last Selenium 3 Java release and appears only in the archive.
- [web] Selenium — *Java 8 support in Selenium* (2023) — confirmed newer Selenium releases raised the baseline to Java 11.
- [web] Maven Central — `org/seleniumhq/selenium/selenium-java/3.141.59/` — confirmed the 2018-11-14 publication date; SeleniumHQ `README.md` at tag `selenium-3.141.59` confirmed "built with Java 8".
- [web] bonigarcia/webdrivermanager — `CHANGELOG.md`, `pom.xml` and `WebDriverManager.java` at tag `webdrivermanager-5.1.0`, plus issue #1092 — confirmed Java 8 compatibility, Selenium declared `provided`, and the explicit Selenium 3/4 compatibility branching.
- [web] Maven Central — `io/cucumber/cucumber-jvm/7.2.3` and `io/cucumber/cucumber-junit/7.3.4` POMs — confirmed the Java 8 compile target and that `cucumber-junit` 7.3.4 declares `junit` 4.13.2.
- [web] cucumber/cucumber-jvm — v8.0.0 release notes and issue #2962 — confirmed that the Java 17 baseline arrives only with Cucumber-JVM 8.
- [web] Jamie Tanna — `cucumber-reporting-plugin` `build.gradle` and `README.md` at v7.2.0, plus the `reporting-plugin-7.2.0.pom` — confirmed the Java 8 toolchain, the Cucumber-JVM 7 / `io.cucumber` requirement, and the `me.jvt.cucumber.report.PrettyReports:<dir>` plugin name.
- [web] Apache Maven — *Maven Surefire Plugin, System Requirements History* — confirmed Surefire 3.0.0-M5 requires Maven 3.0 and JDK 7.
- [web] Maven Central — `junit/junit/4.13.2` POM and directory listing, plus `junit.org/junit4` — confirmed the Java 5 floor, the 2021-02-13 final-release date, and JUnit 4's maintenance-only status.
- [web] Jenkins — *Cucumber reports* plugin page, *Pipeline Steps Reference* entry for `cucumber`, plugin `README.md` and `pom.xml` — confirmed the plugin id `cucumber-reports`, its `fileIncludePattern`/`sortingMethod`/threshold parameters, its consumption of Cucumber JSON, and that the step is valid inside a scripted `node {}` pipeline.


# 4. Process Flowchart

## 4.1 Workflow Actors, Boundaries and Notation

### 4.1.1 Actors and Swimlane Assignment

Every workflow in this specification executes inside one JVM and drives one remote web application; the "actors" are therefore software components rather than people or departments. The lanes used by every diagram in this section are fixed as follows.

| Swimlane | Actor | Responsibility in the flow | Evidence |
|---|---|---|---|
| Trigger | Developer IDE or Jenkins agent | Starts a run, either by executing a runner class directly or by `mvn clean test` | `README.md:68-93`, `Jenkins:5-14` |
| Build | Apache Maven and `maven-surefire-plugin` 3.0.0-M5 | Compiles `src/main/java` into `target/classes`, copies `features`, then launches the one runner class its `<includes>` pattern matches | `pom.xml:15-32` |
| Test engine | Cucumber-JVM 7.x behind JUnit 4 `@RunWith(Cucumber.class)` | Reads `features`, `glue`, `tags`, `dryRun` and the four report plugins from `@CucumberOptions`; selects scenarios; reports per-step status | `CukesRunner.java:7-20`, `pom.xml:53-80` |
| Automation | Glue code (`com.testinium.step_definitions`), 11 classes, 92 bindings | Binds Gherkin text to browser actions and JUnit `Assert` assertions; owns the `@After` teardown | `src/main/java/com/testinium/step_definitions/` |
| Automation | Page objects (`com.testinium.pages`), 10 classes, 131 `@FindBy` locators | Locate ERP controls; initialised through `PageFactory.initElements(Driver.getDriver(), this)` | `src/main/java/com/testinium/pages/`, e.g. `LoginP.java:9-11` |
| Automation | `Driver` and `ConfigurationReader` | One browser per thread from an `InheritableThreadLocal`; `configuration.properties` lookups | `Driver.java:11-57`, `ConfigurationReader.java:7-29` |
| Driver supply | `WebDriverManager` 5.1.0 and the installed browser binary | Resolves the driver executable, then Selenium launches Chrome or Firefox | `Driver.java:30-41`, `pom.xml:42-46` |
| Subject under test | Odoo-family ERP reached at the configured URL | Renders the UI, enforces field rules and role permissions, persists business records | `LoginSD.java:22-23`, `LoginP.java:13-32` |
| Evidence | Cucumber plugins and PrettyReports | Write `target/cucumber-reports.html`, `target/cucumber.json`, `target/rerun.txt`, `target/cucumber/`; the `@After` hook attaches PNG screenshots | `CukesRunner.java:9-14`, `Hooks.java:11-18` |
| Delivery | Jenkins `cucumber` step | Aggregates every `**/*.json` into the build page | `Jenkins:15-17` |

### 4.1.2 System Boundary

The boundary is narrow and is drawn by what the code can reach. Inside the boundary: the Gherkin specifications, the glue and page layers, the driver factory, and the four report artifacts. Outside the boundary, three external systems are contacted, and only three.

```mermaid
flowchart LR
    subgraph INSIDE["Inside the harness boundary"]
        FEAT["Gherkin specifications<br/>10 feature files"]
        GLUE["Glue and page layers<br/>92 bindings, 131 locators"]
        DRV["Driver factory<br/>InheritableThreadLocal"]
        ART["Report artifacts<br/>html, json, rerun, PrettyReports"]
    end
    subgraph OUTSIDE["External systems"]
        ERPSYS[("ERP under test<br/>web.table.url")]
        WDM["WebDriverManager<br/>driver-binary host"]
        BROWSER["Local browser process"]
        GH["GitHub remote"]
        JENK["Jenkins with Cucumber plugin"]
    end
    FEAT --> GLUE
    GLUE --> DRV
    DRV --> WDM
    DRV --> BROWSER
    BROWSER --> ERPSYS
    GLUE --> ART
    GH --> JENK
    JENK --> ART
```

Three consequences follow from this boundary and are stated here because the later sub-sections depend on them:

1. **No programmatic service integration exists.** A full-text sweep of every tracked file for HTTP-client, database, messaging, scheduling and spreadsheet/JSON-parsing APIs returned no hit in `src/main/java` (the only matches were the substring `DriverManager` inside `Driver.java` and the words `POI`/`Excel` inside a chart script in `target/cucumber-reports.html`). The harness therefore has no API, event or batch integration to document; §4.4 documents the three interactions it does have and says so explicitly.
2. **No Jira, ALM or test-management write path exists.** Issue keys appear only as Gherkin tags (`@UPGN-286` … `@UPGN-292`, `@UPGN-340` … `@UPGN-344`), and the screenshots in `image/Jira-Test-Exectuion.png` and `image/Jenkins-Cucumber-Reports.png` show results transferred by hand or by the Jenkins plugin.
3. **The ERP is the only stateful participant.** All business state changes in every flow below are the ERP's; the harness persists only report artifacts.

### 4.1.3 Notation and Diagram Conventions

All diagrams are Mermaid.js and use one convention set, so a reader can compare flows directly.

| Element | Meaning in this section |
|---|---|
| `([text])` stadium node | Start or end point of a workflow |
| `[text]` rectangle | Process step, one Gherkin step or one glue method call |
| `{text}` diamond | Decision point; both outgoing edges are labelled with the condition |
| `[(text)]` cylinder | A persistent store (the ERP database or an on-disk artifact) |
| `subgraph` block | A swimlane; the lane title names the actor from §4.1.1 |
| Edge label `F-0xx` | The step belongs to the requirement family documented in §2.1 |
| Edge label with "fail" / "timeout" | The error path analysed in §4.7 |

Two scope notes apply to every flow. First, a **Gherkin step is the unit of process** — Cucumber reports per-step status, so a flow that stops mid-scenario ends on the boundary of the step that threw. Second, **`dryRun = false`** (`CukesRunner.java:17`) means every flow below is executed against a live ERP; there is no simulation, stub or fixture layer anywhere in the repository.


## 4.2 High-Level System Workflow

The canonical run has exactly one shape: a trigger hands the project to Maven, Maven launches the single Cucumber runner, Cucumber selects scenarios by tag, each step drives a real browser against the ERP, and a teardown hook closes the browser and flushes four report artifacts. Everything else in this section is a variation of that shape.

### 4.2.1 High-Level System Workflow

```mermaid
flowchart TD
    subgraph L_TRIGGER["Trigger lane"]
        S(["Run started<br/>IDE run or mvn clean test"])
    end
    subgraph L_BUILD["Build lane: Maven and Surefire"]
        P1["Compile src/main/java<br/>copy features into target/classes"]
        P2["Surefire applies include<br/>**/CukesRunner*.java"]
        D0{"Runner class<br/>loadable as a test?"}
    end
    subgraph L_ENGINE["Test engine lane: Cucumber-JVM"]
        P3["Read CucumberOptions<br/>features, glue, tags, dryRun, plugins"]
        P4["Parse 10 feature files<br/>build the scenario inventory"]
        D1{"Any scenario matches<br/>tags = @Smoke?"}
        P5["Execute Background steps"]
        P6["Execute the scenario's steps in order"]
    end
    subgraph L_AUTO["Automation lane"]
        P7["First glue field initialiser<br/>calls Driver.getDriver"]
        D2{"browser key resolved<br/>from configuration.properties?"}
        P8["WebDriverManager resolves the driver<br/>browser launched and maximised"]
        P9["Page object locates the control<br/>and performs the action"]
        D3{"Wait or assertion<br/>satisfied?"}
    end
    subgraph L_ERP["ERP lane"]
        P10[("Odoo-family ERP<br/>record created, edited or deleted")]
    end
    subgraph L_EVIDENCE["Teardown and evidence lane"]
        P11["Hooks.teardownScenario runs as @After"]
        D4{"scenario.isFailed?"}
        P12["Attach PNG screenshot<br/>named after the scenario"]
        P13["Driver.closeDriver<br/>quit browser and clear thread link"]
        P14["Plugins flush html, json, rerun<br/>and PrettyReports artifacts"]
        E_NONE(["No scenarios executed<br/>build still succeeds"])
        E_NOCFG(["Run aborts with NullPointerException<br/>in Driver.getDriver"])
        E_OK(["Scenario passed"])
        E_FAIL(["Scenario failed<br/>build still succeeds"])
    end

    S --> P1 --> P2 --> D0
    D0 -- "no" --> E_NONE
    D0 -- "yes" --> P3 --> P4 --> D1
    D1 -- "no" --> E_NONE
    D1 -- "yes" --> P5 --> P6 --> P7 --> D2
    D2 -- "no, key is null" --> E_NOCFG
    D2 -- "yes" --> P8 --> P9 --> P10 --> D3
    D3 -- "yes, steps remain" --> P6
    D3 -- "yes, last step" --> E_OK --> P11
    D3 -- "no" --> E_FAIL --> P11
    P11 --> D4
    D4 -- "yes" --> P12 --> P13
    D4 -- "no" --> P13
    P13 --> P14
```

### 4.2.2 Step-by-Step Walkthrough

| # | Step | Actor | Evidence | Failure or divergence |
|---|---|---|---|---|
| 1 | A run is triggered by executing `CukesRunner` in an IDE or by `mvn clean test` in the pipeline | Developer or Jenkins | `README.md:68-93`, `Jenkins:5-14` | — |
| 2 | Maven compiles the Java sources and copies the ten feature files to `target/classes/features` | Build | `pom.xml:15-32`, `target/classes/features/` | Compilation failure ends the run before any scenario executes |
| 3 | Surefire matches only `**/CukesRunner*.java` | Build | `pom.xml:26-28` | The checkout contains no `test-classes` directory, so the include can match nothing and the run executes zero scenarios while the build still succeeds |
| 4 | Cucumber reads `features = "src/main/resources/features"`, `glue = "com/testinium/step_definitions"`, `dryRun = false`, `tags = "@Smoke"` and four plugins | Test engine | `CukesRunner.java:9-18` | An undefined step makes the scenario `undefined` and it is not executed |
| 5 | Scenario selection applies the tag filter | Test engine | `CukesRunner.java:18`, `Crm.feature:1` | Only `@Smoke` on `Crm.feature` matches, so a default run reaches four CRM scenarios and nothing else |
| 6 | For each selected scenario the `Background` block runs first | Test engine | `Crm.feature:6-7`, `Session.java:12-18` | The background step performs the login and asserts nothing, so a rejected login surfaces later as a missing element in the first business step |
| 7 | The first glue method that touches a page object or the driver triggers `Driver.getDriver()` | Automation | `LoginP.java:9-11`, `LoginSD.java:17`, `Driver.java:21-45` | If `browser` is `null` the `switch` at `Driver.java:29` throws `NullPointerException`; the run aborts on the first step |
| 8 | `WebDriverManager.chromedriver().setup()` resolves the driver binary, a browser is constructed, maximised, and a 10-second implicit wait is applied | Driver supply | `Driver.java:30-41` | Driver download requires outbound network access; the `firefox` branch still provisions Chrome's driver |
| 9 | Each step locates controls through `@FindBy` fields on an initialised page object and acts on them | Automation | `LoginP.java:13-32`, `InventoryP.java:14-36` | A stale locator raises `NoSuchElementException` or a wait `TimeoutException` |
| 10 | The ERP validates input, applies role permissions and persists the record | ERP | `Inventory.feature:26-31`, `EmployeeP.java:41-48` | ERP-side rule violations surface as notification text or missing elements, not as API errors |
| 11 | Assertions run at the end of the step | Automation | `LoginSD.java:41-58`, `Calendar.java:41-47` | `AssertionError` fails the step; later steps in the same scenario are reported `skipped` |
| 12 | `@After teardownScenario` captures a screenshot on failure and always quits the browser | Evidence | `Hooks.java:11-18` | Only failure screenshots exist; a passing scenario captures nothing |
| 13 | Cucumber flushes the four artifacts; Jenkins later aggregates every `**/*.json` | Evidence | `CukesRunner.java:9-14`, `Jenkins:15-17` | `testFailureIgnore=true` (`pom.xml:25`) keeps the build green regardless of step status |

### 4.2.3 Terminal States of the Workflow

The flow above has five distinct terminal states, and only two of them indicate whether the ERP is healthy. Distinguishing them is a precondition for reading any result from this harness.

| Terminal state | Condition | Observable signal | Does it mean the ERP works? |
|---|---|---|---|
| Scenario passed | All steps of all selected scenarios passed | Cucumber status `passed`; counts in `target/cucumber.json` | Yes, for the selected slice only |
| Scenario failed | A step threw `AssertionError`, `NoSuchElementException` or a wait `TimeoutException` | Status `failed`, PNG attachment, entries in `overview-failures.html` and `rerun.txt` | Yes — evidence the ERP differs from expectation or the UI changed |
| No scenarios executed | Surefire found no loadable test class, or no scenario matched `@Smoke` | Empty or absent reports; green build | No signal at all |
| Run aborted on configuration | `configuration.properties` missing or `browser` unresolved | `NullPointerException` at `Driver.java:29`; the "File is not found in the ConfigurationReader class" line on stdout | No signal about the ERP |
| Undefined or skipped steps | A step text has no binding, or an earlier step failed | Status `undefined` / `skipped`; the committed `target/cucumber.json` records 3 skipped steps | No signal for the affected scenarios |

The last three rows are why §4.7 treats "build success" as a non-signal and why §4.8 records the timing budgets rather than any service-level target.


## 4.3 Authentication and Session Lifecycle Flows

Authentication is the only workflow every other feature depends on: six feature files open with `Given User login to test other features`, one feature opens with `When User is on the dashboard`, and two feature files navigate the login page themselves. The three flows below are therefore the upstream half of the whole suite.

### 4.3.1 Login and Credential Validation (F-001)

`Login.feature` holds five Scenario Outlines, all preceded by `Given User is on the upgenix login page` (`Login.feature:9-10`). The flow has three mutually exclusive ERP responses and four different assertions, so the decision structure is explicit rather than implied by step order.

```mermaid
flowchart TD
    subgraph L_SPEC["Feature lane: Login.feature"]
        S0(["Background: User is on the upgenix login page"])
        S1["When User enters string username"]
        S2["And User enters string password"]
        S3["And User clicks the login button"]
        S4["And User clicks the enter button"]
        S5["Then User should see the password in bullet signs"]
    end
    subgraph L_GLUE["Glue lane: LoginSD"]
        G0["Driver.get of web.table.url"]
        G1["inputEmail.sendKeys"]
        G2["inputPassword.sendKeys"]
        G3["button.click"]
        G4["wait 3 s for visibility of dashboard element"]
    end
    subgraph L_ERP["ERP lane"]
        V1{"Both fields filled<br/>and credentials valid?"}
        V2{"Both fields filled<br/>and credentials rejected?"}
        V3{"A field left empty?"}
        R1["Dashboard rendered<br/>oe_main_menu_navbar present"]
        R2["Alert banner rendered<br/>class alert"]
        R3["Browser blocks submission<br/>and reports validationMessage"]
    end
    subgraph L_ASSERT["Assertion lane"]
        A1{"Page title equals Odoo?"}
        A2{"alertErrorMessage is displayed?"}
        A3{"validationMessage equals the expected string?"}
        A4{"password input type equals password?"}
        PASS(["Step passed"])
        FAIL(["Step failed: AssertionError or TimeoutException"])
    end

    S0 --> G0 --> S1 --> G1 --> S2 --> G2
    G2 --> S5 --> A4
    G2 --> S3 --> G3
    S2 --> S4 --> G3
    G3 --> V1
    V1 -- "yes" --> R1 --> G4 --> A1
    V1 -- "no, wrong password or user" --> V2
    V2 -- "yes" --> R2 --> A2
    V2 -- "no" --> V3
    V3 -- "yes" --> R3 --> A3
    A1 -- "pass" --> PASS
    A1 -- "fail" --> FAIL
    A2 -- "pass" --> PASS
    A2 -- "fail" --> FAIL
    A3 -- "pass" --> PASS
    A3 -- "fail" --> FAIL
    A4 -- "pass" --> PASS
    A4 -- "fail" --> FAIL
```

| Scenario | Tag | Decision exercised | ERP response expected | Assertion actually executed | Evidence |
|---|---|---|---|---|---|
| Log in with valid credentials, 13 SalesManager and 15 PosManager rows | `@UPGN-286` | Credentials valid | Dashboard with navbar `#oe_main_menu_navbar` and title `Odoo` | Visibility wait then `assertEquals` on the title | `Login.feature:13-54`, `LoginSD.java:41-47` |
| Log in with invalid credentials, 5 + 5 rows mixing wrong password, malformed user and near-miss accounts | `@UPGN-287` | Credentials rejected | Alert banner with class `alert` | `assertTrue(isDisplayed)` | `Login.feature:57-81`, `LoginSD.java:49-52` |
| Submit with the username field empty | `@UPGN-288` | Field-level constraint | Browser-native message `Veuillez renseigner ce champ.` | Attribute read from the `login` element, then `assertEquals` | `Login.feature:84-99`, `LoginSD.java:54-58` |
| Password masking by default | `@UPGN-289` | None — no submission | Input renders with `type=password` | `assertTrue(type.equals("password"))` | `Login.feature:104-118`, `LoginSD.java:60-63` |
| Submit with the Enter key, 3 + 3 rows | `@UPGN-290` | Keyboard submission | Same dashboard as `@UPGN-286` | Same title assertion | `Login.feature:121-142`, `LoginSD.java:65-68` |

Two facts limit what this flow proves. The Enter-key scenario never presses Enter: `User clicks the enter button` is bound to `loginP.button.click()`, byte-for-byte the same call as `User clicks the login button` (`LoginSD.java:36-39` and `65-68`). And the title assertion is locale-independent only because the ERP returns `Odoo`; the logout flow asserts a different, marketing-style title (§4.3.3), so the pair is not a single consistent contract with the ERP.

### 4.3.2 Shared Authenticated Session Bootstrap (F-003)

The seven-times-reused `Given User login to test other features` is the compressed login: three actions, no wait, no assertion (`Session.java:12-18`). Its flow is deliberately minimal, which is why every module flow downstream inherits a silent-authentication risk.

```mermaid
flowchart LR
    subgraph L_BG["Background lane"]
        B0(["Given User login to test other features"])
    end
    subgraph L_GLUE["Glue lane: Session"]
        B1["Driver.get of web.table.url"]
        B2["inputLogin.sendKeys of username property"]
        B3["inputPass.sendKeys of password property"]
        B4["loginButton.click"]
    end
    subgraph L_ERP["ERP lane"]
        B5{"Credentials from configuration<br/>accepted?"}
        B6["Dashboard rendered"]
        B7["Login page retained<br/>or alert shown"]
    end
    B0 --> B1 --> B2 --> B3 --> B4 --> B5
    B5 -- "yes" --> B6
    B5 -- "no" --> B7
    B6 --> N1["Next business step proceeds"]
    B7 --> N2["First business step fails on a missing module link"]
```

The step asserts nothing, so a rejected login does not fail here; it fails one step later with a `NoSuchElementException` in the module flow, which is the most common failure shape in this suite (§4.8 discusses the diagnostic cost). `EmployeeFc.feature` bypasses this step entirely: it has a prose-only `Background:` line with no steps and starts from `When User is on the dashboard`, which re-navigates to the `url` property and calls `EmployeeP.login()` with the hard-coded pair `posmanager50@info.com` / `posmanager` (`EmployeeStage.java:22-26`, `EmployeeP.java:59-63`).

### 4.3.3 Logout and Session Invalidation (F-002)

Logout is the only flow in the suite that exercises browser history as a security boundary, and it has the longest chain of ERP confirmations.

```mermaid
flowchart TD
    subgraph L_SPEC["Feature lane: Logout.feature"]
        O0(["Background: Given User is on the upgenix login page"])
        O1["Login with string username and string password"]
        O2["And User should see the dashboard"]
        O3["And User click Log out option"]
        O4["Then User should see the login dashboard"]
        O5["Then User can not click the step back button to go the home page"]
    end
    subgraph L_GLUE["Glue lane: LogOutSD"]
        O6["wait 3 s for o_user_menu visibility"]
        O7["popUpButton.click then logOutButton.click"]
        O8["assertEquals on title<br/>Login pipe Best solution for startups"]
        O9["navigate back then assert warning is displayed"]
    end
    subgraph L_ERP["ERP lane"]
        O10{"Session terminated<br/>server side?"}
        O11["Login page rendered"]
        O12["Warning dialog rendered<br/>o_dialog_warning modal-body"]
    end
    O0 --> O1 --> O2 --> O3 --> O6 --> O7 --> O10
    O10 -- "yes" --> O11 --> O4 --> O8
    O4 --> O5 --> O9 --> O12
    O10 -- "no" --> F1(["Step failed"])
    O8 --> P1(["Scenario passed"])
    O12 --> P1
```

| Checkpoint | Business rule verified | Where enforced | Evidence |
|---|---|---|---|
| User menu reachable after login | An authenticated session exposes the account menu | Page object locator | `LogOutP.java:14-15` |
| Logout action applied | Selecting `Log out` ends the session and returns the login page | Title assertion on `Login | Best solution for startups` | `LogOutSD.java:23-28` |
| History does not restore the session | A terminated session cannot be resumed with the browser back button | Warning dialog must be displayed after `navigate().back()` | `LogOutSD.java:30-34`, `LogOutP.java:20-21` |
| Coverage breadth | Both personas, three accounts each | Six example rows across two Examples tables | `Logout.feature:21-33`, `47-59` |

The back-button assertion is the strongest authorisation check in the repository, and it is the only one that observes a server-side session decision rather than a rendered label.


## 4.4 ERP Module Regression Flows

Seven flows cover the seven ERP modules. They share one skeleton, which is worth stating once so the per-module diagrams can concentrate on what differs:

```mermaid
flowchart LR
    A["Open module from the ERP menu<br/>partialLinkText or absolute xpath"] --> B["Open the list or kanban view"]
    B --> C["Click the create control<br/>accesskey c or o-kanban-button-new"]
    C --> D["Fill mandatory fields<br/>sendKeys on generated field ids"]
    D --> E{"Save or Cancel"}
    E -- "save" --> F[("Record persisted in the ERP")]
    E -- "cancel" --> G["Form discarded, no record"]
    F --> H["Re-open the module or search for the record"]
    H --> I{"Verification available?"}
    I -- "assertion present" --> J["Status passed or AssertionError"]
    I -- "no assertion" --> K["Status passed regardless of result"]
```

That last branch is the decisive difference between modules: `Hooks` only distinguishes passed from failed, so a flow whose verification step performs no `Assert` can never fail. Assertion counts per glue class make the gap measurable — Calendar 7, EmployeeStage 6, Crm 4, LoginSD 4, Notes 3, LogOutSD 2, Contacts 1, Sales 1, Inventory 0, Session 0.

### 4.4.1 CRM Pipeline Management (F-004)

`Crm.feature` is the only `@Smoke` feature, so this is the flow a default run and the Jenkins pipeline actually execute. It is also the flow with the recorded failures.

```mermaid
flowchart TD
    subgraph CR_SPEC["Feature lane: Crm.feature, tag @Smoke"]
        C0(["Background: User login to test other features"])
        C1["User click on the crm dashboard"]
        C2["User click on the pipeline button"]
        C3["User can create the new pipeline"]
        C4["User can see the total price"]
        C5["User can see new pipeline"]
        C6["User can drag and drop the pipeline"]
        C7["User can see the new changes in progress"]
        C8["User can register new customer"]
        C9["User can print the profile"]
    end
    subgraph CR_GLUE["Glue lane: Crm.java"]
        G1["crmLink click plus 2 s visibility wait"]
        G2["opportunity title test plus ENTER,<br/>customer and customerId click,<br/>expectedRevenue clear and set 8, priority, create"]
        G3["Integer.parseInt of totalPrice text, add 8"]
        G4["Actions clickAndHold, pause 2 s, moveToElement,<br/>pause 2 s, release, then sleep 2 s"]
        G5["customerSideButton, createCustomer,<br/>inputName Test, search string aa"]
    end
    subgraph CR_ASSERT["Assertion lane"]
        D1{"parsed total plus 8 equals 89?"}
        D2{"card title equals test?"}
        D3{"destination card title equals test?"}
        P(["Scenario passed"])
        X(["AssertionError or NoSuchElementException"])
    end

    C0 --> C1 --> G1 --> C2 --> C3 --> G2
    G2 --> C4 --> G3 --> D1
    D1 -- "yes" --> C5 --> D2
    D2 -- "yes" --> P
    D2 -- "no" --> X
    D1 -- "no" --> X
    C6 --> G4 --> C7 --> D3
    D3 -- "yes" --> P
    D3 -- "no" --> X
    C8 --> G5 --> C9
```

| Decision point | Rule applied | Consequence observed |
|---|---|---|
| Which module is reachable from the dashboard | `crmLink` must resolve; the background login asserts nothing | A rejected login fails here, not at the background step |
| Is the pipeline total correct | Hard-coded 89 compared against `Integer.parseInt(totalPrice.getText()) + 8` (`Crm.java:46-56`) | The check passes only when the on-screen total parses to 81; the committed run records `expected:<8> but was:<89>`, i.e. the parse yielded 0 or a non-numeric value — `AssertionError` at `Crm.java:54` |
| Did the drag land on the next stage | Destination card title must equal `test` (`Crm.java:121-130`) | Position-dependent; two `pause(2000)` calls plus a 2 s sleep are the only synchronisation |
| Is the printed profile correct | None — the print step ends on a dropdown click (`Crm.java:145-153`) | Cannot fail |

Both entries in the committed `target/cucumber.json` failure list belong to this flow: the `AssertionError` above and an `org.openqa.selenium.NoSuchElementException` on the same `Crm.feature:13` step, which is what a missing pipeline form control looks like.

### 4.4.2 Sales Customer Management (F-005)

Sales is the only flow that creates a dependent master record mid-form, and it carries a title comparison whose operands make success a race condition.

```mermaid
flowchart TD
    subgraph SA_SPEC["Feature lane: Sales.feature"]
        S1["User click on the sales dashboard"]
        S2["User click customers button"]
        S3["User can create the customer"]
        S4["User can save the customer"]
        S5["User can find his name string from search bar"]
        S6["User can create new customer"]
        S7["User can get the error"]
    end
    subgraph SA_GLUE["Glue lane: Sales.java"]
        G1["salesPartial click"]
        G2["customersButton click plus title comparison<br/>Customers dash plus current title"]
        G3["sendKeys Lucas, address,<br/>stateOptions click, createAndEditState click"]
        G4["stateName Albania, stateCode 78,<br/>countryStateButton, countrySelection"]
        G5["saveButton click, createCustomer click,<br/>customersButton click"]
        G6["searchBar sendKeys name plus ENTER"]
    end
    subgraph SA_ERP["ERP lane"]
        E1{"Mandatory name field filled?"}
        E2["Customer plus new state and country persisted"]
        E3["Notification manager shows<br/>The following fields are invalid:"]
    end
    subgraph SA_ASSERT["Assertion lane"]
        A1{"Customers dash plus title equals<br/>Customers dash Odoo?"}
        A2["No assertion: values printed to stdout only"]
        P(["Scenario passed"])
        X(["AssertionError"])
    end

    S1 --> G1 --> S2 --> G2 --> A1
    A1 -- "yes" --> S3
    A1 -- "no" --> X
    S3 --> G3 --> G4 --> S4 --> G5 --> E1
    E1 -- "yes" --> E2 --> S5 --> G6 --> A2
    E1 -- "no" --> E3 --> S7 --> A2
    S6 --> G3
    A1 -- "pass" --> P
    A2 --> P
```

| Decision point | Rule applied | Consequence observed |
|---|---|---|
| Customers list reached | `assertEquals` between `"Customers - " + getTitle()` and `"Customers - Odoo"` (`Sales.java:31-37`) | Passes only while the browser title is still exactly `Odoo`, i.e. before the customers view finishes loading; once the title is `Customers - Odoo` the expected value becomes `Customers - Customers - Odoo` and the step fails |
| Missing state record | The flow uses the autocomplete entry `Create and Edit...` to create state `Albania` code `78` inside the customer form (`Sales.java:46-52`) | Couples the test to a state record it creates itself; re-running against a database that already holds `Albania` changes the autocomplete outcome |
| Required-name rejection | Expected text `The following fields are invalid:` is read from `o_notification_manager` into a local and printed (`Sales.java:87-96`) | No assertion, so the scenario cannot fail |
| Search finds the customer | `searchBar` accepts `Lucas` and the `nameCheck` text is printed (`Sales.java:66-78`) | No assertion; the Scenario Outline parameter `<name>` is used only for the search string |

### 4.4.3 Inventory Product Management (F-006)

Inventory contains the suite's clearest required-field branch, and its verification steps are the weakest in the repository — the class contains zero `Assert` calls.

```mermaid
flowchart TD
    subgraph IN_SPEC["Feature lane: Inventory.feature"]
        I1["Logged user clicks on Inventory Module"]
        I2["User clicks on Product module"]
        I3["User clicks create button"]
        I4["User enters Product Name"]
        I5["User clicks the save button"]
        I6["User sees the created Product"]
        I7["User should see the error"]
        I8["User should see the title includes the Product Name"]
    end
    subgraph IN_GLUE["Glue lane: Inventory.java, 20 s waits"]
        J1["inventoryModule click"]
        J2["wait for products visibility, then click"]
        J3["createBtn click"]
        J4["productName sendKeys IBM"]
        J5["wait for saveBtn visibility, then click"]
        J6["fieldError.isDisplayed with no Assert"]
        J7["createdProduct.isDisplayed with no Assert"]
        J8["productsList.isDisplayed with no Assert"]
        J9["getTitle equals Products dash Odoo, result discarded"]
    end
    subgraph IN_ERP["ERP lane"]
        K1{"Name field empty?"}
        K2[("Product persisted")]
        K3["Notification manager message"]
    end
    subgraph IN_OUT["Outcome lane"]
        P(["Scenario passed"])
        F(["Step failed: NoSuchElementException or TimeoutException"])
    end

    I1 --> J1 --> I2 --> J2 --> J3 --> J9
    J3 --> I3 --> I4 --> J4 --> I5 --> J5 --> K1
    K1 -- "no" --> K2 --> I6 --> J7 --> P
    K1 -- "yes" --> K3 --> I7 --> J6 --> P
    I8 --> J8 --> P
    J6 --> F
    J7 --> F
    J8 --> F
```

| Decision point | Rule applied | Consequence observed |
|---|---|---|
| Empty-name submission rejected | `inventory.fieldError.isDisplayed()` on `o_notification_manager` (`Inventory.java:42-45`) | Return value discarded, so the branch passes even when no message appears |
| Product actually created | `createdProduct.isDisplayed()` (`Inventory.java:57-60`) | Same gap; additionally the product name is hard-coded `IBM` while the listing check looks for a `span` whose text is `EY` (`InventoryP.java:32-36`) |
| Products view reached | `Driver.getDriver().getTitle().equals("Products - Odoo")` (`Inventory.java:26-29`) | Boolean discarded; the step only fails if the call itself throws |

The only way this flow fails is a missing element or an exhausted wait, which is why its two 20-second waits (`Inventory.java:13,22,38`) function as the real gate.

### 4.4.4 Contact Management (F-007)

Contacts is the only flow that covers the full record lifecycle — create, edit, delete and print — and the only one that reaches a native browser download.

```mermaid
flowchart TD
    subgraph CO_SPEC["Feature lane: Contact.feature"]
        N0(["Background: login, then User is at Contact dashboard"])
        N1["User clicks the create button"]
        N2["User enters name, street, phone and email"]
        N3["User clicks save button"]
        N4["User sees the created new contact details at dashboard"]
        N5["User clicks list section and choose the profile"]
        N6["User clicks Action to choose delete button"]
        N7["User sees deleted profile"]
        N8["User selects the profile, then clicks for editing button"]
        N9["User sees the updated contact details at dashboard"]
        N10["User clicks the print button and then select due payments"]
        N11["User can see the downloaded file"]
    end
    subgraph CO_GLUE["Glue lane: Contacts.java, five 3 s sleeps"]
        M1["contactModule click after 3 s sleep"]
        M2["createContact click after 3 s sleep"]
        M3["nameInput clear and sendKeys,<br/>streetInput, phoneNoInput, emailInput"]
        M4["contactModule click, okBtn click"]
        M5["callList click, sleep 3 s, newContact click"]
        M6["actionInput click, sleep 3 s, deleteInput click"]
        M7["assertEquals of deleteInput text against Deleted"]
        M8["firstUser click, editBtn click,<br/>printInput click, sleep 3 s, duePayment click"]
    end
    subgraph CO_ERP["ERP lane"]
        Q1[("Contact saved")]
        Q2{"Contact removed<br/>from the list?"}
        Q3["Printable report rendered or download started"]
    end
    subgraph CO_ASSERT["Assertion lane"]
        R1{"Menu label equals Deleted?"}
        P(["Scenario passed"])
        X(["AssertionError"])
    end

    N0 --> M1 --> N1 --> M2 --> N2 --> M3 --> N3 --> M4 --> N4
    N5 --> M5 --> N6 --> M6 --> Q2 --> N7 --> M7 --> R1
    R1 -- "yes" --> P
    R1 -- "no" --> X
    N8 --> M8 --> N9 --> P
    N10 --> M8 --> Q3 --> N11 --> P
```

| Decision point | Rule applied | Consequence observed |
|---|---|---|
| Deletion occurred | `contactP.deleteInput.getText()` compared to `Deleted` (`Contacts.java:72-77`) | The element is the Action-menu entry itself (`//a[@data-index='3']`), so the assertion reads the menu label, not the record state |
| Correct contact selected | Fixed index `(//div[@class='o_checkbox']/input)[12]` (`ContactsP.java:38-39`) | Requires at least twelve contacts on the list; a different data volume selects nothing |
| Edit persisted | None — the step re-opens the Contacts module (`Contacts.java:85-88`) | Cannot fail |
| Download produced | None — the step clicks the due-payments menu entry (`Contacts.java:101-104`) | The browser download is never inspected; no filesystem path exists in the code |

### 4.4.5 Calendar Event Management (F-008)

Calendar has the most computed expectations in the suite: it derives the expected label from the widget's own DOM attributes instead of a constant.

```mermaid
flowchart TD
    subgraph CA_SPEC["Feature lane: Calendar.feature, tag @Calendar"]
        A1["User click on the calendar dashboard"]
        A2["User click on day, week and month button"]
        A3["User should see the last stage of calendar view"]
        A4["User click day on the calendar and display day"]
        A5["User click month on the calendar and display month"]
        A6["User click on desired date time"]
        A7["User enters string in the box and clicks the create button"]
        A8["User can see all the note, select it, edit it"]
        A9["User can save all edit"]
    end
    subgraph CA_GLUE["Glue lane: Calendar.java"]
        B1["day click, read dayCalendar text,<br/>read data-month and data-year"]
        B2["12-branch switch maps data-month plus 1 to a month name"]
        B3["build label Meetings then sleep 3 s and read dateActual"]
        B4["dateBox click, assert createNote displayed"]
        B5["summaryBox sendKeys, createButton click,<br/>assert getNote text equals input"]
        B6["editButton click, editText clear and sendKeys,<br/>tagsCheckbox.isSelected discarded"]
    end
    subgraph CA_ERP["ERP lane"]
        D1[("Event created on the fixed table cell index 29")]
        D2["View label re-rendered for the selected period"]
    end
    subgraph CA_ASSERT["Assertion lane"]
        E1{"title equals Meetings dash Odoo?"}
        E2{"computed day label equals dateActual?"}
        E3{"computed month label equals dateActual?"}
        P(["Scenario passed"])
        X(["AssertionError"])
    end

    A1 --> A2 --> A3 --> E1
    A4 --> B1 --> B2 --> B3 --> E2
    A5 --> B2 --> E3
    A6 --> B4 --> A7 --> B5 --> D1 --> P
    A8 --> B6 --> A9 --> P
    E1 -- "yes" --> P
    E1 -- "no" --> X
    E2 -- "yes" --> P
    E2 -- "no" --> X
    E3 -- "yes" --> P
    E3 -- "no" --> X
    B3 --> D2
```

| Decision point | Rule applied | Consequence observed |
|---|---|---|
| Day-view label format | `Meetings` plus month name, day, comma, year built from `data-month`, `data-year` and the highlighted cell (`Calendar.java:49-101`) | Self-consistent with the widget, so it fails when the widget changes, not when the ERP day is wrong |
| Month-view label format | `Meetings` plus month name and year (`Calendar.java:106-158`) | Same self-referential property |
| Event created in the right slot | Fixed locator `(//td[@class='fc-widget-content'])[29]` (`CalendarP.java:40-41`) | Event lands wherever cell 29 happens to be in the current month |
| Event text stored | `assertEquals(calendarP.getNote.getText(), eventName)` (`Calendar.java:174`) | Real assertion, but the expected and actual arguments are swapped, so a mismatch reports inverted names |
| Edit saved | None — the flow ends on `saveButton.click()` (`Calendar.java:198-201`) | Cannot fail |

Both 3-second sleeps in this class sit immediately before a label read (`Calendar.java:99,155`), which is the only case in the suite where a fixed sleep guards an assertion rather than a navigation.

### 4.4.6 Notes Management (F-009)

Notes is the flow whose state transitions are most visible: a note moves between two kanban stages by drag and drop, and the destination column is asserted.

```mermaid
flowchart TD
    subgraph NO_SPEC["Feature lane: Notes.feature"]
        T1["User clicks the Notes module"]
        T2["User clicks create button in Notes module"]
        T3["User enters a tag name and a description"]
        T4["User clicks save button"]
        T5["User sees the created new notes"]
        T6["User clicks the edit button, enters new description"]
        T7["User should see the Notes list"]
        T8["User move element from New section to Today section"]
        T9["User sees Today new added element"]
    end
    subgraph NO_GLUE["Glue lane: Notes.java"]
        U1["sleep 2 s, notesModule click"]
        U2["wait for creatingNotes, then click"]
        U3["tagsN sendKeys New Tag plus ENTER, tabindex click,<br/>description sendKeys, saveBtn click"]
        U4["assertEquals of createdMessage text against Note created"]
        U5["appK click on the existing note title"]
        U6["description clear and sendKeys FKASDFGASDFADSFADS,<br/>inventoryP.saveBtn click, notesModule click"]
        U7["Actions clickAndHold newTable, pause 2 s,<br/>moveToElement todayTable, pause 2 s, release"]
        U8["assertEquals of todayTable text against Today"]
    end
    subgraph NO_ERP["ERP lane"]
        V1[("Note created in the New stage")]
        V2{"Card moved to Today?"}
    end
    subgraph NO_ASSERT["Assertion lane"]
        P(["Scenario passed"])
        X(["AssertionError"])
    end

    T1 --> U1 --> T2 --> U2 --> T3 --> U3 --> T4 --> V1 --> T5 --> U4 --> P
    T6 --> U5 --> U6 --> T7 --> P
    T8 --> U7 --> V2 --> T9 --> U8
    U4 -- "no" --> X
    U8 -- "yes" --> P
    U8 -- "no" --> X
```

| Decision point | Rule applied | Consequence observed |
|---|---|---|
| Note creation confirmed | Flash message must equal `Note created` (`Notes.java:49-54`) | Solid assertion; the arguments to `assertEquals` are swapped, so a failure message inverts expected and actual |
| Editable note exists | Step targets the fixed title `BDD Approach Framework with Cucumber` (`NotesP.java:35-36`) | Depends on a note that must already exist in the ERP, not one this suite created |
| Stage transition | Source `(//div[@data-id='1193']/div)[2]` and target `(//div[@data-id='1194']/div)[1]` (`NotesP.java:38-42`) | Record ids are environment-specific; the drag silently does nothing against another database |
| Destination column correct | `todayTable` text must equal `Today` (`Notes.java:82-88`) | Asserts the column header, not the moved card, so it passes even when the drag fails |

That last row is a design decision worth flagging for maintenance: it converts a drag failure into a green result, which §4.6 discusses as an unverifiable transaction boundary.

### 4.4.7 Employee Management (F-010)

Employees is the only flow that re-authenticates inside the scenario and the only one that walks a three-stage side menu before creating a record.

```mermaid
flowchart TD
    subgraph EM_SPEC["Feature lane: EmployeeFc.feature, tags @UPGN-340 to @UPGN-344"]
        W1["User is on the dashboard or employees dashboard"]
        W2["User clicks Employees stage"]
        W3["User clicks Challenges stage"]
        W4["User clicks Departments stage"]
        W5["User should see the last stage title"]
        W6["User creates new employees string in the Employees stage"]
        W7["User should see the Employee created message under full profile"]
        W8["User should see listed employees in the Employees stage"]
        W9["User edits created employees in the Employees module"]
        W10["User should see the edited name in the Employees module"]
    end
    subgraph EM_GLUE["Glue lane: EmployeeStage.java, eight sleeps"]
        X1["Driver.get of url property, then EmployeeP.login<br/>with posmanager50 at info.com, sleep 3 s"]
        X2["emplStage click, wait for EmplTitle, assert title Employees dash Odoo"]
        X3["badgesBtn, challengesBtn, goalsHistoryBtn clicks with waits"]
        X4["departmentsBtn click then sleep 7 s"]
        X5["createBtn click, sleep 3 s, wait title New dash Odoo,<br/>employeesName sendKeys, savedMessage click"]
        X6["chooseEmployee click, editEmployee click, sleep 3 s,<br/>nameEdit clear and set Sterling, sleep 3 s, save"]
        X7["emplStage click, wait title Employees dash Odoo"]
    end
    subgraph EM_ERP["ERP lane"]
        Y1[("Employee record created")]
        Y2[("Employee record renamed Sterling")]
    end
    subgraph EM_ASSERT["Assertion lane"]
        Z1{"title equals Departments dash Odoo?"}
        Z2{"createdMessage displayed?"}
        Z3{"No assertion on the edited name"}
        P(["Scenario passed"])
        X(["AssertionError or TimeoutException"])
    end

    W1 --> X1 --> W2 --> X2 --> W3 --> X3 --> W4 --> X4 --> W5 --> Z1
    W6 --> X5 --> Y1 --> W7 --> Z2
    W8 --> X7 --> P
    W9 --> X6 --> Y2 --> W10 --> Z3 --> P
    Z1 -- "yes" --> P
    Z1 -- "no" --> X
    Z2 -- "yes" --> P
    Z2 -- "no" --> X
```

| Decision point | Rule applied | Consequence observed |
|---|---|---|
| Which credentials apply | `EmployeeP.login()` hard-codes `posmanager50@info.com` / `posmanager` (`EmployeeP.java:59-63`) | The flow bypasses the shared session step, so it needs its own valid account present in the ERP |
| Stage navigation preserved | Successive title assertions `Employees - Odoo` and `Departments - Odoo` (`EmployeeStage.java:28-56`) | Real assertions on the browser title, so an ERP menu change fails the flow |
| Employee created | `createdMessage.isDisplayed()` on the paragraph whose text is `Employee created` (`EmployeeStage.java:76-82`) | Assertion present |
| Employee listed | Title assertion after re-opening the module (`EmployeeStage.java:84-89`) | Proves the module opens, not that the created employee is in the list |
| Edit applied | None — the final step only clicks the Employees stage (`EmployeeStage.java:107-110`) | Cannot fail, so `@UPGN-343` is not actually verified |

The seven-step menu walk with eight fixed sleeps makes this the slowest flow per scenario in the suite; §4.9 quantifies that cost.


## 4.5 Integration Workflows and Interaction Sequences

The harness integrates with three external systems and no others. This sub-section inventories those interfaces, then shows the interaction order for a single scenario and for the two unattended sequences that exist.

### 4.5.1 Integration Inventory

| Interface | Direction | Protocol or mechanism | Chamged in | Frequency | Evidence |
|---|---|---|---|---|---|
| ERP web application | Outbound request, inbound render | HTTP over a real browser session; URL from `web.table.url` or `url` | `Driver.getDriver()` and every page-object action | Every step | `Session.java:14-17`, `LoginSD.java:22-23`, `EmployeeStage.java:24` |
| Driver binary host | Outbound download | `WebDriverManager.chromedriver().setup()` resolves or downloads the executable | `Driver.java:31,37` | Once per browser creation, i.e. once per scenario | `Driver.java:29-42`, `pom.xml:42-46` |
| GitHub remote | Outbound clone | `git` step in the pipeline | `Jenkins:2-4` | Once per build | `Jenkins:3` |
| Jenkins Cucumber plugin | Inbound consumption of `**/*.json` | Not a network interface exposed to the code | `Jenkins:15-17` | Once per build | `Jenkins:15-17` |
| Jira | None in code | Tags only, results attached manually | — | Manual | `Login.feature:13,58,85,105,122`, `README.md:163-165` |

No API client, message producer or consumer, database connection, scheduler or batch framework appears in any tracked source file; a keyword sweep for HTTP clients, JDBC, JMS, Kafka, Quartz, `@Scheduled`, `ExecutorService` and JSON/Excel parsers returned no hit inside `src/main/java`. There is consequently no event-processing flow or data-replication flow to document — the "integration workflows" of this system are the browser session, the driver download, the Git clone and the report handoff.

### 4.5.2 End-to-End Execution Sequence

The sequence below is the authoritative ordering for one scenario. Two properties are visible in it: the browser is created lazily at the first page-object construction rather than in a `@Before` hook, and the teardown hook runs before the report plugins flush.

```mermaid
sequenceDiagram
    autonumber
    participant TRIG as Trigger: IDE or Jenkins
    participant MVN as Maven and Surefire
    participant CUK as Cucumber-JVM
    participant GLUE as Glue layer
    participant DRV as Driver factory
    participant WDM as WebDriverManager
    participant BR as Browser process
    participant ERP as ERP under test
    participant REP as Report plugins

    TRIG->>MVN: mvn clean test
    MVN->>MVN: compile src/main/java, copy features to target/classes
    MVN->>CUK: launch CukesRunner under JUnit 4
    CUK->>CUK: read CucumberOptions, parse the ten feature files
    loop each selected scenario
        CUK->>GLUE: run Background steps, then scenario steps in order
        GLUE->>DRV: getDriver from the first page object constructor
        DRV->>DRV: read browser key from configuration.properties
        alt browser key resolved
            DRV->>WDM: request chromedriver
            WDM-->>DRV: driver executable path
            DRV->>BR: construct browser, maximise, implicit wait 10 s
        else browser key null
            DRV-->>GLUE: throw NullPointerException
        end
        GLUE->>BR: WebElement actions for each step
        BR->>ERP: UI requests
        ERP-->>BR: rendered pages, dialogs, notification messages
        GLUE->>GLUE: WebDriverWait polling and JUnit Assert
        CUK->>GLUE: invoke Hooks.teardownScenario as @After
        GLUE->>BR: capture screenshot bytes when the scenario failed
        GLUE->>DRV: closeDriver
        DRV->>BR: quit and clear the thread-local link
    end
    CUK->>REP: flush html, json, rerun and PrettyReports outputs
    REP-->>TRIG: four artifacts under target
```

### 4.5.3 Data Handed Between Systems

| Data item | Producer | Consumer | Form | Direction |
|---|---|---|---|---|
| ERP URL, browser name, credentials, expected employee title | `configuration.properties` (external to the repository) | `ConfigurationReader`, then `Driver`, `Session`, `EmployeeStage` | Six Java property keys: `browser`, `web.table.url`, `url`, `username`, `password`, `EmplTitle` | Into the harness |
| Persona credential tables | Gherkin `Examples` blocks | Login and Logout flows | Plain text rows, 52 example rows in `Login.feature` | Inside the harness |
| Business record payloads | Page-object `sendKeys` calls | ERP forms | Keystrokes against generated field ids such as `o_field_input_470` | Outbound |
| Rendered state | ERP | Glue assertions | DOM text, element visibility, page title, `validationMessage` attribute | Inbound |
| Failure evidence | `Hooks` | Cucumber `Scenario` attachment | PNG bytes, named after the scenario | Internal |
| Run results | Cucumber plugins | Jenkins, humans, `FailedTestRunner` | `target/cucumber.json`, `target/cucumber-reports.html`, `target/rerun.txt`, `target/cucumber/` | Outbound to the pipeline |

Nothing in this table is a machine-to-machine contract in the usual sense: the only structured format the harness emits is `target/cucumber.json`, and its sole programmatic consumer is the Jenkins `cucumber` step, which globs `**/*.json` and sorts alphabetically (`Jenkins:15-17`).

### 4.5.4 Unattended and Replay Sequences

Two sequences run without a person present. The first is the CI batch: clone, build and run, publish. It has no retry, no timeout, no notification and no artefact archiving, which is what makes a green build an ambiguous signal.

```mermaid
flowchart LR
    subgraph CI["CI lane: Jenkins node block"]
        C1(["Build triggered"])
        C2["stage Clone code<br/>git clone Upgenix-QA"]
        C3["stage Run tests<br/>sh mvn clean test or bat mvn clean test"]
        C4["stage Generate report<br/>cucumber step on **/*.json"]
        C5(["Build page shows Cucumber report"])
    end
    subgraph WS["Workspace lane"]
        W1[("target/classes, cucumber.json,<br/>cucumber-reports.html, rerun.txt")]
    end
    subgraph OUT["Outcome lane"]
        O1{"Scenario statuses<br/>recorded in JSON?"}
        O2["Counts published, sorting ALPHABETICAL"]
        O3["Green build regardless of status<br/>testFailureIgnore true"]
    end
    C1 --> C2 --> C3 --> W1 --> C4 --> O1
    O1 -- "yes" --> O2 --> C5
    O3 --> C5
```

The second is the failure replay, the only feedback loop in the system:

```mermaid
flowchart LR
    R1(["CukesRunner run completes"])
    R2[("target/rerun.txt<br/>file:path:line:line entries")]
    R3{"File non-empty?"}
    R4["FailedTestRunner reads features equals at target/rerun.txt"]
    R5["Only the failed scenario locations re-execute"]
    R6(["Nothing to replay"])
    R1 --> R2 --> R3
    R3 -- "yes" --> R4 --> R5
    R3 -- "no" --> R6
    R5 --> R1
```

The committed replay state documents one outstanding location, `file:src/main/resources/features/Crm.feature:9:24`, and the replay runner is outside the Surefire include pattern, so it runs only when invoked explicitly from an IDE or by a modified pipeline.


## 4.6 Validation Rules and Authorization Checkpoints

Validation in this system happens at three distinct levels, and only two of them are enforced. The ERP enforces its own field and role rules on every save; Gherkin decides which of those rules is exercised; and a step assertion decides whether the observed result can fail the run. Where the third level is missing, the flow observes a rule without verifying it.

### 4.6.1 Validation Checkpoints in a Step

```mermaid
flowchart TD
    A(["Gherkin step text"]) --> B{"Bound to a glue method?"}
    B -- "no" --> B1["Scenario marked undefined<br/>not executed"]
    B -- "yes" --> C["Glue method drives a page-object action"]
    C --> D{"ERP accepts the input?"}
    D -- "yes" --> E[("Record persisted")]
    D -- "no" --> F["Notification banner, native validationMessage,<br/>or warning dialog rendered"]
    E --> G{"Step contains Assert or ExpectedConditions?"}
    F --> G
    G -- "yes" --> H{"Observed equals expected?"}
    G -- "no" --> I["Step passed unconditionally<br/>result printed to stdout at most"]
    H -- "yes" --> J(["Step passed"])
    H -- "no" --> K(["AssertionError<br/>remaining steps skipped"])
    I --> J
```

### 4.6.2 Business Rules Exercised and Their Enforcement Status

| Module | Rule exercised | Input used | Expected ERP signal | Enforced by an assertion | Evidence |
|---|---|---|---|---|---|
| Login | Credentials must be valid | 14 SalesManager and 16 PosManager rows plus invalid variants | Dashboard title `Odoo` | Yes, title `assertEquals` | `Login.feature:13-54`, `LoginSD.java:41-47` |
| Login | Invalid credentials rejected | Wrong password, malformed user, wrong case | Alert banner; comment says `Wrong login/password` | Partially — only `isDisplayed` on the banner, the message text is never compared | `Login.feature:57-81`, `LoginSD.java:49-52` |
| Login | Mandatory field cannot be empty | Username left empty | Browser message `Veuillez renseigner ce champ.` | Yes, `validationMessage` compared | `Login.feature:84-99`, `LoginSD.java:54-58` |
| Login | Password masked by default | One password value | Input `type` attribute is `password` | Yes | `Login.feature:104-118`, `LoginSD.java:60-63` |
| Logout | Session invalidated server-side | Valid credentials then logout | Login-page title and a warning after back navigation | Yes, both | `LogOutSD.java:23-34` |
| CRM | Expected revenue arithmetic | Revenue `8` typed into the pipeline form | On-screen total equals 81 so that +8 equals the hard-coded 89 | Yes, but data-dependent; recorded failure | `Crm.java:34-56` |
| Sales | Customer name is mandatory | Form saved with no name | Notification manager message `The following fields are invalid:` | No — values printed only | `Sales.java:87-96` |
| Inventory | Product name is mandatory | Form saved with no name | Notification manager message `The following fields are invalid:` | No — `isDisplayed` result discarded | `Inventory.feature:26-31`, `Inventory.java:42-45` |
| Contact | Contact is removable | Action menu, delete | Record disappears from the list | No — the Action label is compared to `Deleted` | `Contacts.java:61-77` |
| Notes | Note creation is persisted | Tag `New Tag` and a description | Flash message `Note created` | Yes | `Notes.feature:10-16`, `Notes.java:49-54` |
| Notes | Card moves between stages | Drag from New to Today | Destination column shows `Today` | Weak — asserts the column header, not the card | `Notes.java:76-88` |
| Employee | Employee creation confirmed | Name `Cristiano Ronaldo` | Flash message `Employee created` | Yes, `isDisplayed` on the message element | `EmployeeStage.java:66-82` |
| Employee | Employee edit persists | Name changed to `Sterling` | Updated name in the module | No — final step re-opens the module only | `EmployeeStage.java:91-110` |

Two rules are documented in Gherkin but have no scenario at all: `Login.feature:102` records "User land on the 'reset password' page after clicking on the Reset password link", and the `resetPass` locator exists unused in `LoginP.java:22-23`. The rule is therefore recorded but not exercised.

### 4.6.3 Assertion Coverage by Flow

| Flow | `Assert` calls in glue class | What can fail a step | What passes silently |
|---|---|---|---|
| Calendar (F-008) | 7 | Titles, computed day and month labels, event text | Post-edit save |
| Employee (F-010) | 6 | Stage titles, created message | Edited name |
| CRM (F-004) | 4 | Total price arithmetic, card titles | Customer registration and print |
| Login (F-001) | 4 | Title, alert visibility, validation message, masking | Enter-key path, which clicks the button instead |
| Notes (F-009) | 3 | Flash message, module presence, destination column | Whether the card actually moved |
| Logout (F-002) | 2 | Login-page title, warning dialog | — |
| Contact (F-007) | 1 | Action-menu label | Edit and print |
| Sales (F-005) | 1 | Malformed title comparison | Blank-name rejection and search result |
| Inventory (F-006) | 0 | Nothing except a missing element or an exhausted wait | All four scenarios' verification steps |
| Session (F-003) | 0 | Nothing | Authentication itself |

### 4.6.4 Authorization Checkpoints

Authorization is exercised through persona selection, and the mechanism is tag-driven rather than asserted.

| Checkpoint | Mechanism | What the flow verifies | Evidence |
|---|---|---|---|
| Persona selection | `@SalesManager` and `@PosManager` tags on `Examples` blocks, each carrying its own account rows | That each persona can reach the login page and authenticate | `Login.feature:20-54`, `Logout.feature:21-33` |
| Module access | The module link must resolve after the shared background login | Only that the link is present for the account in `username` | `Session.java:12-18`, `Section 2.1.3` |
| Permission-dependent write | Sales flow creates a state and a country inline; Employee flow creates an employee | That the account is permitted; a permission denial surfaces as a missing element | `Sales.java:46-52`, `EmployeeStage.java:66-74` |
| Session termination | Back navigation after logout must show a warning | That the session is invalidated server-side | `LogOutSD.java:30-34` |
| Cross-persona data separation | Not exercised | Nothing — no scenario compares what one persona sees against another | — |

There is no explicit authorization assertion anywhere: no flow checks that a SalesManager is denied a module reachable by a PosManager, and no flow asserts a permission error message. Authorization coverage is therefore implicit in which account the configuration supplies, not verified by the suite.

### 4.6.5 Regulatory and Compliance Checks

No regulatory control is implemented in code: no audit trail, retention rule, consent check, data-masking rule or access log exists in any source file, and no scenario asserts one. Two compliance-relevant properties are observable and are recorded for completeness rather than as controls: working credentials for both personas are committed in plaintext inside the Gherkin `Examples` tables (`Login.feature:20-99`, `Logout.feature:21-59`), and the flows create real business records (customers, products, employees, contacts, events, notes) in the target ERP with no cleanup step, so a run mutates the environment it measures. Section 1.2 records the secret-handling limitation from the dependency side; §4.6.3 above records the corresponding assertion gap.


## 4.7 State Management, Persistence and Transaction Boundaries

Two stores matter in this system: the harness's own in-process state, which lives for one scenario, and the ERP's database, which each scenario mutates irreversibly. Nothing in the repository defines a transaction boundary, a rollback or a cleanup step, and several flows only work *because* earlier runs left data behind.

### 4.7.1 In-Process State Model

| State | Holder | Scope and lifetime | Created or cleared by | Evidence |
|---|---|---|---|---|
| Browser session | `InheritableThreadLocal<WebDriver>` named `driverPool` | One per thread; survives every scenario on that thread until teardown | `Driver.getDriver()` creates; `Driver.closeDriver()` quits and removes | `Driver.java:17-55` |
| Configuration values | `private static Properties properties` | One per JVM; loaded once by a static initialiser | `ConfigurationReader` static block; never reloaded | `ConfigurationReader.java:9-25` |
| Page-object locators | Instance fields on 10 page classes | One instance per glue class per scenario, resolved by `PageFactory` at construction | Constructed on first use in a scenario; discarded with the scenario | `LoginP.java:9-11`, `InventoryP.java:10-12` |
| Wait objects | `WebDriverWait` instance fields per glue class | Per scenario; timeouts differ by class, 2 s to 20 s | Field initialiser calls `Driver.getDriver()` | `Crm.java:18`, `Contacts.java:15`, `Inventory.java:13` |
| Scenario outcome | `io.cucumber.java.Scenario` passed to the hook | One per scenario | Cucumber, read by `Hooks` | `Hooks.java:11-16` |
| Console diagnostics | `System.out` | Not persisted by the harness | 8 `println` calls in `Crm.java`, 6 in `Sales.java`, plus `printStackTrace` in `ConfigurationReader` | `Crm.java:51-52`, `Sales.java:34-35,74-75,93-94` |

Caching requirements are minimal and implicit: the only cache is the static `Properties` object, and the only object reuse is the thread-scoped driver. There is no memoisation of element lookups, no HTTP cache control, no response caching and no shared fixture container.

### 4.7.2 Browser and Scenario State Transitions

```mermaid
stateDiagram-v2
    [*] --> NoDriver
    NoDriver --> ConfigurationFault: getDriver with an unresolved browser key
    ConfigurationFault --> [*]: NullPointerException aborts the step
    NoDriver --> Creating: getDriver with browser key chrome or firefox
    Creating --> Ready: driver constructed, window maximised, 10 s implicit wait
    Ready --> Ready: subsequent steps reuse the thread instance
    Ready --> ScreenshotTaken: teardown hook with scenario failed
    Ready --> Closed: teardown hook with scenario passed
    ScreenshotTaken --> Closed: closeDriver after attaching the PNG
    Closed --> [*]: quit issued and thread-local entry removed
    Closed --> Creating: next scenario on the same thread
```

The transition into `Creating` is not driven by a lifecycle hook: `Hooks` declares only `@After` (`Hooks.java:11`), so the browser appears at the first step whose glue class holds a page-object field, because that class's field initialiser calls `Driver.getDriver()`.

### 4.7.3 ERP Record Lifecycle Transitions

Business state lives entirely in the ERP, and the suite exercises seven transitions across the module flows.

```mermaid
stateDiagram-v2
    [*] --> Absent
    Absent --> FormOpen: create control clicked
    FormOpen --> Absent: form navigated away
    FormOpen --> Rejected: save with a mandatory field blank
    Rejected --> FormOpen: field corrected and re-saved
    FormOpen --> Saved: save accepted by the ERP
    Saved --> Edited: edit form saved
    Edited --> Listed: module re-opened
    Listed --> Deleted: delete chosen from the Action menu
    Saved --> Accumulated: run ends with no cleanup
    Edited --> Accumulated: run ends with no cleanup
    Accumulated --> [*]
    Deleted --> [*]
```

| Transition | Flow that performs it | Verification of the post-state | Evidence |
|---|---|---|---|
| `Absent → Saved` | CRM pipeline, Sales customer, Inventory product, Contact, Calendar event, Note, Employee | Partial: CRM and Notes assert content, Inventory and Contacts assert nothing, Employee asserts the flash message | `Crm.java:34-44`, `Notes.java:49-54`, `EmployeeStage.java:76-82` |
| `FormOpen → Rejected` | Inventory blank name, Sales blank name, Login empty field | Full only for Login, where `validationMessage` is compared | `Inventory.java:42-45`, `Sales.java:87-96`, `LoginSD.java:54-58` |
| `Saved → Edited` | CRM pipeline edit, Calendar event text, Notes description, Contact fields, Employee name | Full only for CRM, where the card title is re-read | `Crm.java:70-104`, `Calendar.java:187-201`, `Notes.java:56-74` |
| `Saved → Deleted` | Contact deletion | Weak: the Action label is compared to `Deleted` | `Contacts.java:61-77` |
| `Saved → Accumulated` | Every flow | None | No cleanup step exists in any glue class or hook |

### 4.7.4 Persistence Points

| Persistence point | Store | Trigger | Consequence if it fails |
|---|---|---|---|
| Record save | ERP database | Save control click in a module form | The following verification step fails on a missing element |
| Session creation and invalidation | ERP server-side session store | Login submit, logout action | Login assertion fails, or the back-button checkpoint fails |
| Report artifacts | Local filesystem under `target/` | Plugin flush at the end of the run | Jenkins `cucumber` step finds no JSON and publishes nothing |
| Failure screenshots | Embedded in the Cucumber JSON and HTML | `@After` hook on failure | Triage falls back to the stack trace alone |
| Replay list | `target/rerun.txt` | `rerun:` plugin | `FailedTestRunner` has nothing to replay |

The harness itself writes no other durable state: no database, no cache server, no message store, and no temporary files of its own.

### 4.7.5 Transaction Boundaries and Their Absence

Each ERP save is the only durable commit in a scenario, and no flow issues a compensating action. The observable consequence is that the suite depends on the accumulated state of previous runs, which turns several flows into order-dependent tests:

| Flow | Dependency on previously persisted state | Evidence |
|---|---|---|
| Contact deletion | The checkbox selector is the twelfth entry in the list, so at least twelve contacts must exist | `ContactsP.java:38-39` |
| Notes edit | The step opens an existing note titled `BDD Approach Framework with Cucumber` | `NotesP.java:35-36` |
| Notes stage move | Source and target columns are identified by record ids `1193` and `1194` | `NotesP.java:38-42` |
| Inventory listing | The listing assertion looks for a product whose kanban title is `EY` | `InventoryP.java:32-33` |
| CRM arithmetic | The hard-coded 89 only holds when the existing pipeline total parses to 81 | `Crm.java:46-56` |
| Sales customer creation | A state named `Albania` is created inline, so a second run meets an existing autocomplete entry | `Sales.java:46-52` |

Three properties follow. **No rollback exists** — a failed assertion leaves the record that the flow created. **No idempotence exists** — repeating a flow adds another record and shifts index-based selectors. **No test isolation exists** — the only per-scenario isolation is the browser lifecycle in §4.7.2; the data layer is shared across scenarios, threads and builds.


## 4.8 Error Handling, Retry and Recovery

The harness has no retry, no fallback and no exception handling of its own: a search for `try`, `catch`, `retry`, `while` and `for` across `src/main/java/com/testinium` returns nothing except `ConfigurationReader`'s single `IOException` catch, which prints a message and continues with empty properties. Failure handling is therefore entirely delegated to three mechanisms outside the glue code — Cucumber's step-status propagation, the single `@After` hook, and the rerun-file replay loop.

### 4.8.1 Failure Taxonomy

| Fault | First visible symptom | Where it originates | Recovery available |
|---|---|---|---|
| Unresolved configuration key | `NullPointerException` at the `switch` in `Driver.getDriver()`; the step that first touches a page object fails | `Driver.java:27-29` with `configuration.properties` absent | Supply the file; there is no fallback value |
| Driver provisioning failure | `WebDriverException` during `WebDriverManager.chromedriver().setup()` | `Driver.java:31,37` | Manual: network access to the driver host, or a local driver |
| Stale or ambiguous locator | `NoSuchElementException: no such element: Unable to locate element` | Any `@FindBy` in the ten page classes | None automatic; the locator must be updated |
| Expected condition never met | `TimeoutException` from `WebDriverWait` | `ExpectedConditions` calls, timeouts 2 s to 20 s | None automatic; a longer timeout is a code change |
| Behaviour differs from expectation | `AssertionError` with the expected and actual values | 28 `Assert` calls across eight glue classes | None automatic; re-run after the ERP or the expectation changes |
| ERP validation rule violated by the test | Missing element or absent banner on the next step | The flow itself, e.g. a blank mandatory field | None; the scenario fails later and less clearly |
| Undefined step | Scenario reported `undefined`, not executed | A Gherkin step with no binding | Author a binding; `dryRun = false` does not warn |
| Failure inside the hook | A second error reported against the `@After` hook | `Hooks.java:14` calls `Driver.getDriver()` again for the screenshot | None; the original cause is preserved in the step failure, but the hook error is added |

### 4.8.2 Error-Handling Flowchart

```mermaid
flowchart TD
    E0(["A step throws an exception"]) --> T{"Which fault class?"}
    T -- "NullPointerException in getDriver" --> C1["Configuration fault<br/>browser key unresolved"]
    T -- "WebDriverException in driver setup" --> C2["Driver provisioning fault"]
    T -- "NoSuchElementException" --> C3["Locator no longer matches the ERP DOM"]
    T -- "TimeoutException" --> C4["Expected condition never satisfied"]
    T -- "AssertionError" --> C5["Observed behaviour differs from expected"]
    C1 --> R1["No retry and no fallback:<br/>the step fails immediately"]
    C2 --> R1
    C3 --> R1
    C4 --> R1
    C5 --> R1
    R1 --> S1["Cucumber records failed<br/>and marks remaining steps skipped"]
    S1 --> H1["@After Hooks.teardownScenario runs"]
    H1 --> F1{"scenario.isFailed?"}
    F1 -- "yes" --> F2["Capture screenshot bytes<br/>attach as image png named after the scenario"]
    F1 -- "no" --> F3["No screenshot captured"]
    F2 --> Q1["Driver.closeDriver quits and clears the thread-local"]
    F3 --> Q1
    Q1 --> A1["rerun plugin appends the scenario location<br/>to target/rerun.txt"]
    A1 --> A2["json and html plugins record the failure<br/>PrettyReports renders overview pages"]
    A2 --> N1{"Any notification step in code?"}
    N1 -- "none" --> N2["Jenkins cucumber step publishes counts only"]
    N2 --> RC["Recovery path: FailedTestRunner replays<br/>the locations listed in target/rerun.txt"]
    RC --> DONE(["Fix the cause, replay, or accept the failure"])
```

### 4.8.3 Retry and Fallback Behaviour

| Mechanism | Present | Detail |
|---|---|---|
| Step-level retry | No | Nothing re-invokes a failed step; no `retry` runner, no rerun-count option, no Surefire `rerunFailingTestsCount` |
| Test-level retry | No | No JUnit `@Rule` for retries and no custom runner |
| Implicit wait as automatic re-attempt | Yes, indirect | A 10-second Selenium implicit wait (`Driver.java:34,40`) makes each element lookup poll the DOM, which is the only automatic repetition in the system |
| Explicit wait polling | Yes | Nine `WebDriverWait` instances poll `ExpectedConditions` for 2 s to 20 s (`Calendar.java:15`, `Contacts.java:15`, `Crm.java:18`, `EmployeeStage.java:14`, `Inventory.java:13`, `LogOutSD.java:13`, `LoginSD.java:17`, `Notes.java:19`, `Sales.java:17`) |
| Fixed sleep as a substitute for retry | Yes, widely | 17 `Thread.sleep` calls totalling 53 s plus 8 s of `Actions.pause`, all unconditional |
| Browser fallback | No | The only branch is the configuration value; the `firefox` case still provisions Chrome's driver (`Driver.java:37`), and there is no `default` case |
| Fallback locator | No | Every element has exactly one locator; no secondary strategy |
| Degraded-mode assertion | No | A failing assertion cannot be downgraded; `testFailureIgnore=true` only hides the result from Maven |

### 4.8.4 Notification Flows

| Stage | What is published | Consumer | Delay |
|---|---|---|---|
| Step failure | Status `failed` on the step and `skipped` on later steps | Cucumber run output | Immediate |
| Scenario teardown | PNG screenshot, named after the scenario | Attached to the scenario in the JSON and HTML reports | Immediate |
| Plugin flush | `target/cucumber.json`, `target/cucumber-reports.html`, `target/cucumber/` site, `target/rerun.txt` | Developers, Jenkins, `FailedTestRunner` | End of run |
| Pipeline | Build page with scenario, feature and step counts, alphabetical sorting | Anyone with Jenkins access | End of build |

No email, chat, webhook or ticket-creation notification exists. The failure text itself never reaches Jira automatically: the issue keys live only as tags, so a failed `@UPGN-343` scenario does not update that issue.

### 4.8.5 Recovery Procedures

1. **Replay the failed subset.** Run `FailedTestRunner`, whose `features = "@target/rerun.txt"` re-executes exactly the recorded locations (`FailedTestRunner.java:9-12`). The committed replay list holds one entry, `file:src/main/resources/features/Crm.feature:9:24`.
2. **Read the failure evidence.** Open `target/cucumber/cucumber-html-reports/overview-failures.html` for the failure index, then the per-feature report for the attached screenshot and stack trace.
3. **Fix the cause on one of the two sides.** Either the locator or expectation is stale (a code change in `pages/` or `steps/`), or the ERP changed (a data or configuration change in the target environment).
4. **Restore the configuration.** If the fault was the missing `configuration.properties`, no replay helps until the six keys resolve; `ConfigurationReader` prints a single line and returns `null` for every key.
5. **Repair the data the run consumed.** Because no flow cleans up, a recovery may need the ERP records that the index-based selectors expect: twelve contacts, a note named `BDD Approach Framework with Cucumber`, record ids `1193` and `1194`, a product titled `EY`, and a pipeline whose existing total parses to 81.

Two recovery limits are worth stating plainly. First, the failure list is overwritten on every run, so the previous run's replay set is lost as soon as a new run starts. Second, because the pipeline sets `testFailureIgnore=true` (`pom.xml:25`), a failing suite never fails the build, so no automated recovery is ever triggered — recovery is always a human decision made from the published reports.


## 4.9 Timing, SLA and Execution Constraints

No service-level agreement, throughput target, deadline or response-time budget is recorded anywhere in the repository. What the code does define is a synchronisation budget — the waits and sleeps that bound how long a step may take and how long a run lasts — and one observed run provides the only measured numbers available.

### 4.9.1 Synchronisation Budget

| Mechanism | Value | Applies to | Evidence |
|---|---|---|---|
| Implicit wait | 10 s | Every element lookup once the browser exists | `Driver.java:34,40` |
| Explicit wait, shortest | 2 s | Calendar and CRM classes | `Calendar.java:15`, `Crm.java:18` |
| Explicit wait, typical | 3 s | Login, Logout, Employee | `LoginSD.java:17`, `LogOutSD.java:13`, `EmployeeStage.java:14` |
| Explicit wait, long | 20 s | Contacts, Inventory, Notes | `Contacts.java:15`, `Inventory.java:13`, `Notes.java:19` |
| Explicit wait, sales | 4 s | Sales | `Sales.java:17` |
| Fixed sleeps | 17 calls, 53 s total | Employee 8 calls (28 s), Contacts 5 (15 s), Calendar 2 (6 s), CRM 1 (2 s), Notes 1 (2 s) | `EmployeeStage.java:48,62,68,70,95,97,100,103`; `Contacts.java:19,25,57,64,98`; `Calendar.java:99,155`; `Crm.java:117`; `Notes.java:23` |
| Drag-and-drop pauses | 4 `Actions.pause` calls, 8 s total | CRM and Notes drags, 2 s before move and 2 s before release | `Crm.java:110-115`, `Notes.java:79` |
| Page-load timeout | Not set | Selenium's default therefore applies | `Driver.java:30-41` |
| Script timeout | Not set | No JavaScript is executed anywhere | `Driver.java:30-41` |

The fixed portion alone is 61 s of unconditional waiting per full pass through those five classes, independent of how fast the ERP responds. Because the sleeps are unconditional, they are spent even when the UI is already settled, and because the explicit waits are per class rather than per condition, a slow module under a 2-second wait fails on a healthy ERP while a fast module under a 20-second wait hides a genuine regression for 20 s.

### 4.9.2 Observed Durations

The committed `target/cucumber.json` records one run, started `2022-09-07T13:37:26.297Z`, covering the CRM feature. It is the only timing evidence in the repository.

| Observation | Measured value | Source |
|---|---|---|
| Shared background login step | 30,202,000,000 ns, about 30.2 s | `User login to test other features`, `target/cucumber.json` |
| CRM dashboard step | 2.618 s | `User click on the crm dashboard` |
| Pipeline form step | 2.975 s | `User click on the pipeline button` |
| Pipeline creation step | 3.273 s | `User can create the new pipeline` |
| Failing total-price step | 0.067 s | `User can see the total price`, fails by assertion |
| Scenario statuses in that run | 19 passed, 2 failed, 3 skipped | `target/cucumber.json` |

Two conclusions are safe from these numbers. A single authenticated module scenario costs roughly 35 to 40 s of wall time before any module-specific sleep, so the 34 authored scenarios cannot complete in under about 20 minutes serially. And the login step dominates: at 30 s it is charged to every scenario that uses the shared background, which is why the CRM failure list contains both an assertion failure and a locator failure on the same step.

### 4.9.3 Concurrency and Parallelism Constraints

| Constraint | Configuration | Consequence |
|---|---|---|
| Maven-side parallelism | `parallel=methods`, `useUnlimitedThreads=true`, `threadCount` commented out (`pom.xml:22-25`) | Surefire may run test methods concurrently with no upper bound |
| Cucumber-side parallelism | None configured; no `cucumber.properties`, no parallel plugin and no JUnit Platform parallel settings exist in the repository | Scenario-level parallelism cannot be assumed from the POM alone; the effective parallel unit is whatever Surefire's JUnit 4 provider schedules |
| Driver isolation | One browser per thread through `InheritableThreadLocal` (`Driver.java:17`) | Threads cannot share or corrupt each other's browser, which is what makes any parallel setting safe at the driver layer |
| Execution topology | Local browser, no `RemoteWebDriver`, no Selenium Grid, no headless options | Parallel width is capped by the RAM and display resources of a single host |
| Shared data | All threads and builds target the same ERP instance with no data isolation (§4.7.5) | Parallel execution races on the same records, and index-based selectors can shift between runs |
| Per-scenario cost | 30 s background plus 2-to-28 s of fixed sleeps depending on the module | Unbounded threads multiply both host load and ERP-side contention |

### 4.9.4 Timing Constraints That Must Be Respected

1. **A scenario cannot start before the browser exists**, and the browser is created inside the first step, not in a hook, so the first step's measured duration includes driver provisioning and any driver download (`Driver.java:29-42`).
2. **The 10-second implicit wait is the floor for every negative check.** Verifying that an element is absent therefore costs 10 s per lookup, which is why the negative flows use immediate visibility assertions against present elements instead.
3. **The 2-second waits in Calendar and CRM are the tightest constraints in the suite.** Any host slower than the observed 2.6-to-3.3 s step times will produce `TimeoutException` failures that look like ERP regressions.
4. **The 3-second sleeps before Calendar label reads are load-bearing.** Removing them without replacing them with a condition-based wait would make the label assertion race the widget re-render (`Calendar.java:99,155`).
5. **No timeout exists at the pipeline level.** The Jenkins pipeline sets no `timeout` option (`Jenkins:1-17`), so a hung run holds the agent until it is killed manually.


## 4.10 References

Every claim in this section rests on a file in the checkout. The list below gives each cited path and what it established. No web sources were consulted for this section; all external facts (library versions, error strings, ERP behaviour) were read from the repository itself.

**Repository root**

- `pom.xml` — Java 8 compiler settings; Surefire 3.0.0-M5 configuration (`parallel=methods`, `useUnlimitedThreads=true`, `testFailureIgnore=true`, include `**/CukesRunner*.java`); the eight dependency declarations including selenium-java 3.141.59, webdrivermanager 5.1.0, cucumber-java 7.2.3, duplicate cucumber-junit 7.2.3/7.3.4, junit 4.13.2 and reporting-plugin 7.2.0.
- `README.md` — documented invocation paths, IDE/runner usage, prerequisite stack and the Jira/Jenkins screenshots that bound the integration claims.
- `Jenkins` — the three-stage scripted pipeline (clone, `mvn clean test`, `cucumber` aggregation over `**/*.json`), and the absence of timeout, archiving and notification steps.
- `target/cucumber.json` — the only measured run: start timestamp `2022-09-07T13:37:26.297Z`, 19 passed / 2 failed / 3 skipped, 30.2 s background login step, 2.618–3.273 s CRM steps, the `AssertionError expected:<8> but was:<89>` at `Crm.java:54` and the `NoSuchElementException` on `Crm.feature:13`; also the committed merge-conflict markers at lines 1 and 5.
- `target/rerun.txt` — the single replay entry `file:src/main/resources/features/Crm.feature:9:24`.
- `target/cucumber-reports.html`, `target/cucumber/cucumber-html-reports/` (including `overview-failures.html`, `overview-steps.html`, `report-feature_*.html`) — the rendered evidence artifacts referenced by the notification and recovery flows.
- `target/classes/features/` — proof that Maven copies the Gherkin resources for the runner.
- `image/Jenkins-Cucumber-Reports.png`, `image/Jira-Test-Exectuion.png` — the manual, non-programmatic transfer of results to Jenkins and Jira.

**Runners and utilities**

- `src/main/java/com/testinium/runners/CukesRunner.java` — the four report plugins, `features`, `glue`, `dryRun = false` and `tags = "@Smoke"` that define the top-level flow.
- `src/main/java/com/testinium/runners/FailedTestRunner.java` — the `features = "@target/rerun.txt"` replay loop.
- `src/main/java/com/testinium/utilities/Driver.java` — `InheritableThreadLocal` browser pool, the chrome and firefox switch, the Chrome driver in both branches, maximise, 10 s implicit wait, quit-on-close, and the `NullPointerException` path when the browser key is unresolved.
- `src/main/java/com/testinium/utilities/ConfigurationReader.java` — the static `Properties` load from `configuration.properties`, the single `IOException` catch and the null-returning lookup.

**Step definitions (glue)**

- `src/main/java/com/testinium/step_definitions/Hooks.java` — the only hook: `@After teardownScenario` with failure screenshot and unconditional `closeDriver`.
- `src/main/java/com/testinium/step_definitions/LoginSD.java` — login actions, the `Odoo` title assertion, alert visibility, `validationMessage` comparison, masking check and the Enter-key binding that clicks the button.
- `src/main/java/com/testinium/step_definitions/Session.java` — the seven-times-reused background login step and its three configuration keys.
- `src/main/java/com/testinium/step_definitions/LogOutSD.java` — logout clicks, login-page title assertion and the back-navigation warning check.
- `src/main/java/com/testinium/step_definitions/Crm.java` — pipeline creation, the hard-coded 89 arithmetic check, edit and drag-and-drop flow with `Actions.pause` and `Thread.sleep`.
- `src/main/java/com/testinium/step_definitions/Sales.java` — the malformed title comparison, inline state creation, and the unasserted search and warning steps.
- `src/main/java/com/testinium/step_definitions/Inventory.java` — the discarded `getTitle` boolean and the unasserted `isDisplayed` verification steps.
- `src/main/java/com/testinium/step_definitions/Contacts.java` — the five 3 s sleeps, the Action-menu comparison against `Deleted`, and the unverified print step.
- `src/main/java/com/testinium/step_definitions/Calendar.java` — the day and month label computation, the 12-branch month switch, the event creation assertion and the load-bearing 3 s sleeps.
- `src/main/java/com/testinium/step_definitions/Notes.java` — flash-message assertion, the edit path that reuses `InventoryP`, and the New-to-Today drag.
- `src/main/java/com/testinium/step_definitions/EmployeeStage.java` — the three-stage menu walk, eight sleeps including the 7 s departments pause, and the unverified edit step.

**Page objects**

- `src/main/java/com/testinium/pages/` — the ten page classes, each initialising `PageFactory` against `Driver.getDriver()`; together they hold the 131 locators that every flow depends on.
- `src/main/java/com/testinium/pages/LoginP.java`, `LogOutP.java`, `SessionP.java` — the authentication locators, including the unused `resetPass` element.
- `src/main/java/com/testinium/pages/InventoryP.java` — the eight locators including `o_field_input_479`, the notification manager and the hard-coded `EY` listing check.
- `src/main/java/com/testinium/pages/SalesP.java` — `menu_id=447&action=48` routing, generated field ids `o_field_input_470` to `518`, and the unused `allCustomers` list.
- `src/main/java/com/testinium/pages/ContactsP.java` — the twelfth-checkbox selector, Action-menu indices, and the print dropdown.
- `src/main/java/com/testinium/pages/NotesP.java` — the fixed note title and the `data-id` `1193`/`1194` stage columns.
- `src/main/java/com/testinium/pages/CrmP.java` — the 28 pipeline locators including `totalPrice`, the edit fields and the drag endpoints.
- `src/main/java/com/testinium/pages/CalendarP.java` — the day, week and month controls, `data-month`/`data-year` readers and the cell-29 `dateBox`.
- `src/main/java/com/testinium/pages/EmployeeP.java` — the Employees, Badges, Challenges, Goals History and Departments links, the `Employee created` message element, and the hard-coded `login()` credentials.

**Feature specifications**

- `src/main/resources/features/` — the ten Gherkin files that define every process documented here.
- `Login.feature` — five Scenario Outlines, tags `@Login`, `@UPGN-286` to `@UPGN-290`, the 52 example rows, and the recorded-but-unexercised reset-password rule.
- `Logout.feature` — the two outlines with `@UPGN-291` and `@UPGN-292` covering session invalidation and the back button.
- `Session.feature` — the single bootstrap scenario.
- `Crm.feature` — the only `@Smoke` feature; four scenarios including the failing total-price step.
- `Sales.feature` — three scenarios covering customer creation, blank-name rejection and search.
- `Inventory.feature` — four scenarios covering product creation, listing and blank-name rejection.
- `Contact.feature` — four scenarios covering create, delete, edit and print; its title duplicates the Inventory feature.
- `Calendar.feature` — four scenarios covering view switching, label computation and event create/edit.
- `Notes.feature` — three scenarios covering creation, editing and stage movement.
- `EmployeeFc.feature` — four scenarios with issue tags `@UPGN-340` to `@UPGN-344` and a prose-only Background.


# 5. System Architecture

## 5.1 High-Level Architecture

The system is a single-module Java acceptance-test harness, not a deployed service. It contains no server, no database, no message broker and no inbound interface of its own; its entire runtime is a JVM process that drives a browser against an Odoo-based ERP web application and writes report files. Everything below describes the architecture of that harness and the interfaces it crosses.

### 5.1.1 System Overview

**What the system is.** The repository `org.example:testinium-qa:1.0-SNAPSHOT` (`pom.xml:7-9`) holds one Maven module, jar-packaged by default, targeting Java 8 (`pom.xml:11-14`). Its tracked content is 46 hand-authored files: 26 Java classes under `src/main/java/com/testinium`, 10 Gherkin feature files under `src/main/resources/features`, the root `pom.xml`, `README.md`, `.gitattributes`, an extension-less Jenkins pipeline file named `Jenkins`, and two report screenshots under `image/`. There is no `src/test` tree — application and test code alike live under `src/main` — and no deployable artefact is produced.

**Architecture style and rationale.** The harness is a four-layer, runner-driven BDD stack in which each layer depends only on the one below it, and all coupling between the top two layers is by string matching rather than Java references:

| Layer | Content | Depends on |
|---|---|---|
| Specification | 10 `.feature` files, Gherkin text plus tags | nothing (pure text) |
| Automation (glue) | 11 classes in `step_definitions`, 91 active step bindings, one `@After` hook | page objects, `Driver`, `ConfigurationReader` |
| Page abstraction | 10 `<Module>P` classes, 131 `@FindBy` elements | Selenium `PageFactory`, `Driver` |
| Driver and configuration seam | `Driver`, `ConfigurationReader` | Selenium 3.141.59, WebDriverManager 5.1.0, a properties file |

The rationale is visible in the code shape. Scenario intent is isolated in Gherkin so a business reader can review acceptance criteria without reading Java; the 131 locators are quarantined in ten page classes so a UI change touches one file rather than every step; and every browser access funnels through the single `Driver.getDriver()` seam (`Driver.java:21-45`), which is the only place a `WebDriver` is constructed. There is no dependency-injection container, no base test class, no service/repository layer and no external configuration framework: Cucumber's default object factory constructs a fresh glue instance per scenario, and its field initialisers pull the page objects and driver in on first use.

**Key architectural principles.**

- **Declaration over code.** A scenario that needs new behaviour needs new Gherkin text plus one binding; nothing else in the stack changes.
- **One browser seam.** `Driver.getDriver()` is the sole construction point for `ChromeDriver`/`FirefoxDriver`; no class instantiates a driver directly.
- **Per-scenario isolation.** `Hooks.teardownScenario` (`Hooks.java:11-18`) quits the browser and clears the thread-local after every scenario, so each scenario starts from a clean session.
- **Externalised environment.** The target URL and browser choice are meant to arrive through `configuration.properties` rather than literals; no URL literal exists in any `.java` or `.feature` file.
- **Reports are the product.** The four Cucumber plugins (`CukesRunner.java:9-14`) are the only output the harness produces; there is no return channel, no ticket update and no API callback.

**System boundaries and major interfaces.** Everything under `src/` is inside; the ERP, the browser, the driver-binary host, Maven Central, Jenkins, Jira and GitHub are outside.

| Interface | Direction | Mechanism |
|---|---|---|
| Harness → ERP under test | out | Browser-mediated HTTP; DOM queries and user-gesture simulation only |
| Harness → browser | out | W3C WebDriver JSON over HTTP on a localhost port | 
| Harness → driver binary host | out | WebDriverManager download at first `getDriver()` |
| Run trigger → harness | in | Maven Surefire, IDE launch of a runner class, or a Jenkins `mvn clean test` |
| Harness → report files | out | Four filesystem artefacts under `target/` |
| Harness ↔ Jira | none at runtime | Issue keys exist only as Gherkin tags (`@UPGN-286` … `@UPGN-344`) |

```mermaid
flowchart TB
    subgraph SpecLayer["Specification layer"]
        FEAT["10 .feature files<br/>src/main/resources/features"]
    end
    subgraph ExecLayer["Execution layer - com.testinium"]
        RUN["runners: CukesRunner, FailedTestRunner"]
        ENG["Cucumber-JVM 7.x engine"]
        GLUE["step_definitions: 11 classes, 91 bindings, Hooks"]
        PAGES["pages: 10 classes, 131 FindBy elements"]
        DRV["utilities.Driver: one WebDriver per thread"]
        CR["utilities.ConfigurationReader"]
    end
    subgraph ReportLayer["Reporting layer"]
        RH["target/cucumber-reports.html"]
        RJ["target/cucumber.json"]
        RR["target/rerun.txt"]
        RP["target/cucumber/ PrettyReports site"]
    end
    subgraph ExtLayer["External boundary"]
        WDM["WebDriverManager binary host"]
        BR["Browser process"]
        ERP["Odoo-based ERP under test"]
        JEN["Jenkins cucumber plugin"]
    end
    CFGFILE["configuration.properties<br/>CWD-relative, absent from checkout"]
    FEAT --> ENG
    RUN --> ENG
    ENG --> GLUE
    GLUE --> PAGES
    PAGES --> DRV
    GLUE --> DRV
    GLUE --> CR
    DRV --> CR
    CR --> CFGFILE
    DRV --> WDM
    DRV --> BR
    BR --> ERP
    ENG --> RH
    ENG --> RJ
    ENG --> RR
    ENG --> RP
    RJ --> JEN
    RR --> RUN
```

Two facts about this diagram are architectural, not incidental. First, `configuration.properties` is drawn as an external, missing dependency: `ConfigurationReader` opens it relative to the process working directory and swallows the failure (`ConfigurationReader.java:12-25`), so the `browser`, `url`, `web.table.url`, `EmplTitle`, `username` and `password` keys resolve to `null` in the checked-out tree. Second, the only path from reports back into execution is `target/rerun.txt` feeding `FailedTestRunner`, which makes the rerun file a queue rather than a report.

### 5.1.2 Core Components Table

| Component | Primary Responsibility | Key Dependencies | Integration Points and Critical Considerations |
|---|---|---|---|
| Gherkin specification set (`src/main/resources/features`, 10 files) | Declares scenarios, tags, `Background` login steps and `Scenario Outline` data tables; the sole discovery path for the whole suite | Cucumber-JVM 7.x parser | Addressed by a hard-coded relative path from both runners (`CukesRunner.java:15`), so it only resolves when the JVM starts at the repository root; only `Crm.feature` carries `@Smoke` |
| Runner layer (`runners.CukesRunner`, `runners.FailedTestRunner`) | Entry points: plugin selection, feature path, glue package, tag filter, `dryRun` | JUnit 4.13.2, `cucumber-junit` 7.3.4, `me.jvt.cucumber:reporting-plugin` 7.2.0 | No logic beyond annotations; `CukesRunner` is the only class Surefire is told to include yet it compiles to `target/classes`, not `target/test-classes` |
| Cucumber-JVM execution engine (`cucumber-java` 7.2.3, `cucumber-junit` 7.3.4) | Parses Gherkin, builds pickles, matches step text to bindings, owns step status and object lifecycle | JUnit 4 runner API | Constructs one instance of every glue class per scenario and discovers glue by package scan of `com/testinium/step_definitions`, which is also how `Hooks` is found |
| Glue layer (`step_definitions`, 11 classes, 91 bindings) | Translates step text into page-object calls, explicit waits and `Assert` checks | Page objects, `Driver`, `ConfigurationReader`, JUnit `Assert` | Holds mutable per-scenario state (page objects, nine `WebDriverWait` instances) and 17 unconditional `Thread.sleep` calls; timeouts differ per class (2 s to 20 s) |
| Page object layer (`pages`, 10 classes, 131 elements) | Encapsulates every locator and the click/typing sequences for one ERP module | Selenium `PageFactory`, `@FindBy`, `Driver` | Each no-arg constructor calls `PageFactory.initElements(Driver.getDriver(), this)`, so constructing a page object creates a browser; 96 of 131 locators (73%) are XPath, many positional |
| Driver lifecycle seam (`utilities.Driver`) | Lazily creates one browser per thread, applies window and timeout defaults, quits and clears on teardown | Selenium `ChromeDriver`/`FirefoxDriver`, WebDriverManager 5.1.0, `ConfigurationReader` | The only driver factory; `firefox` still provisions the Chrome driver (`Driver.java:37`), there is no `default` branch, no headless mode and no remote/Grid execution |
| Configuration seam (`utilities.ConfigurationReader` + `configuration.properties`) | Supplies `browser`, `url`, `web.table.url`, `EmplTitle`, `username`, `password` from one properties file | `java.util.Properties`, `FileInputStream` | Loaded once in a static block; a missing file prints one line and leaves every key `null`; the file is not tracked in the repository |
| Reporting pipeline (`html:`, `json:`, `rerun:`, PrettyReports plugins) | Converts in-memory step results into four filesystem artefacts, including failure screenshots | Cucumber formatter API, `reporting-plugin` 7.2.0 | All four outputs land in `target/`; the committed `cucumber.json` and `cucumber-reports.html` are in unresolved git-conflict state and the HTML does not execute |
| Build and CI harness (`pom.xml` Surefire, `Jenkins`) | Resolves dependencies, compiles, decides what runs, publishes counts | Maven 3, Surefire 3.0.0-M5, Jenkins Cucumber Reports plugin, JDK 8 | `parallel=methods` with `useUnlimitedThreads=true` and `testFailureIgnore=true`; the pipeline has no artefact archiving, timeout or notification step |

### 5.1.3 Data Flow Description

**Primary data flow.** A run is a single synchronous chain: text enters at the top, a boolean leaves at the bottom, and files are written at the end.

1. A runner class is launched — by Surefire, by the IDE, or implicitly by the Jenkins "Run tests" stage. The runner's annotations name the feature directory, the glue package and a tag filter (`CukesRunner.java:8-20`).
2. The engine reads each `.feature` file, builds a Gherkin document, and expands `Scenario Outline`/`Examples` rows into pickles. Tag filtering happens here: with `tags = "@Smoke"`, nine of the ten features are excluded before any Java executes.
3. Per scenario, the engine instantiates the glue classes it needs. Field initialisers then construct the page object and the `WebDriverWait`, and the first `PageFactory.initElements(Driver.getDriver(), this)` triggers browser creation (`Driver.java:21-45`).
4. Each step's text is matched to a binding by exact pattern; `{string}`, `{int}`-style captures and `Examples` values arrive as Java method arguments.
5. A page-object field access is a lazy, re-evaluated locator: the proxy resolves `@FindBy` against the live DOM on every read, so no element handle is cached between steps.
6. Element actions and reads become W3C WebDriver commands against the session; the ERP server sees ordinary browser traffic and produces DOM state, notification banners and page titles.
7. Assertions compare observed strings, titles and attributes against literals, `configuration.properties` values, or `Examples` arguments; the outcome becomes the step status.
8. `Hooks.teardownScenario` runs, attaches a PNG when the scenario failed, then quits the browser. At the end of the run the plugins flush the four artefacts.

**Integration patterns and protocols.** All outbound interaction is synchronous request/response over HTTP. There is no polling loop between components, no event bus, no queue and no callback: the harness blocks on each WebDriver command and on each `ExpectedConditions` poll, and the whole run is bounded only by those timeouts.

**Data transformation points.**

| Transformation | From → To | Location |
|---|---|---|
| Tag selection | `@Smoke` annotation → set of executed pickles | `CukesRunner.java:18` |
| Scenario outline expansion | `Examples` table row → one pickle with substituted step text and arguments | `Crm.feature:16-24`, `Login.feature:113-149` |
| Step binding | Step text + captures → Java method call | glue classes, e.g. `Crm.java:70-81` |
| Locator resolution | `@FindBy` expression → live `WebElement` proxy | every page class constructor |
| Text to number | `totalPrice.getText()` → `Integer.parseInt(...) + 8` | `Crm.java:48-49` |
| Calendar attribute decoding | `data-month` / `data-year` attributes → month name via 12-branch `switch` | `Calendar.java:54-96` |
| Outcome to status | `Assert.assertEquals` → `passed` or `failed` step result | 28 assertion sites |
| Status to artefact | Step results → HTML, JSON, rerun list, multi-page site | four Cucumber plugins |

**Key data stores and caches.** The harness owns no database and no persistent business state. What it holds is:

| Store | Nature | Lifetime |
|---|---|---|
| Browser session (cookies, in-page state) | The only stateful store during a run; carries the ERP login across the scenarios of one scenario | Until `Hooks` quits the browser |
| `Properties` object in `ConfigurationReader` | In-memory cache of the six configuration keys, filled once per JVM | Process lifetime |
| `InheritableThreadLocal<WebDriver> driverPool` | One browser handle per thread, reused by every page object on that thread | Until `closeDriver()` |
| `src/main/resources/features` and its `target/classes/features` copy | System of record for scenario intent, duplicated by Maven resource processing | Repository / build |
| `target/rerun.txt` | Work queue read by `FailedTestRunner`; currently one entry, `file:src/main/resources/features/Crm.feature:9:24` | Rewritten every run |
| ERP-side records | The real persistence: customers, pipelines, employees, contacts, notes and products created by the scenarios | Beyond the run; nothing cleans them up |

```mermaid
flowchart LR
    T1["Gherkin step text"] --> T2["Pickle step plus arguments"]
    T2 --> T3["Glue method invocation"]
    T3 --> T4["Page field access"]
    T4 --> T5["PageFactory proxy re-locates FindBy"]
    T5 --> T6["WebDriver command on the session"]
    T6 --> T7["Browser DOM query or mutation"]
    T7 --> T8["ERP server round trip"]
    T8 --> T9["Observed text, title, attribute"]
    T9 --> T10["Assert comparison against expected value"]
    T10 --> T11["Step status"]
    T11 --> T12["Four report artefacts flushed"]
```

### 5.1.4 External Integration Points

| System Name | Integration Type and Data Exchange Pattern | Protocol / Format | SLA Requirements |
|---|---|---|---|
| Odoo-based ERP under test ("Testinium" app) | Outbound UI automation. Request/response per user gesture; the harness reads DOM state and page titles and writes business records | HTTPS through the browser; HTML/DOM addressed by XPath (96 of 131 locators), `id`, `name`, `className` and `partialLinkText` | None declared. Reachability and the tenant's data set are hard preconditions; asserted titles include `Odoo`, `Employees - Odoo`, `Meetings - Odoo`, `Products - Odoo`, `Customers - Odoo`, `Login \| Best solution for startups` |
| Local browser process | Outbound process control through the WebDriver session. One session per scenario; the recorded reference run used Chrome 105.0.5195.102 with Selenium 3.141.59 | W3C WebDriver JSON over HTTP on a localhost port | None declared. A graphical session and an installed browser are required — no `ChromeOptions`, headless flag or remote driver exists in `src` |
| WebDriverManager binary host | Outbound dependency provisioning. First `Driver.getDriver()` resolves and downloads the driver binary, then it is cached on the host | HTTPS download of an executable/archive | None declared; a download failure surfaces as a `WebDriverException` in the first step that needs the browser |
| Maven Central | Build-time dependency resolution for eight declared artefacts | HTTPS, Maven POM/JSON | None declared; no wrapper, lockfile or offline cache is committed |
| Jenkins | Orchestration. Clones the repository, runs `mvn clean test`, then reads `**/*.json` through the Cucumber Reports plugin to publish counts | Groovy scripted pipeline; JSON report files on the workspace | None declared; the publish step is configured with `-1` for every failure/pending/skipped threshold, so it never fails the build |
| Jira | Traceability only, and one-way by human convention. Issue keys are Gherkin tags (`@UPGN-286`…`@UPGN-292`, `@UPGN-340`…`@UPGN-344`) with no client or API dependency | Plain text inside `.feature` files | None; no runtime exchange, so a failed tagged scenario never updates its issue |
| GitHub remotes | Source distribution and CI checkout | HTTPS git | None declared. `README.md:59` clones `BalamiRR/Testinium-QA.git` while `Jenkins:3` clones `BalamiRR/Upgenix-QA.git` — two different remote names for the same pipeline |
| Report consumers (humans, browsers) | Inbound read of generated files; no API | HTML, JSON, plain text, PNG, embedded CSS/JS | None declared. Artefacts are never archived by the pipeline, so they exist only in the workspace and on the build page |

No external system enforces or measures a service level for this harness. The only quantitative constraints are the ones baked into the code: a 10-second implicit wait on every element lookup, explicit waits of 2 to 20 seconds, and roughly 53 seconds of unconditional `Thread.sleep` across 17 calls.


## 5.2 Component Details

This section details each component in the harness, then presents the three views required to reason about it: how components collaborate, how their states change, and how the two canonical flows unfold in time.

### 5.2.1 Gherkin Specification Layer

| Aspect | Detail |
|---|---|
| Purpose and responsibilities | Declares every acceptance scenario, its preconditions (`Background`), its parameter tables (`Examples`) and its traceability tags. It is the only artefact a business stakeholder edits, and the only place a scenario's intent exists |
| Technologies and frameworks | Gherkin as parsed by Cucumber-JVM 7.x (`cucumber-java` 7.2.3, `cucumber-junit` 7.3.4); keywords `Feature`, `Background`, `Scenario`, `Scenario Outline`, `Examples`, `Given/When/Then/And` |
| Key interfaces and APIs | Reached through a filesystem path (`features = "src/main/resources/features"` in `CukesRunner.java:15`) rather than a classpath resource; each step line is a string contract with one glue binding; tags are the only selection API available to a run |
| Data persistence requirements | Ten plain-text files under `src/main/resources/features`, duplicated by Maven resource processing into `target/classes/features/` |
| Scaling considerations | Cost is linear in scenarios; the `Background` login is re-executed per scenario, and no data partitioning exists, so parallel scenarios contend for the same ERP tenant and the same accounts |

| File | Feature title | Feature-level tag | Scenarios |
|---|---|---|---|
| `Calendar.feature` | Testinium app Calendar Module | `@Calendar` | 3 scenarios + 1 outline |
| `Contact.feature` | Testinium app Inventory feature | none | 2 scenarios + 2 outlines |
| `Crm.feature` | Testinium app CRM Module | `@Smoke` | 3 scenarios + 1 outline |
| `EmployeeFc.feature` | Testinium app Employees module | `@UPGN-344` | 2 scenarios + 2 outlines |
| `Inventory.feature` | Testinium app Inventory feature | none | 4 scenarios |
| `Login.feature` | Testinium app login feature | `@Login` | 5 outlines |
| `Logout.feature` | Testinium app logout feature | `@LogOut` | 2 outlines |
| `Notes.feature` | Testinium app login feature | none | 3 scenarios |
| `Sales.feature` | .... app Sales feature | none | 2 scenarios + 1 outline |
| `Session.feature` | Default | none | 1 scenario |

Two composition facts drive behaviour. Only five files carry a feature-level tag, so the five untagged files (`Contact`, `Inventory`, `Notes`, `Sales`, `Session`) are reachable only by editing the runner's `tags` expression or by running them from an IDE. And because `@Smoke` appears on `Crm.feature` alone, the tag filter in `CukesRunner` selects one feature file out of ten. Titles are also reused verbatim across files — `Contact.feature` announces "Testinium app Inventory feature" and `Notes.feature` announces "Testinium app login feature" — so report headings cannot be used to identify the module under test.

### 5.2.2 Runner and Execution Engine

| Aspect | Detail |
|---|---|
| Purpose and responsibilities | `runners.CukesRunner` is the scheduled entry point; `runners.FailedTestRunner` is the replay entry point. Both are annotation-only classes: no fields, no methods, no logic |
| Technologies and frameworks | JUnit 4.13.2 `@RunWith(Cucumber.class)` with `@CucumberOptions`; `cucumber-junit` resolves to 7.3.4 because the dependency is declared twice (7.2.3 with `test` scope, then 7.3.4 without a scope, which wins for the single coordinate) |
| Key interfaces and APIs | Four plugin strings, one feature path, one glue package, `dryRun = false`, and a tag expression — the complete configuration surface of the suite |
| Data persistence requirements | None of its own; it writes nothing directly, but names the four artefacts the plugins write |
| Scaling considerations | Parallelism is decided entirely by Surefire (`parallel=methods`, `useUnlimitedThreads=true`), so thread count equals the number of test methods Cucumber exposes; no thread-count cap is active because `<threadCount>4</threadCount>` is commented out at `pom.xml:24` |

| Runner | Configuration | Effect |
|---|---|---|
| `CukesRunner` | `plugin`: `html:target/cucumber-reports.html`, `json:target/cucumber.json`, `rerun:target/rerun.txt`, `me.jvt.cucumber.report.PrettyReports:target/cucumber` | All four artefacts are produced on every run |
| `CukesRunner` | `features = "src/main/resources/features"`, `glue = "com/testinium/step_definitions"` | Discovery is positional; the same paths must be re-declared by any new runner |
| `CukesRunner` | `dryRun = false`, `tags = "@Smoke"` | Glue is actually executed, and only CRM scenarios are selected |
| `FailedTestRunner` | `glue = "com/testinium/step_definitions"`, `features = "@target/rerun.txt"` | Replays exactly the locations the previous run recorded; it declares no plugins, so it overwrites no report |

`README.md:77-88` documents `tags = "@LogOut"` for the same runner, while `CukesRunner.java:18` sets `@Smoke`; the code is authoritative and the README example is stale.

### 5.2.3 Step Definition (Glue) Layer

| Aspect | Detail |
|---|---|
| Purpose and responsibilities | Binds 91 active step texts to page-object calls, explicit waits and assertions; owns the per-scenario working set of page objects and the one teardown hook |
| Technologies and frameworks | `io.cucumber.java.en.*` annotations, JUnit 4 `Assert`, Selenium `WebDriverWait`/`ExpectedConditions`/`Actions`/`Keys`; no logging framework and no `try`/`catch` anywhere |
| Key interfaces and APIs | The step-text pattern is the inbound API; the page-object fields are the outbound one. `Hooks` contributes the only cross-cutting interception point (`@After teardownScenario`) |
| Data persistence requirements | None. State exists only as instance fields for the duration of one scenario; durable effects are written into the ERP, not into the harness |
| Scaling considerations | Cucumber's default object factory builds a fresh instance of each glue class per scenario, so the class is safe for parallel use; the ERP data it creates is not — no scenario cleans up, and positional locators bind to record ordering |

| Glue class | ERP module | Bindings | Explicit wait |
|---|---|---|---|
| `Session` | Shared login used by four feature `Background`s | 1 | none (relies on the 10 s implicit wait) |
| `LoginSD` | Login | 9 | 3 s |
| `LogOutSD` | Logout | 3 | 3 s |
| `EmployeeStage` | Employees | 12 | 3 s |
| `Calendar` | Calendar | 13 | 2 s |
| `Crm` | CRM | 12 | 2 s |
| `Sales` | Sales | 7 | 4 s |
| `Contacts` | Contacts | 14 | 20 s |
| `Inventory` | Inventory | 9 | 20 s |
| `Notes` | Notes | 11 | 20 s |
| `Hooks` | Cross-cutting teardown | 0 | not applicable |

Three patterns in this layer shape the architecture. First, every glue class instantiates its page object and its `WebDriverWait` as a field initialiser, so the act of constructing a glue class opens a browser — the wait timeout therefore also pins the browser lifecycle. Second, waiting is inconsistent by construction: a 20-second timeout in the three newest modules sits beside a 2-second timeout in `Calendar` and `Crm`, and 17 `Thread.sleep` calls totalling about 53 seconds mask the difference. Third, the shared background step `User login to test other features` (`Session.java:12-18`) is the single point through which four features authenticate, which makes that one binding a suite-wide dependency.

### 5.2.4 Page Object Layer

| Aspect | Detail |
|---|---|
| Purpose and responsibilities | Encapsulates all 131 locators and the multi-step interactions for one ERP module, so glue code speaks in field names rather than selectors |
| Technologies and frameworks | Selenium 3.141.59 `@FindBy` and `PageFactory`; proxies are created against `Driver.getDriver()`, and one field is a `List<WebElement>` (`SalesP.allCustomers`) |
| Key interfaces and APIs | Public `WebElement` fields, plus `EmployeeP.login()` and `EmployeeP.login(String, String)` — the latter ignores both arguments and types the hard-coded `posmanager50@info.com` / `posmanager` pair (`EmployeeP.java:59-69`) |
| Data persistence requirements | None; the layer is stateless apart from the proxies, which re-resolve their locator on every access |
| Scaling considerations | Proxies avoid stale-handle errors but multiply round trips; 96 of 131 locators are XPath and several are positional or id-based on framework-generated ids, so the layer is the primary source of run-to-run fragility and of parallel contention on record ordering |

| Page class | Elements | Representative fragility |
|---|---|---|
| `CrmP` | 28 | Generated ids `o_field_input_125`, `o_field_input_127`; absolute XPath `/html/body/div[1]/div[2]/div[1]/div[2]/div[2]/div/div[1]/button`; kanban identifiers `data-id='1'`, `data-id='2'` |
| `SalesP` | 20 | Generated ids `o_field_input_470`…`o_field_input_518`; menu-id hrefs `/web#menu_id=447&action=48`; `//li[@id='ui-id-30']/a` |
| `CalendarP` | 21 | Generated ids `o_field_input_46`, `o_field_input_59`; positional cell `(//td[@class='fc-widget-content'])[29]` |
| `ContactsP` | 16 | Positional `(//div[@class='o_checkbox']/input)[12]` and `//a[@data-index='3']`; assumes at least twelve contacts exist |
| `EmployeeP` | 15 | Absolute XPath chains and `//*[@id="o_field_input_678"]` |
| `NotesP` | 10 | Hard-coded record ids `data-id='1193'` and `data-id='1194'`; a specific note title literal |
| `InventoryP` | 8 | `o_field_input_479`; product title literal `EY` |
| `LoginP` | 7 | Duplicate `@FindBy(name="password")` on `inputPassword` and `bulletPass` |
| `LogOutP` | 3 | Session-menu class name |
| `SessionP` | 3 | Login form ids shared with `EmployeeP` |

### 5.2.5 Driver Lifecycle Seam

| Aspect | Detail |
|---|---|
| Purpose and responsibilities | Provides the single lazily-initialised browser per thread, applies window and timeout defaults, and guarantees the handle is cleared after teardown |
| Technologies and frameworks | Selenium 3.141.59 `ChromeDriver`/`FirefoxDriver`, `io.github.bonigarcia:webdrivermanager` 5.1.0 for binary provisioning, `java.util.concurrent.TimeUnit` for timeouts |
| Key interfaces and APIs | `public static WebDriver getDriver()` and `public static void closeDriver()` (`Driver.java:21`, `50`); the class is uninstantiable by design through a private constructor (`Driver.java:13-15`) |
| Data persistence requirements | One process-local `InheritableThreadLocal<WebDriver> driverPool` (`Driver.java:17`); no state survives the process |
| Scaling considerations | Horizontal scaling is per thread: one browser per thread, unbounded, because `useUnlimitedThreads=true`. There is no Grid, no remote driver and no headless option, so each parallel thread needs a display and a local browser install; `InheritableThreadLocal` rather than `ThreadLocal` lets a spawned thread inherit the parent's browser |

Two defects in the seam are architectural rather than cosmetic. The `firefox` branch calls `WebDriverManager.chromedriver().setup()` before constructing a `FirefoxDriver` (`Driver.java:37`), so the Firefox path is provisioned with the wrong binary. And the `switch` has no `default`, so any value other than `chrome` or `firefox` — including the `null` that follows a missing properties file — returns a null driver instead of failing with a clear message.

### 5.2.6 Configuration Seam

| Aspect | Detail |
|---|---|
| Purpose and responsibilities | Supplies the six environment-dependent values the suite needs, so that browser choice and target URL are not literals in code |
| Technologies and frameworks | `java.util.Properties` loaded through `FileInputStream` in an unnamed static block (`ConfigurationReader.java:11-25`); no Spring, no owner library, no environment-variable overlay |
| Key interfaces and APIs | `public static String getProperty(String keyword)`; the key space is implicit and undocumented in code |
| Data persistence requirements | One file, `configuration.properties`, resolved relative to the JVM working directory. It is not tracked in the repository and not present in the checkout |
| Scaling considerations | The file is read once per JVM, so every thread and every scenario sees one immutable snapshot; changing an environment means restarting the process |

| Key | Consumer | Effect when the key is absent |
|---|---|---|
| `browser` | `Driver.java:27` | `switch` on `null` throws `NullPointerException` in `getDriver()` |
| `url` | `EmployeeStage.java:24`, `60`, `93` | `driver.get(null)` fails the step that starts the Employees flow |
| `web.table.url` | `LoginSD.java:22`, `Session.java:14`, `EmployeeStage.java:18` | Login steps fail before any assertion runs |
| `EmplTitle` | `EmployeeStage.java:31` | `ExpectedConditions.titleIs(null)` never matches, so the wait times out |
| `username` | `Session.java:15` | `sendKeys(null)` fails the shared background step |
| `password` | `Session.java:16` | Same |

Because the loader catches `IOException`, prints one line and continues, an absent file degrades to a suite where every key is `null`. The component therefore has a hard, undocumented deployment requirement: the properties file must exist in the directory the JVM starts in.

### 5.2.7 Reporting Pipeline and Build Harness

| Aspect | Detail |
|---|---|
| Purpose and responsibilities | Turns in-memory step results into reviewable artefacts, and decides what the build runs and whether a failure is allowed to fail it |
| Technologies and frameworks | Cucumber built-in `html`, `json` and `rerun` plugins plus `me.jvt.cucumber:reporting-plugin` 7.2.0 (PrettyReports); `maven-surefire-plugin` 3.0.0-M5; a Jenkins scripted pipeline using the Cucumber Reports plugin's `cucumber` step |
| Key interfaces and APIs | Plugin strings on the runner; Surefire `includes`; the Jenkins `cucumber` step with `fileIncludePattern: '**/*.json'` |
| Data persistence requirements | Files under `target/`, none archived by CI: `cucumber-reports.html` (1,440,365 bytes on 41 physical lines), `cucumber.json` (12,042 bytes), `rerun.txt`, and the ~25-file PrettyReports site under `target/cucumber/cucumber-html-reports/` |
| Scaling considerations | Report size grows with step count and is dominated by the single minified bundle in the HTML file; nothing rotates or prunes `target/`, and the rerun list is overwritten every run so only the latest replay set survives |

| Pipeline stage | Action | Architectural consequence |
|---|---|---|
| Clone code | `git 'https://github.com/BalamiRR/Upgenix-QA.git'` | The remote named here differs from the `Testinium-QA` remote in `README.md:59` |
| Run tests | `mvn clean test` (via `sh` on Unix, `bat` otherwise) | Runs from the workspace root, which is the only directory in which the configuration file can be found |
| Generate report | `cucumber failedFeaturesNumber: -1, failedScenariosNumber: -1, failedStepsNumber: -1, fileIncludePattern: '**/*.json', pendingStepsNumber: -1, skippedStepsNumber: -1, sortingMethod: 'ALPHABETICAL', undefinedStepsNumber: -1` | Every threshold is `-1`, so the publish step never fails the build; combined with `testFailureIgnore=true` (`pom.xml:25`), no scenario outcome can change the build result |

The same wiring has a second consequence worth naming: because all suite classes compile from `src/main/java` into `target/classes` and the checkout contains no `src/test/java`, there is no `target/test-classes`, so Surefire's `**/CukesRunner*.java` include has no compiled test class to match. The scheduled `mvn clean test` therefore has nothing to launch unless a runner is started directly from an IDE.

### 5.2.8 Component Interaction Diagram

```mermaid
flowchart TD
    RUNNER["CukesRunner or FailedTestRunner"]
    ENG["Cucumber-JVM engine"]
    GLUE["Glue classes: Calendar, Contacts, Crm,<br/>EmployeeStage, Inventory, LogOutSD,<br/>LoginSD, Notes, Sales, Session"]
    HOOK["Hooks - After hook"]
    PAGE["Page objects: ten ModuleP classes"]
    DRV["Driver - getDriver and closeDriver"]
    CFG["ConfigurationReader"]
    WDM["WebDriverManager"]
    SESSION["WebDriver session"]
    DOM["ERP DOM and page titles"]
    REP["Four report plugins"]
    RUNNER -->|"glue package scan and tag filter"| ENG
    ENG -->|"new instance per scenario"| GLUE
    ENG -->|"package scan"| HOOK
    GLUE -->|"new ModuleP()"| PAGE
    GLUE -->|"getDriver()"| DRV
    GLUE -->|"getProperty()"| CFG
    PAGE -->|"PageFactory.initElements(getDriver(), this)"| DRV
    DRV -->|"getProperty(browser)"| CFG
    DRV -->|"setup()"| WDM
    DRV -->|"new ChromeDriver or FirefoxDriver"| SESSION
    PAGE -->|"element command"| SESSION
    SESSION -->|"HTTP round trip"| DOM
    HOOK -->|"screenshot then quit and remove"| DRV
    ENG -->|"step results at end of run"| REP
```

### 5.2.9 State Transition Diagrams

**Browser lifecycle per thread.**

```mermaid
stateDiagram-v2
    [*] --> Uninitialised
    Uninitialised --> Resolving: Driver.getDriver called
    Resolving --> Failed: browser key null or unrecognised
    Resolving --> Provisioned: WebDriverManager setup succeeds
    Provisioned --> Active: driver constructed, maximised, 10 s implicit wait
    Active --> Active: element command or explicit wait poll
    Active --> Closed: Driver.closeDriver called by Hooks
    Closed --> Uninitialised: driverPool.remove
    Uninitialised --> Failed: setup throws WebDriverException
    Failed --> [*]
```

**Scenario and step outcome.** This is the state machine the four report plugins observe; it explains why a run can show `skipped` steps without any skipped scenario.

```mermaid
stateDiagram-v2
    [*] --> Discovered
    Discovered --> Excluded: no tag matches the runner filter
    Discovered --> Selected: tag matches
    Selected --> BackgroundRunning: Background steps execute
    BackgroundRunning --> StepRunning: first scenario step
    StepRunning --> StepPassed: no exception and assertions hold
    StepPassed --> StepRunning: next step
    StepPassed --> ScenarioPassed: last step finished
    StepRunning --> StepFailed: exception thrown
    ScenarioPassed --> Teardown: After hook
    BackgroundRunning --> StepFailed: background step throws
    StepFailed --> StepsSkipped: remaining steps not attempted
    StepsSkipped --> Teardown: After hook
    Teardown --> Reported: plugins flush statuses
    Excluded --> Reported
    Reported --> [*]
```

### 5.2.10 Sequence Diagrams for Key Flows

**Flow A — shared login background** (`Crm.feature:7`, bound to `Session.java:12`). This flow runs before every scenario of the four features that use it, and its first execution in a JVM is also where browser provisioning happens.

```mermaid
sequenceDiagram
    participant FE as Feature Background
    participant ENG as Cucumber engine
    participant SG as Session glue
    participant DR as Driver
    participant WDM as WebDriverManager
    participant BR as Browser
    participant ERP as ERP web client
    FE->>ENG: Given User login to test other features
    ENG->>SG: user_login_to_test_other_features()
    SG->>DR: getDriver()
    DR->>WDM: chromedriver().setup()
    WDM-->>DR: cached or downloaded driver binary
    DR->>BR: construct driver, maximise, implicit wait 10 s
    DR-->>SG: WebDriver session
    SG->>DR: get(ConfigurationReader web.table.url)
    DR->>BR: navigate
    BR->>ERP: request login page
    ERP-->>BR: login form
    SG->>BR: type username and password, click Log in
    BR->>ERP: submit credentials
    ERP-->>BR: dashboard plus session cookie
    SG-->>ENG: step passed
```

**Flow B — a scenario that creates and then verifies ERP state** (`Crm.feature:9-14`, bound to `Crm.java:21-68`). The failure branch shown at the end is the one recorded in `target/cucumber.json`.

```mermaid
sequenceDiagram
    participant ENG as Cucumber engine
    participant CG as Crm glue
    participant CP as CrmP
    participant WD as WebDriver session
    participant ERP as ERP web client
    ENG->>CG: new Crm, then first step
    CG->>CP: new CrmP drives PageFactory.initElements
    ENG->>CG: user_click_on_the_crm_dashboard()
    CG->>CP: crmLink.click()
    CP->>WD: locate partial link CRM and click
    WD->>ERP: navigate to CRM module
    CG->>CP: createButton and form fields
    CP->>WD: click create, type title, budget and priority
    WD->>ERP: persist the new pipeline
    CG->>CP: totalPrice.getText()
    CP->>WD: re-locate the kanban total element
    WD-->>CP: observed text
    CG->>CG: parseInt(text) plus 8 compared with the constant 89
    alt assertion holds
        CG-->>ENG: step passed, next step verifies the title
    else assertion fails
        CG-->>ENG: AssertionError, expected 8 but was 89
        ENG->>ENG: later steps marked skipped, Hooks attaches a screenshot
    end
```


## 5.3 Technical Decisions

### 5.3.1 Decision Summary and Tradeoffs

| Decision | Selected option | Alternative rejected | Tradeoff accepted |
|---|---|---|---|
| Architecture style | Layered BDD: Gherkin specification, glue, page objects, driver seam, each depending only downward | A single monolithic JUnit class per module; a keyword-driven framework with an external data file | Two artefacts must be edited for any new behaviour (feature text and its binding), and step-text wording becomes a compatibility contract |
| Communication pattern | Synchronous, in-process WebDriver commands; the browser is the only transport to the system under test | API-level tests against ERP endpoints; an internal service or façade layer | No coverage without a working UI and a graphical session; every assertion is bound to rendered DOM |
| Data storage | No harness datastore; the ERP holds all durable state and files hold all evidence | A local database of test data, fixtures or results | Test outcomes depend on live tenant data, no run history exists, and 131 locators bind to records the harness does not own |
| Caching | No application cache; three implicit caches only (properties snapshot, per-thread driver, driver-binary cache) | A shared driver pool or a response/element cache | Element proxies re-query the DOM on every access, increasing round trips but avoiding stale handles |
| Security | None inside the harness; the ERP session is established by UI login using configuration keys or literals | A secrets manager, token-based API login, or per-run credential injection | Credentials exist in plaintext in feature files and in `EmployeeP`, and the harness cannot run without a reachable tenant |
| Test selection and parallelism | Gherkin tag filter plus Surefire `parallel=methods` with `useUnlimitedThreads=true` and `testFailureIgnore=true` | Selection by suite file, or a fixed thread cap with failure-aware gating | One feature file is selected by default, thread count is unbounded, and no scenario result can fail the build |
| Configuration | A single CWD-relative `configuration.properties` read once per JVM | Environment variables, system properties, or classpath resources | The suite only runs from the directory holding the file, and the file is absent from the repository |
| Reporting | Four file-based Cucumber plugins, with JSON as the CI contract | A database-backed dashboard or a hosted test-management integration | History lives only in whatever the CI workspace retains; reports are never archived by the pipeline |

### 5.3.2 Architecture Decision Records

**ADR-01 — Architecture style: layered BDD with page objects**

| Field | Content |
|---|---|
| Context | The suite must express acceptance criteria that business reviewers can read, yet drive a UI whose DOM is unstable. Two change rates must be decoupled: scenario intent changes with requirements, locators change with the application |
| Decision | Four explicit layers, wired by a runner. Gherkin holds intent (`src/main/resources/features`); 11 glue classes hold orchestration; 10 page classes hold the 131 locators; `Driver` and `ConfigurationReader` hold environment mechanics. Coupling between the specification and glue layers is by exact step-text match only, never by a Java reference |
| Alternatives rejected | A single class per module with hard-coded Selenium calls (rejected: no business-readable specification, and locator churn spreads to logic); an external keyword/data-driven engine (rejected: adds a framework dependency for a suite of ten feature files) |
| Consequences | A reworded step breaks binding silently at run time, so the step text is an API. The layering is genuinely acyclic: `step_definitions` → `pages`/`utilities` → Selenium, with no upward reference anywhere in the 11 glue classes. It also means duplicate step text is fatal, and the suite holds exactly 91 active bindings with no duplicates |

**ADR-02 — Communication pattern: synchronous in-process browser commands**

| Field | Content |
|---|---|
| Context | The system under test is an Odoo-based ERP reachable only as a web client; the scenarios verify what a human would see, including drag-and-drop, print menus and native validation messages |
| Decision | Every interaction is a blocking WebDriver command or an `ExpectedConditions` poll against one local browser session per scenario. There is no service layer, no message queue, no async continuation and no protocol beside WebDriver |
| Alternatives rejected | API-level tests (rejected: several assertions are inherently visual — `validationMessage`, bullet-masked password, printed PDF menu, kanban drag); async/batch execution (rejected: nothing in the stack could consume it, and `Hooks` teardown assumes one scenario per browser) |
| Consequences | Total run time equals the sum of every round trip and every wait; the recorded run measured 20 step results totalling 124.84 s (mean 6.24 s, maximum 30.20 s). A hung command blocks its thread indefinitely, because no global timeout is configured |

**ADR-03 — Data storage: no harness datastore**

| Field | Content |
|---|---|
| Context | The suite creates customers, pipelines, employees, contacts, notes and products, and later asserts against them |
| Decision | Keep no datastore in the harness. Provisioned data lives in the ERP; evidence lives in files under `target/`; the only process state is a `Properties` snapshot and an `InheritableThreadLocal<WebDriver>` |
| Alternatives rejected | A seeded test database (rejected: the harness has no database access — it speaks HTTP only through a browser); a results database (rejected: no server component exists to host it) |
| Consequences | Scenarios are order- and data-dependent: `ContactsP` selects the twelfth checkbox, `NotesP` addresses records `1193`/`1194`, `InventoryP` expects a product titled `EY`, and `Crm.java:49` hard-codes an expected total of 89. Nothing is torn down, so repeated runs accumulate records and eventually break positional locators |

**ADR-04 — Caching strategy: deliberately none, three implicit caches**

| Field | Content |
|---|---|
| Context | The harness could cache element lookups, configuration or sessions to cut run time |
| Decision | Add no application cache. Three implicit caches exist as side effects: `ConfigurationReader` loads the properties file once in a static block; `Driver` reuses one browser per thread across every page object and step in a scenario; WebDriverManager caches the downloaded driver binary on the host |
| Alternatives rejected | Caching `WebElement` references (rejected implicitly by using `PageFactory` proxies, which re-locate on every access and so cannot go stale); a cross-scenario driver pool (rejected by `Hooks`, which always quits and removes the browser) |
| Consequences | Correctness is preferred over speed: a lookup costs a round trip every time, and the 10-second implicit wait applies to each. Configuration is frozen for the JVM lifetime, so an environment change requires a restart |

**ADR-05 — Security mechanism: none in the harness**

| Field | Content |
|---|---|
| Context | The suite must authenticate against the ERP, and its scenarios reference credentials for two account roles |
| Decision | Delegate all authentication and authorisation to the ERP's own login form. The harness holds no user store, issues no tokens, validates no certificates and enforces no roles. Credentials arrive either from `configuration.properties` (`username`, `password` at `Session.java:15-16`) or as plaintext literals — `salesmanager7@info.com` … `posmanager6@info.com` in `Login.feature:113-149` and `posmanager50@info.com` / `posmanager` inside `EmployeeP.login()` |
| Alternatives rejected | A secrets manager or environment-variable injection (rejected: `ConfigurationReader` has no such overlay); API-token login (rejected: no API client exists) |
| Consequences | Credentials for two roles are committed in cleartext in two places, the properties file that should carry the intended credentials is untracked, and a missing login step fails the scenario rather than the build. Authorisation coverage exists only as `@SalesManager`/`@PosManager` tags on `Examples` blocks in `Login.feature` and `Logout.feature` |

**ADR-06 — Test selection and parallel execution**

| Field | Content |
|---|---|
| Context | Ten feature files exist, but the build must run in CI unattended, and a red UI test must not block delivery of the harness itself |
| Decision | Select scenarios with a Gherkin tag expression in the runner (`tags = "@Smoke"`), execute with Surefire `parallel=methods` and `useUnlimitedThreads=true`, and decouple the build result from scenario results with `testFailureIgnore=true` |
| Alternatives rejected | Running every feature by default (rejected: only one feature carries `@Smoke`); a bounded thread count (rejected: `<threadCount>4</threadCount>` is present but commented out at `pom.xml:24`); gating the build on results (rejected in favour of report-only publishing) |
| Consequences | The scheduled run exercises CRM only, and nine feature files depend on a manual edit or an IDE run. Because threads are unbounded and there is no data partitioning, raising coverage would immediately increase contention on one tenant and one account |

**ADR-07 — Configuration externalisation**

| Field | Content |
|---|---|
| Context | Browser choice, target URL and credentials differ per machine and per environment |
| Decision | One properties file, resolved relative to the JVM working directory by `FileInputStream("configuration.properties")`, read once, exposed through a static `getProperty` |
| Alternatives rejected | Classpath loading (rejected: the file is expected beside the project, not inside the jar); environment-variable precedence or a typed configuration object (rejected: neither exists in code) |
| Consequences | The suite works only when launched from the directory that holds the file, and the file is not in the repository — so in the checked-out tree all six keys resolve to `null` and `Driver.getDriver()` throws on the `switch`. This is the harness's largest environmental precondition |

**ADR-08 — Reporting and CI contract**

| Field | Content |
|---|---|
| Context | Results must be readable by developers, replayable without rerunning everything, and consumable by Jenkins |
| Decision | Register four plugins on the runner: single-file HTML for humans, JSON as the CI contract (`fileIncludePattern: '**/*.json'`), a rerun list as the replay queue, and the PrettyReports multi-page site for navigation. Publish counts only, with `-1` thresholds |
| Alternatives rejected | A single JSON artefact consumed by an external dashboard (rejected: no such service exists in the solution); a JUnit XML formatter (not declared) |
| Consequences | Four artefacts must stay consistent, and three of them live under `target/` with no archival step, so history is lost with the workspace. The committed `cucumber.json` and `cucumber-reports.html` additionally carry unresolved git-conflict markers, which makes the HTML report non-executable as committed |

### 5.3.3 Execution Decision Tree

The tree below traces the decisions that determine whether a run does anything at all, and which failure mode appears first when it does not.

```mermaid
flowchart TD
    S(["mvn clean test, IDE run, or Jenkins stage"]) --> Q1{"Runner launched from target/test-classes?"}
    Q1 -- "no src/test tree, so target/test-classes absent" --> Z1["Surefire include matches nothing<br/>no scenario executes"]
    Q1 -- "runner started directly" --> Q2{"Tag filter tags = Smoke"}
    Q2 -- "no matching tag" --> Z2["Feature excluded from the run"]
    Q2 -- "Crm.feature matched" --> Q3{"configuration.properties in working directory?"}
    Q3 -- "no" --> Z3["All keys null<br/>NullPointerException in getDriver"]
    Q3 -- "yes" --> Q4{"Value of browser"}
    Q4 -- "chrome" --> Z4["ChromeDriver via WebDriverManager"]
    Q4 -- "firefox" --> Z5["FirefoxDriver provisioned with chrome driver setup"]
    Q4 -- "unrecognised" --> Z6["No default branch<br/>getDriver returns null"]
    Z4 --> Q5{"Element located within 10 s implicit and 2 to 20 s explicit wait?"}
    Z5 --> Q5
    Q5 -- "no" --> Z7["NoSuchElementException or TimeoutException"]
    Q5 -- "yes" --> Q6{"Assertion holds?"}
    Q6 -- "yes" --> Z8["Step passed"]
    Q6 -- "no" --> Z9["AssertionError, screenshot attached,<br/>rerun location recorded"]
    Z7 --> Z10["After hook quits browser<br/>build still succeeds"]
    Z8 --> Z10
    Z9 --> Z10
    Z1 --> Z10
```


## 5.4 Cross-Cutting Concerns

### 5.4.1 Monitoring and Observability

Observability in this harness is entirely retrospective and file-based. There is no metrics endpoint, no health check, no APM agent, no dashboard and no alerting: the only way to learn what a run did is to open one of the four artefacts it wrote, or the Jenkins build page that summarised them.

| Signal | Source | Retention | Consumer |
|---|---|---|---|
| Step status (`passed`, `failed`, `skipped`, `undefined`) | Cucumber runtime, per step | Until the next run overwrites it | Developers reading the HTML or PrettyReports pages |
| Scenario and feature aggregates (19 steps, 2 failed, 4 skipped in the recorded PrettyReports run) | PrettyReports `overview-*.html` | Until the next run | Developers, reviewers |
| Failure detail (stack trace, assertion message, driver dump) | `cucumber.json` and the HTML report | Until the next run | Developers triaging a red scenario |
| Screenshot of a failed scenario | `Hooks.teardownScenario`, attached as `image/png` | Embedded in the report of that run | Developers diagnosing a UI mismatch |
| Replay queue | `target/rerun.txt`, currently one location | Overwritten each run | `FailedTestRunner` |
| Build-level counts | Jenkins `cucumber` step reading `**/*.json` | Jenkins build history only | Anyone with build access |
| Console text | 15 `System.out.println` calls, 14 of them dumping expected versus actual values | Jenkins console log, if captured | Developers reading raw logs |

| Capability | Status |
|---|---|
| Centralised log aggregation | Absent — nothing is logged beyond console output |
| Distributed tracing or correlation ids | Absent — the closest thing is the feature-relative step location recorded per result |
| Metrics, thresholds or SLO tracking | Absent — the pipeline's publish step passes `-1` for every threshold |
| Artefact archiving or trend history | Absent — no `archiveArtifacts`, `junit` or retention step exists in `Jenkins` |
| Notification on failure | Absent — no email, chat, webhook or ticket update anywhere in the repository |
| Environment fingerprint in the report | Partial — the recorded run's JSON carries the browser version, JDK build and host name inside Selenium's error dump, but no run metadata is emitted deliberately |

### 5.4.2 Logging and Tracing Strategy

The harness has no logging framework at all: no SLF4J, Log4j or `java.util.logging` import appears in any of the 26 Java files, and no logging dependency is declared in `pom.xml`. What replaces it is a mixture of Cucumber's own reporting and ad-hoc console output.

| Layer | Signal emitted | Destination |
|---|---|---|
| Cucumber engine | Step start/finish, status, duration in nanoseconds | In-memory results, flushed to the four artefacts at end of run |
| Cucumber engine | `error_message` with the full Java stack trace per failure | `cucumber.json`, HTML report |
| Glue layer | 14 `System.out.println` pairs printing `actualName`/`expectedName`, `totalPrice`/`price` and `actualWarning`/`expectedWarning` (`Crm.java:51-52,63-64,97-98,126-127`; `Sales.java:34-35,74-75,93-94`) | Standard output only — never written to a report file |
| Configuration seam | One line when the properties file cannot be opened, then `e.printStackTrace()` | Standard output only |
| Selenium | Command-level protocol logs are available but not enabled; the driver dump only appears inside a failure message | Failure artefacts |
| Timestamps | `start_timestamp` per scenario (for example `2022-09-07T13:37:26.297Z`) and per-step duration in nanoseconds | `cucumber.json` |

Tracing a single assertion therefore requires correlating three things by hand: the failing step's feature file and line, the glue binding name recorded in the JSON `match.location` (for example `com.testinium.step_definitions.Crm.userCanSeeTheTotalPrice()`), and the console pairs printed by the step. There is no run id, no session id exposed in an artefact, and no way to correlate a report with the ERP-side record it created.

### 5.4.3 Error Handling Patterns

Error handling is deliberately delegated rather than implemented. Across all 26 classes there is exactly one `try`/`catch` — the `IOException` guard in `ConfigurationReader.java:12-24` — and no retry loop, fallback locator, guard clause or custom exception anywhere else. The architecture therefore relies on three external mechanisms: Cucumber's step-status propagation, the single `@After` hook, and the rerun-file replay loop. Section §4.8 documents the resulting fault taxonomy and per-fault recovery in full; this subsection documents the pattern itself.

| Mechanism | Owner | Scope | What it guarantees |
|---|---|---|---|
| Exception propagation and skip | Cucumber engine | Per step | The failing step is recorded `failed`, every later step in that scenario is recorded `skipped`, and the scenario ends without cascading errors |
| Failure interception | `Hooks.teardownScenario` (`Hooks.java:11-18`) | Per scenario | A PNG of the failure is attached and the browser is always quit, so one broken scenario cannot poison the next |
| Replay queue | `rerun` plugin plus `FailedTestRunner` | Post-run, manual | Exactly the recorded locations can be re-executed, in the same order |
| Result isolation from the build | `testFailureIgnore=true` (`pom.xml:25`) and `-1` publish thresholds | Per build | A failing suite still produces a successful build, so failure never blocks anything |
| Implicit re-attempt | 10-second Selenium implicit wait | Per element lookup | Transient DOM latency is absorbed without any code-level retry |
| Explicit re-attempt | `WebDriverWait` with `ExpectedConditions` | Per wait call | Conditions are polled for 2 to 20 seconds depending on the glue class |

```mermaid
flowchart TD
    E1(["Step method throws an exception"]) --> M1{"Handled inside the glue code?"}
    M1 -- "no try or catch exists" --> P1["Cucumber marks the step failed<br/>and skips the remaining steps"]
    P1 --> H1["Hooks.teardownScenario runs"]
    H1 --> F1{"scenario.isFailed?"}
    F1 -- "yes" --> S1["TakesScreenshot returns bytes<br/>attached to the scenario as image png"]
    F1 -- "no" --> S2["No attachment"]
    S1 --> Q1["Driver.closeDriver quits and clears the thread-local"]
    S2 --> Q1
    Q1 --> A1["Plugins flush at end of run"]
    A1 --> R1["rerun.txt records the scenario location"]
    A1 --> R2["cucumber.json feeds the Jenkins publish step"]
    A1 --> R3["HTML and PrettyReports pages for humans"]
    R1 --> RC["FailedTestRunner replays the recorded locations"]
    R2 --> DEC["Human decision"]
    R3 --> DEC
    RC --> DEC
    DEC --> FIX1["Fix a locator in pages"]
    DEC --> FIX2["Fix an expectation in step_definitions"]
    DEC --> FIX3["Restore configuration.properties"]
    DEC --> FIX4["Repair ERP data the locators assume"]
```

One structural weakness belongs to this pattern: the hook re-enters `Driver.getDriver()` to capture the screenshot (`Hooks.java:14`). If the failure was a driver-provisioning fault, the hook fails too and a second error is reported against the teardown, obscuring the original cause.

### 5.4.4 Authentication and Authorization Framework

There is no authentication or authorization framework inside the harness. Identity is whatever the ERP session holds, established once per scenario through the login form and destroyed by teardown; the harness owns no user directory, no token store, no role model and no permission checks.

| Concern | Implementation | Gap |
|---|---|---|
| Credential source | `username` and `password` keys via `ConfigurationReader` for the shared background login (`Session.java:15-16`); plaintext `@Examples` rows for the login scenarios; hard-coded literals in `EmployeeP.login()` | The properties file carrying the intended values is absent from the repository |
| Login paths | Three: the shared `Given User login to test other features` background used by CRM, Contact, Notes and Sales; `EmployeeStage`'s `login()` plus a direct navigation to the `url` key; `LoginSD`'s synthetic entering of `{string}` credentials | Each path authenticates differently, so a credential change must be applied in three places |
| Session continuity | The browser's cookie jar carries the session for every step of one scenario | Any mid-scenario session loss fails subsequent steps with no re-authentication path |
| Role coverage | `@SalesManager` and `@PosManager` tags on `Examples` blocks in `Login.feature` and `Logout.feature`; module features assume PosManager | Role-specific authorization is asserted only in the login and logout features; the other seven feature files assume one role |
| Secret handling | None — no vault, no environment indirection, no masking of values in reports | Credentials appear verbatim in committed feature files and in the console output of some steps |
| Transport security | Delegated entirely to the browser; no certificate handling, proxy or custom TLS configuration exists in `src` | The harness cannot pin, trust a private CA, or run against a self-signed endpoint without external browser configuration |

### 5.4.5 Performance Requirements and SLAs

No service level is declared anywhere in the repository — not in `README.md`, not in `pom.xml`, not in the pipeline. The only enforceable numbers are the waits compiled into the code and the durations observed in the recorded run.

| Measure | Value | Source |
|---|---|---|
| Implicit wait per element lookup | 10 s | `Driver.java:34`, `40` |
| Explicit wait per glue class | 2 s (Calendar, Crm), 3 s (LoginSD, LogOutSD, EmployeeStage), 4 s (Sales), 20 s (Contacts, Inventory, Notes) | the nine `new WebDriverWait(...)` field initialisers |
| Unconditional fixed sleeps | 17 `Thread.sleep` calls totalling about 53 s, plus 8 s of `Actions.pause` | glue classes; heaviest in `EmployeeStage` (8 calls) and `Contacts` (5 calls) |
| Recorded step durations | 20 results, 124.84 s total, mean 6.24 s, maximum 30.20 s | `target/cucumber.json` |
| Recorded login background | 30.20 s on the first scenario of the JVM (browser provisioning included), then 3.13 s, 2.34 s and 2.46 s | `target/cucumber.json` |
| Recorded worst-case step | 20.40 s; two failures at 15.99 s and 15.84 s (locator never resolved) | `target/cucumber.json` |
| Report size | 1.44 MB single-file HTML, 12 KB JSON, ~25-file PrettyReports site | `target/` |
| Concurrency | Unbounded: `parallel=methods` with `useUnlimitedThreads=true`, one browser per thread | `pom.xml:22-23` |

Two performance properties follow from the architecture rather than from configuration. First, the theoretical worst case for a single missing element is the sum of the implicit wait and the class's explicit wait, and with 131 locators and a 20-second class the worst-case latency per scenario is measured in minutes, not seconds. Second, there is no wall-clock bound on a run: Surefire is not configured with a forked-process timeout, the pipeline declares no `timeout`, and the `@After` hook has no guard, so a hung WebDriver command hangs the build indefinitely.

### 5.4.6 Disaster Recovery Procedures

Recovery assets are the four report files, the replay list, and the source tree itself. Everything else — tenant data, browser binaries, the configuration file — lives outside the repository and must be restored by hand.

| Failure | Recovery asset | Procedure | Residual gap |
|---|---|---|---|
| Failed scenarios in the last run | `target/rerun.txt` | Launch `FailedTestRunner`, which reads the recorded locations | Overwritten by the next run, so only the most recent set is available |
| Reports corrupted or unreadable | The runner's plugin list | Delete `target/` and re-run; the three generated reports regenerate deterministically | The committed `cucumber.json` and `cucumber-reports.html` carry unresolved conflict markers and are not repairable by rerunning, only by regeneration |
| Missing or wrong environment configuration | None in the repository | Recreate `configuration.properties` in the JVM working directory with `browser`, `url`, `web.table.url`, `EmplTitle`, `username` and `password` | The correct values are unrecoverable from the checkout; reconstruction needs tenant knowledge |
| Driver binary unavailable | WebDriverManager host cache | Re-run with network access so provisioning repeats | Offline hosts have no committed binary to fall back on |
| Browser crash mid-scenario | Per-scenario isolation | Re-run the scenario; `Hooks` ensures no stale session carries over | The failure must be diagnosed from the report, since no in-step guard exists |
| Stale locator after an ERP upgrade | 131 `@FindBy` declarations in one place per module | Update the page class, then replay the recorded scenarios | No secondary locator strategy exists, so each stale locator is a code change |
| ERP data drift (records deleted, ordering changed) | None | Recreate the data the locators assume: at least twelve contacts, a note titled `BDD Approach Framework with Cucumber`, records `1193` and `1194`, a product titled `EY`, and a pipeline whose existing total parses such that the computed value matches 89 | The harness cannot self-heal its own fixtures |
| Loss of run history | None | Not recoverable | History is lost with the CI workspace; there is no archive step |

### 5.4.7 Architectural Assumptions and Constraints

- **A reachable, data-bearing ERP tenant is a precondition.** The harness has no fixtures and no seeding; every scenario assumes records it did not create.
- **A display and a locally installed browser are required.** No headless flag, `ChromeOptions` or `FirefoxOptions` is set, and no remote `WebDriver`, Grid or container exists anywhere in `src`.
- **The process starts in the repository root.** Both the feature path (`src/main/resources/features`) and the configuration file (`configuration.properties`) are resolved relative to the working directory.
- **The tenant's UI text is stable.** Assertions compare literal strings such as `Odoo`, `Customers - Odoo`, `Note created`, `Employee created` and the French native validation message `Veuillez renseigner ce champ.`; a localisation change breaks them.
- **Generated element ids are acceptable as locators.** 96 of 131 locators are XPath, several addressing ids of the form `o_field_input_<n>` that the ERP framework assigns.
- **One tenant, one account per role, no isolation.** Parallel execution with unbounded threads shares all of it.
- **Nothing requires a build gate.** The architecture treats test results as information to publish, not as a control, which is why `testFailureIgnore=true` and `-1` thresholds coexist with a CI pipeline.
- **The layout is intentionally unconventional.** Code lives in `src/main/java` rather than `src/test/java`, so no compiled output reaches `target/test-classes` and the default Surefire include cannot select a test class.


## 5.5 References

Every claim in this section rests on the files below. One figure needs stating precisely here, because the report artefacts disagree in presentation: the PrettyReports overview is authoritative for the recorded run, and it records five scenarios and 24 steps across two features — "Testinium app CRM Module" with 19 steps (14 passed, 2 failed, 3 skipped) in 1 min 40.186 s and "Testinium app Inventory feature" (the Contact feature) with 5 passed steps in 24.654 s, a combined 124.84 s, which equals the sum of the 20 per-step durations recorded in `target/cucumber.json`.

**Build, CI and repository-level files**

- `pom.xml` — module coordinates and Java 8 target; Surefire 3.0.0-M5 with `parallel=methods`, `useUnlimitedThreads=true`, the commented-out `threadCount`, `testFailureIgnore=true` and the `**/CukesRunner*.java` include; all eight dependency declarations including the duplicate `cucumber-junit` (7.2.3 test scope, 7.3.4 unscoped)
- `Jenkins` — the three-stage scripted pipeline, the `Upgenix-QA.git` checkout remote, `mvn clean test`, and the `cucumber` publish step with `fileIncludePattern: '**/*.json'` and `-1` thresholds
- `README.md` — the declared tool stack, the documented clone URLs (`Testinium-QA.git`), the `@LogOut` runner example that diverges from `CukesRunner`, the pre-requisite list, and the report-generation commands
- `.gitattributes` — `*.html linguist-detectable=false`, the only repository-wide attribute
- `image/` — `Jenkins-Cucumber-Reports.png` and `Jira-Test-Exectuion.png`, the screenshots the README cites as its reporting and Jira evidence

**Runner and framework seam**

- `src/main/java/com/testinium/runners/CukesRunner.java` — the four plugin strings, `features = "src/main/resources/features"`, `glue = "com/testinium/step_definitions"`, `dryRun = false`, `tags = "@Smoke"`
- `src/main/java/com/testinium/runners/FailedTestRunner.java` — `features = "@target/rerun.txt"` and the absence of plugins
- `src/main/java/com/testinium/utilities/Driver.java` — private constructor, `InheritableThreadLocal<WebDriver>`, the chrome/firefox switch with no `default`, the Chrome-driver call in the Firefox branch, maximise, 10-second implicit wait, and `closeDriver()`
- `src/main/java/com/testinium/utilities/ConfigurationReader.java` — the static `Properties` block, the CWD-relative `configuration.properties` load, and the swallowed `IOException`; establishes both the six-key configuration contract and the missing-file failure mode

**Step definition (glue) layer** — `src/main/java/com/testinium/step_definitions/`

- `Hooks.java` — the single `@After` hook, the screenshot attachment on failure, the unconditional `closeDriver()`, and the re-entry into `getDriver()` that can double-fault
- `Session.java` — the shared `User login to test other features` binding and the `username`/`password` key consumption used by four feature backgrounds
- `LoginSD.java`, `LogOutSD.java` — the login and logout bindings, the 3-second waits, and the title assertions
- `EmployeeStage.java` — the `url` and `EmplTitle` key usage, the eight `Thread.sleep` calls, and `EmployeeP.login()`
- `Crm.java` — the pipeline steps, the `parseInt(...) + 8` against the constant 89, and the drag-and-drop action
- `Calendar.java` — the 2-second wait and the `data-month`/`data-year` decoding switch
- `Sales.java`, `Contacts.java`, `Inventory.java`, `Notes.java` — the remaining module bindings, their 4/20/20/20-second waits, and the fixed sleeps

**Page object layer** — `src/main/java/com/testinium/pages/`

- `CrmP.java`, `SalesP.java`, `CalendarP.java`, `ContactsP.java`, `EmployeeP.java`, `NotesP.java`, `InventoryP.java`, `LoginP.java`, `LogOutP.java`, `SessionP.java` — the 131 `@FindBy` declarations (96 XPath, 12 `partialLinkText`, 8 `id`, 8 `name`, 7 `className`), the `PageFactory.initElements(Driver.getDriver(), this)` constructor pattern, the generated `o_field_input_*` ids, the positional selectors, and the hard-coded credentials in `EmployeeP.login()`

**Specification layer** — `src/main/resources/features/`

- `Crm.feature` — the `@Smoke` tag that defines what the scheduled run executes, its `Background` login step, and its single Examples row
- `Contact.feature`, `Inventory.feature` — the two files that share the feature title "Testinium app Inventory feature" and carry no tags
- `Login.feature`, `Logout.feature` — the `@UPGN-286`…`@UPGN-292` traceability tags, the `@SalesManager`/`@PosManager` Examples tags, and the plaintext credential table
- `EmployeeFc.feature` — the `@UPGN-340`…`@UPGN-344` tag family
- `Calendar.feature`, `Notes.feature`, `Sales.feature`, `Session.feature` — the remaining spec files, their tags (`@Calendar`; none; none; none) and scenario composition

**Generated artefacts and build output** — `target/`

- `target/cucumber.json` — the recorded step results, durations, `match.location` bindings, the two failures (`AssertionError expected:<8> but was:<89>` at `Crm.java:54`; `NoSuchElementException` on `//input[@id='o_field_input_125']`), the Chrome 105.0.5195.102 / chromedriver 105.0.5195.52 driver dump, and the unresolved git-conflict markers
- `target/cucumber-reports.html` — the single-file HTML formatter output, 1,440,365 bytes on 41 lines, and its own unresolved conflict markers
- `target/rerun.txt` — the single replay location `file:src/main/resources/features/Crm.feature:9:24`
- `target/cucumber/cucumber-html-reports/` — the PrettyReports site whose `overview-features.html` supplies the authoritative per-feature step, scenario and duration aggregates quoted above, and whose `overview-tags.html` lists the `@Smoke` and `@Dash` tag pages
- `target/classes/` — the resource copy confirming `features/` is processed into the classpath and that no compiled test class reaches `target/test-classes`

**Related sections of this specification**

- §3.6 Development & Deployment — toolchain versions, artefact table, pipeline view
- §4.8 Error Handling, Retry and Recovery — the fault taxonomy, retry inventory and recovery procedures referenced by 5.4.3

No external web sources were consulted; every statement above derives from the repository files listed here.


# 6. SYSTEM COMPONENTS DESIGN

## 6.1 Core Services Architecture

### 6.1.1 Applicability Determination

#### 6.1.1.1 The Determination

**Core Services Architecture is not applicable for this system.**

The repository `org.example:testinium-qa:1.0-SNAPSHOT` (`pom.xml:7-9`) is a single-module Maven build of a Cucumber/Selenium acceptance-test harness. Its entire runtime is one JVM process that drives a local browser against an external ERP web application and writes report files. It exposes no inbound interface: it opens no listening socket, registers no endpoint, publishes no message, and owns no business datastore. There is therefore no service to bound, no service boundary to defend, no inter-service transport to specify, no registry to discover peers through, and no instance pool to balance or to fail over (§5.1.1, §5.1.2).

Three structural facts settle the determination:

1. **One deployable unit, and it is not deployable.** The POM declares no `<packaging>` (jar by default), no parent, no aggregator and no `distributionManagement`, so no artefact is ever published or run as a server process (§3.6.1, §3.6.3). The only launch paths are Maven Surefire, an IDE execution of a runner class, or the Jenkins `mvn clean test` stage (`Jenkins:6-12`).
2. **No distributed component exists.** A case-insensitive search of every file under `src`, plus `pom.xml`, `README.md` and `Jenkins`, for `docker`, `kubernetes`, `k8s`, `spring`, `@RestController`, `Servlet`, `HttpServer`, `kafka`, `rabbit`, `jms`, `rest-assured`, `RestTemplate`, `actuator`, `grpc`, `zookeeper`, `eureka`, `consul`, `nginx`, `hystrix` and `resilience4j` returns no match. No `Dockerfile`, compose file, Kubernetes manifest, `.github/workflows`, `.gitlab-ci.yml` or infrastructure-as-code directory is tracked (§3.6.3).
3. **All coupling is in-process.** The seven collaborators inside the harness — runners, Cucumber engine, glue classes, page objects, `Driver`, `ConfigurationReader`, report plugins — call one another through ordinary Java method invocation and share one heap (§5.1.3). The only network traffic the harness originates is browser traffic to the ERP and one driver-binary download; neither is a call between two components of this system.

#### 6.1.1.2 Evidence Table for the Requested Concerns

Each area this section was asked to document is mapped below to what the repository actually contains, and to the sub-section where the genuine, in-process equivalent is recorded.

| Requested concern | Finding for this repository | Recorded in |
|---|---|---|
| Service boundaries and responsibilities | No services. Eight in-process components with one-way dependencies | §6.1.2.1 |
| Inter-service communication patterns | No inter-service transport. Three real interfaces: in-JVM call, W3C WebDriver JSON over localhost HTTP, HTTPS to the ERP | §6.1.2.2, Figure 6.1-1 |
| Service discovery mechanisms | None. Discovery is a file-system path, a package scan and an external binary download | §6.1.2.3 |
| Load balancing strategy | None. The only scheduler is Surefire's thread pool | §6.1.2.3 |
| Circuit breaker patterns | None. Nothing counts failures, opens a circuit or sheds load | §6.1.2.4 |
| Retry and fallback mechanisms | No step or test retry. The only repetition is the implicit-wait re-poll and a human-triggered rerun-file replay | §6.1.2.4, §4.8.3 |
| Horizontal / vertical scaling | One browser per thread, unbounded, on one host; width must be added by hand | §6.1.3.1, Figure 6.1-2 |
| Auto-scaling triggers and rules | None. No metrics, no queue, no orchestrator | §6.1.3.2 |
| Resource allocation strategy | Single JVM fork, no `forkCount`, no heap or capability settings, one browser per thread | §6.1.3.2 |
| Performance optimization techniques | Lazy `PageFactory` proxies, condition-based waits, session reuse within a scenario, tag-filtered run size, parallel execution; no headless mode and no data-seeding shortcut | §6.1.3.3 |
| Capacity planning guidelines | Derivable only from measured per-scenario cost, because no SLA, quota or target exists | §6.1.3.4, §4.9.2 |
| Fault tolerance mechanisms | Scenario- and thread-level isolation; no environment-level isolation | §6.1.4.1, Figure 6.1-3 |
| Disaster recovery procedures | No service to recover; the unit of recovery is a run, replayed from `target/rerun.txt` | §6.1.4.2, §4.8.5 |
| Data redundancy approach | None. Report files exist as a single unarchived copy and are overwritten each run | §6.1.4.2 |
| Failover configurations | One configuration branch for browser choice, which is defective; no secondary driver, host or locator | §6.1.4.3 |
| Service degradation policies | Explicit and deliberate: failures never change the build result, so a degraded run always completes and publishes | §6.1.4.3 |

#### 6.1.1.3 How the Rest of This Section Reads

Because the vocabulary of service architecture has no referent here, the sub-sections that follow apply it in the only way the evidence supports: each requested property is stated as absent, and the mechanism that in fact governs that property is named and evidenced. Where a property genuinely exists in an in-process form — component boundaries (§6.1.2.1), concurrency-based scaling (§6.1.3.1), per-scenario fault containment (§6.1.4.1) and the "never fail the build" degradation policy (§6.1.4.3) — it is documented in full, because those are the properties an operator of this harness actually depends on.

Two consequences of the determination are worth carrying into the following sub-sections. First, every reliability property of this system is a property of a *run*, not of a *service*: there is no long-lived process to keep available, so "resilience" means how a run isolates, records and replays failure. Second, the component boundaries that do exist are enforced by convention rather than by any runtime mechanism — no container, no module system, no interface contract — which is why the layering described in §6.1.2.1 is stated in terms of dependency direction as observed in the sources.


### 6.1.2 Service Components

The harness has no services, but it does have components with boundaries, and those boundaries are the load-bearing structure of the system. This sub-section names them, states what each exclusively owns, and then documents the four properties the section prompt groups under service components: communication (§6.1.2.2), discovery and load distribution (§6.1.2.3), and circuit breaking with retry and fallback (§6.1.2.4). Component technology and per-class detail live in §5.2, and the dependency map lives in §5.1.2; what follows is confined to the boundary view.

#### 6.1.2.1 Component Boundaries and Responsibilities

| Component | Exclusive responsibility | What crosses its boundary | Evidence |
|---|---|---|---|
| Runner layer (`runners.CukesRunner`, `runners.FailedTestRunner`) | Holds every run-level decision: feature path, glue package, tag expression, `dryRun`, plugin list | Inbound: a launch from Surefire, an IDE or Jenkins. Outbound: five annotation string values and one replay path | `CukesRunner.java:8-20`, `FailedTestRunner.java:8-12` |
| Cucumber-JVM 7.x engine (`cucumber-java` 7.2.3, `cucumber-junit` 7.3.4) | Parses Gherkin, expands `Scenario Outline` rows into pickles, matches step text to bindings, owns step status and object lifecycle | Reads the feature directory; constructs glue instances by reflection; emits step results to formatters | §5.2.2, `CukesRunner.java:15-16` |
| Glue layer (`step_definitions`, 10 binding classes plus `Hooks`, 91 active bindings) | Translates step text into page calls, explicit waits and `Assert` comparisons; owns the per-scenario working set and the single teardown hook | Inbound: step text with captured arguments. Outbound: page-object calls, `Driver` calls, `ConfigurationReader` reads | §5.2.3, `Hooks.java:11-18` |
| Page object layer (`pages`, 10 `<Module>P` classes, 131 `@FindBy` elements) | Owns every locator and every multi-gesture interaction for one ERP module | Inbound: field accesses from glue. Outbound: lazy locator resolution against the live driver | §5.2.4, `LoginP.java:9-11` |
| Driver lifecycle seam (`utilities.Driver`) | Sole construction point for `WebDriver`; window and timeout defaults; guaranteed teardown | Inbound: `getDriver()` / `closeDriver()` calls. Outbound: `WebDriverManager`, the browser process, the thread-local slot | `Driver.java:17,21-55` |
| Configuration seam (`utilities.ConfigurationReader` + `configuration.properties`) | Supplies the six environment keys from one properties file, loaded once per JVM | Inbound: one `FileInputStream` open at class initialisation. Outbound: `String` values, possibly `null` | `ConfigurationReader.java:9-29`, §5.2.6 |
| Reporting pipeline (four Cucumber plugins) | Converts in-memory step results into `target/` artefacts, including failure screenshots | Inbound: step and hook results at end of run. Outbound: four file-system outputs | `CukesRunner.java:9-14`, `Hooks.java:14-15` |
| Build and CI harness (`pom.xml` Surefire, `Jenkins`) | Decides what is compiled, what is launched, how wide it runs, and whether a failure may fail the build | Inbound: a Git checkout. Outbound: the Surefire include list, thread policy, and the published Cucumber counts | `pom.xml:15-32`, `Jenkins:1-17` |

Dependency direction is one-way and acyclic: `runners` name string paths and touch no class; `step_definitions` depend on `pages`, `Driver` and `ConfigurationReader`; `pages` depend only on Selenium proxies and `Driver`. Two crossings are worth naming because they loosen that layering without breaking it. Glue classes read environment values directly rather than through a page or a fixture — `Session.java:14-16` pulls `web.table.url`, `username` and `password` itself, making the shared login step the only place where credentials cross from configuration into a browser session. And every page-object constructor calls `PageFactory.initElements(Driver.getDriver(), this)` (for example `LoginP.java:10`), so constructing a page object constructs a browser: object lifetime and process lifetime are coupled at that single line.

#### 6.1.2.2 Inter-Component Communication Patterns

Every call inside the harness is a synchronous, in-process Java invocation. The full set of real communication paths is:

| Path | Mechanism and protocol | Blocking semantics | Evidence |
|---|---|---|---|
| Engine → glue | Reflection; a fresh instance of each needed glue class per scenario, then a direct method call per matched step | Synchronous; one step completes before the next starts | Cucumber 7.x object factory, §5.2.3 |
| Glue → page object | Field access on a `@FindBy` proxy, re-resolving the locator against the live DOM on each read | Synchronous; blocks for the implicit wait (10 s) if the element is absent | `Driver.java:34`, §5.2.4 |
| Page or glue → `Driver` | Static method call on a thread-local slot; first call constructs the browser | Synchronous; the first call in a JVM may block on a driver-binary download | `Driver.java:17,21-45` |
| `Driver` → browser | W3C WebDriver JSON over HTTP on a localhost port | Synchronous request/response per command | §5.1.4 |
| Browser → ERP | HTTPS page loads, form posts and XHR issued by the application under test | Synchronous as seen by the step, which blocks on the resulting DOM condition | §5.1.4 |
| `ConfigurationReader` → file | One `FileInputStream` open and `Properties.load` in a static initialiser | Synchronous, once per JVM; failure is caught and printed | `ConfigurationReader.java:11-25` |
| `Driver` → binary host | HTTPS download of the browser driver, cached on the host after the first success | Synchronous; inside the first `getDriver()` | `Driver.java:31` |
| Engine → report files | Plugin flush of step results, screenshots and failure locations | Deferred to end of run, except the screenshot attachment performed in `Hooks` | `CukesRunner.java:9-14`, `Hooks.java:15` |
| `target/rerun.txt` → `FailedTestRunner` | A file used as a work queue; the runner reads it as its feature source | Read once at the start of the replay run | `FailedTestRunner.java:11` |

There is no asynchronous path, no message broker, no callback, no event bus and no polling loop between components. The only repeated request in the whole system is Selenium's own condition polling inside `WebDriverWait`, and the only deferred channel is the report flush at the end of a run.

**Figure 6.1-1 — Runtime interaction paths of the single-process harness.** The dashed boundary encloses everything that runs inside one JVM; nothing in the diagram is a service call.

```mermaid
flowchart LR
    CFGF["configuration.properties<br/>CWD-relative, untracked"]
    subgraph Suite["JVM process - no inbound listener"]
        RUN["Runner layer<br/>CukesRunner, FailedTestRunner"]
        ENG["Cucumber-JVM engine"]
        GLUE["Glue layer<br/>10 classes, 91 bindings, Hooks"]
        PAGE["Page objects<br/>10 classes, 131 locators"]
        DRV["Driver seam<br/>InheritableThreadLocal slot"]
        CONF["ConfigurationReader<br/>static Properties"]
    end
    subgraph Host["Host-side boundaries"]
        BIN["Driver binary cache<br/>WebDriverManager 5.1.0"]
        BROWSER["Browser process<br/>one per thread"]
        REP["target/ artefacts<br/>html, json, rerun, PrettyReports"]
    end
    subgraph Remote["External system"]
        ERP["ERP web application"]
    end
    RUN -->|"annotation strings"| ENG
    ENG -->|"reflection, new instance per scenario"| GLUE
    GLUE -->|"new ModuleP"| PAGE
    GLUE -->|"getDriver"| DRV
    GLUE -->|"getProperty"| CONF
    PAGE -->|"PageFactory.initElements"| DRV
    CONF -->|"FileInputStream, once per JVM"| CFGF
    DRV -->|"setup and download"| BIN
    DRV -->|"W3C WebDriver JSON over localhost HTTP"| BROWSER
    BROWSER -->|"HTTPS page load and form post"| ERP
    ENG -->|"plugin flush at end of run"| REP
```

#### 6.1.2.3 Service Discovery and Load Balancing

**Service discovery: none.** No registry, resolver or health endpoint exists, and nothing in the repository mentions one. Four discovery-like mechanisms stand in its place, each of them a static, positional convention rather than a lookup:

| Discovery target | Mechanism | Failure mode when it does not resolve | Evidence |
|---|---|---|---|
| Feature files | File-system path string `src/main/resources/features`, resolved against the JVM working directory | No features found; the run completes with nothing executed and no error | `CukesRunner.java:15` |
| Glue classes and hooks | Package scan of `com/testinium/step_definitions` | Steps report `undefined`; `Hooks` is never registered, so no screenshot and no browser teardown | `CukesRunner.java:16`, `FailedTestRunner.java:10` |
| Browser driver binary | `WebDriverManager.chromedriver().setup()` resolves and caches the binary at first use | `WebDriverException` in the first step that needs a browser | `Driver.java:31` |
| Environment values | One `configuration.properties` in the working directory, read once per JVM | Every key resolves to `null`; `Driver` then throws `NullPointerException` at its `switch` | `ConfigurationReader.java:14,27-29`, `Driver.java:27-29` |

The nearest thing to a service registry is therefore the file system: the configuration file supplies the ERP endpoint, and WebDriverManager supplies the browser binary. Both are resolved once and cached for the life of the process, which means the harness cannot re-resolve a changed endpoint, a rotated credential or a newer driver without a restart.

**Load balancing: none.** No load balancer, Selenium Grid, `RemoteWebDriver` or executor distributes work; a search across `src/main/java` for `RemoteWebDriver`, `headless`, `ChromeOptions`, `FirefoxOptions` and `setCapability` returns nothing. The only scheduler is Maven Surefire, configured at `pom.xml:21-29`:

| Surefire setting | Value | Consequence for distribution |
|---|---|---|
| `parallel` | `methods` | Scheduling is at JUnit description level over the descriptions the Cucumber JUnit 4 runner publishes; no scenario-level parallel provider is configured (§4.9.3) |
| `useUnlimitedThreads` | `true` | No upper bound on threads, so nothing balances load against host capacity |
| `threadCount` | commented out at `pom.xml:24` | The one available cap is inert; a value of 4 is documented but not applied |
| `includes` | `**/CukesRunner*.java` | Only one runner class is ever scheduled by the build; `FailedTestRunner` is launched ad hoc |

Because there is no distributor, "load balancing" in this system reduces to two manual decisions: which scenarios the tag expression selects (`tags = "@Smoke"` at `CukesRunner.java:18` selects `Crm.feature` alone, four scenarios of the thirty-four authored across ten features), and how many threads the host can actually carry. Both decisions are made by whoever edits the runner or the POM. No health check, heartbeat or readiness probe exists, so a wedged browser is indistinguishable from a slow ERP except by timeout.

#### 6.1.2.4 Circuit Breaking, Retry and Fallback Mechanisms

No circuit breaker, retry policy or fallback chain is implemented anywhere in the harness. The following table records each requested pattern against what the code actually does; §4.8.3 covers the failure taxonomy and the absence of exception handling in depth.

| Pattern | Present | Actual behaviour | Evidence |
|---|---|---|---|
| Circuit breaker | No | Nothing counts consecutive failures, opens a circuit or short-circuits the remaining scenarios. An ERP outage produces one `TimeoutException` per waiting step for every remaining scenario | `Driver.java:34`, §4.8.1 |
| Bulkhead | Partially, by accident of design | The thread-local driver slot gives each thread its own browser, and `Hooks` quits it after every scenario, so a poisoned session cannot leak into the next scenario on that thread | `Driver.java:17`, `Hooks.java:17` |
| Timeout / deadline | Yes, the only bounded wait | 10 s implicit wait on every lookup; explicit waits of 2 s (Calendar, CRM), 3 s (Login, Logout, Employee), 4 s (Sales) and 20 s (Contacts, Inventory, Notes). No page-load or script timeout is set | `Driver.java:34,40`; `Calendar.java:15`; `Crm.java:18`; `LoginSD.java:17`; `LogOutSD.java:13`; `EmployeeStage.java:14`; `Sales.java:17`; `Contacts.java:15`; `Inventory.java:13`; `Notes.java:19` |
| Implicit-wait re-poll | Yes, indirect | The 10 s implicit wait makes each absent-element lookup poll the DOM — the only automatic repetition in the system | `Driver.java:34,40` |
| Fixed sleep as a retry substitute | Yes, widely | 17 `Thread.sleep` calls totalling about 53 s and four `Actions.pause` calls totalling 8 s, all unconditional | §4.9.1 |
| Step-level retry | No | Nothing re-invokes a failed step; no rerun-count option, no Surefire `rerunFailingTestsCount`, no JUnit retry rule | §4.8.3 |
| Run-level replay | Yes, human-triggered | The `rerun:` plugin writes failing locations to `target/rerun.txt` (`CukesRunner.java:12`); `FailedTestRunner` replays exactly those locations (`FailedTestRunner.java:11`). It is never invoked automatically, because Surefire includes only `CukesRunner` (`pom.xml:27`) | `CukesRunner.java:12`, `FailedTestRunner.java:11`, `target/rerun.txt` |
| Browser fallback | Nominally, but defective | The `browser` key selects between a Chrome and a Firefox branch (`Driver.java:29-42`), yet the `firefox` case still calls `WebDriverManager.chromedriver().setup()` (`Driver.java:37`) and there is no `default` branch, so an unrecognised or missing value yields a `null` driver | `Driver.java:29-44` |
| Locator fallback | No | Every one of the 131 elements has exactly one locator; no secondary strategy or retry-with-alternate-selector exists | §5.2.4 |
| Backpressure | No | Unbounded threads with no queue, so load is never refused or throttled | `pom.xml:22-23` |

The practical reading is that resilience in this harness is *reactive and human-driven*: failure is recorded precisely (status, stack trace, screenshot, replay coordinates) but never handled automatically. The replay queue is the only mechanism that converts a recorded failure back into execution, and it does so only when a person launches `FailedTestRunner`.


### 6.1.3 Scalability Design

Scalability here means how many scenarios a single host can execute in how much wall-clock time, because there is no service tier whose capacity could be extended. The levers are the Surefire thread policy (`pom.xml:21-29`), the one-browser-per-thread driver slot (`Driver.java:17`), the tag expression that decides how many scenarios exist in a run (`CukesRunner.java:18`), and the throughput of the ERP tenant that every thread shares.

#### 6.1.3.1 Horizontal and Vertical Scaling Approach

**Vertical scaling — available, and the only path with any support in the code.** Adding CPU and RAM to the executing host raises the usable thread count, and each thread buys a browser: `Driver.getDriver()` builds one driver per thread from an `InheritableThreadLocal` slot and reuses it for every step of every scenario scheduled on that thread (`Driver.java:17,21-45`). No heap, JVM-argument, headless or browser-capability setting exists to tune, so nothing inside the build constrains how large a host can be used, and nothing inside the build helps either: the POM declares no `argLine`, no `forkCount` and no `reuseForks`, so the suite runs in one default fork with default memory.

**Horizontal scaling — possible only by hand, and self-defeating past a point.** The harness has no orchestrator, no work queue, no sharding and no unique host identity. Scaling out therefore means starting additional JVMs on additional machines, each of which must be provisioned independently with:

| Provisioning requirement | Why it cannot be inherited | Evidence |
|---|---|---|
| A `configuration.properties` in the working directory | The file is untracked, CWD-relative and read once per JVM | `ConfigurationReader.java:14`, §5.2.6 |
| A graphical session and an installed browser | No `ChromeOptions`, no headless flag, no `RemoteWebDriver` | `Driver.java:29-42`, §3.6.2 |
| Outbound HTTPS to the driver-binary host | Binaries are resolved at first `getDriver()` and cached per host | `Driver.java:31` |
| Network reach to the same ERP tenant | One `web.table.url` key, one target, no per-worker shard | `Session.java:14` |

Past the first few hosts, horizontal growth stops buying throughput. Every worker drives the same ERP instance with the same accounts, no scenario partitions its data, and many locators are positional or bound to record ordering (§5.2.4, §4.7.5). Additional threads and additional hosts therefore contend for the same records, and the failure they produce — a `TimeoutException` against a 2 s wait in CRM or Calendar — is indistinguishable from a genuine regression.

**Figure 6.1-2 — Scalability architecture: how one configuration directive becomes N browsers against one shared tenant, with no coordinator in between.**

```mermaid
flowchart TB
    POM["pom.xml Surefire 3.0.0-M5<br/>parallel=methods<br/>useUnlimitedThreads=true<br/>threadCount commented out"]
    POM --> SCHED["Surefire scheduler<br/>one default fork<br/>no forkCount, no argLine"]
    SCHED --> W1["Thread 1"]
    SCHED --> W2["Thread 2"]
    SCHED --> WN["Thread N - unbounded"]
    W1 --> S1["driverPool slot 1<br/>browser A"]
    W2 --> S2["driverPool slot 2<br/>browser B"]
    WN --> SN["driverPool slot N<br/>browser N"]
    S1 --> TENANT["Single shared ERP tenant<br/>one web.table.url, shared accounts"]
    S2 --> TENANT
    SN --> TENANT
    HOST["Host limits<br/>one graphical session<br/>one browser install<br/>CPU and RAM"] --> S1
    HOST --> S2
    HOST --> SN
    TENANT --> RACE["Contention and ordering drift<br/>positional and index-based locators"]
    RACE --> SYMPTOM["Symptom looks like a timeout<br/>at the 2 s module wait"]
```

Two properties of that diagram matter operationally. The thread fan-out is unbounded by configuration, so the number of browsers a run attempts to open is a property of the suite's description tree, not of any capacity statement in the repository. And the fork into the tenant is a many-to-one edge, which is why throughput — not CPU — becomes the binding constraint first.

#### 6.1.3.2 Auto-Scaling Triggers and Resource Allocation

**Auto-scaling: absent.** There is no metric, no queue-depth signal, no orchestrator and no elastic agent pool; the Jenkins pipeline is a plain `node {}` block that runs on whichever agent it lands on (`Jenkins:1-17`). Nothing observes a run in progress, so nothing can react to it.

What exists instead is a small set of static allocation decisions, all of them repository-level:

| Allocation lever | Current value | Effect on resources | Evidence |
|---|---|---|---|
| `parallel` | `methods` | Enables concurrent scheduling; the widest lever in the build | `pom.xml:22` |
| `useUnlimitedThreads` | `true` | Removes the thread ceiling, so the browser count is bounded only by the host | `pom.xml:23` |
| `threadCount` | commented out (`4`) | The only available ceiling; inert as committed | `pom.xml:24` |
| `forkCount` / `reuseForks` / `argLine` | not declared | One default fork, default heap, no per-fork isolation or JVM tuning | `pom.xml:15-32` |
| `testFailureIgnore` | `true` | Keeps the run going after failures — more work per run, but complete reporting | `pom.xml:25` |
| Tag expression | `@Smoke` | Cuts the scheduled set from ten features to one, the cheapest capacity control available | `CukesRunner.java:18` |

Each thread's resource claim is one browser process, one graphical session and one WebDriver HTTP channel to that browser. Because the driver slot is `InheritableThreadLocal` rather than a pool with a bound, a thread that spawns another thread shares its browser instead of acquiring a new one (`Driver.java:17`) — the only case in which the browser count can be lower than the thread count.

#### 6.1.3.3 Performance Optimization Techniques

The techniques already in use, and the ones conspicuously absent, together explain the observed per-scenario cost:

| Technique | Status | Detail | Evidence |
|---|---|---|---|
| Lazy locator proxies | In use | `PageFactory` proxies re-resolve each `@FindBy` on every access, so no stale handle is ever cached — at the price of an extra round trip per access | §5.2.4, `LoginP.java:10` |
| Session reuse within a scenario | In use | One browser serves every step of a scenario; login happens once per scenario, not once per step | `Driver.java:21-45` |
| Condition-based waiting | Partially | `WebDriverWait` with `ExpectedConditions.visibilityOf(...)` in nine glue classes, at timeouts of 2 s to 20 s | §4.9.1 |
| Tag-filtered run size | In use | `@Smoke` selects `Crm.feature` only, which is the single most effective runtime reduction available | `CukesRunner.java:18` |
| Parallel execution | In use, uncapped | Thread policy described in §6.1.3.1 | `pom.xml:22-23` |
| Fixed sleeps | In use, expensive | 17 `Thread.sleep` calls (~53 s) plus four `Actions.pause` calls (~8 s) spent unconditionally | §4.9.1 |
| Repeated authentication | In use, dominant | The shared `Background` step re-navigates and re-types credentials for every scenario of the four features that use it; measured at about 30.2 s for a single execution | `Session.java:12-18`, §4.9.2 |
| Headless execution | Absent | No headless option is set, so every thread needs a display | `Driver.java:29-42` |
| Data seeding or API shortcuts | Absent | All prerequisite state is created through the UI, so setup cost is paid at UI speed | §5.1.3 |
| Failure-triggered retry | Absent | A flake costs a full replay run rather than a re-attempt | §4.8.3 |

The single largest structural optimisation available is also the one the current lifecycle blocks: because `Hooks` quits the browser after every scenario (`Hooks.java:17`), the authenticated session cannot be reused, so the ~30 s login is paid per scenario. Reusing a browser across the scenarios of a feature, or persisting and injecting cookies, would cut a five-scenario feature by roughly 2 minutes — but it would also weaken the per-scenario isolation that currently makes parallel execution safe.

#### 6.1.3.4 Capacity Planning Guidelines

No SLA, throughput target, deadline or response-time budget exists anywhere in the repository (§4.9). The guidelines below are therefore derived from the only measured numbers available and from the configuration as committed; they are planning rules, not contractual limits.

**Baseline costs.** One authenticated module scenario costs roughly 30 s of shared login plus 2.6 s to 3.3 s per module step, before module-specific sleeps (§4.9.2). The suite declares thirty-four scenario entries across ten feature files, of which the `@Smoke` filter schedules four — the whole `Crm.feature`. A full pass through the five classes that sleep unconditionally adds about 61 s of fixed delay per run (§4.9.1).

**Rules to plan against:**

1. **One browser, one display, one thread.** Budget a browser process and a graphical session for every concurrent thread, plus headroom for the JVM and the Maven process. A host without a display can run nothing, so a headless container is not a valid capacity plan (§3.6.2).
2. **Cap concurrency deliberately.** Set `threadCount` at `pom.xml:24` and remove or bound `useUnlimitedThreads`; as committed there is no ceiling, so a large suite would attempt as many browsers as the scheduler produces. Choose a count the host sustains with the 2 s CRM and Calendar waits still passing, not the count the CPU nominally allows.
3. **Size runs by tag, not by threads.** The tag expression is the cheapest lever and the most predictable: `@Smoke` schedules four scenarios, and five of the ten feature files carry no tag at all and are reachable only by changing that expression (§5.2.1).
4. **Treat the ERP tenant as the shared bottleneck.** Plan throughput at the tenant, not the host: there is no data partition, the accounts are shared, and locators assume accumulated records exist (twelve contacts, note ids `1193`/`1194`, a product titled `EY`, a pipeline total that parses to 81 — §4.8.5). Width beyond what the tenant tolerates converts cleanly into timeout failures.
5. **Reserve wall-clock for fixed delays.** About 61 s of unconditional waiting is spent per pass through the five sleeping glue classes regardless of ERP responsiveness; it cannot be shortened by a faster environment (§4.9.1).
6. **Plan for a hung run holding the agent.** No pipeline `timeout`, no workspace cleanup and no artefact archiving exists (`Jenkins:1-17`, §3.6.3), so an orphaned browser session consumes capacity until someone kills it.
7. **Do not count on the build to launch the suite at all.** All classes compile to `target/classes`, no `target/test-classes` exists, and Surefire's include therefore matches no loadable test class (§5.2.7, §3.6.2). Capacity planned around `mvn clean test` assumes a launch path the committed wiring does not provide.


### 6.1.4 Resilience Patterns

Resilience in this system is the resilience of a run, not of a service. There is no long-lived process whose availability could be protected; what must survive is the integrity of a run's evidence, the isolation of one scenario's failure from the next, and the ability to replay exactly what failed. §4.8 documents the failure taxonomy, the error-handling flow and the five-step recovery procedure; this sub-section documents only the patterns and the boundaries those procedures rest on.

#### 6.1.4.1 Fault Tolerance Mechanisms and Containment Boundaries

Fault tolerance exists at three levels and is absent at the fourth, which is the one that matters most over time:

| Containment boundary | Mechanism | Blast radius of a failure | Evidence |
|---|---|---|---|
| Scenario | The single `@After` hook runs whether the scenario passed or failed: it attaches a PNG screenshot when `scenario.isFailed()`, then always quits the browser and clears the thread-local slot | One scenario. The next scenario on the same thread starts with a fresh browser and a clean session | `Hooks.java:11-18` |
| Thread | One `InheritableThreadLocal<WebDriver>` slot per thread, touched only through `getDriver()`/`closeDriver()` | One thread. No other thread can read or corrupt that browser handle | `Driver.java:17,21-55` |
| Run | `testFailureIgnore=true` keeps executing after failures, so one broken module does not truncate the run | One scenario's remaining steps; every other scheduled scenario still runs | `pom.xml:25` |
| Environment | No mechanism at all | Unbounded. The ERP records a run creates or deletes persist after it ends, and later runs read that mutated state through positional and index-based locators | §4.7.5, §5.2.4 |

Two of these are robust. The thread-local slot is the reason any parallel setting is safe at the driver layer at all, and the `@After` hook guarantees that a failed scenario cannot leave an orphaned browser holding host resources for the rest of the run. The third is nominal: `testFailureIgnore=true` preserves reporting completeness but also means the run's failure never reaches anything that could act on it (§6.1.4.3).

The fourth boundary is the system's real fragility. Because nothing is cleaned up and nothing is partitioned, a failed scenario can leave half-created records that shift record ordering, and a positional locator such as `(//td[@class='fc-widget-content'])[29]` will then resolve to a different element on the next run (§5.2.4). The only scenario in the suite that removes what it creates is the contact-delete flow (`Contacts.java:61-75`), and it does so as part of the test's own subject matter rather than as teardown.

**Figure 6.1-3 — Resilience pattern implementation: which boundary contains a failure, and what each boundary does with it.**

```mermaid
flowchart TD
    FAIL(["A step throws an exception"]) --> Q{"Which boundary must contain it?"}
    Q -->|"scenario"| SC["After hook runs in all cases"]
    Q -->|"thread"| TH["Thread-local slot isolates the browser"]
    Q -->|"run"| RN["testFailureIgnore keeps the run going"]
    Q -->|"environment"| EN["No containment boundary exists"]
    SC --> SC1["Screenshot attached if the scenario failed"]
    SC1 --> SC2["Browser quit, driverPool entry removed"]
    SC2 --> NEXT["Next scenario starts with a fresh session"]
    TH --> NEXT
    RN --> REP["Four artefacts flushed at end of run"]
    REP --> REPLAY["Replay queue in target/rerun.txt<br/>FailedTestRunner launched by hand"]
    REPLAY --> FIX["Human fixes locator,<br/>configuration or ERP data"]
    REP --> GATE["Build result unchanged<br/>no automated recovery is triggered"]
    EN --> DRIFT["Ordering drift and shared accounts<br/>carried into the next run"]
```

#### 6.1.4.2 Disaster Recovery Procedures and Data Redundancy

**There is no service state to recover and no redundancy to fail over to.** The harness owns no database; its only durable outputs are files under `target/`. Data redundancy in the classical sense does not apply, and the redundancy that does exist is accidental rather than designed:

| Asset | Durability as committed | Recovery if lost | Evidence |
|---|---|---|---|
| Browser session (cookies, in-page state) | Lives only until the `@After` hook quits the browser | Re-created by re-running the scenario, at the cost of a fresh ~30 s login | `Hooks.java:17`, §4.9.2 |
| `Properties` snapshot | One in-memory copy per JVM, filled at class initialisation | Re-read only by restarting the process | `ConfigurationReader.java:11-25` |
| `target/cucumber-reports.html`, `target/cucumber.json` | Single copy in the workspace, overwritten every run, unarchived by the pipeline | None; the previous run's evidence is gone once a new run starts | `CukesRunner.java:10-11`, `Jenkins:1-17` |
| `target/rerun.txt` | Single copy, overwritten every run; currently one entry, `file:src/main/resources/features/Crm.feature:9:24` | None; the replay set is lost on the next run | `CukesRunner.java:12`, `target/rerun.txt` |
| `target/cucumber/` PrettyReports site | Single copy, regenerated every run | Regenerated only from a re-run | `CukesRunner.java:13` |
| Committed report copies in Git | Two files tracked in the repository, but each contains two unresolved merge-conflict markers | Not usable as evidence: neither copy is valid output | `target/cucumber.json`, `target/cucumber-reports.html` |
| ERP-side records | The real system of record; owned by the application under test, not by this harness | Out of scope of the harness: requires an external tenant reset or manual data repair | §5.1.3, §4.8.5 |

Because nothing is archived, the Jenkins pipeline's only durable publication is the build page produced by the Cucumber Reports plugin from `**/*.json` on the workspace (`Jenkins:14-16`, §3.6.3). If the workspace is cleaned, the evidence is gone.

Recovery is therefore a procedure rather than a system property, and it is entirely human-initiated: replay the recorded locations with `FailedTestRunner`, read the failure evidence in the PrettyReports site, fix the locator, the expectation or the ERP data, restore the configuration file when that was the fault, and repair the ERP state the index-based selectors depend on. §4.8.5 sets out that sequence step by step; its two hard limits are that the replay list is overwritten every run and that, because the build never fails on a scenario (`pom.xml:25`), no automated recovery is ever triggered.

#### 6.1.4.3 Failover Configurations and Service Degradation Policies

**Failover: absent at every failure domain.** No secondary driver, host, endpoint or locator exists, and the one configuration-level alternative that was intended does not work.

| Failure domain | Intended failover | Actual outcome | Evidence |
|---|---|---|---|
| Browser selection | A `switch` on the `browser` key offering `chrome` or `firefox` | The `firefox` branch calls `WebDriverManager.chromedriver().setup()` before constructing a `FirefoxDriver`, and there is no `default` branch, so selecting Firefox provisions the wrong binary and an unknown value yields a `null` driver | `Driver.java:29-44` |
| Browser crash mid-scenario | None | The next command in the step throws; the remaining steps of that scenario are skipped; the next scenario gets a new browser | `Hooks.java:17`, §4.8.1 |
| Driver binary unavailable | None | `WebDriverException` inside the first `getDriver()`; every scenario that needs a browser fails the same way | `Driver.java:31` |
| ERP unavailable or slow | None | One `TimeoutException` per waiting step, no backoff, no short-circuit, for every remaining scenario | §4.8.1 |
| Host or agent loss | None | The pipeline has no retry, no `post` block and no timeout, so the build simply stops holding the agent | `Jenkins:1-17`, §4.9.4 |
| Locator drift in the ERP | None | One strategy per element, so a changed DOM fails the step outright | §5.2.4 |
| Missing configuration | None | Every key resolves to `null`; the failure surfaces as a `NullPointerException` at the `switch` rather than as a clear message | `ConfigurationReader.java:21-24`, `Driver.java:27-29` |

**Degradation policy: deliberate and uniform — the system prefers a complete, honest report over a failing signal.** The policy is expressed in exactly two places, and together they mean that no scenario outcome can ever change a build's result:

| Trigger | Configured degradation | Consequence | Evidence |
|---|---|---|---|
| A step fails | Remaining steps of that scenario are marked `skipped`; the scenario is reported failed | Partial evidence, captured with a screenshot, rather than an aborted run | `Hooks.java:11-18`, §4.8.4 |
| Any scenario fails | Surefire records the failure and continues; the build succeeds | A red suite produces a green build | `pom.xml:25` |
| Failures published to Jenkins | Every threshold is `-1` (`failedFeaturesNumber`, `failedScenariosNumber`, `failedStepsNumber`, `pendingStepsNumber`, `skippedStepsNumber`, `undefinedStepsNumber`) | The publish step never fails the build either | `Jenkins:14-16` |
| No test class matches the Surefire include | Nothing is launched | A build that executes zero scenarios still succeeds | `pom.xml:26-28`, §5.2.7 |
| Configuration file absent | The loader prints one line and returns `null` for every key | The suite degrades silently into `NullPointerException`s rather than failing fast | `ConfigurationReader.java:21-24` |

This is a coherent choice for a suite in stabilisation, and it should be read as the system's actual degradation policy rather than as an oversight: partial results are always published, no run is ever abandoned early, and the judgement about whether the ERP regressed is left to the people reading the reports. The cost is that the harness has no operational resilience at all — nothing observes a run, nothing retries it, nothing escalates its failure, and the only path from a recorded failure back into execution is a person launching `FailedTestRunner`.


### 6.1.5 References

| Path | What it established in this section |
|---|---|
| `pom.xml` | Single-module, jar-default, Java 8 build with no parent or distribution; Surefire 3.0.0-M5 policy of `parallel=methods`, `useUnlimitedThreads=true`, commented `threadCount`, `testFailureIgnore=true`, and the `**/CukesRunner*.java` include; absence of `forkCount`, `argLine` and any deployment plugin |
| `Jenkins` | The complete CI surface: three stages (clone, `mvn clean test`, Cucumber report publish), a plain `node {}` with no timeout, no archiving and every publish threshold at `-1` |
| `README.md` | Documented prerequisites (JDK 1.8+, Maven, IDE, browser driver on the class path), the intended report commands, and the stale `tags = "@LogOut"` example |
| `src/main/java/com/testinium/utilities/Driver.java` | The only `WebDriver` construction point: `InheritableThreadLocal` slot (line 17), lazy `getDriver()` (21-45), 10 s implicit wait (34, 40), `firefox` branch provisioning the Chrome driver (37), no `default` branch, `closeDriver()` quit-and-remove (50-55) |
| `src/main/java/com/testinium/utilities/ConfigurationReader.java` | One-per-JVM `Properties` load from a CWD-relative `configuration.properties` (lines 11-25) and the swallow-and-print `IOException` path that degrades every key to `null` |
| `src/main/java/com/testinium/runners/CukesRunner.java` | The four report plugin strings (9-14), the positional feature path (15), the glue package scan (16) and the `@Smoke` tag filter (18) that reduces the run to `Crm.feature` |
| `src/main/java/com/testinium/runners/FailedTestRunner.java` | The replay entry point, `features = "@target/rerun.txt"` (11), and the absence of plugins on that runner |
| `src/main/java/com/testinium/step_definitions/Hooks.java` | The single `@After` hook: failed-scenario screenshot attachment (13-15) and unconditional browser teardown (17) — the per-scenario containment boundary |
| `src/main/java/com/testinium/step_definitions/Session.java` | The shared `Background` login step (12-18) that reads `web.table.url`, `username` and `password` and is re-executed per scenario |
| `src/main/java/com/testinium/step_definitions/Contacts.java` | The only in-scenario data cleanup (61-75), illustrating that no teardown restores ERP state |
| `src/main/java/com/testinium/step_definitions/` | The glue layer's exposure of `WebDriverWait`: `Calendar.java:15` (2 s), `Crm.java:18` (2 s), `LoginSD.java:17` (3 s), `LogOutSD.java:13` (3 s), `EmployeeStage.java:14` (3 s), `Sales.java:17` (4 s), `Contacts.java:15` (20 s), `Inventory.java:13` (20 s), `Notes.java:19` (20 s) |
| `src/main/java/com/testinium/pages/` | Ten page classes with 131 `@FindBy` elements and constructors that call `PageFactory.initElements(Driver.getDriver(), this)` — for example `LoginP.java:10` — coupling page-object construction to browser construction |
| `src/main/resources/features/` | Ten feature files declaring thirty-four scenario entries, of which only `Crm.feature` carries `@Smoke` |
| `target/rerun.txt` | The single replay entry `file:src/main/resources/features/Crm.feature:9:24`, showing the replay queue as it stood in the committed tree |
| `target/cucumber.json` | The recorded run of the `@Smoke` selection: one feature, four scenarios, two failed; also the evidence that the file is committed in unresolved merge-conflict state |
| `target/cucumber-reports.html` | Second committed artefact in unresolved conflict state, establishing that the tracked report copies are not usable recovery evidence |
| `target/` | Absence of `test-classes/` and `surefire-reports/`, and the presence of `classes/` and `cucumber/` — the evidence that the Surefire include matches no loadable test class |


## 6.2 Database Design

### 6.2.1 Applicability Determination

#### 6.2.1.1 The Determination

**Database Design is not applicable to this system.**

The repository `org.example:testinium-qa:1.0-SNAPSHOT` (`pom.xml:7-9`) is a Cucumber/Selenium acceptance-test harness. It owns no datastore: it opens no connection, defines no schema, executes no statement, and holds no record between runs. Everything it knows at run time comes from three places — a Gherkin text file on the classpath, a `configuration.properties` file in the working directory, and the live ERP web page rendered in a browser it controls. Everything it leaves behind is a file under `target/` (§6.2.3.1).

Four facts settle the determination:

1. **No persistence technology is on the classpath.** The POM declares eight dependencies (`pom.xml:34-81`): `selenium-java` 3.141.59, `webdrivermanager` 5.1.0, `javafaker` 1.0.2, `cucumber-java` 7.2.3, `cucumber-junit` 7.2.3, `me.jvt.cucumber:reporting-plugin` 7.2.0, `junit` 4.13.2 and a second `cucumber-junit` 7.3.4. Not one is a JDBC driver, an ORM, a connection pool or a migration tool, and the only build plugin is `maven-surefire-plugin` 3.0.0-M5 (`pom.xml:17-30`).
2. **No persistence code or data exists.** A case-insensitive text sweep of all 87 tracked files — including the committed `target/` output — for `jdbc`, `java.sql`, `javax.sql`, `hibernate`, `javax.persistence`, `jakarta.persistence`, `@Entity`, `@Table`, `@Column`, `flyway`, `liquibase`, `hikari`, `DataSource`, `getConnection`, `create table`, `create index`, `insert into`, `foreign key`, `primary key` and `alter table` returns **zero matches**. No `.sql`, `.db`, `.sqlite`, `.csv` or `.xlsx` file is tracked or present in the working tree.
3. **The only file input in the harness is the configuration file.** The single `FileInputStream` in `src/main/java` is at `ConfigurationReader.java:14`, opening `configuration.properties`; the single file output is indirect, through the four Cucumber plugins named in `CukesRunner.java:9-14`.
4. **The system of record belongs to the application under test, not to this repository.** The harness mutates ERP records only by typing into rendered form fields and clicking buttons. It never sees a table, a row, a key or a transaction; it sees a DOM (§6.2.1.3).

#### 6.2.1.2 Evidence for Each Requested Concern

Each area the section prompt names is mapped below to what the repository actually contains, and to the sub-section that documents the genuine equivalent.

| Requested concern | Finding for this repository | Documented in |
|---|---|---|
| Entity relationships and data models | No schema. A conceptual model of the ERP entities the suite exercises, inferred from Gherkin and locators, is the only entity view that exists | §6.2.2 |
| Indexing, partitioning, replication, backup | Absent at every layer. The nearest real property is that report artefacts have no replica and no backup | §6.2.5.4, §6.1.4.2 |
| Migration procedures, versioning, archival | No migration, no schema version, no archival. Git history of `.feature` text is the only data versioning | §6.2.3.5 |
| Storage and retrieval mechanisms | Four Cucumber plugin outputs plus an in-report screenshot attachment; `configuration.properties` as the only input store | §6.2.3.1, §6.2.3.3 |
| Caching policies | `Properties` read once per JVM; `WebDriverManager` binary cached on the host; session state cached only for the life of a scenario | §6.2.3.6 |
| Retention, privacy, audit, access control | No retention rule, no privacy control, no audit log, no access control. Credentials and personal names are committed in plaintext | §6.2.4 |
| Query optimization, pooling, read/write splitting, batching | Absent — no query is ever issued. What remains are artefact-write cost and the UI-speed cost of creating test data | §6.2.5.1 |

#### 6.2.1.3 The Two Persistence Boundaries

Two persistence boundaries matter to a reader of this section, and they behave very differently.

**Boundary A — the ERP database under test.** The harness crosses it only through the browser. A step definition types into a form (`Inventory.java:49` sends `IBM` to the product name field), clicks save, and the ERP writes the record in its own database. The suite's next step then reads the same value back through the rendered page (`Crm.java:58-68` reads the pipeline title and compares it to `test`). This boundary is one-directional in the harness's code: it has no query surface at all, so every data assertion in the suite is really a DOM assertion about a value the ERP chose to render.

**Boundary B — the local file system.** This boundary the harness does own, and it is entirely write-only during a run: `configuration.properties` is read once at JVM start (`ConfigurationReader.java:11-25`), and four plugins flush `target/cucumber-reports.html`, `target/cucumber.json`, `target/rerun.txt` and the PrettyReports site at the end of the run (`CukesRunner.java:9-14`). `target/rerun.txt` is the one case of a write feeding a later read, because `FailedTestRunner` uses it as its feature source (`FailedTestRunner.java:11`).

**Figure 6.2-1 — Data flow across the two persistence boundaries.** The harness writes to the ERP only through the DOM and writes locally only as report artefacts; no arrow carries a record, a row or a query.

```mermaid
flowchart LR
    subgraph Inputs["Inputs read at run time"]
        FEA["Gherkin feature files<br/>10 files, src/main/resources/features"]
        CFG["configuration.properties<br/>CWD-relative, untracked"]
    end
    subgraph Harness["Single JVM - no datastore"]
        GLUE["Glue layer<br/>literal data + Examples arguments"]
        PAGE["Page objects<br/>21 hard-coded field and record ids"]
        DRV["Driver seam<br/>InheritableThreadLocal WebDriver"]
    end
    subgraph BoundaryA["Boundary A - external, write via DOM only"]
        UI["ERP web forms and kanban views"]
        DB[("ERP system of record<br/>never addressed by the harness")]
    end
    subgraph BoundaryB["Boundary B - local, write-only during a run"]
        REP["target/cucumber-reports.html<br/>target/cucumber.json"]
        RERUN["target/rerun.txt"]
        PRETTY["target/cucumber/ PrettyReports site"]
        SHOT["Failure PNG embedded in report"]
    end
    FEA -->|"step text and Examples rows"| GLUE
    CFG -->|"six keys, once per JVM"| GLUE
    GLUE -->|"sendKeys, click"| PAGE
    PAGE -->|"WebDriver commands"| DRV
    DRV -->|"HTTPS page interaction"| UI
    UI -->|"server-side write"| DB
    DB -->|"rendered values read back as DOM text"| UI
    GLUE -->|"plugin flush at end of run"| REP
    GLUE --> RERUN
    GLUE --> PRETTY
    SHOT --> REP
    RERUN -->|"replay feature source"| GLUE
```

The consequences of this arrangement run through the rest of the section. Because the harness cannot create data faster than the UI accepts it, data setup is the dominant runtime cost (§6.2.5.2). Because it cannot query the ERP, it verifies data only where a page happens to render it — and two of its data checks do not assert at all (`Sales.java:66-78`, `Sales.java:87-96`). And because it cannot delete what it creates, except in the one contact-deletion scenario (`Contacts.java:61-66`), the ERP state it depends on drifts with every run (§6.2.2.3).


### 6.2.2 Conceptual Data Model of the Exercised ERP Entities

#### 6.2.2.1 Entity Inventory and Attributes

No schema definition exists, but the suite does assert against, and write to, a fixed set of ERP records. The table below reconstructs those entities from the two places the harness states them: the Gherkin step text and the literal data its step definitions submit.

| Entity | Attributes the suite writes or reads | Evidence |
|---|---|---|
| Account (login identity) | Username, password, role group (`SalesManager` or `PosManager`) | `Login.feature:21-54`, `Logout.feature:22-33`, `Session.java:14-16` |
| Contact | Name, street, phone, email; deletion via the Action menu | `Contact.feature:16-17`, `Contacts.java:33-44`, `Contacts.java:61-66` |
| Sales customer | Name, address, state name, state code | `Sales.java:44-49` |
| Inventory product | Product name; the feature's user story also names product type, cost and sale price, barcode and picture | `Inventory.java:49`, `Inventory.feature:5-7` |
| Employee | Name (create, then re-edit), department stage | `EmployeeFc.feature:22-33`, `EmployeeStage.java:72,102` |
| CRM opportunity (pipeline) | Title, expected revenue, probability, customer link, kanban stage | `Crm.feature:23-24`, `Crm.java:36-40`, `Crm.java:70-80`, `CrmP.java:37-70` |
| Note | Tag name, description, stage column (`New`, `Today`) | `Notes.java:35,41,64`, `NotesP.java:38,41` |
| Calendar event (meeting) | Summary text, clicked date/time slot, edited body text | `Calendar.feature:30-31`, `Calendar.java:171,192` |

Attribute values are literal, not generated: `IBM` for the product (`Inventory.java:49`), `Lucas` with address `1 boulevard auguste rodin 75000`, state `Albania` and state code `78` for the customer (`Sales.java:44-49`), `New Tag` with description `This note is an example for the Testinium App` for the note (`Notes.java:35,41`), `test` with revenue `8` for the pipeline (`Crm.java:36-40`), `&Dustin` / `Haussman` / `+99999999999` / `abcd@info.com` for the contact (`Contact.feature:16-17`), and `Cristiano Ronaldo`, `Lionel Messi` and `Sterling` for the employee (`EmployeeFc.feature:22-33`, `EmployeeStage.java:102`). `javafaker` 1.0.2 is declared at `pom.xml:47-52` but referenced nowhere in `src` — the capability to generate synthetic attributes was provisioned and never used, so every fixture is hand-written text.

#### 6.2.2.2 Entity Relationship Diagram

**Figure 6.2-2 — Conceptual entity model of the ERP records the suite exercises.** Relationships are the ones the step definitions demonstrably traverse; attribute types are inferred from the values submitted, not from any schema. Nothing in this diagram is defined or owned by the repository.

```mermaid
erDiagram
    ACCOUNT ||--o{ CONTACT : "creates and deletes"
    ACCOUNT ||--o{ SALES_CUSTOMER : "creates"
    ACCOUNT ||--o{ OPPORTUNITY : "creates and edits"
    ACCOUNT ||--o{ PRODUCT : "creates"
    ACCOUNT ||--o{ EMPLOYEE : "creates and edits"
    ACCOUNT ||--o{ NOTE : "creates and moves"
    ACCOUNT ||--o{ CALENDAR_EVENT : "creates and edits"
    SALES_CUSTOMER ||--o{ OPPORTUNITY : "is linked to"
    STAGE_COLUMN ||--o{ OPPORTUNITY : "holds by kanban order"
    STAGE_COLUMN ||--o{ NOTE : "holds by record id"
    DEPARTMENT ||--o{ EMPLOYEE : "groups"

    ACCOUNT {
        string username
        string password
        string roleGroup
    }
    CONTACT {
        string name
        string street
        string phone
        string email
    }
    SALES_CUSTOMER {
        string name
        string address
        string stateName
        string stateCode
    }
    OPPORTUNITY {
        string title
        int expectedRevenue
        int probability
    }
    PRODUCT {
        string productName
    }
    EMPLOYEE {
        string name
    }
    DEPARTMENT {
        string departmentName
    }
    NOTE {
        string tagName
        string description
    }
    CALENDAR_EVENT {
        string summary
        datetime slot
    }
    STAGE_COLUMN {
        string name
        int recordId
    }
```

Three properties of this model shape everything the harness does. First, every relationship is many-to-one from the record back to the account that created it, and the suite never varies that account within a scenario — the shared login step authenticates once per scenario (`Session.java:12-18`). Second, the opportunity-to-customer link is the only association the suite establishes explicitly, by clicking a customer picker before saving (`Crm.java:37-38`). Third, every other relationship is inferred by the harness from rendering position rather than from data: the note's stage, the opportunity's stage and the employee's department are all identified by kanban column or record id, not by a foreign key the harness can read.

#### 6.2.2.3 The Implicit Seed-State Contract

The closest thing this repository has to a schema contract is an undocumented, mutable assumption about the state of the ERP database. Twenty-one long-lived database identifiers are hard-coded into the page objects, and a set of aggregates is hard-coded into the assertions.

| Kind of identifier | Values hard-coded | Evidence |
|---|---|---|
| ORM field ids | `o_field_input_46`, `_59`, `_125`, `_127`, `_470`, `_474`, `_477`, `_479`, `_516`, `_517`, `_518`, `_678` | `CalendarP.java:61,67`; `CrmP.java:52,55`; `SalesP.java:26,29,32,38,41,44`; `InventoryP.java:29`; `EmployeeP.java:56` |
| Kanban record ids | `data-id='1'` (×4), `'2'` (×2), `'1193'`, `'1194'` | `CrmP.java:37,40,43,64,67,70`; `NotesP.java:38,41` |
| Menu and action ids | `menu_id=272`, `menu_id=274`, `menu_id=447` | `CrmP.java:61,73`; `SalesP.java:20,71` |

The assertions encode the same assumption numerically. `Crm.java:46-56` parses whatever integer the page shows as the pipeline total, adds the `8` it just typed, and asserts the sum equals `89` — which is only true if the pre-existing pipeline total renders as `81`. `Crm.java:58-68` asserts the pipeline title equals `test`, `Contacts.java:72-77` asserts the Action-menu item reads `Deleted`, `Notes.java:53` asserts the confirmation reads `Note created`, and `InventoryP`'s list locator targets a product titled `EY`. Every one of these holds only against a specific ERP database snapshot.

No fixture, seed script, snapshot dump or documented precondition exists in the repository to create that snapshot: there is no `.sql` file, no setup module, no `@Before` hook (`Hooks.java` defines only the single `@After` teardown at lines 11-18), and no cleanup that restores state other than the contact-deletion scenario (`Contacts.java:61-66`). The seed-state contract is therefore satisfied only by an ERP tenant that someone else maintains, and the suite degrades in ways that look like product regressions when that tenant drifts — the recorded failure `expected:<8> but was:<89>` at `Crm.java:54` in `target/cucumber.json` is exactly this class of failure.

#### 6.2.2.4 Constraints and Integrity Rules Observed at the UI Boundary

The only constraints the harness can observe are the ones the ERP enforces in the browser, and they are all of the `required-field` kind. The table records each one and whether the suite actually verifies it.

| Constraint | How the ERP expresses it | Does the suite assert it |
|---|---|---|
| Product name is mandatory | Notification `The following fields are invalid:` after saving a blank name (`Inventory.feature:26-31`) | No — `Inventory.java` calls `isDisplayed()` without an `Assert` |
| Customer name is mandatory | Same notification on the Sales customer form (`Sales.feature:19-23`) | No — `Sales.java:87-96` computes both strings and only prints them |
| Login username is mandatory | Browser-native message `Veuillez renseigner ce champ.` read from the field's `validationMessage` | Yes — `LoginSD.java:57`, `Login.feature:89` |
| Password is masked | `type` attribute equals `password` | Yes — `LoginSD.java:62` |
| Credentials must match an existing account | `.alert` element displayed on the login page | Yes — `LoginSD.java:51` |
| An opportunity must reference a customer | Customer picker must be completed before the pipeline saves | Implicitly — the step always clicks it (`Crm.java:37-38`) |

No unique, foreign-key, check or cardinality constraint is exercised anywhere, and no transactional boundary is observable: the harness cannot tell a committed record from a rendered one. §4.6 covers the validation checkpoints in workflow terms and §4.7 covers the write ordering and transaction visibility the suite actually depends on.


### 6.2.3 File-Based Persistence and Data Management

#### 6.2.3.1 The Artefact Store

The harness's own persistent surface is `target/`. Four Cucumber plugins declared in one annotation (`CukesRunner.java:9-14`) produce every file in it, and every file is rewritten on the next run.

| Path | Producer | Format and lifetime |
|---|---|---|
| `target/cucumber-reports.html` | `html:` plugin | Self-contained HTML with an embedded JSON message array and webpack bundle; 1,440,365 bytes as committed; overwritten each run |
| `target/cucumber.json` | `json:` plugin | One JSON array of features, elements, steps and statuses; 12,042 bytes as committed; overwritten each run |
| `target/rerun.txt` | `rerun:` plugin | Plain text, one failing location per line; currently `file:src/main/resources/features/Crm.feature:9:24`; overwritten each run |
| `target/cucumber/cucumber-html-reports/` | `me.jvt.cucumber.report.PrettyReports:target/cucumber` | Static site of 8 HTML pages (overview-features, overview-failures, overview-steps, overview-tags, 2 feature reports, 2 tag reports) plus `css/`, `fonts/`, `images/`, `js/`; regenerated each run |

Two lesser stores sit beside them. `target/classes/features/` holds Maven's resource-processed copy of all ten `.feature` files — the classpath materialisation of the input, produced by the build rather than by a test run. And failure screenshots are **not** written as files at all: `Hooks.java:14-15` captures a PNG into memory and hands it to `scenario.attach(...)`, so the image becomes a payload inside the JSON message stream and therefore inside `cucumber-reports.html` and the PrettyReports pages.

Data retrieval is equally narrow. A human reads the HTML reports; the Jenkins Cucumber Reports step reads `**/*.json` from the workspace (`Jenkins:14-16`); and `FailedTestRunner` reads `target/rerun.txt` as its feature source (`FailedTestRunner.java:11`). No other consumer exists, and no artefact is imported back into the harness as data.

#### 6.2.3.2 Test Data Sources and Substitution

Test data reaches the browser through exactly one mechanism: Gherkin text matched to a step method, with `Scenario Outline` `Examples` cells substituted into `{string}` parameters. Examples of the substitution in use are `Contact.feature:16-17` (`&Dustin` / `Haussman` / `+99999999999` / `abcd@info.com`), `Crm.feature:23-24` (`Test2` / `30` / `2`), `EmployeeFc.feature:22-23` and `:32-33` (`Cristiano Ronaldo`, `Lionel Messi`), `Calendar.feature:30-31` (`Test test`), `Sales.feature:31-32` (`Lucas`), and the 28-account login matrix at `Login.feature:21-54`.

Three properties of that mechanism matter for data management:

| Property | Observation | Consequence |
|---|---|---|
| Data is compile-time constant | All fixtures are literals in `.feature` files or in step definitions; `javafaker` 1.0.2 is declared (`pom.xml:47-52`) but never referenced | A run cannot vary its data, so re-runs collide on the same names and accumulate duplicate records in the ERP |
| No external fixture load | No `.sql`, `.csv`, `.json` or Excel fixture is tracked or read; no JDBC or HTTP seeding exists | Prerequisite state must already be in the ERP tenant, or be created by an earlier step of the same scenario |
| Substitution is string-only | `{string}` parameters are passed straight to `sendKeys` (`Contacts.java:33-44`, `Sales.java:44-49`) | No conversion, formatting, escaping or validation happens between the `Examples` cell and the ERP field — including the deliberately malformed `&Dustin` probe at `Contact.feature:17` |

The one place data is *derived* rather than supplied is arithmetic on a rendered value: `Crm.java:48` parses the pipeline total from the page, adds `8`, and compares the sum to a literal `89`.

#### 6.2.3.3 The Configuration Store

The harness's only input store is a single properties file that the repository does not contain.

| Key | Read by | Behaviour when absent |
|---|---|---|
| `browser` | `Driver.java:27` | `null` reaches the `switch`, which has no `default` branch — the first `getDriver()` throws |
| `web.table.url` | `LoginSD.java:22`, `Session.java:14`, `EmployeeStage.java:18` | `driver.get(null)` in the shared login step |
| `url` | `EmployeeStage.java:24,60,93` | `driver.get(null)` inside employee steps |
| `username`, `password` | `Session.java:15-16` | `sendKeys(null)` in the shared login step |
| `EmplTitle` | `EmployeeStage.java:31` | `titleIs(null)` wait until timeout |

`ConfigurationReader.java:11-25` opens `configuration.properties` by bare relative name in a static initialiser, so resolution depends on the JVM working directory; it loads once per JVM and closes the stream. The `IOException` path prints `File is not found in the ConfigurationReader class` and a stack trace, then leaves the `Properties` object empty — every key then returns `null` (`ConfigurationReader.java:27-29`). No sample, template, schema or documented key list is committed, so the file's contract exists only in the six call sites listed above.

#### 6.2.3.4 Storage and Retrieval: The Data Flow

**Figure 6.2-3 — From Gherkin cell to assertion to report.** The left branch carries test input into the ERP; the right branch carries outcomes into files. The two branches meet only in the assertion inside the glue class.

```mermaid
flowchart TD
    EX["Examples table row<br/>Contact, Crm, Employee, Calendar, Sales, Login"]
    STEP["Step text with {string} parameters"]
    GLUE["Glue method parameter<br/>String name, street, phone, email"]
    SEND["sendKeys into ERP form field"]
    ERPWRITE["ERP writes the record<br/>outside the harness boundary"]
    RENDER["ERP renders the record in a list, kanban or detail view"]
    READ["DOM text read through a page-object locator"]
    ASSERT{"Assert compared?"}
    FAIL["Scenario marked failed<br/>later steps skipped"]
    EVID["Evidence: status, stack trace, failure location"]
    SHOT["After hook attaches PNG<br/>embedded in the message stream"]
    JSON["target/cucumber.json"]
    HTML["target/cucumber-reports.html"]
    PRETTY["PrettyReports site under target/cucumber"]
    RERUN["target/rerun.txt replay queue"]
    EX --> STEP --> GLUE --> SEND --> ERPWRITE --> RENDER --> READ --> ASSERT
    ASSERT -->|"yes, Crm, Contacts, Notes, Login, Calendar, Employee"| EVID
    ASSERT -->|"no, Sales and Inventory blank-field checks"| EVID
    EVID --> SHOT --> JSON
    EVID --> HTML
    EVID --> PRETTY
    EVID --> RERUN
    RERUN -->|"FailedTestRunner reads it as feature source"| STEP
```

The asymmetry in the diagram is the whole story of data verification in this suite: input always reaches the ERP, but output only sometimes becomes an assertion. `Crm.java:58-68`, `Contacts.java:72-77`, `Notes.java:53` and the login and calendar checks compare a rendered string with a constant, whereas `Sales.java:66-78` and `Sales.java:87-96` read the value, print it, and assert nothing — so the blank-customer-name constraint and the customer-search constraint are exercised but never verified.

#### 6.2.3.5 Versioning, Migration and Archival

| Requested procedure | Status in this repository |
|---|---|
| Schema migration | Not applicable and absent. No migration tool, no DDL, no version table, no changelog |
| Data versioning | Git only. Fixture values live in versioned `.feature` text; each file's history is its only record. The project carries 3 commits, all titled "Add files via upload" |
| Run-record versioning | None. Report files carry a run timestamp inside their JSON (`testRunStarted` epoch in `target/cucumber.json`) but no run id, no build number and no content hash |
| Archival | None. Every artefact is rewritten in place each run, and the Jenkins pipeline has no `archiveArtifacts`, no `post` block and no workspace cleanup (`Jenkins:1-17`) |

What stands in for an archive is the accident of two report files being committed to Git — and both are in unresolved merge-conflict state (`target/cucumber.json` and `target/cucumber-reports.html` each contain `<<<<<<< HEAD`, `=======` and `>>>>>>> feature/Contact` markers). The tracked copies therefore preserve two competing runs rather than one usable record, and the committed HTML throws a `SyntaxError` when opened.

#### 6.2.3.6 Caching Policies

The harness caches four things and invalidates three of them aggressively.

| Cached item | Scope and invalidation | Evidence |
|---|---|---|
| `Properties` snapshot | One per JVM, loaded at class initialisation, never reloaded — a changed or rotated value requires a process restart | `ConfigurationReader.java:9-25` |
| Browser driver binary | Cached on the host by `WebDriverManager` after the first successful download; shared by every subsequent run on that machine | `Driver.java:31` |
| Browser session | Reused for every step of one scenario, then destroyed unconditionally by the `@After` hook | `Driver.java:21-55`, `Hooks.java:17` |
| Rendered record state | Not cached. Page objects are `PageFactory` proxies, so every field read re-resolves its locator against the live DOM | `LoginP.java:10`, §5.2.4 |

There is no result cache, no memoisation of ERP reads, no HTTP cache configuration and no shared session across scenarios — which is why the ~30 s authenticated login measured in `target/cucumber.json` is paid once per scenario rather than once per run (§6.2.5.2).


### 6.2.4 Compliance Considerations

#### 6.2.4.1 Credentials and Secret Handling

Credentials are the harness's most exposed data class, and they are stored three ways, none of them protected.

| Location | Exposure | Evidence |
|---|---|---|
| Gherkin `Examples` tables | 28 valid account rows in the login feature and 6 per logout outline, each carrying a plaintext password (`salesmanager`, `posmanager`) | `Login.feature:21-54`, `Logout.feature:22-33` |
| Java source | A working account hard-coded in a page-object login helper, plus a second overload that accepts parameters and then ignores them | `EmployeeP.java:59-63`, `EmployeeP.java:64-68` |
| `configuration.properties` | Referenced as `username` and `password` (`Session.java:15-16`) — the only correctly externalised credentials, and the file is not in the repository at all | `Session.java:14-16`, `ConfigurationReader.java:14` |

The suite also verifies that the login form masks its password field (`LoginSD.java:62`, `Login.feature:105-118`) while storing the same passwords in clear text in the repository. No secret manager, environment-variable indirection, encryption, vault or CI-injected credential exists; the property file is read as plain text from the working directory. Because the same accounts appear in both the feature files and the page object, rotating them requires edits in at least three places.

#### 6.2.4.2 Personal Data in Fixtures and Evidence

The fixtures and the failure evidence both contain personal-looking data.

| Data class | Instances | Where it persists |
|---|---|---|
| Person names | `Cristiano Ronaldo`, `Lionel Messi`, `Sterling` (employee), `Dustin` (contact), `Lucas` (customer) | `.feature` files, step definitions, and every report a run produces |
| Contact details | `abcd@info.com`, `+99999999999`, `Haussman`, `1 boulevard auguste rodin 75000` | `Contact.feature:16-17`, `Sales.java:45` and report output |
| Account identifiers | 47 distinct `@info.com` mailbox names across Login and Logout | `.feature` files and report output |
| Screen captures | A PNG of the failing page, attached for every failed scenario | Embedded in `target/cucumber.json`, `target/cucumber-reports.html` and PrettyReports (`Hooks.java:14-15`) |

The screenshot path is the one that widens exposure beyond the fixtures: the captured frame contains whatever the ERP rendered at the moment of failure — a contact record, a customer list, an employee profile — so the evidence file inherits the ERP's data classification. Two committed copies of that evidence (`target/cucumber.json`, `target/cucumber-reports.html`) are versioned in Git in merge-conflict state, which means the captured page content is retained in repository history with no expiry.

#### 6.2.4.3 Retention Rules and Disposal

No retention rule, disposal procedure or data-classification policy is stated anywhere in the repository.

| Data | Retention as observed | Disposal mechanism |
|---|---|---|
| Report artefacts under `target/` | Until the next run overwrites them; no archive, no expiry | Overwrite only |
| Report copies committed to Git | Indefinite, in repository history | None |
| ERP records created by the suite | Indefinite — no teardown restores ERP state | Only the contact-deletion scenario removes its own record (`Contacts.java:61-66`) |
| `target/rerun.txt` replay queue | Until the next run overwrites it | Overwrite only |

The practical consequence is that the ERP tenant accumulates the suite's fixtures permanently: contacts named `&Dustin`, customers named `Lucas`, employees named `Cristiano Ronaldo` and `Lionel Messi`, products named `IBM`, notes tagged `New Tag`, and one new pipeline per run. Because the assertions were written against a snapshot that predates those records (§6.2.2.3), the accumulating data is also a correctness hazard, not only a privacy one.

#### 6.2.4.4 Audit Mechanisms and Traceability

Auditability rests on three channels, and none of them is an audit log.

| Channel | What it records | Limitation |
|---|---|---|
| Cucumber report artefacts | Per-step status, duration, failure type, stack trace, feature and line location | Overwritten each run; no build number, no operator identity, no content hash |
| `target/rerun.txt` | The failing scenario locations from the last run | Single line as committed; overwritten each run |
| `@UPGN-` Gherkin tags | 12 issue keys (`UPGN-286` to `UPGN-292`, `UPGN-340` to `UPGN-344`) | Tags only — no Jira client, no API dependency in `pom.xml`, no status write-back |

Nothing records who ran the suite, against which ERP tenant, with which configuration, or what data existed beforehand. There is no database-side audit trail the harness could read even if it wanted one, because it has no query surface at all. §4.8 documents what evidence survives a failure.

#### 6.2.4.5 Access Controls

The harness implements no access control of its own, and the controls it relies on are all external.

| Control point | Implementation |
|---|---|
| ERP authorisation | Wholly delegated to the tenant: the suite logs in as an existing account and inherits that account's rights. The `@SalesManager` and `@PosManager` tags select `Examples` rows; they grant nothing |
| File-system protection of `configuration.properties` | None in the repository — permissions are whatever the host gives the working directory |
| Protection of report artefacts | None; readable by anyone with workspace access, including the embedded failure screenshots |
| Segregation of duties | None — the same credential set is used by every scenario, every module and the CI pipeline |

The one authorisation behaviour the harness does test is session invalidation after logout: `Logout.feature:36-45` asserts that the browser Back button cannot restore the authenticated page, and `LogOutSD.java:33` asserts the resulting warning dialog is shown. That is a control check on the application under test, not a control the harness enforces.


### 6.2.5 Performance Optimization

#### 6.2.5.1 Non-Applicable Database Optimizations

Each optimization the section prompt names has no referent here, because the harness issues no query. The table records what governs the same concern instead.

| Technique | Status | What governs the concern instead |
|---|---|---|
| Query optimization | Not applicable | The ERP executes every query. The nearest analogue is locator cost: 131 `@FindBy` proxies re-resolve against the DOM on every access (§5.2.4) |
| Connection pooling | Not applicable | No connection exists. The nearest analogue is the thread-local `WebDriver` slot, which is a pool of exactly one browser per thread with no upper bound (`Driver.java:17`, `pom.xml:22-23`) |
| Read/write splitting | Not applicable | Every write and every read-back goes through one browser session against one tenant (`Session.java:14`), so there is nothing to split |
| Batch processing | Not applicable and absent | `Scenario Outline` rows execute as independent pickles, each repeating the login `Background` step; there is no bulk write path of any kind |
| Caching | In use, four narrow cases | Listed in §6.2.3.6 |

#### 6.2.5.2 I/O and Data-Setup Cost Profile

The performance that *is* measurable belongs to two places: writing report artefacts and creating data through the UI.

| Cost centre | Measured or declared value | Evidence |
|---|---|---|
| Authenticated login per scenario | 30.20 s for the first scenario in the recorded run, then 3.13 s, 2.34 s and 2.46 s for later ones in the same feature | `target/cucumber.json` |
| Individual UI steps | 2.6 s to 3.3 s per step, with the fastest recorded step 0.067 s and the slowest failure 15.99 s | `target/cucumber.json` |
| Unconditional delays | 17 `Thread.sleep` calls totalling about 53 s, plus four `Actions.pause` calls totalling about 8 s | §4.9.1 |
| HTML report write | `target/cucumber-reports.html` at 1,440,365 bytes, of which one line is 1,381,454 characters | `target/cucumber-reports.html` |
| JSON report write | `target/cucumber.json` at 12,042 bytes for one feature and four scenarios | `target/cucumber.json` |
| PrettyReports generation | 8 HTML pages plus `css/`, `fonts/`, `images/` and `js/` regenerated from the JSON at the end of every run | `target/cucumber/` |

Two conclusions follow. First, data setup is not an I/O cost but a rendering cost: the suite pays UI round trips for every record it needs, and pays an authenticated login for every scenario because the `@After` hook guarantees the session is destroyed (`Hooks.java:17`). Second, report writing is the only bulk I/O the harness performs, it happens once at the end of a run, and it is proportionate to the number of steps and screenshots rather than to any data volume.

The parallel setting interacts with that final write. `useUnlimitedThreads=true` with `parallel=methods` (`pom.xml:22-23`) lets several scenarios run at once, but all four plugins write to the same four fixed paths (`CukesRunner.java:9-14`), so concurrent writers contend for one file set and the last flush wins. Nothing partitions reports per thread or per feature.

#### 6.2.5.3 Data-Volume Growth Effects

Because the suite creates records and never removes them, the ERP's data volume is the one quantity that changes monotonically across runs, and it degrades the suite in three ways.

| Growth effect | Mechanism | Observable symptom |
|---|---|---|
| Record accumulation | Every run creates a contact, customer, product, employee, note, event and pipeline; only the contact-deletion scenario removes anything (`Contacts.java:61-66`) | Duplicate fixtures with identical names across runs |
| Ordering drift | Kanban and list locators address records by position or by record id (`data-id='1'`, `'2'`, `'1193'`, `'1194'`), not by content | A positional locator such as `(//td[@class='fc-widget-content'])[29]` resolves to a different record after enough records exist (§5.2.4) |
| Aggregate drift | `Crm.java:48-54` adds `8` to whatever total the page renders and requires `89` | The recorded `AssertionError: expected:<8> but was:<89>` at `Crm.java:54` in `target/cucumber.json` |

There is no pruning, no fixture reset, no per-run data namespace and no partitioning of the tenant by run, so growth is unbounded and its effects are indistinguishable from product regressions.

#### 6.2.5.4 Replication and Redundancy Architecture

**Nothing in this system is replicated, and there is no backup tier.** One workspace, one copy of each artefact, and one ERP tenant.

**Figure 6.2-4 — Replication architecture as observed: a single writer and no replica.** The dashed blocks are the redundancy that does not exist; the only duplication in the repository is the two accidentally committed, conflicted report copies.

```mermaid
flowchart TB
    subgraph Writer["Single writer per run"]
        JVM["One Maven JVM<br/>default fork, unbounded threads"]
        PLUG["Four Cucumber plugins<br/>fixed output paths"]
    end
    subgraph Primary["Primary artefact store - single copy"]
        H["target/cucumber-reports.html"]
        J["target/cucumber.json"]
        R["target/rerun.txt"]
        P["target/cucumber/ PrettyReports"]
    end
    subgraph Absent["Redundancy that does not exist"]
        REPLICA["No replica workspace<br/>no secondary path"]
        BACKUP["No backup or snapshot<br/>no archiveArtifacts in Jenkins"]
        FAILOVER["No failover host<br/>no secondary ERP tenant"]
    end
    subgraph Tenant["Application under test"]
        ERP[("ERP system of record<br/>single shared tenant")]
    end
    subgraph Accidental["Only duplication present"]
        GIT["Two report files committed to Git<br/>both in unresolved conflict state"]
    end
    JVM --> PLUG
    PLUG --> H --> GIT
    PLUG --> J --> GIT
    PLUG --> R
    PLUG --> P
    PLUG -.->|"no write path"| REPLICA
    PLUG -.->|"no write path"| BACKUP
    JVM -->|"many-to-one, shared accounts"| ERP
    ERP -.->|"no replica, no standby"| FAILOVER
    GIT -.->|"not valid output: conflict markers"| H
```

The three dashed edges are the whole redundancy position. Artefacts are overwritten in place, so a lost workspace loses the run's evidence; the pipeline archives nothing (`Jenkins:1-17`); and the two copies that do survive in version control are corrupt. For the ERP data itself there is no redundancy question the harness can answer — the tenant's backup and replication are the application operator's responsibility and are invisible from this repository. Fault containment at the scenario, thread and run level is covered in §6.1.4.1, and the recovery procedure that stands in for restore-from-backup in §6.1.4.2 and §4.8.5.


### 6.2.6 References

#### 6.2.6.1 Figures Corrected After Re-Verification

Two counts stated earlier in this section were superseded by a later, exhaustive count. The corrected values are authoritative:

| Statement | Corrected value | Evidence |
|---|---|---|
| "Twenty-one" hard-coded ERP identifiers (§6.2.1.3 figure label, §6.2.2.3) | **24 occurrences of 19 distinct values**: 12 ORM field ids (`o_field_input_46` … `_678`), 4 kanban record ids (`data-id` `1`, `2`, `1193`, `1194`), 3 menu ids (`272`, `274`, `447`) | `CalendarP.java:61,67`; `CrmP.java:37,40,43,52,55,61,64,67,70,73`; `SalesP.java:20,26,29,32,38,41,44,71`; `InventoryP.java:29`; `EmployeeP.java:56`; `NotesP.java:38,41` |
| "47 distinct `@info.com` mailbox names" (§6.2.4.2) | **36 distinct `@info.com` values** across the fixture files — 35 login mailboxes plus the contact e-mail fixture `abcd@info.com` | `Login.feature:21-54`, `Logout.feature:22-33`, `Contact.feature:17` |

#### 6.2.6.2 Reference Inventory

| Path | What it established in this section |
|---|---|
| `pom.xml` | Eight dependencies, none a JDBC driver, ORM, pool or migration tool; Surefire 3.0.0-M5 as the only build plugin; `javafaker` 1.0.2 declared at 47-52 and never used; `parallel=methods` with `useUnlimitedThreads=true` at 22-23 |
| `Jenkins` | The complete CI surface — three stages, no `archiveArtifacts`, no `post` block, no timeout; the Cucumber Reports step reads `**/*.json` (14-16), the only machine consumer of an artefact |
| `src/main/java/com/testinium/runners/CukesRunner.java` | The four plugin output paths (9-14) that constitute the entire artefact store |
| `src/main/java/com/testinium/runners/FailedTestRunner.java` | `features = "@target/rerun.txt"` (11) — the only case of a written file being read back as input |
| `src/main/java/com/testinium/utilities/ConfigurationReader.java` | The only `FileInputStream` in the harness (14), once-per-JVM load (11-25), and the swallow-and-print `IOException` path that degrades every key to `null` (21-29) |
| `src/main/java/com/testinium/utilities/Driver.java` | `InheritableThreadLocal<WebDriver>` slot (17), lazy creation and binary download (21-45), quit-and-remove (50-55) — the browser-session lifetime that governs caching and data-setup cost |
| `src/main/java/com/testinium/step_definitions/Hooks.java` | The single `@After` hook: in-memory PNG capture (14) attached to the scenario (15), never written as a file; unconditional teardown (17); no `@Before` hook anywhere |
| `src/main/java/com/testinium/step_definitions/Session.java` | The shared login step (12-18) reading `web.table.url`, `username` and `password` — one authenticated account per scenario |
| `src/main/java/com/testinium/step_definitions/Contacts.java` | Contact attribute writes (33-44), the suite's only record deletion (61-66), the `Deleted` assertion (72-77), the assert-free "updated contact details" step (85-88) and the unverified print/download step (95-104) |
| `src/main/java/com/testinium/step_definitions/Crm.java` | Pipeline writes (36-40), the hard-coded aggregate assertion `89` (46-56), the title read-back (58-68) and the field edits (70-80) |
| `src/main/java/com/testinium/step_definitions/Sales.java` | Customer attribute writes (44-49) and the two read-back checks that print without asserting (66-78, 87-96) |
| `src/main/java/com/testinium/step_definitions/Notes.java` | Note tag and description literals (35, 41, 64), the `Note created` assertion (52-53) and the kanban drag between stages (76-80) |
| `src/main/java/com/testinium/step_definitions/Inventory.java` | Product name literal `IBM` (49) and the assert-free blank-field check (42-45) |
| `src/main/java/com/testinium/step_definitions/EmployeeStage.java` | Employee name write (72), hard-coded edit name `Sterling` (102), and the `url` / `EmplTitle` configuration keys (24, 31, 60, 93) |
| `src/main/java/com/testinium/step_definitions/LoginSD.java` | Credential read and title assertion (22-46), alert check (51), the `Veuillez renseigner ce champ.` assertion (57) and the password-masking check (62) |
| `src/main/java/com/testinium/step_definitions/LogOutSD.java` | Session-invalidation assertion on the browser Back button (27-33) |
| `src/main/java/com/testinium/step_definitions/Calendar.java` | Event summary write (171) and edit text `Hello My Friends` (192) |
| `src/main/java/com/testinium/pages/` | Ten page objects holding all 131 `@FindBy` locators, including the 24 hard-coded ERP identifiers cited in §6.2.2.3 |
| `src/main/resources/features/` | Ten feature files supplying every fixture value through `Examples` tables and step text; the only versioned record of test data |
| `src/main/resources/features/Contact.feature` | Contact fixture `&Dustin` / `Haussman` / `+99999999999` / `abcd@info.com` (16-17); delete, edit and print scenarios (19-41) |
| `src/main/resources/features/Crm.feature` | Pipeline fixtures `Test2` / `30` / `2` (23-24) and the four CRM scenarios (9-34) |
| `src/main/resources/features/EmployeeFc.feature` | Employee fixtures `Cristiano Ronaldo` (22-23) and `Lionel Messi` (32-33) |
| `src/main/resources/features/Calendar.feature` | Event fixture `Test test` (30-31) |
| `src/main/resources/features/Sales.feature` | Customer fixture `Lucas` (31-32) and the blank-name constraint scenario (19-23) |
| `src/main/resources/features/Inventory.feature` | Product user story naming type, price, barcode and picture (5-7) and the blank-name constraint scenario (26-31) |
| `src/main/resources/features/Login.feature` | The 28-row valid-account matrix (21-54), the invalid-credential matrix (65-81) and the French required-field message (89, 105-118) |
| `src/main/resources/features/Logout.feature` | Six account rows per outline (22-33) and the session-invalidation scenario (36-45) |
| `target/cucumber-reports.html` | The largest artefact the harness writes (1,440,365 bytes, one line of 1,381,454 characters) and the fact that it is committed with unresolved merge-conflict markers |
| `target/cucumber.json` | The recorded run — login duration 30.20 s, step durations 2.6-3.3 s, `AssertionError: expected:<8> but was:<89>` at `Crm.java:54`, driver `chrome=105.0.5195.102` — and its second set of conflict markers |
| `target/rerun.txt` | The replay queue as committed: `file:src/main/resources/features/Crm.feature:9:24` |
| `target/cucumber/` | The PrettyReports site — 8 HTML overview and detail pages plus `css/`, `fonts/`, `images/`, `js/` — regenerated in full on every run |
| `target/classes/features/` | Maven's resource-processed copy of all ten `.feature` files: the classpath materialisation of the harness's only input store |

No web source was consulted for this section. The one external fact used — that the application under test presents itself as `Odoo`, and therefore owns a database this repository never addresses — is taken from the page titles asserted in the harness itself (`LoginSD.java:46`, `EmployeeStage.java:32,52,88`) and from the ERP menu and field identifiers in the page objects, not from vendor documentation.


## 6.3 Integration Architecture

### 6.3.1 API Design

The harness does not require integration with an external *service API* — it requires integration with three external systems (the ERP web application, the browser-driver binary distribution and the CI runner) — so the "not applicable" clause of this section is not invoked. What is genuinely absent is an **API of its own**: the suite publishes no endpoint, hosts no server, and calls no application API, SDK or RPC stub. A case-insensitive sweep of `src/`, `pom.xml`, `Jenkins` and `README.md` for HTTP-client, REST, SOAP, GraphQL, JMS, Kafka, JDBC, OAuth and cloud-SDK markers returns zero hits, and the complete unique-import list of all 25 Java files contains only Selenium, Cucumber, JUnit, `WebDriverManager` and JDK types.

The integration surface therefore consists of exactly four interfaces, and the rest of this sub-section documents those rather than a service API:

| Interface | Direction | Carrier | Declared in |
|---|---|---|---|
| WebDriver client protocol to a local driver process | outbound | JSON over HTTP on a loopback port | `Driver.java:29-42` |
| `configuration.properties` key/value contract | inbound | `java.util.Properties` text file, CWD-relative | `ConfigurationReader.java:11-25` |
| Report artefact contract | outbound | files under `target/` (HTML, JSON, plain text) | `CukesRunner.java:9-14` |
| Gherkin step and tag vocabulary | internal, plus manual Jira traceability | `.feature` text matched to 92 step methods | `src/main/resources/features/`, `step_definitions/` |

#### 6.3.1.1 Protocol Specifications

Every interface the suite crosses is synchronous, has no schema registry, and is configured nowhere: there is not a single URL, port, host, header or content-type literal in any `.java` or `.feature` file.

| Interface | Protocol and encoding | Endpoint or location | Evidence |
|---|---|---|---|
| Harness → driver process | JSON over HTTP on a loopback TCP port chosen at runtime; Selenium 3.141.59 negotiates **W3C WebDriver** or legacy **JSON Wire** per session | Implicit — `new ChromeDriver()` / `new FirefoxDriver()` with no `usingPort`, no `RemoteWebDriver` | `Driver.java:29-42`; no port/host literal repository-wide |
| Browser → ERP application | HTML/DOM over HTTP(S), performed by the browser, not by harness code | `configuration.properties` keys `web.table.url` and `url` | `LoginSD.java:22-23`; `Session.java:14`; `EmployeeStage.java:18,24,60,93` |
| Harness → driver binary host | HTTPS download of a driver archive, cached on disk, path exported as a system property | `WebDriverManager.chromedriver().setup()` with no repository, proxy, version or checksum argument | `Driver.java:31,37`; `pom.xml:41-46` |
| Harness → report consumers | Filesystem write of four artefacts: HTML, Cucumber JSON, plain-text rerun list, PrettyReports site | `target/cucumber-reports.html`, `target/cucumber.json`, `target/rerun.txt`, `target/cucumber/` | `CukesRunner.java:9-14` |
| Build → Maven Central | HTTPS POM/JAR resolution at build time | Eight declared coordinates, no parent POM, no wrapper, no lockfile | `pom.xml:37-80` |
| Config file → harness | `java.util.Properties` line-oriented text, read once into a static field | `configuration.properties` resolved against the JVM working directory | `ConfigurationReader.java:14-18` |

Two protocol properties are worth stating plainly, because they define the failure envelope. First, the client-to-driver hop is **local and unauthenticated**: for a locally spawned driver the base URL is loopback, ChromeDriver accepts local connections only by default, and the suite never configures a driver port or a remote server, so no Selenium Grid or cloud device farm can be reached without code change. Second, the harness's own protocol is **request/response with no server push**: it issues a WebDriver command and blocks until the driver answers or the wait expires, so latency is bounded only by the waits inventoried in §6.3.1.4.

```mermaid
flowchart TB
    subgraph InboundIf["Inbound interfaces"]
        TRG["Run trigger:<br/>Surefire, IDE, Jenkins mvn clean test"]
        PRP[("configuration.properties<br/>6 keys, CWD-relative, untracked")]
    end
    subgraph HarnessProc["Harness process - one JVM"]
        RUN["CukesRunner / FailedTestRunner"]
        ENG["Cucumber-JVM 7.x engine"]
        GLUE["Glue layer: 92 step methods"]
        PAGES["Page objects: 131 locators"]
        DRV["utilities.Driver<br/>InheritableThreadLocal WebDriver"]
        CR["utilities.ConfigurationReader"]
        PLG["Cucumber plugins: html, json, rerun, PrettyReports"]
    end
    subgraph OutboundIf["Outbound interfaces"]
        WDM["WebDriverManager 5.1.0<br/>HTTPS binary resolution"]
        DRVSRV["Driver process<br/>JSON over HTTP, loopback"]
        BRW["Browser process"]
        ERP["ERP web application<br/>HTML over HTTP or HTTPS"]
        ART[("target/ artefacts<br/>HTML, JSON, rerun.txt")]
    end
    TRG --> RUN
    PRP --> CR
    RUN --> ENG
    ENG --> GLUE
    GLUE --> PAGES
    GLUE --> DRV
    PAGES --> DRV
    DRV --> CR
    DRV --> WDM
    DRV --> DRVSRV
    DRVSRV --> BRW
    BRW --> ERP
    ENG --> PLG
    PLG --> ART
```

#### 6.3.1.2 Authentication Methods

The harness performs **no machine authentication**. There is no API key, bearer token, OAuth or OIDC flow, HMAC signature, client certificate or service-account credential anywhere in the code or the POM, and the local driver accepts its loopback clients without credentials. Authentication exists only as *application behaviour under test*: the browser posts the ERP's own login form, and the harness asserts what the ERP renders in response.

| Credential path | Where it is stored | Consumed by | Evidence |
|---|---|---|---|
| Persona logins written in Gherkin | Plaintext `Examples` tables — 58 pipe rows in `Login.feature`, 16 in `Logout.feature` | `LoginSD` / `LogOutSD` step arguments | `Login.feature:20-56,65-83,91-101,110-118,130-142` |
| Shared background login | `username` and `password` keys of `configuration.properties` | `Session.user_login_to_test_other_features` | `Session.java:15-16` |
| Hard-coded employee account | Literal `posmanager50@info.com` / `posmanager` inside `EmployeeP.login()`, in **both** overloads — the parameters are ignored | `EmployeeStage` steps calling `employeePage.login()` | `EmployeeP.java:57-65` |

The login form contract is itself locator-based rather than message-based: `name=login`, `name=password` and `xpath //button[.='Log in']` (`LoginP.java:16-24`), with the authenticated state detected by the presence of `id=oe_main_menu_navbar` (`LoginP.java:25`). Session state is the browser's own cookie jar; the harness never reads or writes a cookie, and because `Hooks.teardownScenario` always calls `Driver.closeDriver()` (`Hooks.java:12-17`), **every scenario re-authenticates from scratch**. That cost is measurable in the committed report: the shared `User login to test other features` background step recorded 30.2 s in the CRM run and 15.8 s in the Contact run (`target/cucumber.json` step durations).

Three authentication defects follow from the same design. The credentials are readable plaintext in a public repository; the missing `configuration.properties` is swallowed by an empty `catch` that prints `File is not found in the ConfigurationReader class` and leaves every key `null` (`ConfigurationReader.java:21-24`), after which `switch (browserType)` in `Driver.getDriver()` throws `NullPointerException`; and failure screenshots are attached after the fact from an authenticated page (`Hooks.java:13-15`), so run artefacts can carry session-bearing content.

#### 6.3.1.3 Authorization Framework

No authorization framework exists in the harness: no roles, scopes, claims, policy engine, access-decision component or permission table. Authorization is entirely the ERP's own, and the harness exercises it through **persona accounts** whose only programme representation is a pair of Gherkin tags.

| Persona | Representation | What the harness verifies | Evidence |
|---|---|---|---|
| SalesManager | `@SalesManager` tag on `Examples` blocks (7 occurrences) | Dashboard title equals `Odoo`; alert visibility on bad credentials | `Login.feature`; `LoginSD.java:41-46,49-52` |
| PosManager | `@PosManager` tag on `Examples` blocks (7 occurrences) | Same checks, plus every module flow whose `Background` uses the config-supplied login | `Session.java:14-17`; `EmployeeP.java:57-65` |
| Unauthorized / empty input | Scenario without a persona tag (`@UPGN-288`) | Browser-native `validationMessage` equals `Veuillez renseigner ce champ.` | `LoginSD.java:60-65`; `Login.feature:85-101` |

The authorization assertions are content assertions: page titles (`Odoo`, `Employees - Odoo`, `Departments - Odoo`, `Meetings - Odoo`, `New - Odoo`, `Login | Best solution for startups`) read from `Driver.getDriver().getTitle()` and compared with `Assert`. Two of these checks are weaker than they look — `Inventory.user_see_the_products` computes `getTitle().equals("Products - Odoo")` and **discards the boolean** (`Inventory.java:26-29`), and `Sales.user_click_customers_button` compares a title against `"Customers - " + getTitle()`, an expression that cannot hold for any title (`Sales.java:28-34`) — so two module-level authorization expectations are never actually enforced.

The single negative authorization probe in the suite is the logout replay: after signing out, the step navigates back and asserts that the post-logout warning is displayed rather than the restored page (`LogOutSD.java:33-35`). This is the only place where the harness checks a server-side session-invalidation control rather than a rendered label. Separately, the harness imposes no privilege boundary of its own: the CI pipeline holds no credential binding step (`Jenkins:6-13`), so whoever can trigger a build can spend the ERP accounts the repository already exposes.

#### 6.3.1.4 Rate Limiting Strategy

There is no designed rate-limiting strategy: no client-side quota, token bucket, concurrency cap, `Retry-After` handling, exponential backoff or circuit breaker exists. What the suite has instead is a set of fixed waits, used as timing substitutes, and an unbounded runner fan-out.

| Mechanism | Configured value | Scope | Evidence |
|---|---|---|---|
| Implicit wait | 10 s on every element lookup | Whole session, both browsers | `Driver.java:33,39` |
| Explicit `WebDriverWait` | 2 s (Calendar, Crm), 3 s (EmployeeStage, LogOutSD, LoginSD), 4 s (Sales), 20 s (Contacts, Inventory, Notes) | One instance per glue class, one timeout for all its conditions | `Calendar.java:15`; `Crm.java:18`; `LoginSD.java:17`; `Sales.java:17`; `Contacts.java:15`; `Inventory.java:13`; `Notes.java:19` |
| Unconditional sleeps | 17 `Thread.sleep` calls, 53,000 ms total (2 × 2000, 14 × 3000, 1 × 7000) | Inside step methods, paid even when the UI is already ready | `EmployeeStage.java:48,62,68,70,95,97,100,103`; `Contacts.java:19,25,57,64,98`; `Calendar.java:99,155`; `Crm.java:117`; `Notes.java:23` |
| Gesture pauses | `Actions.clickAndHold(...).pause(2000)...release()` | Drag-and-drop in CRM pipeline and Notes board | `Crm.java:108-116`; `Notes.java:78-79` |
| Runner concurrency | `parallel=methods`, `useUnlimitedThreads=true`, no `threadCount` (commented out) | Entire Surefire run | `pom.xml:19-24` |

The consequence for the ERP is that throttling is **implicit and unbounded**: every thread that reaches `Driver.getDriver()` opens its own browser session, so a run's outbound concurrency is whatever the JVM's thread pool decides rather than a configured number. The sleeps do not protect the target; they pace individual steps while the fan-out grows. Likewise, the driver-binary download is unthrottled and unseeded — `WebDriverManager` resolves against the installed browser version and caches the result on disk with a TTL, so the first scenario executed on each thread pays the resolution cost and later ones reuse the cache (`Driver.java:31,37`).

#### 6.3.1.5 Versioning Approach

Nothing in this system is versioned at the interface level: no URI version segment, no `Accept` version header, no schema version in the properties file, no `@Deprecated` compatibility shim, and no published artefact whose consumers could pin a contract. Versioning happens incidentally, in three places.

| Contract | Pin or version | Drift exposure | Evidence |
|---|---|---|---|
| WebDriver client dialect | Selenium 3.141.59, which speaks both W3C and legacy JSON Wire, negotiated per session | A Selenium 4 upgrade silently drops the JSON Wire path; browser drivers only ever move forward | `pom.xml:37-41` |
| Browser binary under test | Unpinned — resolved from whatever browser is installed on the host | A browser auto-update can break locators and waits with no repository change | `Driver.java:31,37` |
| ERP DOM and string contract | Unpinned and unversioned; includes runtime-generated ids (`o_field_input_46`, `_59`, `_125`, `_127`, `_470`, `_474`, `_477`, `_479`, `_678`) and positional XPath | Any ERP patch can renumber ids or shift layout, breaking 96 of the 131 XPath locators | `CalendarP.java:61,67`; `CrmP.java:52,55`; `EmployeeP.java:56`; `InventoryP.java:29`; `SalesP.java:26,29,32` |
| Cucumber build stack | `cucumber-java` 7.2.3 and `cucumber-junit` declared twice — 7.2.3 with `test` scope and 7.3.4 without — so one version resolves per coordinate by Maven's duplicate handling rather than an explicit choice | Mixed 7.2/7.3 runner and engine artefacts at runtime | `pom.xml:56-60,73-77` |
| Report schema | Cucumber Messages `protocolVersion 17.1.1`, written by `cucumber-jvm 7.2.3` | The Jenkins plugin parses the JSON without consulting that version, so an engine upgrade changes the payload under a fixed consumer | `target/cucumber-reports.html:30-34` |

Because the suite lives under `src/main` and produces no deployable artefact, there is no consumer-facing version at all; the practical version boundary is the commit, and the only backward-compatibility guarantee is the stability of the Gherkin step text that binds features to glue.

#### 6.3.1.6 Documentation Standards

No API-documentation standard applies, because there is no API: the repository contains no OpenAPI/Swagger definition, WSDL, AsyncAPI document, JSON Schema, contract test, or Javadoc build step, and the code carries only a handful of explanatory comments (`Driver.java:17-20,44-46`; `ConfigurationReader.java:7-16`).

What substitutes for interface documentation is a set of behavioural and operational artefacts, each with a known accuracy gap:

| Artefact | Documentation scope | Accuracy note | Evidence |
|---|---|---|---|
| 10 Gherkin feature files | Executable specification of every business flow, persona and expected message | Authoritative — the only document that cannot drift from behaviour, because drift fails the run | `src/main/resources/features/` |
| `README.md` | Tooling, prerequisites, framework setup, sample runner, Jenkins and Jira sections | Diverges from the code: sample uses `tags = "@LogOut"` while the runner uses `@Smoke`; instructs `mvn test -Dcucumber.options="–plugin ..."` although no code or configuration file reads that property | `README.md:76-99,152-165`; `CukesRunner.java:18` |
| `@UPGN-*` tags (12 in total) | Traceability from scenario to Jira issue (`@UPGN-286`…`@UPGN-292`, `@UPGN-340`…`@UPGN-344`) | Tag-only convention: no API, client or credential exists, and a run never updates the issue | `Login.feature`; `Logout.feature`; `EmployeeFc.feature`; `README.md:163-165` |
| `pom.xml` dependency comments | Provenance links to `mvnrepository.com` for 5 of the 8 declared coordinates | Informal; `javafaker` 1.0.2 is documented but never imported anywhere in `src/` | `pom.xml:38,43,48,53,58` |
| `Jenkins` pipeline file | The operational contract with CI — clone, run, publish | Undocumented in the README, and it clones a differently named remote than the README instructs | `Jenkins:1-18`; `README.md:59` |

The consequence for anyone integrating with this suite is that the **step text and the locator strings are the interface**, and both are documented only by the files that consume them: renaming a step rebinds every scenario that uses the wording, and changing a locator silently changes the ERP-side contract without any version marker.


### 6.3.2 Message Processing

No message broker, queue manager, stream processor, scheduler or batch framework is present: the POM declares no JMS, AMQP, Kafka, RabbitMQ, SQS, Quartz or Spring Batch coordinate, and the sources contain no `ExecutorService`, `CompletableFuture`, `@Scheduled` or socket code. The suite nevertheless moves three kinds of message-like data, and each is documented below for what it is: in-process test events published to report plugins, synchronous WebDriver command/response pairs, and file-based handoffs under `target/`.

#### 6.3.2.1 Event Processing Patterns

The only event mechanism is Cucumber-JVM's in-process publication of run and step events to its registered plugins. The pattern is **publish/subscribe inside a single JVM with no persistence and no replay**: the engine emits an event as each step and scenario resolves, four plugins named in `CukesRunner.java:9-14` consume it, and nothing is retained afterwards beyond the files they write.

| Event source | Subscriber | Consumed for | Retention |
|---|---|---|---|
| Step and scenario results | `html:`, `json:`, `rerun:` and `me.jvt.cucumber.report.PrettyReports:` plugins | Report files, rerun list, multi-page site | Files under `target/`, no event log |
| Scenario outcome at teardown | `Hooks.teardownScenario` (`@After`) | Failure screenshot attachment, browser disposal | PNG attached to the scenario, discarded with the run |
| Cucumber Messages stream | The HTML plugin's embedded `window.CUCUMBER_MESSAGES` payload, `protocolVersion 17.1.1` | Browser-rendered report | Embedded in `target/cucumber-reports.html` |

Two ordering properties matter operationally. The browser is created **lazily on first use**, not by a `@Before` hook — `Hooks` declares only `@After` (`Hooks.java:11`), so the first page-object constructor reaches `Driver.getDriver()` mid-scenario and any failure before that point leaves no browser to dispose. And the teardown hook fires **before** the plugins flush, which is what makes the screenshot attachment possible (`Hooks.java:13-15`) but also means no subscriber can inspect the live driver once the hook has run.

```mermaid
sequenceDiagram
    autonumber
    participant ENG as Cucumber-JVM engine
    participant GLUE as Glue method
    participant DRV as utilities.Driver
    participant DS as Driver process
    participant BR as Browser
    participant ERP as ERP application
    participant HK as Hooks teardown
    participant PLG as Report plugins

    ENG->>GLUE: step event - invoke bound method
    GLUE->>DRV: getDriver - lazily create session
    DRV->>DS: POST /session over loopback HTTP
    DS->>BR: launch and attach
    DS-->>DRV: session id and capabilities
    GLUE->>DS: find, click, sendKeys, getTitle commands
    DS->>BR: DOM query or gesture
    BR->>ERP: HTTP request
    ERP-->>BR: HTML, banner, title
    BR-->>DS: element state, text, title
    DS-->>GLUE: JSON response
    GLUE->>GLUE: JUnit Assert comparison
    GLUE-->>ENG: step status - passed, failed or skipped
    ENG-->>PLG: step and scenario result event
    ENG->>HK: @After teardownScenario(scenario)
    HK->>DS: GET /screenshot when scenario failed
    HK->>DRV: closeDriver - DELETE /session, clear thread-local
    ENG->>PLG: test run finished - flush artefacts
```

#### 6.3.2.2 Message Queue Architecture

There is none in the brokered sense. The nearest architectural analogue is `target/rerun.txt`, which behaves as a **single-producer, single-consumer, non-durable work queue** and is the only feedback path from a run back into execution.

| Property | `target/rerun.txt` | `target/cucumber.json` |
|---|---|---|
| Producer | Cucumber `rerun:` plugin (`CukesRunner.java:11`) | Cucumber `json:` plugin (`CukesRunner.java:10`) |
| Consumer | `FailedTestRunner` via `features = "@target/rerun.txt"` | Jenkins `cucumber` step, glob `**/*.json` (`Jenkins:15-17`) |
| Payload | One line per failed scenario: `file:<path>:<line>:<line>`; committed state is `file:src/main/resources/features/Crm.feature:9:24` | Cucumber Messages JSON with per-step status, duration and `error_message` |
| Delivery semantics | Overwritten on every run, no acknowledgement, no dedup, no TTL; drained only when a human launches the replay runner, which is outside the Surefire include `**/CukesRunner*.java` | Read whole, sorted `ALPHABETICAL`; no freshness check, so a stale checked-in copy is indistinguishable from a fresh one |

Three consequences follow. The queue holds **only the most recent run's failures** — a second run overwrites the first list, so an unreplayed failure is lost. Consumption is **manual**, because `FailedTestRunner` never runs under `mvn test`. And the JSON handoff has no freshness marker at the consumer: `target/cucumber.json` and the PrettyReports tree are tracked in git and currently carry unresolved conflict markers (`<<<<<<< HEAD` … `>>>>>>> feature/Contact` at `target/cucumber.json:1-5`), so the Jenkins step's `**/*.json` glob can ingest a corrupt, committed artefact from the checkout rather than the run it just executed.

#### 6.3.2.3 Stream Processing Design

No stream-processing design exists: no windowing, aggregation, watermark, offset tracking, partitioning or exactly-once guarantee, and no streaming client in the dependency set. The only data that flows continuously is the step-result stream inside one JVM, and it is handled in a **single pass with no buffering layer**: the engine hands each resolved step to the plugins, the plugins accumulate in memory, and everything is serialised at the end of the run.

Operational output is equally unbuffered — the suite writes no structured log, no metrics and no traces. The only direct diagnostics in the code are `System.out.println` calls in `ConfigurationReader` (the missing-file notice, `ConfigurationReader.java:22`) and in assertion helpers that print the compared values before failing (`Crm.java:49-51`, `Sales.java:36-37`). Everything an operator can observe after a run is therefore the four artefacts, not a stream.

#### 6.3.2.4 Batch Processing Flows

A batch in this system is one Maven Surefire execution: a single JVM that selects scenarios by tag, executes them in parallel by method with unbounded threads, and writes the artefacts when the run ends. There is no chunking, no checkpointing, no restart-from-failure (other than the manual rerun list) and no cleanup step for the ERP records the scenarios create.

| Batch job | Trigger | Unit of work | Output and exit behaviour |
|---|---|---|---|
| CI batch | Jenkins `stage('Run tests')` → `sh`/`bat "mvn clean test"` (`Jenkins:6-13`) | Every pickle selected by `tags = "@Smoke"` — 4 CRM scenarios of 34 declared | Four artefacts; build result independent of scenario status |
| Local Maven batch | `mvn test` from the repository root | Same selection | Same artefacts in the developer workspace |
| IDE runner launch | JUnit launch of `CukesRunner` or `FailedTestRunner` | Whole tag selection, or exactly the recorded failures | Same artefacts; the only way the replay runner normally executes |
| Report-publish batch | Jenkins `stage('Generate report')` (`Jenkins:15-17`) | All `**/*.json` found in the workspace | Counts on the build page; every threshold `-1`, so never fails |

Volume is small and measurable. Ten feature files declare 34 scenarios, of which the `Login` outline alone expands through 10 `Examples` tables; the default Surefire selection reaches only `Crm.feature`, whose recorded run completed its 4 scenarios in roughly 101 seconds (`testRunStarted` 1662557845 → `testRunFinished` 1662557946, `success` `false`). A full-suite run would pay the 53 seconds of unconditional sleeps per scenario path plus 30-second-class logins, and would repeat the same fixed literals (`test`, `Lucas`, `Albania`, `Sterling`) against the ERP, so repeated batches accumulate duplicate business records rather than converging on a fixture state.

```mermaid
flowchart LR
    B1(["mvn clean test"]) --> B2["Compile src/main/java<br/>copy features to target/classes"]
    B2 --> B3["CukesRunner under JUnit 4"]
    B3 --> B4{"Tag filter<br/>@Smoke"}
    B4 -- "matches Crm.feature" --> B5["Pickles executed<br/>parallel=methods, unbounded threads"]
    B4 -- "9 other features" --> B6["Excluded before execution"]
    B5 --> B7["Per scenario: lazy browser,<br/>steps, assertions, teardown"]
    B7 --> B8[("target/cucumber.json<br/>cucumber-reports.html<br/>rerun.txt, cucumber/")]
    B8 --> B9["Jenkins cucumber step<br/>all thresholds -1"]
    B8 --> B10{"Failures recorded<br/>in rerun.txt?"}
    B10 -- "yes" --> B11["Manual FailedTestRunner replay"]
    B10 -- "no" --> B12(["Nothing to replay"])
    B9 --> B13(["Build marked success<br/>testFailureIgnore true"])
```

#### 6.3.2.5 Error Handling Strategy

The strategy is single-layer: let the exception escape the step method, let Cucumber mark the step failed, capture a screenshot at teardown, and record the status in the report files. Nothing retries, nothing classifies, nothing compensates, and nothing downstream reacts to the outcome.

| Failure class | Detected by | Recorded in | Effect on pipeline |
|---|---|---|---|
| Element absent, hidden or not interactable | `NoSuchElementException` / `TimeoutException` from implicit 10 s or explicit 2–20 s waits | `error_message` in the JSON, PNG attachment, rerun entry | Step failed; build unaffected |
| Assertion mismatch on text, title or attribute | JUnit `Assert` | `error_message` with the expected/actual pair | Step and scenario failed; build unaffected |
| ERP unreachable or wrong `url` value | `WebDriverException` / `TimeoutException` on `get(url)` | Background step failure; every scenario in the feature fails | Run effectively aborts, build still unaffected |
| Missing or incomplete `configuration.properties` | `NullPointerException` from `switch (browserType)` on a `null` key | Stack trace as step error; `Hooks` may attempt a second browser creation | Step failed; build unaffected |
| Driver binary unobtainable | `WebDriverException` from `WebDriverManager` at first `getDriver()` | Same as above | Step failed; build unaffected |
| JVM interruption mid-run | Nothing | Nothing — artefacts are only flushed at run end | No report at all |

Propagation stops at two deliberate suppression points. `maven-surefire-plugin` is configured `testFailureIgnore=true` (`pom.xml:25`), so Surefire exits successfully however many scenarios fail; and the Jenkins `cucumber` step sets `failedFeaturesNumber`, `failedScenariosNumber`, `failedStepsNumber`, `pendingStepsNumber`, `skippedStepsNumber` and `undefinedStepsNumber` all to `-1`, i.e. every failure rule disabled (`Jenkins:15-17`). A completely red run therefore yields a green build whose only quality signal is the count table on the build page.

Recovery is limited to replay. There is no `rerunFailingTestsCount`, no retry analyzer, no backoff around the ERP, no cleanup of records created before the failure, and no notification of any kind. The recorded run shows the typical residual failure: `AssertionError: expected:<8> but was:<89>` raised from `Crm.userCanSeeTheTotalPrice`, where the step adds 8 to the on-screen total and compares the sum against a hard-coded 89 (`Crm.java:48-54`), leaving `file:src/main/resources/features/Crm.feature:9:24` queued in `target/rerun.txt` for a replay that only a person can start.


### 6.3.3 External Systems

Six systems sit outside the checkout and one more is referenced only by convention. The integration style is uniform and unusual for an enterprise system: the harness never calls a provider API, so every external contract is either a **binary distribution channel**, a **CI handoff through files**, or the **rendered UI of the ERP application** treated as an interface.

| External system | Integration pattern | Coupling surface | Failure signal |
|---|---|---|---|
| ERP web application (Odoo/Upgenix "Testinium") | Outbound UI automation through a real browser; no stub, no service virtualisation, no contract test | DOM locators, page titles, notification and validation strings | `NoSuchElementException`, `TimeoutException`, assertion mismatch; screenshot attached |
| Local browser process | Outbound process control through one WebDriver session per scenario | Browser vendor and version installed on the host; no Options, headless flag or remote endpoint (`Driver.java:29-42`) | `SessionNotCreatedException` / `WebDriverException` at first step |
| Driver-binary distribution host | Pull-based provisioning at execution time, cached on the host | HTTPS reachability plus a browser version `WebDriverManager` can satisfy | `WebDriverException` inside the first `getDriver()` |
| Maven Central | Build-time dependency resolution of 8 coordinates | HTTPS, POM/JAR; no wrapper, parent POM or lockfile (`pom.xml:1-82`) | Build failure before any test runs |
| GitHub remote | Inbound clone by CI | HTTPS git; `Jenkins:3` clones `BalamiRR/Upgenix-QA.git`, `README.md:59` clones `BalamiRR/Testinium-QA.git` | Clone failure, or a checkout of the wrong repository |
| Jenkins + Cucumber Reports plugin | Inbound trigger, outbound ingestion of report files from the workspace | `**/*.json` glob and the `cucumber` step parameters (`Jenkins:15-17`) | Plugin step error; otherwise a green build regardless of results |
| Jira | **No integration** — 12 `@UPGN-*` tags and a README screenshot only | Plain-text tags in `.feature` files | None; failing scenarios never update an issue |

#### 6.3.3.1 Third-Party Integration Patterns

The dominant pattern is **black-box, presentation-layer integration**: the system under test is reached only through what a browser can see and click, so the "API" is the DOM and the "schema" is the set of locator expressions. This buys vendor-independence — nothing in the suite knows Odoo's RPC layer — at the cost of every contract being a string match.

The supporting patterns are narrower. Driver provisioning is **deferred to first use rather than declared**: `WebDriverManager.chromedriver().setup()` runs inside `Driver.getDriver()` (`Driver.java:31,37`), so the network dependency is only discovered when the first scenario starts, and the failure surfaces as a step error rather than a build error. Dependency resolution is **unlocked**: no `dependencyManagement`, no parent POM, no Maven wrapper and no checksum pinning, so two builds of the same commit can resolve different transitive trees. CI integration is **file-mediated and one-directional**: the workspace is the only channel between the harness and Jenkins, there is no archive-artefacts step, and nothing is retained once the workspace is reused. Traceability to Jira is **human, not machine**: the `@UPGN-*` tags give a reviewer a manual link, and `image/Jira-Test-Exectuion.png` records a person copying results into an issue.

| Dependency | Version | Role | Scope |
|---|---|---|---|
| `org.seleniumhq.selenium:selenium-java` | 3.141.59 | WebDriver client, page factory, waits, `Actions` | compile |
| `io.github.bonigarcia:webdrivermanager` | 5.1.0 | Driver-binary resolution and download | compile |
| `com.github.javafaker:javafaker` | 1.0.2 | Declared for generated test data — **never imported in `src/`** | compile |
| `io.cucumber:cucumber-java` | 7.2.3 | Gherkin parsing, step annotations, engine | compile |
| `io.cucumber:cucumber-junit` | 7.2.3 | JUnit 4 runner bridge | `test` |
| `me.jvt.cucumber:reporting-plugin` | 7.2.0 | `PrettyReports` site generator | compile |
| `junit:junit` | 4.13.2 | `@RunWith`, `Assert`, `@After` | compile |
| `io.cucumber:cucumber-junit` | 7.3.4 | Duplicate declaration of the same coordinate, no scope | compile |

Runtime topology implied by these patterns: a host with a graphical session and an installed Chrome or Firefox, outbound HTTPS to the ERP and to the driver distribution host, a JDK 8 toolchain, and — for unattended runs — a Jenkins agent carrying the Cucumber Reports plugin. The committed report fixes the reference host precisely: `os` `Windows 10`, `cpu` `amd64`, `runtime` `OpenJDK 64-Bit Server VM`, feature source `file:///C:/Selenium/Testinium-QA/src/main/resources/features/Crm.feature` (`target/cucumber-reports.html:30-34`).

#### 6.3.3.2 Legacy System Interfaces

The ERP behind the integration is a legacy Odoo/OpenERP web client, and the harness meets it exactly where it is oldest: a server-rendered, jQuery-era back office whose element identifiers are generated at render time.

| Legacy characteristic | Evidence in the harness | Integration consequence |
|---|---|---|
| Runtime-generated field identifiers | `id=o_field_input_46`, `_59`, `_125`, `_127`, `_470`, `_474`, `_477`, `_479`, `_678` | Ids are not part of any published contract; an ERP patch that renumbers fields breaks the locator silently |
| Positional, structure-dependent XPath | `//html/body/div[1]/div[2]/div[2]/div/div/div/div[1]`, `//html/body/div[1]/div[2]/div[1]/div[2]/div[1]/div/div[1]/button[1]` (`EmployeeP.java:50-56`) | Any added wrapper element invalidates the path; 96 of 131 locators are XPath |
| Anchor-text navigation | `partialLinkText` for `Employees`, `Badges`, `Challenges`, `Goals History`, `Departments` (`EmployeeP.java:25-37`) | Menu labels are the interface; relabelling in another language breaks navigation |
| Locale-bound validation text | Browser-native `validationMessage` asserted equal to `Veuillez renseigner ce champ.` (`LoginSD.java:60-65`) | The assertion is French-browser specific and cannot hold in an English locale |
| Brand-specific page titles | `Odoo`, `Employees - Odoo`, `Departments - Odoo`, `New - Odoo`, `Meetings - Odoo`, `Customers - Odoo`, `Products - Odoo`, `Login \| Best solution for startups` | Titles carry vendor branding and marketing copy; a rebrand becomes a test failure |
| Legacy menu and kanban markers | `oe_main_menu_navbar`, `o-kanban-button-new`, `o_form_button_save`, `o_form_button_edit`, `o_field_char o_field_widget o_input` | Class-name coupling to one specific web-client generation |

The harness carries a legacy interface of its own: Selenium 3.141.59 is the last Java line that speaks the JSON Wire protocol alongside W3C, and it negotiates the dialect per session. Because the suite never configures a remote endpoint or a driver port, it is bound to locally spawned drivers and to a visible browser — there is no headless, Grid or device-farm escape hatch (`Driver.java:29-42`). The practical legacy risk is therefore compounded: a modernisation of either side breaks the integration, and the ERP's own UI generation is the side that changes without anyone editing this repository.

#### 6.3.3.3 API Gateway Configuration

No gateway, reverse proxy, ingress, service-discovery registry or egress proxy is configured anywhere in the repository: no host, port, route, base path, TLS or CORS setting exists in the code, the POM or the pipeline, and `WebDriverManager`'s proxy and mirror controls (`wdm.proxy*`, `driverRepositoryUrl`, cache seeding) are left at their defaults.

| Gateway concern | Status in this system | Evidence |
|---|---|---|
| Endpoint resolution | One indirection only — the `web.table.url` and `url` keys of `configuration.properties`; environment switching is a file swap, not a profile or gateway route | `Session.java:14`; `EmployeeStage.java:18,24,60,93` |
| Egress control and proxy | None configured for the JVM or for driver downloads; the first `getDriver()` reaches the internet directly | `Driver.java:31,37`; full dependency/import sweep |
| TLS termination, CORS, auth injection | Not applicable — the browser terminates TLS with the ERP, and no request is signed or rewritten by the harness | `LoginSD.java:22-23` |
| CI-side ingress | The Jenkins `node {}` block is the only unattended entry point; no webhook, parameter or credential binding is configured | `Jenkins:1-18` |
| Artefact read path | A single glob, `**/*.json`, from workspace to Jenkins; no retention or archive step | `Jenkins:15-17` |

The operational consequence is that the suite has **no network abstraction layer to configure**. On a build agent without outbound HTTPS to the driver distribution host, the very first scenario fails with a driver-provisioning error, and the only remedy available without code change is an environment-level property or cache that the repository does not document.

#### 6.3.3.4 External Service Contracts

Each contract below is enforced by one side only — the harness asserts, the provider does not acknowledge — which is why every breakage signal is a red step rather than a negotiation error.

| Contract | What the harness depends on | Where expressed | Breakage signal |
|---|---|---|---|
| ERP route and authentication page | The URL serves an Odoo login page with `name=login`, `name=password`, a `Log in` button and an `oe_main_menu_navbar` dashboard marker | `LoginP.java:16-25`; `SessionP.java:14-22`; `configuration.properties` keys | Background login step fails; every scenario in the feature fails |
| ERP DOM structure | The locator set — 96 XPath, 12 `partialLinkText`, 8 `name`, 8 `id`, 7 `className` across 131 annotations | 10 page classes in `src/main/java/com/testinium/pages/` | `NoSuchElementException` mid-flow, screenshot of the point of failure |
| ERP expected content | Page titles, `Employee created` notification, `Veuillez renseigner ce champ.` validation text | 10 glue classes, 31 `@Then` methods | Assertion mismatch with expected/actual in the JSON |
| WebDriver dialect | A driver process that completes the W3C or JSON Wire handshake on a loopback port | `new ChromeDriver()` / `new FirefoxDriver()` with no configuration | `SessionNotCreatedException` at scenario start |
| Driver distribution | HTTPS access to the host `WebDriverManager` 5.1.0 uses for the detected browser version | `Driver.java:31,37` | `WebDriverException` inside the first step that needs a browser |
| Jenkins report ingestion | Cucumber JSON in `**/*.json`, parseable and fresh, with counts published regardless of thresholds | `Jenkins:15-17` | Plugin step error on malformed JSON; otherwise a green build |
| Source distribution | A cloneable git remote containing this commit | `Jenkins:3`; `README.md:59` | Clone failure; the two names disagree |
| Jira traceability | Agreement that `@UPGN-nnn` tags refer to real issues | `Login.feature`, `Logout.feature`, `EmployeeFc.feature` | None detectable at runtime |

The end-to-end integration flow, including the two human-mediated steps that have no automated counterpart, is:

```mermaid
sequenceDiagram
    autonumber
    participant DEV as Developer or Jenkins trigger
    participant GIT as GitHub remote
    participant MVN as Maven and Surefire
    participant WDMH as Driver distribution host
    participant DRV as Driver process
    participant BR as Browser
    participant ERP as ERP application
    participant WS as target/ workspace
    participant JEN as Jenkins cucumber step
    participant HUM as Reviewer and Jira

    DEV->>GIT: clone repository
    GIT-->>DEV: sources, features, tracked target/ artefacts
    DEV->>MVN: mvn clean test
    MVN->>MVN: resolve 8 coordinates from Maven Central
    MVN->>DRV: JUnit launches CukesRunner, first getDriver()
    DRV->>WDMH: HTTPS request for matching driver binary
    WDMH-->>DRV: driver archive, cached on host
    DRV->>BR: spawn browser on loopback HTTP session
    BR->>ERP: GET login page at web.table.url
    ERP-->>BR: login form with name=login and name=password
    BR->>ERP: POST credentials from Gherkin or properties
    ERP-->>BR: dashboard, session cookie, page title
    loop each module step
        BR->>ERP: clicks, form input, drag and drop
        ERP-->>BR: DOM state, notification, title
    end
    BR-->>DRV: command responses, failure screenshot bytes
    MVN->>WS: flush cucumber.json, HTML report, rerun.txt, PrettyReports
    JEN->>WS: read **/*.json from the workspace
    JEN-->>DEV: counts on the build page, build stays green
    WS-->>HUM: manual replay of rerun.txt, manual attachment of results to Jira
```


### 6.3.4 References

- `pom.xml` — the eight dependency coordinates, the duplicate `cucumber-junit` declarations, Surefire's `parallel=methods` / `useUnlimitedThreads=true` / `testFailureIgnore=true` / `**/CukesRunner*.java` include pattern, Java 8 target, absence of a parent POM or wrapper.
- `Jenkins` — the scripted pipeline: clone stage against `BalamiRR/Upgenix-QA.git`, `sh`/`bat "mvn clean test"`, and the `cucumber` step with `fileIncludePattern: '**/*.json'`, `sortingMethod: 'ALPHABETICAL'` and every threshold set to `-1`.
- `README.md` — documented tooling, prerequisites, the sample `@CucumberOptions` with `tags = "@LogOut"`, the `-Dcucumber.options` instructions, and the Jira execution section that has no code counterpart.
- `image/Jira-Test-Exectuion.png` — evidence that Jira traceability is a manual attachment step rather than an integration.
- `src/main/java/com/testinium/utilities/Driver.java` — the single WebDriver construction point: `InheritableThreadLocal` pool, `WebDriverManager.chromedriver().setup()`, `ChromeDriver`/`FirefoxDriver`, window maximisation, 10-second implicit wait, no port, Options, headless or remote configuration, `closeDriver()` teardown.
- `src/main/java/com/testinium/utilities/ConfigurationReader.java` — the `configuration.properties` contract read from the JVM working directory, loaded once in a static block, with the swallowed `IOException` that leaves every key `null`.
- `src/main/java/com/testinium/runners/CukesRunner.java` — the four report plugins, the hard-coded feature and glue paths, `dryRun = false`, and `tags = "@Smoke"`.
- `src/main/java/com/testinium/runners/FailedTestRunner.java` — the replay runner whose only configuration is `features = "@target/rerun.txt"`.
- `src/main/java/com/testinium/step_definitions/Hooks.java` — the sole lifecycle subscriber: `@After` teardown that attaches a PNG on failure and always quits the browser.
- `src/main/java/com/testinium/step_definitions/LoginSD.java` — login-form interaction, the `Odoo` title assertion, the `validationMessage` assertion, and the 3-second wait.
- `src/main/java/com/testinium/step_definitions/Session.java` — the shared background login that consumes the `username` and `password` configuration keys.
- `src/main/java/com/testinium/step_definitions/EmployeeStage.java` — `url` and `EmplTitle` consumption, `Employees - Odoo`, `Departments - Odoo` and `New - Odoo` assertions, and the seven-second sleep.
- `src/main/java/com/testinium/step_definitions/LogOutSD.java` — the logout title assertion and the single negative authorization probe that navigates back after sign-out.
- `src/main/java/com/testinium/step_definitions/Crm.java` — the drag-and-drop `Actions` chain with 2-second pauses and the recorded `expected:<8> but was:<89>` assertion failure.
- `src/main/java/com/testinium/step_definitions/Sales.java` — the unsatisfiable `"Customers - " + getTitle()` comparison and the 4-second wait.
- `src/main/java/com/testinium/step_definitions/Inventory.java` — the discarded `getTitle().equals("Products - Odoo")` result and the 20-second wait.
- `src/main/java/com/testinium/step_definitions/Calendar.java` — the `Meetings - Odoo` assertion, the 2-second wait and two sleeps.
- `src/main/java/com/testinium/step_definitions/Contacts.java` — the 20-second wait and five sleeps.
- `src/main/java/com/testinium/step_definitions/Notes.java` — the 20-second wait and the second drag-and-drop `Actions` chain.
- `src/main/java/com/testinium/pages/` — the page-object layer holding all 131 `@FindBy` locator annotations across ten classes.
- `src/main/java/com/testinium/pages/LoginP.java` — the login-form locator contract (`name=login`, `name=password`, `//button[.='Log in']`, `oe_main_menu_navbar`) and the `alert` class locator.
- `src/main/java/com/testinium/pages/SessionP.java` — the duplicate login-form locators used by the shared background step.
- `src/main/java/com/testinium/pages/EmployeeP.java` — `partialLinkText` menu navigation, the positional XPath pairs, the generated `o_field_input_678` id, and the hard-coded `posmanager50@info.com` account in both `login()` overloads.
- `src/main/java/com/testinium/pages/CalendarP.java` — generated `o_field_input_46` and `o_field_input_59` ids.
- `src/main/java/com/testinium/pages/CrmP.java` — generated `o_field_input_125` and `o_field_input_127` ids.
- `src/main/java/com/testinium/pages/InventoryP.java` — the `o-kanban-button-new` class locator and the generated `o_field_input_479` id.
- `src/main/java/com/testinium/pages/SalesP.java` — generated `o_field_input_470`, `_474` and `_477` ids.
- `src/main/resources/features/` — the ten Gherkin files that constitute the executable specification and the step/tag vocabulary.
- `src/main/resources/features/Login.feature` — ten `Examples` tables, the `@UPGN-286`…`@UPGN-290` tags, the persona tags and the `Veuillez renseigner ce champ.` expectation.
- `src/main/resources/features/Logout.feature` — `@UPGN-291` and `@UPGN-292` plus the back-button scenario.
- `src/main/resources/features/EmployeeFc.feature` — `@UPGN-340`…`@UPGN-344` and the `Employee created` expectation.
- `src/main/resources/features/Crm.feature` — the only `@Smoke`-tagged feature, and therefore the whole default CI selection.
- `target/cucumber.json` — the committed run record: per-step statuses and durations, the `Crm.java:54` assertion failure, the `file:///C:/Selenium/Testinium-QA/...` source URI, and the `<<<<<<< HEAD` / `>>>>>>> feature/Contact` conflict markers.
- `target/cucumber-reports.html` — the embedded Cucumber Messages metadata (`protocolVersion 17.1.1`, cucumber-jvm 7.2.3, Windows 10, amd64) and the `testRunStarted`/`testRunFinished` timestamps with their `success` flags.
- `target/cucumber/` — the generated PrettyReports site, also committed in unresolved-conflict state.
- `target/rerun.txt` — the single queued replay entry, `file:src/main/resources/features/Crm.feature:9:24`.
- `target/classes/` — the partially committed build output (four `.class` files and the copied feature files) that shows `target/` is tracked in git.
- [web] SeleniumHQ 3.141.59 sources (`ProtocolHandshake.java`, `HttpCommandExecutor.java`, `DriverService.java`, `PortProber.java`) — confirmed that the 3.x client negotiates JSON Wire or W3C per session, speaks JSON over HTTP, and uses a runtime-selected loopback port.
- [web] Selenium documentation, *Upgrade to Selenium 4* and *JSON Wire Protocol Specification* — confirmed that Selenium 3 supported both protocols and that Selenium 4 removed the legacy one.
- [web] W3C WebDriver specification — confirmed the remote end is an HTTP server with a loopback-by-default binding.
- [web] ChromeDriver *Security considerations* — confirmed ChromeDriver restricts connections to the local host by default.
- [web] `webdrivermanager-5.1.0` packaged properties, `Config.java` and `WebDriverManager.java`, plus the 5.x documentation — confirmed shell-based browser-version detection, the on-disk cache with TTL, `wdm.*` system properties and environment-variable overrides, and the proxy and mirror controls the repository leaves unset.
- [web] Jenkins *Cucumber reports* pipeline step reference and `cucumber-reports-plugin` README — confirmed the `cucumber` step's parameters, that `-1` disables a failure rule, and that the step leaves the build green without such a rule.


## 6.4 Security Architecture

### 6.4.1 Applicability Determination

#### 6.4.1.1 The Determination

**The "not applicable" clause is not invoked, and no security framework is claimed, because the harness has neither.** What the repository does contain is a set of security-relevant *behaviours* — credential handling, session lifetime, delegated authorisation and artefact exposure — and those are documented here as they are observed.

The repository `org.example:testinium-qa:1.0-SNAPSHOT` (`pom.xml:7-9`) is a Cucumber/Selenium acceptance-test harness (§6.1.1.1). It authenticates no user of its own, authorises no request, terminates no session it did not open, holds no key material and writes no audit record. A case-insensitive sweep of every tracked source, resource, build and pipeline file for `oauth`, `jwt`, `bearer`, `token`, `mfa`, `otp`, `cookie`, `encrypt`, `decrypt`, `cipher`, `hash`, `bcrypt`, `pbkdf`, `salt`, `tls`, `ssl`, `certificate`, `vault`, `secret`, `mask`, `redact`, `sanitize`, `audit`, `permission`, `privilege`, `scope`, `policy`, `csrf`, `xss`, `owasp`, `gdpr`, `hipaa`, `pci`, `soc2`, `iso27001` and `complian` returns matches only on the word *credentials* inside the Gherkin prose of `Login.feature` and inside `README.md`. No authentication framework, authorisation system, key store, masking rule or compliance statement exists to document.

Three facts nevertheless keep this section in scope, and they are the reason it reports a posture rather than declaring the area vacuous:

1. **The harness authenticates with real accounts.** The default branch names 33 distinct ERP mailboxes and 11 distinct password values in plaintext, and the page-object layer hard-codes a 34th account (`Login.feature:21-54`, `Login.feature:65-81`, `Logout.feature:22-33`, `README.md:137-148`, `EmployeeP.java:59-69`).
2. **It emits personal and host data as evidence.** Failure screenshots attach the live ERP page (`Hooks.java:14-15`), report step names carry interpolated `Examples` values, and the committed `target/cucumber.json` records a workstation profile path, a WebDriver session id and a loopback debugger port.
3. **It runs unattended with no privilege boundary.** The pipeline binds no credential, archives nothing, and cannot fail on a security-relevant assertion (`Jenkins:1-17`, `pom.xml:25`).

#### 6.4.1.2 Evidence for Each Requested Area

| Requested area | Finding for this repository | Documented in |
|---|---|---|
| Authentication: identity, MFA, sessions, tokens, passwords | No identity provider. Three credential paths, single-factor password entry, one browser session per scenario, no token, no password policy of its own | §6.4.2 |
| Authorization: RBAC, permissions, resources, PEPs, audit | No role model, no permission table, no policy engine. Every enforcement point belongs to the ERP; audit is report files only | §6.4.3 |
| Data protection: encryption, keys, masking, transport, compliance | No encryption, no key material, no masking, transport delegated to the browser, no compliance control or statement | §6.4.4 |
| Zones and boundaries | Five zones crossed by the harness, four of them with no control at the crossing | §6.4.5, Figure 6.4-3 |
| Control matrix and compliance | 18 controls assessed; 2 present, 3 partial, 13 absent. No standard is claimed anywhere | §6.4.6 |

#### 6.4.1.3 The Practices That Stand In For A Framework

Because the harness owns none of the three sub-systems, its security behaviour is the sum of five delegations. Naming them precisely is what the "standard practices" answer amounts to for this system.

| Delegated practice | What it concretely means here | Enforced by | Residual exposure |
|---|---|---|---|
| Authentication and authorisation | The ERP validates the password and decides what the account may see; the harness only fills the form and reads the result | ERP tenant (`LoginP.java:13-26`, `LoginSD.java:19-63`) | The harness cannot distinguish a permission failure from a rendering change |
| Transport security | The browser negotiates TLS with whatever scheme `web.table.url` supplies; there is no certificate, proxy or pinning configuration in `src` | Browser, not harness (`LoginSD.java:22-23`) | Any scheme, including `http://`, is accepted without validation |
| Session hygiene | Every scenario ends with `quit()`, so no session, cookie or token survives into the next scenario | `Hooks.java:11-18`, `Driver.java:50-55` | Costs a re-login per scenario (30.20 s recorded) and hides session-reuse defects |
| Secret isolation | Intended as one `configuration.properties` outside version control | Absent from `main`; the intended values are recoverable from two remote branches | Credentials still sit in Gherkin, `README.md` and `EmployeeP.java` |
| Change review | Every fixture, locator and credential is ordinary versioned text | Git | Nothing scans the diff for secrets, and reports are committed alongside the code |

#### 6.4.1.4 Security-Relevant Assets and Their Custody

The harness is a credential-bearing client with no store of its own. The table lists every asset that matters and who actually holds it.

| Asset | Custody | Classification | Control present |
|---|---|---|---|
| 33 ERP mailboxes and 11 passwords | `Login.feature`, `Logout.feature`, `README.md:137-148`; one more in `EmployeeP.java:59-69` | Secret, and live in a shared tenant | None — plaintext, versioned, no scanning |
| Shared login credentials (`username`, `password`) | `configuration.properties` in the JVM working directory | Secret | Host file permissions only; values exist in branch history (commit `d56b0d0`) |
| ERP records the suite creates and reads | The tenant's own database | Business data, partly personal (`Cristiano Ronaldo`, `Lucas`, `&Dustin`, `abcd@info.com`) | Tenant-side only; no cleanup except `Contacts.java:61-66` |
| Failure screenshots | Attached into the Cucumber message stream (`Hooks.java:14-15`) | Whatever the failing page rendered | None — no redaction, no retention limit |
| Report artefacts | `target/` and Git history | Step names, stack traces, host paths, session ids | None; two artefacts committed in conflict state |
| Driver binary and browser | Host cache and host install | Operational | None — no checksum or version pin stored |
| Jira issue keys | 12 `@UPGN-*` Gherkin tags | Low | None needed; no client or credential exists |

The harness holds no database, no server, no API key, no service account, no client certificate, no keystore and no trust store. That is a genuine simplification: there is no persistent secret store to protect, and the entire credential surface is text in the repository, one untracked properties file, and the browser's own cookie jar.


### 6.4.2 Authentication Framework

#### 6.4.2.1 Identity Management

Identity in this system is an ERP account, and the harness is a client of it rather than a manager of it. There is no user directory, no account store, no claim or attribute source, no provisioning or de-provisioning step, and no notion of the operator who ran the suite. `ConfigurationReader`, `Driver` and the glue layer together know only a mailbox string and a password string.

Four credential paths exist, and they do not agree with one another:

| Credential path | Source of the credential | Consumed by | Evidence |
|---|---|---|---|
| Shared background login | `username` and `password` keys of `configuration.properties` | The `Given User login to test other features` step used by seven features (Calendar, Contact, Crm, Inventory, Notes, Sales, Session) | `Session.java:12-18` |
| Page-object login | Literal `posmanager50@info.com` / `posmanager` compiled into both `login()` overloads | `EmployeeFc.feature`'s dashboard, create and edit steps | `EmployeeP.java:59-69`; `EmployeeStage.java:24-26,60-62,93-94` |
| Explicit Gherkin credentials | Plaintext `Examples` cells | `Login.feature` and `Logout.feature` outlines | `Login.feature:21-54,65-81`, `Logout.feature:22-33` |
| Operator-supplied file | A `configuration.properties` created by hand in the JVM working directory | Any path above when the key is present | `ConfigurationReader.java:11-25` |

Identity verification is **indirect and presentation-based**. The harness types credentials and then judges the ERP's response by three rendered signals: the presence of the authenticated chrome element `id=oe_main_menu_navbar` (`LoginP.java:25-26`, waited on at `LoginSD.java:43`), the exact document title `Odoo` (`LoginSD.java:44-46`), and the `.alert` element for a rejected attempt (`LoginP.java:28-29`, asserted at `LoginSD.java:49-52`). Nothing reads a response code, a header, a cookie or a token; a successful login is one whose dashboard marker renders.

Three identity defects follow from the design and each has a concrete consequence:

| Defect | Mechanism | Consequence |
|---|---|---|
| Role stated in prose, not enforced in code | Five feature `Backgrounds` begin "As a Posmanager" (`Calendar.feature:5`, `Contact.feature:4`, `Crm.feature:6`, `EmployeeFc.feature:5`, `Inventory.feature:4`), yet the shared login supplies whatever the properties file holds — a *salesmanager* mailbox in the only configuration ever committed to a branch (`d56b0d0`), and a *posmanager* account in `EmployeeP` | The persona a scenario claims and the persona it actually uses can differ, and nothing detects it |
| Parameters ignored | `EmployeeP.login(String, String)` accepts two arguments and types the hard-coded literals instead (`EmployeeP.java:65-69`) | Any attempt to parameterise the employee flow is silently discarded |
| Missing configuration read as absence of identity | A missing properties file leaves every key `null`, so `sendKeys(null)` and `driver.get(null)` fail inside the step (`ConfigurationReader.java:21-24`, `Session.java:14-16`) | A credential problem surfaces as a generic step failure, not as an authentication error |

`Login.feature:12` records the intended scope of identity coverage: "We have 5 types of users but will test only 2 user: PosManager, SalesManager". Those two families account for every one of the 33 mailboxes — 18 `salesmanager*` and 15 `posmanager*` addresses.

#### 6.4.2.2 Multi-Factor Authentication

Multi-factor authentication is absent from the harness in every sense: it is neither implemented, nor configurable, nor tested.

| MFA capability | Status | Evidence |
|---|---|---|
| Second-factor entry step | Absent — the login form the suite drives exposes exactly two fields, `name=login` and `name=password` | `LoginP.java:13-20`, `SessionP.java:14-21` |
| TOTP/OTP, push, WebAuthn or authenticator handling | Absent — zero matches for `otp`, `totp`, `mfa`, `2fa`, `authenticator` | Repository-wide sweep |
| Federated or delegated identity (SAML, OIDC, OAuth) | Absent — no identity provider, no redirect handling, no assertion parsing | Repository-wide sweep |
| Recovery or password-reset flow | Absent — `resetPass` is declared (`LoginP.java:22-23`) and referenced by no glue class; `Login.feature:102` carries the requirement as a comment with no scenario beneath it | `LoginP.java:23`; grep for `resetPass` |
| Conditional access, device trust, step-up | Absent and untestable through the UI contract the harness uses | `LoginSD.java:26-39` |

The operational consequence is specific: the suite's entire interactive contract with the tenant is "fill two fields, click `//button[.='Log in']`". Introducing a second factor in the tenant would break all eight authenticated features at once, because no step exists that can satisfy a challenge, and the harness has no mechanism to obtain or supply a one-time code.

#### 6.4.2.3 Session Management

Session state is the browser's own cookie jar and nothing else. The harness never reads a cookie, sets a cookie, deletes a cookie, or persists anything between scenarios — a sweep for `manage().getCookies`, `addCookie` and `deleteAllCookies` returns no match anywhere in `src/main/java`.

| Session property | Observed behaviour | Evidence |
|---|---|---|
| Where the session lives | Selenium's default browser profile; the ERP issues its cookie on the login POST and the browser replays it | `Session.java:12-18`, `LoginSD.java:36-39` |
| When it starts | Lazily — there is no `@Before` hook; the first page-object constructor calls `Driver.getDriver()`, which builds the browser mid-scenario | `Hooks.java:11`; `LoginP.java:9-11`; `Driver.java:21-45` |
| When it ends | Unconditionally at scenario teardown: `quit()` then removal of the thread-local slot, whether the scenario passed or failed | `Hooks.java:12-18`; `Driver.java:50-55` |
| Concurrency | One browser and therefore one session per thread, created from an `InheritableThreadLocal` slot, with no bound on the number of threads | `Driver.java:17`; `pom.xml:22-24` |
| Reuse across scenarios | None. Every scenario re-authenticates from an empty profile | `Hooks.java:17` |
| Session-invalidation control | The single server-side control the suite verifies: after sign-out, `navigate().back()` must not restore the authenticated page | `LogOutSD.java:30-34`; `LogOutP.java:20-21` |

The policy this amounts to is deliberately harsh and cheap to reason about: **one scenario, one session, zero carry-over.** Its measurable cost is recorded in the committed run — the shared login step took 30.20 s on the first scenario of the JVM (driver provisioning included) and 3.13 s, 2.34 s and 2.46 s on the next three (`target/cucumber.json`). Its benefit is that a leaked or wedged session cannot contaminate a later scenario, which is why unbounded parallel execution remains safe at the driver layer (§6.1.4.1).

What the harness cannot see or assert is equally significant. Idle timeout, absolute timeout, concurrent-session limits, cookie attributes (`HttpOnly`, `Secure`, `SameSite`), cookie scoping and session rotation on privilege change are all decided by the tenant, and none is exercised, because no cookie API call exists to observe them. The one exception, the post-logout Back-button probe, is the only place in the suite where a session-lifecycle control rather than a rendered label is checked.

#### 6.4.2.4 Token Handling

No application token is ever created, stored, refreshed, validated or transmitted by the harness. The absence is total and deliberate in the sense that the design replaces tokens with replayed passwords.

| Token or credential artefact | Present | Evidence |
|---|---|---|
| JWT, bearer token, API key, HMAC signature | Absent — no such literal, header or library exists | `pom.xml:34-81`; repository-wide sweep |
| OAuth/OIDC client registration or refresh flow | Absent | Repository-wide sweep |
| Stored cookie or session blob | Absent — no cookie API call, no `Serializable` credential holder | Repository-wide sweep of `src/main/java` |
| Credential cache across scenarios | Absent — passwords are re-supplied per scenario from Gherkin or the properties file | `Session.java:15-16`; `LoginSD.java:31-34` |
| WebDriver transport session id | Present only inside failure dumps; the committed JSON records `Session ID: 69d7fe29cf1244d61da3418ae3e6bfc2` and `debuggerAddress: localhost:57740` | `target/cucumber.json` |

Two leakage paths matter more than the absent token store.

First, **Cucumber expands `Examples` values into recorded step names**. The committed report proves the mechanism with a non-secret value — `"name":"User can change any user's information like \"Test2\" , \"30\" and \"2\""` in `target/cucumber.json`. Applied to `Login.feature`, the same mechanism writes `User enters "salesmanager7@info.com" username` and `User enters "salesmanager" password` into `cucumber.json`, `cucumber-reports.html` and the PrettyReports site. The plaintext credential therefore becomes report content, not merely test input.

Second, **`Hooks` attaches a PNG of the live page for every failed scenario** (`Hooks.java:13-16`), labelled with `scenario.getName()` and embedded in the same message stream. Any failure inside an authenticated flow therefore captures tenant content — a contact record, a customer list, an employee profile — into the artefact set. The committed artefacts predate that code path and carry no `image/png` embedding, so this exposure applies to every future run rather than to the recorded one.

#### 6.4.2.5 Password Policies

No password policy is defined, documented or enforced by the harness. What exists is coverage of three observations about the ERP's login form; everything a password policy normally covers is either untested or contradicted by how the harness itself stores credentials.

| Policy dimension | Status in this repository | Evidence |
|---|---|---|
| Masking at entry | Asserted — the password field's `type` attribute must equal `password` | `LoginSD.java:60-63`; `Login.feature:105-118` (`@UPGN-289`) |
| Empty required field | Asserted — the browser-native message must equal `Veuillez renseigner ce champ.` | `LoginSD.java:54-58`; `Login.feature:85-99` (`@UPGN-288`) |
| Invalid credential rejection | Asserted — the `.alert` element must be displayed | `LoginSD.java:49-52`; `Login.feature:58-81` (`@UPGN-287`) |
| Length, complexity, character-class rules | Not exercised; no scenario submits a boundary or weak password | `Login.feature:58-81` uses only wrong passwords, not weak ones |
| Expiry, rotation, reuse history | Not exercised, and contradicted in practice: the same password values have been in the repository since the first commit | `Login.feature:23-25`, `Logout.feature:24-26`, `README.md:140-142` |
| Lockout or progressive delay | Not exercised. A run submits ten invalid logins per pass (`Login.feature:65-81`) with no lockout handling, so a tenant policy that locks the account would present as a set of unrelated failures | `Login.feature:65-81` |
| Transport of the password | Typed into whatever `web.table.url` supplies; the only committed value for that key is `https://qa.upgenix.net/web_table` (`d56b0d0`) | `LoginSD.java:22-23`; `ConfigurationReader.java:14` |
| Storage of the password | Plaintext, versioned: 56 credential rows across the two auth features, five more reproduced in `README.md`, one account compiled into a page object | `Login.feature`, `Logout.feature`, `README.md:137-148`, `EmployeeP.java:60-61` |
| Reset flow | No scenario; the locator is unused | `LoginP.java:22-23`; `Login.feature:102` |

The one policy statement the repository does make is a joke at its own expense: the properties file recovered from branch history carries the comment `# Test credentials (should be moved to environment variables)` above a working mailbox and password (`d56b0d0`). No environment-variable indirection exists on the default branch — `System.getenv` has zero occurrences in `src/main/java`.

#### 6.4.2.6 Authentication Flow

**Figure 6.4-1 — Authentication flow across the three credential paths.** Every path converges on the ERP's own form; the harness only supplies strings and then judges rendered evidence. No step of the flow is authenticated by the harness, and teardown is the only lifecycle control it owns.

```mermaid
flowchart TB
    subgraph PathA["Path A - shared background step"]
        A1["Session.java:12-18<br/>web.table.url, username, password"]
    end
    subgraph PathB["Path B - page object"]
        B1["EmployeeP.login()<br/>literal posmanager50@info.com"]
    end
    subgraph PathC["Path C - Gherkin Examples"]
        C1["LoginSD.java:26-39<br/>sendKeys from Examples cells"]
    end
    subgraph ErpZone["ERP tenant - performs all authentication"]
        F1["GET login page<br/>name=login, name=password"]
        F2{"Credentials valid?"}
        SESS[("Server-side session<br/>browser cookie jar")]
        DASH["Dashboard rendered<br/>id=oe_main_menu_navbar<br/>title Odoo"]
        ALERT["Alert rendered<br/>class=alert"]
    end
    subgraph Verify["Harness verification - rendered evidence only"]
        V1["LoginSD:41-47 title equals Odoo"]
        V2["LoginSD:49-52 alert isDisplayed"]
        V3["LoginSD:54-58 validationMessage"]
        V4["LoginSD:60-63 type equals password"]
    end
    T1["Hooks.teardownScenario<br/>PNG on failure, then quit"]
    A1 --> F1
    B1 --> F1
    C1 --> F1
    F1 --> F2
    F2 -- "valid" --> SESS
    SESS --> DASH
    DASH --> V1
    F2 -- "invalid" --> ALERT
    ALERT --> V2
    F1 -- "field left empty" --> V3
    F1 -- "masking check" --> V4
    V1 --> T1
    V2 --> T1
    V3 --> T1
```


### 6.4.3 Authorization System

#### 6.4.3.1 Role-Based Access Control

No role model exists in code. There is no role enumeration, no permission constant, no claims parsing, no policy file and no access-decision class; the words `role`, `permission`, `privilege` and `scope` do not occur in any Java source or resource. Authorisation is entirely the ERP's, and the harness exercises it through **persona accounts whose only programmatic representation is a Gherkin tag**.

| Persona | Representation | Effect on execution | Evidence |
|---|---|---|---|
| SalesManager | `@SalesManager` on five `Examples` blocks in `Login.feature` and two in `Logout.feature` (7 occurrences) | Selects which rows execute when a run is filtered by that tag; grants nothing | `Login.feature:20,65,91,110,130`; `Logout.feature:21,47` |
| PosManager | `@PosManager` on the same seven outlines' alternate blocks (7 occurrences) | Same selection effect; also the persona the module `Backgrounds` claim in prose | `Login.feature:37,74,96,115,137`; `Logout.feature:28,54` |
| Module user, unnamed | The shared login step with no tag at all | The seven features that use it authenticate as whatever account the properties file supplies | `Session.java:12-18` |

Three structural properties of that arrangement matter:

1. **The tags are selection labels, not grants.** The runner's only tag expression is `tags = "@Smoke"` (`CukesRunner.java:18`), so on a default run the persona tags select nothing. A developer can filter a run to `@SalesManager`, but the harness never asserts that a SalesManager *may* do one thing and a PosManager *may not* do another.
2. **Role intent is documented in prose and unverified in code.** Five feature `Backgrounds` open with "As a Posmanager" (`Calendar.feature:5`, `Contact.feature:4`, `Crm.feature:6`, `EmployeeFc.feature:5`, `Inventory.feature:4`), while the credentials those same features use come from three different identities: the properties file (a `salesmanager` mailbox in the only configuration ever committed to a branch), the literal `posmanager50@info.com` in `EmployeeP.java:60`, and the `Examples` rows. A scenario that claims one role can silently run as another.
3. **No role coverage beyond two personas.** `Login.feature:12` states "We have 5 types of users but will test only 2 user: PosManager, SalesManager"; the 33 mailboxes in the repository belong to those two families only (18 `salesmanager*`, 15 `posmanager*`), so no administrative, read-only or cross-tenant role is exercised anywhere.

#### 6.4.3.2 Permission Management

There is no permission catalogue, no assignment mechanism and no least-privilege configuration in the repository. Permissions are whatever the tenant grants to the account the harness happens to log in with.

| Permission dimension | State in this repository | Evidence |
|---|---|---|
| Permission definitions | None. Not modelled, not enumerated, not referenced | Repository-wide sweep for `permission`, `privilege`, `scope` |
| Assignment | Implicit, in the tenant: the harness chooses the account and inherits its groups | `Session.java:15-16`; `EmployeeP.java:60-61` |
| Least privilege | Not applied. The accounts must hold create, edit and delete rights in every module the suite touches, because the scenarios demand them | `Contacts.java:61-66` (delete), `EmployeeStage.java:98-104` (edit), `Crm.java:106-119` (stage move) |
| Separation of duties | None. One credential set serves every module, every scenario and the CI pipeline | `Session.java:12-18`; `Jenkins:1-17` |
| Privilege-escalation coverage | Absent. No scenario attempts an action outside an account's rights | 34 scenarios across 10 features |
| Privilege-boundary of the harness itself | None. Anyone who can trigger a build can spend the tenant accounts the repository exposes, because the pipeline binds no credential and enforces no approval | `Jenkins:6-12` |

The practical consequence is a **destructive default**: the suite's fixtures require write and delete rights in the contact, employee, CRM, sales, inventory, notes and calendar modules of a shared tenant, and no scenario is scoped to a narrower right. A read-only demonstration account could not run this suite.

#### 6.4.3.3 Resource Authorization

Resource-level authorisation is checked, where it is checked at all, by comparing a rendered page title or a message with a constant. The suite contains eight such module-entry checks and 28 `Assert` calls in total; the table records each check and whether it can actually fail.

| Check | Resource | Assertion | Enforceable |
|---|---|---|---|
| Dashboard reached after login | CRM home | title equals `Odoo` | Yes — `LoginSD.java:44-46` |
| Login page after sign-out | Login | title equals `Login \| Best solution for startups` | Yes — `LogOutSD.java:25-27` |
| Customers view reachable | Sales | `assertEquals(expectedTitle, actualTitle)` where `expectedTitle = "Customers - " + getTitle()` | **No** — the expression cannot hold for any title (`Sales.java:31-37`) |
| Products view reachable | Inventory | `getTitle().equals("Products - Odoo")` with the boolean discarded | **No** — result never asserted (`Inventory.java:26-29`) |
| Employees view reachable | Employees | title equals `Employees - Odoo`, twice | Yes — `EmployeeStage.java:32,88` |
| Departments view reachable | Employees | title equals `Departments - Odoo` | Yes — `EmployeeStage.java:52` |
| Meetings view reachable | Calendar | title equals `Meetings - Odoo` | Yes — `Calendar.java:44-46` |
| Contact deletion effective | Contacts | Action menu item reads `Deleted` | Yes — `Contacts.java:72-77` |

Two of the eight are inert, and three further module steps read visibility without asserting it at all (`Inventory.java:44,54,59`; `Sales.java:66-78,87-96` print the compared values and stop). The net position is that **module-level authorisation is effectively verified in five places**, all of them by page title, and that no check distinguishes "the account may not see this" from "the page changed".

The single negative authorisation probe in the suite is the logout replay: `LogOutSD.java:30-34` navigates back after sign-out and asserts that the warning dialog (`//div[@class= 'o_dialog_warning modal-body']`, `LogOutP.java:20-21`) is displayed rather than the restored authenticated page. That is the only place where the harness checks a server-side control rather than a label.

#### 6.4.3.4 Policy Enforcement Points

Every authorisation decision in this system is taken by the ERP. The harness contributes two enforcement-like mechanisms, and neither authorises access to a resource.

| Enforcement point | Layer that decides | What it enforces | Evidence |
|---|---|---|---|
| Login form submission | ERP | Whether the credential pair is accepted | `LoginP.java:13-20`; `LoginSD.java:36-39` |
| Session validation per request | ERP | Whether the browser's cookie still maps to a live session | Implicit; observed only by `LogOutSD.java:30-34` |
| Menu and view rendering | ERP | Which applications and menus the account sees | Page-title assertions in §6.4.3.3 |
| Record-level rights | ERP | Whether the account may create, edit, delete or print a record | `Contacts.java:61-66`; `EmployeeStage.java:98-104`; `Crm.java:145-153` |
| Scenario selection | Harness (`CukesRunner`) | Which scenarios the run attempts — a scope control over its own work, not a privilege control | `CukesRunner.java:15-18` |
| Session termination | Harness (`Hooks`) | That no session survives a scenario | `Hooks.java:11-18` |
| Build trigger | Jenkins | Who may start a run — and nothing in the pipeline authenticates or approves that person | `Jenkins:1-12` |

There is no policy decision point, no policy information point and no policy enforcement point inside the harness; there is also no intercepting proxy, so no request the browser makes can be inspected, modified or refused by harness code.

#### 6.4.3.5 Audit Logging

No audit log exists. The suite emits no structured event, has no logging framework (`org.slf4j`, `java.util.logging` and every logger import return zero matches in `src/main/java`), and retains no record beyond the four artefacts of the last run.

| Audit question | Answerable today | From what |
|---|---|---|
| What was executed and what failed | Yes | `cucumber.json` and the HTML report: per-step status, duration, error message and `match.location`; the committed run records 19 passed, 2 failed, 3 skipped |
| When it ran | Partially | `testRunStarted` / `testRunFinished` epochs in `cucumber.json`; no build number, no run id, no content hash |
| Who ran it, and why | No | Nothing records operator identity or the trigger cause; the pipeline has no `env`, no `currentBuild` reference and no changelog step |
| Against which tenant, with which account | Partially | The ERP URL is never written to an artefact, so the tenant is unrecoverable from a report; the account appears only when a `Login` or `Logout` scenario expands its mailbox into a step name |
| What the run changed in the ERP | No | No query surface, no before/after snapshot, no compensation record; records the suite creates persist |
| Who triaged the result | No | `@UPGN-*` tags give a manual Jira link and `image/Jira-Test-Exectuion.png` shows a person copying results into an issue; no client, API or write-back exists |

Two properties make the gap more than an omission. **The audit trail cannot gate anything**: `testFailureIgnore=true` (`pom.xml:25`) and six `-1` thresholds in the Cucumber Reports step (`Jenkins:15`) mean a security-relevant assertion failing changes no build result. And **the trail is not retained**: there is no `archiveArtifacts`, no `post` block and no workspace cleanup (`Jenkins:1-17`), so the evidence for a run disappears when the workspace is reused, while the two copies committed to Git are in unresolved conflict state (`target/cucumber.json:1-5`, `target/cucumber-reports.html`).

The 15 `System.out.println` calls in `Crm.java`, `Sales.java` and `ConfigurationReader.java` are the only direct diagnostics, and they go to the console rather than to any artefact.

#### 6.4.3.6 Authorization Flow

**Figure 6.4-2 — Authorization flow.** Every decision on the right of the boundary belongs to the ERP; the harness can only choose which scenarios to attempt and then compare what it was allowed to see against a constant.

```mermaid
flowchart TB
    subgraph Harness["Harness side - no decision point"]
        R1["Runner tag expression<br/>@Smoke selects 4 of 34 scenarios"]
        R2["Glue requests a module or a record through the DOM"]
        R3["Glue compares a title, message or visibility against a constant"]
    end
    subgraph Erp["ERP tenant - decision point for every request"]
        P1{"Session cookie still valid?"}
        P2{"Account holds the right for this menu, record or action?"}
        ALLOW["View or action rendered"]
        DENY["Access denied or element absent"]
    end
    subgraph Evidence["Recorded outcome"]
        O1["Assertion passes or step fails with NoSuchElementException or mismatch"]
        O2["Two of eight module checks cannot fail - Sales, Inventory"]
        O3["Report artefact, screenshot on failure, rerun entry"]
    end
    R1 --> R2
    R2 --> P1
    P1 -- "no" --> DENY
    P1 -- "yes" --> P2
    P2 -- "yes" --> ALLOW
    P2 -- "no" --> DENY
    ALLOW --> R3
    DENY --> R3
    R3 --> O1
    R3 --> O2
    O1 --> O3
```


### 6.4.4 Data Protection

#### 6.4.4.1 Encryption Standards

Nothing in the repository encrypts anything. There is no cipher suite, no hashing call, no key derivation, no keystore or trust store, and no library capable of any of them on the classpath: the eight declared dependencies are Selenium, WebDriverManager, `javafaker`, Cucumber, the reporting plugin and JUnit (`pom.xml:34-81`).

| Data at rest | Protection | Evidence |
|---|---|---|
| 56 plaintext credential rows across `Login.feature` and `Logout.feature`, plus five reproduced in `README.md` | None — stored as Gherkin text in version control | `Login.feature:21-54,65-81`; `Logout.feature:22-33`; `README.md:137-148` |
| Working mailbox and password in a page object | None — compiled literal | `EmployeeP.java:60-61,66-67` |
| `configuration.properties` credentials | None — `java.util.Properties` plain text, loaded with no transformation | `ConfigurationReader.java:11-25` |
| Report artefacts, including any attached screenshot | None — plain HTML, JSON and text under `target/` | `CukesRunner.java:9-14`; `Hooks.java:14-15` |
| Driver binary in the host cache | No checksum or signature recorded anywhere in the repository | `Driver.java:31,37` |

Transport encryption is the only encryption that operates, and the harness neither configures nor verifies it. Whatever scheme `web.table.url` supplies is passed straight to `driver.get(...)`, with no scheme check, no upgrade rule and no rejection path:

```java
String url = ConfigurationReader.getProperty("web.table.url");
Driver.getDriver().get(url);
```

| Data path | Encryption in practice | Fixed by the repository |
|---|---|---|
| Browser → ERP tenant | TLS negotiated by the browser, if the URL uses `https` (the only committed value is `https://qa.upgenix.net/web_table`, commit `d56b0d0`) | No — the value is free text in an untracked file, and `http://` would be followed without complaint |
| Harness → driver process | None — JSON over loopback HTTP, unauthenticated | No configuration exists at all |
| Harness → driver distribution host | HTTPS by library default (`WebDriverManager` 5.1.0) | No proxy, mirror or checksum setting is supplied |
| Maven → Maven Central | HTTPS by Maven default, eight coordinates, no lockfile or wrapper | No repository block, no `dependencyManagement`, no version pin beyond the eight literals |

**No encryption standard is declared.** The system inherits whatever the browser, the JDK and Maven choose, and a reader of the repository cannot determine the negotiated protocol version, cipher suite or certificate chain of any hop. There is also no integrity control: no artefact is signed or hashed, and no driver binary is verified before use.

#### 6.4.4.2 Key Management

There is no key material of any kind to manage, and consequently no key lifecycle. The table records each capability a security review would ask for.

| Key-management capability | Status | Consequence |
|---|---|---|
| Inventory of keys, certificates or client secrets | None exists; the repository holds no `.jks`, `.p12`, `.pem`, `.crt` or key file | Nothing to inventory, nothing to leak — and nothing to rotate on compromise |
| Secret manager, vault or environment indirection | None; `System.getenv` and `System.getProperty` have zero occurrences in `src/main/java` | The only externalisation is one properties file in the working directory |
| Trust store, client certificate, private-CA trust | None; no SSL context, no `webdriver.ssl`, no browser capability is set | The harness cannot run against a self-signed or privately issued endpoint without external browser configuration |
| Rotation procedure | Informal and manual, spanning at least four artefacts | Rotating an ERP password requires editing the `Examples` tables, `README.md`, the literal in `EmployeeP.java`, and the properties file — with no list of which accounts are in use |
| Revocation or expiry tracking | None | Password age, mailbox validity and account status are invisible until a login step fails |
| Integrity verification of downloaded binaries | None beyond whatever `WebDriverManager` does by default | Supply-chain trust in the driver distribution host is delegated and unaudited |

The rotation problem is the one that bites operationally. Because the same password value is repeated across dozens of `Examples` rows, a single tenant-side password change on any of the 33 mailboxes invalidates a block of scenarios, and nothing in the repository identifies which account belongs to which scenario without reading the feature files.

#### 6.4.4.3 Data Masking Rules

No masking, redaction, tokenisation or sanitisation exists: `mask`, `redact` and `sanitize` return zero matches across the tree. The one masking *behaviour* in the suite is an assertion about the ERP's password field, not a control the harness applies — `LoginSD.java:60-63` verifies that the field's `type` attribute equals `password` (`@UPGN-289`).

Five data classes leave the harness unmasked:

| Data class | Where it appears unmasked | Masking rule that would apply | Evidence |
|---|---|---|---|
| Passwords and mailboxes | Gherkin `Examples`, `README.md`, the page-object literal, and the properties file in branch history | Externalise to a secret store and redact in any artefact | `Login.feature:21-54`; `README.md:137-148`; `EmployeeP.java:60-61`; commit `d56b0d0` |
| Credentials inside report content | Cucumber expands `Examples` cells into recorded step names, so a `Login` run writes `User enters "salesmanager" password` into all three report formats | Redact step text at the plugin boundary | `target/cucumber.json` proves the expansion mechanism with `"name":"User can change any user's information like \"Test2\" , \"30\" and \"2\""` |
| Live page content | Every failed scenario attaches a PNG of the current ERP frame, labelled with the scenario name | Crop, blur or disable capture for authenticated flows | `Hooks.java:13-16` |
| Host and session identifiers | Failure dumps record the workstation profile `C:\Users\furkan\AppData\Loc…`, the driver session id `69d7fe29…`, and `debuggerAddress: localhost:57740` | Scrub driver output before it enters an artefact | `target/cucumber.json` |
| Personal names and contact details | Fixtures and every report that echoes them: `Cristiano Ronaldo`, `Lionel Messi`, `Sterling`, `Lucas`, `&Dustin`, `abcd@info.com`, `+99999999999` | Generate synthetic data instead of hand-written literals | `EmployeeFc.feature:22-33`; `Sales.java:44-49`; `Contact.feature:16-17` |

`javafaker` 1.0.2 is declared for exactly this purpose (`pom.xml:47-52`) and imported nowhere, so the capability to generate synthetic attributes was provisioned and never used; every fixture is hand-written text. No value is logged deliberately — the 15 `System.out.println` calls in `Crm.java`, `Sales.java` and `ConfigurationReader.java` print compared business values, never a credential — but the reporting path more than compensates for that restraint.

#### 6.4.4.4 Secure Communication

The harness originates four kinds of outbound traffic and verifies the security of none of them. Every channel either has no authentication or relies on a default nobody in the repository chose.

| Channel | Protocol and authentication | Verification performed | Evidence |
|---|---|---|---|
| Harness → local driver process | JSON over HTTP on a loopback port selected at runtime; unauthenticated | None; browser driver accepts local connections by default | `Driver.java:29-42` |
| Browser → ERP tenant | HTML over the scheme in `web.table.url`; session cookie issued by the ERP | Browser default trust; no harness-side check of scheme, chain or hostname | `LoginSD.java:22-23`; `Session.java:14`; `EmployeeStage.java:24,60,93` |
| Harness → driver distribution host and → Maven Central | HTTPS by library and Maven defaults | None; no proxy, mirror, pin or checksum configured | `Driver.java:31,37`; `pom.xml:34-81` |
| CI → GitHub remote | HTTPS clone of a public repository, no credential binding | None; the pipeline supplies no `credentialsId` or `withCredentials` block | `Jenkins:2-4` |

Four controls normally associated with secure communication are absent, and each is absent in a way that produces no diagnostic when it matters:

| Control | Status | Consequence |
|---|---|---|
| TLS enforcement or upgrade | Absent — the URL is used verbatim | A misconfigured `http://` tenant URL silently downgrades every credential transmission |
| Certificate pinning, private-CA trust, mTLS | Absent — no SSL context, no capability, no trust store | The harness cannot detect an interception proxy, and cannot run against a private CA without external configuration |
| Proxy and egress control | Absent — `WebDriverManager`'s proxy and mirror controls are left at their defaults | A build agent with unrestricted egress reaches the tenant and the driver host directly; there is no allowlist |
| Request signing, replay protection, nonce | Absent; the only "replay" in the system is the human-triggered `FailedTestRunner` | No mechanism exists to distinguish a legitimate submission from a replayed one |

The loopback driver channel deserves a specific note because it is the one place where the harness's own traffic could be attacked: the WebDriver server listens on a runtime-chosen port with no authentication, so any local process on the build host that finds the port can drive the already-authenticated browser session.

#### 6.4.4.5 Compliance Controls

The repository states no compliance obligation and implements no compliance control: `gdpr`, `kvkk`, `hipaa`, `pci`, `soc2`, `iso27001`, `owasp`, `asvs`, `nist`, `sbom`, `dependency-check` and `privacy` all return zero matches across every tracked file. What follows is therefore the data-level control position, class by class.

| Data class held by the suite | Classification | Control present | Evidence |
|---|---|---|---|
| ERP credentials (33 mailboxes, 11 passwords) | Secret | None — plaintext, versioned, unscanned | `Login.feature`; `Logout.feature`; `README.md:137-148` |
| Personal data in fixtures (names, street address, phone, e-mail) | Personal data | None — hand-written literals, no minimisation | `Contact.feature:16-17`; `EmployeeFc.feature:22-33`; `Sales.java:44-49` |
| Personal data captured incidentally in screenshots | Personal data of whatever the failing page showed | None — capture always on for failures, no redaction, no retention limit | `Hooks.java:13-16` |
| Host and environment metadata in failure dumps | Internal infrastructure detail | None — written verbatim into a committed artefact | `target/cucumber.json` |
| ERP business records the suite creates | Business data | None — no teardown, no compensation | `Contacts.java:61-66` is the only deletion, and it is the test's subject |

Retention and disposal are equally uncontrolled:

| Data | Retention as observed | Disposal mechanism |
|---|---|---|
| Report artefacts under `target/` | Until the next run overwrites them; no archive, no expiry, no access control | Overwrite only |
| Report and credential copies in Git | Indefinite, in repository history, including two artefacts carrying conflict markers | None practical — history rewriting only |
| ERP records created by the suite | Indefinite; the tenant accumulates one contact, customer, product, employee, note, event and pipeline per run | None; the single delete scenario removes only its own contact |

Three conclusions follow, and they are the compliance position of this system in full. **Minimisation is not practised** — fixtures name real-looking individuals and an employee-named record is created and re-edited on every run. **Data-subject obligations cannot be discharged through this repository** — there is no query surface into the tenant and no index into the artefacts, so a request to locate or erase a person's data has no mechanical answer. **Detection is absent** — nothing inspects an artefact for sensitive content before it is published to the Jenkins build page or committed to Git, so a credential or a captured page reaches its audience with no opportunity to intervene.


### 6.4.5 Security Zone Model

#### 6.4.5.1 Zone Definition

The harness itself is confined to one host, but the data it handles crosses five zones, and the controls at those crossings are what actually determine the system's security posture. The zones are defined by who can reach what, not by network topology, because nothing in the repository configures network topology.

| Zone | Contents | Who can reach it | Control at entry |
|---|---|---|---|
| A — Execution host | JVM harness, browser process, workspace, `configuration.properties`, `target/` | Anyone with the workstation or the CI agent; unbounded parallel threads share it | None inside the repository; host and CI permissions only |
| B — Loopback driver channel | ChromeDriver or geckodriver process, runtime-selected port | Any local process that finds the port | None — unauthenticated HTTP on loopback (`Driver.java:29-42`) |
| C — ERP tenant | Odoo web client and its database, reached only through the browser | The authenticated account and everyone else holding one of the 33 mailboxes | ERP-side authentication and record rights |
| D — Supply chain | Maven Central, driver distribution host, GitHub remote | Anonymous outbound fetch at build and first run | Library defaults; no pin, checksum, proxy or allowlist |
| E — Evidence publication | `target/` artefacts, Jenkins build page, committed report copies, `image/` screenshots | Anyone with workspace, CI or repository read access | None — no redaction, no classification, no retention rule |

One property of Zone E should be stated plainly, because it dominates the risk picture: the declared git remotes are public GitHub URLs (`README.md:59` clones `BalamiRR/Testinium-QA.git`; `Jenkins:3` clones `BalamiRR/Upgenix-QA.git`), so every credential in `Login.feature`, `Logout.feature` and `README.md` should be treated as world-readable unless the real repository is known to be private — a fact the checkout cannot establish.

#### 6.4.5.2 Zone Model

**Figure 6.4-3 — Security zone model and the controls at each crossing.** Solid edges are crossings the harness initiates; the labels state what crosses and whether anything verifies it. Dashed edges are one-way egress paths whose contents are never inspected.

```mermaid
flowchart LR
    subgraph ZoneA["Zone A - execution host"]
        WS[("Workspace<br/>configuration.properties<br/>target/ artefacts")]
        JVMN["Harness JVM<br/>runners, glue, page objects"]
        BROWSER["Browser process<br/>one per thread"]
    end
    subgraph ZoneB["Zone B - loopback driver channel"]
        DRIVER["Driver process<br/>JSON over HTTP, no auth"]
    end
    subgraph ZoneC["Zone C - ERP tenant, external"]
        ERP["Odoo web client<br/>authenticated session"]
        ERPDB[("ERP system of record")]
    end
    subgraph ZoneD["Zone D - supply chain"]
        MAVENR["Maven Central"]
        BINHOST["Driver distribution host"]
        GITR["GitHub remote"]
    end
    subgraph ZoneE["Zone E - evidence publication"]
        ARTS[("Reports and screenshots<br/>step names with credentials")]
        JENK["Jenkins build page"]
        HIST["Git history<br/>committed reports"]
    end
    JVMN -->|"commands, unverified"| DRIVER
    DRIVER -->|"DOM control"| BROWSER
    BROWSER -->|"session cookie over scheme from properties"| ERP
    ERP --> ERPDB
    ERP -->|"rendered business and personal data"| BROWSER
    JVMN -->|"HTTPS, no pin or checksum"| BINHOST
    JVMN -->|"HTTPS, no lockfile"| MAVENR
    GITR -->|"clone with no credential"| WS
    JVMN -.->|"artefacts, no redaction"| ARTS
    ARTS -.-> JENK
    ARTS -.-> HIST
```

#### 6.4.5.3 Boundary Crossings and Their Controls

| Crossing | What crosses | Control at the boundary | Evidence |
|---|---|---|---|
| A → B | Every click, keystroke and DOM read of the run, plus the authenticated session the browser holds | None; the driver accepts local clients without credentials | `Driver.java:29-42` |
| B → A (browser) | DOM manipulation by the driver | None | `Driver.java:32,38` |
| A → C | Credentials typed into the login form; form posts and record writes | Browser TLS (if the URL is `https`) plus ERP authentication | `LoginSD.java:22-34`; `Session.java:14-17` |
| C → A | Rendered pages, notifications, titles and record content, including personal data | ERP record rights only; the harness reads whatever renders | `LoginSD.java:44-46`; page-title assertions in §6.4.3.3 |
| A → D | Anonymous requests for a driver binary and for build dependencies | Library and Maven defaults; nothing in the repository pins, mirrors or verifies | `Driver.java:31,37`; `pom.xml:34-81` |
| D → A | Executable driver binaries and JARs | None recorded; no checksum, signature or version lock | `Driver.java:31,37` |
| A → E | Reports, failure screenshots, expanded step text, host paths, session ids | None; artefacts are written before anyone inspects them | `CukesRunner.java:9-14`; `Hooks.java:14-15` |
| E → readers | The same content, published on the Jenkins build page and committed to Git | Repository or CI access control only; two artefacts are already in conflict state | `Jenkins:14-16`; `target/cucumber.json:1-5` |

Two crossings are weak in a way no amount of harness code fixes. **D → A is unverified code execution**: a driver binary is downloaded at first use and executed, with no integrity check recorded anywhere (`Driver.java:31,37`). **A → E is uncontrolled data egress**: the suite writes whatever the page showed and whatever the step text contained into artefacts that are published to CI and version control, with no inspection step in between. The credential exposure in the fixtures is therefore not a single problem but a boundary problem — the secrets enter at Zone A, are typed into Zone C, and leave through Zone E.


### 6.4.6 Security Control Matrix and Compliance Requirements

#### 6.4.6.1 Security Control Matrix

Eighteen controls are assessed against the evidence in §6.4.2 to §6.4.5. Two are present, three are partial, and thirteen are absent.

| Control area | Control | State | Evidence |
|---|---|---|---|
| Authentication | Every login path drives the ERP's own form and is judged by its rendered response | Present | `LoginSD.java:19-52`; `Session.java:12-18`; `EmployeeP.java:59-69` |
| Session | Every scenario ends with `quit()` and a cleared thread-local slot | Present | `Hooks.java:11-18`; `Driver.java:50-55` |
| Authentication | Password-policy coverage: masking, empty field and invalid credential asserted; length, complexity, lockout and rotation untested | Partial | `Login.feature:58-118`; `LoginSD.java:49-63`; §6.4.2.5 |
| Authorization | Module-level authorisation asserted by page title in five of eight checks; two cannot fail, three read without asserting | Partial | `LoginSD.java:44-46`; `EmployeeStage.java:32,52,88`; `Calendar.java:44-46`; `Sales.java:31-37`; `Inventory.java:26-29` |
| Data protection | Transport security inherited from the browser; no scheme validation, pinning, trust store or proxy | Partial | `LoginSD.java:22-23`; §6.4.4.4 |
| Authentication | Multi-factor authentication coverage | Absent | `LoginP.java:13-20`; repository-wide sweep |
| Authentication | Credential storage outside version control | Absent | 56 rows in `Login.feature`/`Logout.feature`; `README.md:137-148`; `EmployeeP.java:60-61` |
| Authentication | Credential rotation procedure and account inventory | Absent | Repetition across `Examples` blocks; commit `d56b0d0` |
| Authorization | Role model, permission catalogue, least privilege, separation of duties | Absent | Tags only (`Login.feature:20,37`); `Session.java:12-18`; `Jenkins:1-17` |
| Authorization | Negative authorisation coverage beyond the logout Back-button probe | Absent | `LogOutSD.java:30-34` is the only probe |
| Audit | Operator identity, tenant and configuration recorded per run | Absent | No such field in `cucumber.json`; `CukesRunner.java:9-14` |
| Audit | Retention, archiving or immutability of the execution record | Absent | No `archiveArtifacts` or `post` block in `Jenkins:1-17` |
| Governance | Any security-relevant assertion able to fail the build | Absent | `pom.xml:25`; six `-1` thresholds in `Jenkins:15` |
| Data protection | Encryption at rest for credentials or artefacts | Absent | `ConfigurationReader.java:11-25`; no cryptographic dependency in `pom.xml:34-81` |
| Data protection | Masking or redaction of credentials, page content and host identifiers in artefacts | Absent | `Hooks.java:13-16`; `target/cucumber.json` host path and session id |
| Supply chain | Version pinning, lockfile or checksum for dependencies and driver binaries | Absent | `pom.xml:34-81`; `Driver.java:31,37` |
| Governance | Secret scanning, security policy file, dependency-vulnerability scanning | Absent | Zero matches for `security policy`, `dependency-check`, `sbom`; no `SECURITY.md`, no `.github/workflows` |
| Data protection | Data minimisation, retention limits and disposal for fixtures and tenant records | Absent | Literal fixtures; `pom.xml:47-52` (`javafaker` unused); only `Contacts.java:61-66` deletes anything |

#### 6.4.6.2 Compliance Requirements

The repository claims no compliance framework, so the table states what a consumer of this suite would have to establish and what the evidence shows. Nothing below is a certification claim.

| Framework | Requirement the suite touches | Status |
|---|---|---|
| GDPR / KVKK (personal data in fixtures and screenshots) | Lawful basis, minimisation, storage limitation, and the ability to locate or erase a data subject's data | Not met — fixture values are hand-written literals, screenshots capture live tenant pages, artefacts have no retention limit, and no index exists into either the artefacts or the tenant |
| ISO/IEC 27001-style access control and logging (A.8, A.9, A.12) | Documented security policy, least-privilege access, and event logging with retention | Not met — no policy file, no role model, no event log, no archive step |
| OWASP ASVS / WSTG as *test coverage* of the application under test | Authentication (V2), session management (V3) and access control (V4) verification depth | Partial — V2 covered by three checks, V3 by one probe and no cookie-attribute assertion, V4 by title comparisons only; the suite is not an access-control test suite |
| PCI DSS (only if the tenant processes card data) | Segmentation of cardholder data from test evidence | Not determinable — the suite never targets payment fields deliberately, but unconditional failure screenshots could capture whatever the page rendered, and nothing inspects the artefact afterwards |
| Software supply chain assurance | Integrity of build and driver dependencies | Not met — no lockfile, no wrapper, no checksum, and driver binaries are resolved and executed at runtime |

#### 6.4.6.3 Prioritised Remediation

Each item is expressed as the smallest change that closes the largest part of a gap, and each names the artefact that would have to change.

| Control gap | Risk if unchanged | Lowest-cost remedy | Artefact to change |
|---|---|---|---|
| Plaintext credentials in version control | Any reader of the repository or its history obtains live tenant logins | Move the 33 mailboxes to the properties file or a secret store, purge history, and rotate every exposed password | `Login.feature`, `Logout.feature`, `README.md:137-148`, `EmployeeP.java:60-61` |
| Credentials and page content in artefacts | Reports and committed history disclose secrets and tenant data | Set `cucumber.filter.tags` to exclude `@Login` from published runs, and disable screenshot attachment for authenticated flows | `CukesRunner.java:9-18`, `Hooks.java:13-16` |
| No build gate | A security-relevant assertion can fail while the build stays green | Remove `testFailureIgnore` and set a non-negative `failedScenariosNumber` | `pom.xml:25`, `Jenkins:15` |
| Two inert authorisation checks | Regression in the Sales and Inventory modules would pass unnoticed | Restore an `Assert` on `Products - Odoo` and repair the customers title comparison | `Inventory.java:26-29`, `Sales.java:31-37` |
| Hard-coded account in a page object | Non-parameterisable identity and a third credential copy | Use the injected arguments or read the properties keys | `EmployeeP.java:59-69` |
| No secret or dependency scanning | Future credential commits and vulnerable coordinates go undetected | Add a pre-commit secret scan and a dependency check to the pipeline | `Jenkins` |
| No retention or review of evidence | Artefacts accumulate personal data with no expiry | Add `post` archiving with a retention window and a redaction step before publication | `Jenkins` |


### 6.4.7 References

#### 6.4.7.1 Figures Corrected After Re-Verification

Three counts stated earlier in this section were superseded by a later, exhaustive count. The corrected values are authoritative.

| Statement | Corrected value | Evidence |
|---|---|---|
| "18 `salesmanager*` and 15 `posmanager*` addresses" (§6.4.2.1) | **14 `salesmanager*` and 15 `posmanager*` well-formed mailboxes, plus four deliberately malformed addresses** — `salesm27aners@info.com`, `salesmanage28@info.com`, `posmanagerr6@info.com`, `posmanger8@info.com` — used only by the invalid-credential outline, for 33 distinct values in total | `Login.feature:65-81`; distinct-address count over `Login.feature` and `Logout.feature` |
| "module-level authorisation is effectively verified in five places" (§6.4.3.3) | **Six of the eight checks can fail** — dashboard title, post-logout title, employees title (twice), departments title, meetings title and the contact `Deleted` message; only the customers and products checks are inert | `LoginSD.java:44-46`; `LogOutSD.java:25-27`; `EmployeeStage.java:32,52,88`; `Calendar.java:44-46`; `Contacts.java:72-77` |
| "five of eight checks" in the control matrix (§6.4.6.1) | **Six of eight**, with the same two inert checks | as above |

#### 6.4.7.2 Reference Inventory

- `pom.xml` — the eight dependency coordinates (none a cryptographic, secret-management or logging library), Java 8 target, Surefire's `testFailureIgnore=true` and unbounded parallel policy, absence of a parent POM, wrapper, lockfile or deploy plugin.
- `Jenkins` — the whole CI surface: unauthenticated clone of `BalamiRR/Upgenix-QA.git`, `mvn clean test`, and the `cucumber` step with `fileIncludePattern: '**/*.json'` and all six thresholds at `-1`; no credential binding, no archiving, no `post` block.
- `README.md` — the public clone URL, the prerequisites, the stale `tags = "@LogOut"` sample, and lines 137-148 which reproduce five plaintext credential rows outside the feature files.
- `image/Jira-Test-Exectuion.png` — evidence that Jira traceability is a human screenshot step with no client, API or credential.
- `src/main/java/com/testinium/utilities/Driver.java` — the sole `WebDriver` construction point: `InheritableThreadLocal` slot (17), lazy creation with `WebDriverManager.chromedriver().setup()` (21-45), 10 s implicit wait (34, 40), the `firefox` branch that provisions the Chrome driver (37), no `default` branch, `quit()` plus slot removal (50-55), and no options, port, proxy or headless configuration.
- `src/main/java/com/testinium/utilities/ConfigurationReader.java` — the single `FileInputStream` on a CWD-relative `configuration.properties` (14), the once-per-JVM load (11-25), and the swallowed `IOException` that leaves every key `null` (21-29).
- `src/main/java/com/testinium/runners/CukesRunner.java` — the four report plugins (9-14), positional feature and glue paths (15-16), and the `@Smoke` tag expression (18) that is the harness's only scope control.
- `src/main/java/com/testinium/pages/LoginP.java` — the login form contract (`name=login`, `name=password`, `//button[.='Log in']`, `oe_main_menu_navbar`, `.alert`, `bulletPass`) and the declared-but-unused `resetPass` locator (22-23).
- `src/main/java/com/testinium/pages/SessionP.java` — the duplicate login form addressed by `id=` selectors rather than `name=`.
- `src/main/java/com/testinium/pages/EmployeeP.java` — the hard-coded `posmanager50@info.com` / `posmanager` pair inside both `login()` overloads (59-69), the second of which ignores its parameters.
- `src/main/java/com/testinium/pages/LogOutP.java` — the account menu, the `Log out` link and the post-logout warning dialog locator (20-21) used by the only negative session probe.
- `src/main/java/com/testinium/step_definitions/LoginSD.java` — credential entry (26-39), the `Odoo` title assertion (44-46), the alert assertion (49-52), the `validationMessage` assertion (54-58) and the password-masking assertion (60-63).
- `src/main/java/com/testinium/step_definitions/Session.java` — the shared background login that consumes `web.table.url`, `username` and `password` (12-18).
- `src/main/java/com/testinium/step_definitions/LogOutSD.java` — the post-logout title assertion (23-28) and the Back-button session-invalidation probe (30-34).
- `src/main/java/com/testinium/step_definitions/Hooks.java` — the single `@After` hook: in-memory PNG capture and attachment on failure (13-16), then unconditional `closeDriver()` (17); no `@Before`.
- `src/main/java/com/testinium/step_definitions/EmployeeStage.java` — the configuration-supplied dashboard navigation and page-object login (22-26, 58-64, 91-96) and three title assertions (32, 52, 88).
- `src/main/java/com/testinium/step_definitions/Sales.java` — the unsatisfiable `"Customers - " + getTitle()` comparison (31-37) and the two read-and-print steps that assert nothing (66-78, 87-96).
- `src/main/java/com/testinium/step_definitions/Inventory.java` — the discarded `getTitle().equals("Products - Odoo")` result (26-29) and the assert-free visibility reads (44, 54, 59).
- `src/main/java/com/testinium/step_definitions/Crm.java` — the pipeline writes (34-44), the hard-coded aggregate assertion (46-56), the three text assertions (58-68, 89-104, 121-130) and the `Actions` drag-and-drop (106-119).
- `src/main/java/com/testinium/step_definitions/Calendar.java` — the `Meetings - Odoo` title assertion (44-46).
- `src/main/java/com/testinium/step_definitions/Contacts.java` — the only in-scenario record deletion (61-66) and the `Deleted` assertion (72-77).
- `src/main/java/com/testinium/pages/` — the ten page objects holding all 131 `@FindBy` locators and the `PageFactory.initElements(Driver.getDriver(), this)` constructors that build a browser when a page is built.
- `src/main/java/com/testinium/step_definitions/` — the glue layer's 92 step methods, the 28 `Assert` calls and the 15 `System.out.println` calls, the latter confined to `Crm.java`, `Sales.java` and `ConfigurationReader.java`.
- `src/main/resources/features/Login.feature` — 44 credential rows across five `Examples`-bearing outlines, the five `@SalesManager` and five `@PosManager` tags, `@UPGN-286` to `@UPGN-290`, the persona-count comment at line 12, the comment-only reset-password item at line 102, and the French required-field expectation at line 89.
- `src/main/resources/features/Logout.feature` — 12 credential rows, four persona tags, `@UPGN-291`, `@UPGN-292`, and the Back-button scenario at 36-45.
- `src/main/resources/features/Contact.feature` — the personal-data fixture `&Dustin` / `Haussman` / `+99999999999` / `abcd@info.com` (16-17).
- `src/main/resources/features/EmployeeFc.feature` — the personal-name fixtures `Cristiano Ronaldo` and `Lionel Messi` (22-33) and the `@UPGN-340` to `@UPGN-344` tags.
- `src/main/resources/features/Crm.feature` — the `@Smoke` tag at line 1 and the "As a Posmanager" background at line 6.
- `src/main/resources/features/Calendar.feature`, `Inventory.feature`, `Sales.feature` — the "As a Posmanager" backgrounds at lines 5, 4 and 5, and the module steps whose assertions are analysed in §6.4.3.3.
- `src/main/resources/features/` — the ten feature files that constitute the executable specification, the credential inventory and the tag vocabulary.
- `target/cucumber.json` — the committed run record: 19 passed, 2 failed and 3 skipped statuses; the unresolved conflict markers at lines 1, 3 and 5; the `Examples`-expansion proof in a step name; the workstation path `C:\Users\furkan\AppData\Loc…`; the driver session id `69d7fe29…`; `debuggerAddress: localhost:57740`; and the absent `embeddings` array that shows the recorded run predates the screenshot attachment.
- `target/cucumber-reports.html` — the 1,440,365-byte committed report, its own conflict markers, the absence of any `image/png` embedding, and the six occurrences of the contact fixture that show report content echoes personal data.
- git commit `d56b0d0` (present only on two non-default remote branches) — `configuration.properties` with `browser=chrome`, `url=https://qa.upgenix.net/`, `web.table.url=https://qa.upgenix.net/web_table`, `EmplTitle=Employees - Upgenix`, and the plaintext `salesmanager15@info.com` / `salesmanager` pair under the comment "Test credentials (should be moved to environment variables)".
- [web] ChromeDriver *Security considerations* and Chromium's `chromedriver_server.cc` — confirmed that the driver accepts local connections only by default, that its complete switch list contains no credential or TLS option, and that access control is IP and origin allowlisting alone; this is the basis for describing the loopback driver channel as unauthenticated.
- [web] `webdrivermanager-5.1.0` shipped properties and `Config.java` — confirmed HTTPS repository URLs, the `wdm.chromeDriverVersion`, `wdm.proxy*` and mirror controls the repository leaves unset, and the absence of any checksum or signature verification; this is the basis for describing driver-binary integrity as delegated to TLS alone.
- [web] Apache Maven super POM (3.2.3 and later) and Maven Central's HTTPS-only policy — confirmed that dependency resolution to Central is HTTPS by default, which is the only transport protection on the build path.


## 6.5 Monitoring and Observability

### 6.5.1 Applicability Determination

#### 6.5.1.1 The Determination

**Detailed Monitoring Architecture is not applicable for this system.**

`org.example:testinium-qa:1.0-SNAPSHOT` (`pom.xml:7-9`) is a single-module Maven build of a Cucumber/Selenium acceptance-test harness. Its entire runtime is one JVM process that drives a local browser against an external ERP web application and writes report files to `target/`. It opens no listening socket, registers no endpoint, publishes no message, owns no datastore, and runs for minutes at a time under the control of Maven Surefire or a Jenkins stage (`pom.xml:15-32`, `Jenkins:1-17`). There is consequently no service to instrument, no availability objective to defend, no instance to scrape and no request path to trace (§6.1.1, §5.1.1).

A case-insensitive search of every tracked source, resource, build and pipeline file for `logger`, `log4j`, `slf4j`, `logback`, `prometheus`, `micrometer`, `opentelemetry`, `jaeger`, `zipkin`, `statsd`, `datadog`, `sentry`, `actuator`, `/health`, `readiness`, `liveness`, `metric`, `counter`, `timer`, `gauge`, `traceId` and `spanId` returns no monitoring or observability technology of any kind. No `Dockerfile`, compose file, Kubernetes manifest, `.github/workflows` directory or `*.yml` file is tracked, so nothing exists that a collector, agent or sidecar could attach to.

What the project does emit is an **evidence surface, not a telemetry surface**: four Cucumber report artefacts written once at the end of a run, plus console text. Section 6.5.1.2 inventories that surface, and 6.5.1.3 states the basic monitoring practices the system follows in place of a monitoring architecture. Where a monitoring concern has a genuine analogue in a test harness — run health, per-step latency, outcome ratios, failure evidence and the replay queue — that analogue is documented in full, because it is what the suite's operators actually rely on.

#### 6.5.1.2 The Observability Surface That Does Exist

| Requested concern | Finding for this repository | Recorded in |
|---|---|---|
| Metrics collection | Absent as a service concern. The only quantities emitted are Cucumber step counts and nanosecond step durations, published into report files at end of run | §6.5.2.1 |
| Log aggregation | Absent. No logging framework, no log file, no level, no timestamp, no structured format; 15 unstructured `System.out.println` calls and one `printStackTrace` | §6.5.2.2 |
| Distributed tracing | Absent. One JVM, one thread per scenario, no trace/span propagation. The only run identity is the Cucumber envelope epoch timestamp | §6.5.2.3 |
| Alert management | Absent. No notification channel of any kind, and no threshold that could raise one; every Jenkins publish threshold is `-1` | §6.5.2.4 |
| Dashboard design | One generated multi-page static HTML site plus the Jenkins build page, both produced after the run and neither live | §6.5.2.5 |
| Health checks | No probe. The nearest equivalents are three silent preconditions that fail as `NullPointerException` instead of a health signal | §6.5.3.1 |
| Performance metrics | Available and measured: per-step average, maximum and total durations, plus feature and tag durations | §6.5.3.2 |
| Business metrics | Available and measured: pass/fail/skip/pending/undefined step and scenario counts, rolled up per feature and per Jira-linked tag | §6.5.3.3 |
| SLA monitoring | No SLA, SLO, SLI, deadline or error budget is recorded anywhere. Only execution-time envelope constants exist | §6.5.3.4 |
| Capacity tracking | Absent. Thread policy is unbounded, nothing is archived, and the committed reports are stale and unusable | §6.5.3.5 |
| Incident response | Manual and undocumented. No routing, escalation, runbook, post-mortem or improvement-tracking artefact exists | §6.5.4 |

#### 6.5.1.3 Basic Monitoring Practices Followed Instead

Six practices are in force. Each is evidenced, and together they constitute the system's whole observability posture.

| Practice | What it delivers | Evidence |
|---|---|---|
| Four-plugin report pipeline | One run produces `target/cucumber-reports.html`, `target/cucumber.json`, `target/rerun.txt` and the `target/cucumber/` PrettyReports site from every executed step | `CukesRunner.java:9-14` |
| Failure evidence capture | The single `@After` hook attaches a PNG screenshot to the scenario when `scenario.isFailed()`; assertion and exception messages are written into the JSON and HTML reports | `Hooks.java:11-18`; `report-feature_1735223818.html` |
| Failure-location queue | The `rerun:` plugin records exact `file:line:column` locations of failing scenarios; `FailedTestRunner` replays exactly those locations | `CukesRunner.java:12`; `FailedTestRunner.java:11`; `target/rerun.txt` |
| CI aggregation and publication | The Jenkins `cucumber` step reads `**/*.json` from the workspace and renders per-build feature, scenario and step counts on the build page | `Jenkins:14-16` |
| Console diagnostic output | Fourteen `System.out.println` calls print actual-versus-expected values at assertion sites, plus one in the configuration loader | `Crm.java:51-52,63-64,97-98,126-127`; `Sales.java:34-35,74-75,93-94`; `ConfigurationReader.java:22` |
| Run fingerprinting | The Cucumber `meta` envelope records protocol version, engine version, JVM, operating system and CPU, and the `testRunStarted`/`testRunFinished` envelopes record epoch start and end | `target/cucumber-reports.html` (envelope stream) |

The practices this system does **not** follow are equally determinate: no metric is exposed for scraping, no log line leaves the console, no trace crosses a boundary, no threshold can page anyone, no artefact is archived or retained, and nothing observes a run while it is in progress. The remainder of this section documents what exists at that level of fidelity and marks each absence explicitly rather than inferring a capability the repository does not contain.


### 6.5.2 Monitoring Infrastructure

The monitoring infrastructure of this harness consists of one in-process collector — the Cucumber-JVM formatter event stream — and one publication surface — the Jenkins Cucumber Reports step. Nothing runs continuously, so no infrastructure exists to keep running. **Figure 6.5-1** shows the complete path from execution to reader, with the four telemetry tiers a production system would place between them drawn as the empty tiers they are.

**Figure 6.5-1 — Monitoring architecture: the single in-process collection path and the four absent telemetry tiers.**

```mermaid
flowchart LR
    EXE["Execution trigger<br/>mvn clean test, IDE run, Jenkins stage"]
    subgraph InProcess["In-process collection - one JVM"]
        ENG["Cucumber-JVM 7.2.3<br/>formatter event stream"]
        HOOK["@After hook<br/>PNG attach when scenario failed"]
    end
    subgraph Absent["Telemetry tiers - not implemented"]
        MET["Metrics exporter"]
        LOGS["Log shipper"]
        TRACE["Tracer"]
        ALERT["Alert router"]
    end
    subgraph Artefacts["target/ artefacts - flushed at end of run"]
        HTML["cucumber-reports.html"]
        JSONF["cucumber.json"]
        RERUN["rerun.txt"]
        SITE["cucumber/ PrettyReports site"]
    end
    JENK["Jenkins cucumber step<br/>fileIncludePattern **/*.json"]
    PAGE["Jenkins build page<br/>per-build history"]
    RDR(["Engineer reading a report"])
    REPLAY["FailedTestRunner<br/>replays rerun.txt"]
    EXE --> ENG
    ENG --> HTML
    ENG --> JSONF
    ENG --> RERUN
    ENG --> SITE
    HOOK --> HTML
    HOOK --> JSONF
    ENG -.->|"no exporter bound"| MET
    ENG -.->|"no framework, no sink"| LOGS
    ENG -.->|"single process, no propagation"| TRACE
    JSONF -.->|"no thresholds, no channel"| ALERT
    JSONF --> JENK
    JENK --> PAGE
    PAGE --> RDR
    SITE --> RDR
    HTML --> RDR
    RERUN --> REPLAY
    REPLAY -->|"manual relaunch"| EXE
```

#### 6.5.2.1 Metrics Collection

Collection is push-once, in-process and file-based. At the end of a run each of the four plugins configured at `CukesRunner.java:9-14` serialises the accumulated step results into its own artefact. There is no scrape endpoint, no agent, no time-series store and no cross-run aggregation: each run overwrites the previous run's files, so the collection window is exactly one run.

| Collection layer | Mechanism | Granularity emitted | Evidence |
|---|---|---|---|
| Cucumber message stream | `html:` plugin serialises every Cucumber envelope into `window.CUCUMBER_MESSAGES` | Per run: 1 `meta`, 1 `testRunStarted`, 1 `source`, 1 `gherkinDocument`, N `pickle`, N `testCase`, N `testCaseStarted`, M `testStepStarted`/`testStepFinished`, 1 `testRunFinished` | `CukesRunner.java:10`; `target/cucumber-reports.html` (59 envelopes for the CRM run) |
| Legacy JSON formatter | `json:` plugin writes feature → elements → steps with `result.status` and `result.duration` | Per step: status, duration in nanoseconds; per element: `start_timestamp`; per run: one array | `CukesRunner.java:11`; `target/cucumber.json` |
| PrettyReports aggregation | `me.jvt.cucumber.report.PrettyReports:target/cucumber` derives counts, ratios and durations | Per feature, per tag, per step implementation, plus an aggregate row | `CukesRunner.java:13`; `target/cucumber/cucumber-html-reports/` |
| Replay queue | `rerun:` plugin writes failing scenario coordinates | Per failing scenario: `file:line:column` | `CukesRunner.java:12`; `target/rerun.txt` |

Three collection defects are visible in the committed output. Counts of *authored* versus *executed* work disagree inside one artefact: the second merged run in `target/cucumber-reports.html` contains 4 `pickle` envelopes but only 1 `testCase` envelope, so the number of scenarios selected and the number executed cannot be reconciled from the report alone. Per-step wall-clock timestamps are not emitted at all — `cucumber.json` carries `start_timestamp` only per element, and the message stream carries no timestamp on `testStepStarted`. And the only run-level identity is the Cucumber epoch timestamp plus the absolute file URI of the feature file, which records the operator's local path (`file:///C:/Selenium/Testinium-QA/...` in one run, `file:///C:/Users/.../upgenix-qa/...` in the other) rather than a stable run, job or host identifier.

#### 6.5.2.2 Log Aggregation

No logging framework is on the classpath and no log file is written. `pom.xml:34-81` declares Selenium, WebDriverManager, JavaFaker, Cucumber, the PrettyReports plugin and JUnit only; there is no SLF4J binding, Log4j, Logback or `java.util.logging` configuration, and Selenium's own `java.util.logging` output is left at its default, which discards it.

| Property | Actual state | Evidence |
|---|---|---|
| Framework and levels | None. No logger is obtained anywhere; no level such as INFO, DEBUG or WARN is set or configurable | `pom.xml:34-81`; zero grep hits for `logger`/`slf4j`/`log4j`/`logback` under `src` |
| Output destinations | `System.out` only, plus one `printStackTrace` to `System.err` | `Crm.java:51-52,63-64,97-98,126-127`; `Sales.java:34-35,74-75,93-94`; `ConfigurationReader.java:22-23` |
| Line format | Free text with an interpolated value; no timestamp, level, scenario name, thread or run identifier | same lines |
| Retention | No `surefire-reports/` directory is present in `target/`, so even Surefire's captured console output is not retained as an artefact | `target/` contains only `classes/` and `cucumber/` |
| Aggregation | None. Console text is visible only in the transient console of the process that produced it, or in the Jenkins console log of that build; nothing ships it anywhere | `Jenkins:1-17` |

The consequence is a hard observability gap at the moment of failure: the fourteen `System.out.println` calls in the glue layer are the only place where actual and expected values are printed at an assertion site, and those lines appear in no artefact. `Sales.java:66-78` and `Sales.java:87-96` compute and print compared values but assert nothing at all, so for those steps the printed line is the only record that any comparison happened. The configuration loader is the single diagnostic that would explain a whole class of total run failure, and it writes one line and a stack trace before returning `null` for every key (`ConfigurationReader.java:21-24`).

#### 6.5.2.3 Distributed Tracing

Tracing is structurally unnecessary and is not implemented: no component communicates with another except by in-process call, no HTTP client is used by project code, and no trace or span identifier is generated, propagated or recorded (§6.1.2.2). The only causality chain available is Cucumber's own envelope ordering.

| Trace concept | Presence | Substitute available in the artefacts |
|---|---|---|
| Trace identifier | Absent | Run-level `testRunStarted.timestamp` epoch in `target/cucumber-reports.html` |
| Span per scenario | Absent as a span; a `testCaseStarted`/`testCaseFinished` envelope pair brackets each executed scenario | Envelope order in `target/cucumber-reports.html` |
| Span per step | Absent as a span; a `testStepStarted`/`testStepFinished` pair brackets each step and the finished envelope carries the step result | Per-step `result.duration` in `target/cucumber.json`; average, max and total duration in `overview-steps.html` |
| Propagation into the system under test | Absent | Nothing is sent to the ERP beyond browser traffic, so no downstream correlation is possible |
| Exception correlation | Present only as text | `result.error_message` on failed steps, e.g. `java.lang.AssertionError: expected:<8> but was:<89>` and the `NoSuchElementException` for xpath `//input[@id='o_field_input_125']` |

The envelope stream is therefore a single-process trace in practice, and a useful one: because `testStepStarted`/`testStepFinished` pairs are ordered and the finished envelope holds the duration, the critical path of a scenario can be reconstructed from `target/cucumber-reports.html` without any tracing library. What cannot be reconstructed is why a step took as long as it did, since no span carries the browser command, the wait that elapsed or the ERP response it was waiting on.

#### 6.5.2.4 Alert Management

There is no alert management, and — importantly — no signal that could raise an alert if there were one. A failed scenario never changes a build result, never reaches a notification channel, and never persists anywhere a monitoring system could poll.

| Alerting element | Actual state | Evidence |
|---|---|---|
| Notification channels | None. No email, SMTP, Slack, Teams, webhook, PagerDuty or Jira integration exists in the build or the pipeline | `Jenkins:1-17`; `pom.xml:15-32` |
| Build-result threshold | Disabled at the Surefire level: `testFailureIgnore=true` makes the build succeed regardless of scenario outcome | `pom.xml:25` |
| Publish-step threshold | Disabled at the pipeline level: `failedFeaturesNumber`, `failedScenariosNumber`, `failedStepsNumber`, `pendingStepsNumber`, `skippedStepsNumber` and `undefinedStepsNumber` are all `-1` | `Jenkins:14-16` |
| Consequence | A run in which every scenario fails produces a **successful** build with a green build page; the failure is visible only to a person who opens the report | §6.1.4.3, §6.5.4.1 |

The only alerting-like behaviour in the whole system is the visual status column that PrettyReports renders per feature and per tag (`Failed`, `Passed`), which becomes visible only after the report is opened. `overview-failures.html` is the dedicated failure dashboard, and in the committed tree it renders its header row with no failure rows beneath it, even though the same run recorded two failed scenarios — so even the failure view cannot be relied on as delivered.

#### 6.5.2.5 Dashboard Design

Two dashboard surfaces exist, and neither is live. The first is the PrettyReports site written to `target/cucumber/`: a self-contained multi-page static HTML tree generated at end of run. The second is the Jenkins build page, produced by the Cucumber Reports plugin from `**/*.json` and retained in Jenkins' own build history.

| Dashboard surface | Pages and content | Strength | Limitation |
|---|---|---|---|
| PrettyReports site (`target/cucumber/cucumber-html-reports/`) | 4 overview pages (features, tags, steps, failures) and 1 report page per feature and per tag | Renders offline — all assets (`bootstrap.min.css`, `jquery.min.js`, `Chart.min.js`, `moment.min.js`, `jquery.tablesorter.min.js`, Font Awesome) are vendored locally, with no CDN or network reference; four doughnut chart canvases (`features-chart`, `scenarios-chart`, `steps-chart`, `tags-chart`) and sortable tables | Generated only after the run ends; overwritten on the next run; carries no trend, baseline or threshold line |
| Single-page Cucumber HTML report (`target/cucumber-reports.html`) | Client-rendered React view over the raw envelope stream, with per-step status colouring and attached screenshots | Highest fidelity per step; contains the raw message stream and the `meta` environment fingerprint | One file, 1.4 MB, one enormous inline script; the committed copy is invalid JavaScript (see below) |
| Jenkins build page | Per-build totals of failed, pending, skipped and undefined features, scenarios and steps; the only surface with history across runs | The sole cross-run view, and the only place a trend exists | Written by the pipeline that cannot fail; no thresholds, no artefact archiving, no notification |

The site's own header exposes a configuration gap on every page: the project renders as `No Name (add projectName to cucumber-reporting.properties)`, because no `cucumber-reporting.properties` file exists in the repository. The displayed run dates — `07 Sep 2022, 15:39` and `07 Sep 2022, 18:28` — are two unrelated runs merged into one committed artefact.

**Figure 6.5-2 — Dashboard layouts: the page hierarchy of the generated report site and what each page shows.**

```mermaid
flowchart TB
    subgraph Site["PrettyReports static site - target/cucumber/cucumber-html-reports/"]
        direction TB
        OF["overview-features.html<br/>steps, scenarios, features, duration, status"]
        OS["overview-steps.html<br/>occurrences, avg, max, total, ratio"]
        OT["overview-tags.html<br/>rollup per Cucumber tag"]
        OFL["overview-failures.html<br/>failure-only view"]
        RF["report-feature_*.html<br/>one page per feature"]
        RT["report-tag_*.html<br/>one page per tag"]
        ASSETS["Vendored assets<br/>bootstrap, jquery, Chart.min.js, moment, tablesorter"]
    end
    subgraph Build["Jenkins build page"]
        JP["Cucumber reports trend<br/>counts per build"]
    end
    subgraph Single["Single-page report"]
        SR["cucumber-reports.html<br/>raw envelope stream, per-step colour, attachments"]
    end
    OF --> RF
    OT --> RT
    OF --> OS
    OF --> OFL
    OF --> JP
    OS --> JP
    RF --> SR
    ASSETS -.-> OF
    ASSETS -.-> OS
    ASSETS -.-> OT
```

Both committed copies of the single-page report are unusable as delivered: `target/cucumber-reports.html` stores two competing runs around unresolved `<<<<<<< HEAD` / `=======` / `>>>>>>> feature/Contact` markers, so `window.CUCUMBER_MESSAGES` is not valid JavaScript and the page throws a `SyntaxError` on load. `target/cucumber.json` carries the same conflict markers and cannot be parsed either, which means the Jenkins `cucumber` step would find no readable input in a checkout of this commit. Restoring the dashboard to a working state requires only regenerating the artefacts; verifying the fix requires opening them, because nothing in the build checks that a report it produced can be parsed.


### 6.5.3 Observability Patterns

The patterns below are the observability analogues that genuinely exist in a test harness: a precondition that must hold before a run can mean anything, the quantities a run reports about itself, and the bounds within which it must finish. Each is documented at the fidelity the repository supports.

#### 6.5.3.1 Health Checks

No health check, readiness probe or liveness probe exists, because nothing is listening. What a probe would establish for a service, this harness establishes — or fails to establish — through four preconditions, none of which reports a status.

| Precondition | Mechanism | Signal on failure | Evidence |
|---|---|---|---|
| Configuration resolvable | One `FileInputStream("configuration.properties")` in a static initialiser, resolved against the JVM working directory | One console line, `File is not found in the ConfigurationReader class`, plus a stack trace; every key then returns `null` and the failure surfaces later as a `NullPointerException` in `Driver`'s `switch` | `ConfigurationReader.java:11-25`; `Driver.java:27-29` |
| Browser driver available | `WebDriverManager.chromedriver().setup()` inside the first `getDriver()`; the binary is cached on the host after the first success | `WebDriverException` thrown inside the first step that needs a browser; no earlier warning | `Driver.java:31` |
| Browser selectable | `switch` on the `browser` key with `chrome` and `firefox` branches and no `default` | `null` driver returned; the `firefox` branch additionally provisions the Chrome driver, so selecting Firefox is itself a fault | `Driver.java:29-44` |
| Application reachable | `Driver.getDriver().get(ConfigurationReader.getProperty("web.table.url"))` in the shared background step, with no assertion on the loaded page | The 10 s implicit wait expires on the next element lookup; the step reports `TimeoutException` | `Session.java:12-18`; `Driver.java:34` |

The nearest thing to a health endpoint is therefore a **post-run** verdict: `testRunFinished.success` in the envelope stream (recorded as `false` for the CRM run) and the `Status` column of `overview-features.html` (recorded as `Failed` for the CRM feature and `Passed` for the Inventory feature). Both are produced after the run has ended, describe outcome rather than availability, and are consulted only by a human.

#### 6.5.3.2 Performance Metrics

The performance metrics available are per-step durations, aggregated by the PrettyReports step overview into occurrences, average, maximum, total and pass ratio. They are the only timing numbers the system emits.

| Metric | Measured value | Reading | Evidence |
|---|---|---|---|
| Slowest step implementation | `Session.user_login_to_test_other_features`: 4 occurrences, average 9.533 s, maximum 30.202 s, total 38.135 s | One re-authentication per scenario dominates the run: 38.1 s of 100.2 s total | `overview-steps.html`; `Session.java:12-18` |
| Slowest single execution | `Crm.userCanDragAndDropThePipeline`: 20.400 s for one occurrence | A gesture steered by two unconditional 2 s `Actions.pause` calls plus a 2 s `Thread.sleep` | `overview-steps.html`; `Crm.java:106-119` |
| Slowest failing step | `Crm.userCanChangeAnyUserSInformationLikeAnd`: 15.987 s before failing, ratio 0.00% | Timeout-shaped failure: the 2 s CRM wait plus repeated lookups, not a fast assertion | `overview-steps.html`; `Crm.java:70-81` |
| Fastest failing step | `Crm.userCanSeeTheTotalPrice`: 0.067 s, ratio 0.00% | An assertion failure, not a synchronisation failure | `overview-steps.html`; `Crm.java:46-56` |
| Run totals | 13 step implementations, 19 occurrences, average 5.272 s, maximum 38.135 s, total 1:40.186 | Wall-clock cost is concentrated in a handful of steps | `overview-steps.html` |
| Run envelope duration | 101.207 s (1662557845.645 → 1662557946.852) for the CRM run; 25.404 s for the merged Inventory run | The formatter-measured run is 1.0 s longer than the sum of step durations | `target/cucumber-reports.html` |
| Fixed cost floor | 61 s of unconditional waiting per full pass (17 `Thread.sleep` calls plus 4 `Actions.pause` calls); 10 s implicit wait on every lookup | Latency observed in a run is not attributable to the ERP alone | §4.9.1 |

Two limits on these metrics matter operationally. Durations are recorded per step, not per browser command, so a slow step cannot be decomposed into the wait that elapsed versus the ERP work it waited on. And no baseline, percentile or threshold exists against which a duration could be judged — the maximum of 38.135 s is recorded as a number, never compared to anything.

#### 6.5.3.3 Business Metrics

For a test harness the business metrics are the outcome ratios: how much of the suite passed, how much failed, how much never ran, and which requirement tags those outcomes belong to. These are emitted and are the most usable numbers in the repository.

| Metric | Measured value | Business meaning | Evidence |
|---|---|---|---|
| Step outcome counts, CRM feature | 14 passed, 2 failed, 3 skipped, 0 pending, 0 undefined, 19 total | Regression status of the CRM module | `overview-features.html` |
| Scenario outcome counts, CRM feature | 2 passed, 2 failed, 0 total 4 | Two of four authored CRM scenarios broken at the time of the run | `overview-features.html` |
| Suite step ratios (aggregate) | 73.68% passed, 10.53% failed, 15.79% skipped | Roughly one step in seven does not complete | `overview-features.html` |
| Tag-rollup outcome counts | `@Smoke`: 10 passed, 2 failed, 3 skipped of 15, duration 1:2.051, Status Failed; `@Dash`: 3 passed of 3, duration 5.668, Status Passed | The `@Smoke` regression gate is red; the `@Dash` print-payments path is green | `overview-tags.html` |
| Requirement traceability | Scenarios carry Jira-linked tags `@UPGN-286` to `@UPGN-292` and `@UPGN-340` to `@UPGN-344` | Per-requirement pass/fail is derivable from the tag rollup, which is the basis of the Jira test-execution report the README documents | `Login.feature`, `Logout.feature`, `EmployeeFc.feature`; `README.md:163-165` |

The traceability chain is genuine and is the strongest part of the observability design: a failing requirement can be located by tag, then by feature page, then by step, then by the assertion message, without any telemetry infrastructure. Its weakness is that the business-level rollup is computed only inside a generated HTML page, never written to a machine-readable summary, so no external system can consume the outcome ratios without parsing HTML or recomputing them from `cucumber.json`.

#### 6.5.3.4 SLA Monitoring

No service-level agreement, objective, indicator, error budget, deadline or throughput target is recorded anywhere in the repository (§4.9). Nothing measures compliance with a target because no target exists. The properties below are the closest the system comes, and each is stated as it actually stands rather than as a requirement.

| Property | Status | Value or bound | Evidence |
|---|---|---|---|
| Availability objective | Not defined | The harness has no serving path; availability would be a property of the ERP under test, not of this repository | §6.1.1 |
| Run completion deadline | Not defined, and not enforced | The Jenkins pipeline declares no `timeout`, so a hung run holds the agent until a person kills it | `Jenkins:1-17`; §4.9.4 |
| Per-step time bound | Implicit and incidental | Bounded only by the 10 s implicit wait and the 2 s to 20 s explicit waits, none of which is a target | `Driver.java:34,40`; `Crm.java:18`; `Contacts.java:15` |
| Outcome-based gate | Not defined, and deliberately defeated | `testFailureIgnore=true` plus six `-1` publish thresholds mean no outcome can fail the build, so no gate can be enforced | `pom.xml:25`; `Jenkins:14-16` |
| Evidence freshness | Not monitored | The committed reports are dated 07 Sep 2022 and are unparseable, and nothing detects that | `target/cucumber-reports.html`; `target/cucumber.json` |

What *is* measurable, and could serve as an SLA proxy without new instrumentation, is per-run wall time and per-step latency — both already emitted, at 101.207 s and 5.272 s average respectively. Turning either into an SLA would require a baseline, a threshold and a consumer of the threshold, and none of the three exists today.

#### 6.5.3.5 Capacity Tracking

No capacity metric is collected. The levers that would determine capacity are static build settings, and nothing records how close a run comes to exhausting the host.

| Capacity dimension | Actual state | Consequence | Evidence |
|---|---|---|---|
| Concurrency ceiling | `parallel=methods` with `useUnlimitedThreads=true` and the `threadCount` cap commented out | The browser count is bounded only by the host; no metric records how many browsers actually opened | `pom.xml:22-24` |
| Per-thread resource claim | One browser process and one graphical session per thread via the `InheritableThreadLocal` slot, with no headless mode | Capacity is a function of displays and RAM, and no headless fallback exists | `Driver.java:17,29-45` |
| JVM sizing | No `forkCount`, `reuseForks` or `argLine` declared | One default fork at default heap; no memory headroom is specified or observed | `pom.xml:15-32` |
| Shared-tenant pressure | Every thread and every build drives the same ERP instance with the same accounts and no data partition | Throughput saturates at the tenant, and the symptom of saturation is a timeout indistinguishable from a regression | §6.1.3.1, §4.9.3 |
| Evidence retention capacity | None. Four artefacts are overwritten on every run, nothing is archived by the pipeline, and no build retains a workspace snapshot | Historical capacity and trend data have the lifetime of a single run | `CukesRunner.java:10-13`; `Jenkins:1-17` |
| Artefact volume | 1.4 MB single-page report, plus a vendored-asset site and a JSON file per run | Trivial in volume, but never pruned and never versioned deliberately | `target/cucumber-reports.html` |


### 6.5.4 Incident Response

Incident response in this system is entirely manual and largely undocumented. The failure signal is captured precisely and then stops: it reaches no channel, turns no build red, and triggers nothing. **Figure 6.5-3** traces where the signal goes.

**Figure 6.5-3 — Alert flow: how a step failure is captured, then suppressed before any human is notified.**

```mermaid
flowchart TD
    subgraph Capture["Capture - automatic"]
        STEP["Step throws an exception"]
        RES["result.status = failed<br/>result.duration recorded"]
        HOOK["@After hook: PNG attached if scenario failed<br/>browser quit"]
        FLUSH["Four formatters flush at end of run"]
    end
    subgraph Suppress["Suppression - configured"]
        SURE["Surefire testFailureIgnore=true"]
        BUILD["Build result: SUCCESS"]
        PUB["cucumber step: six thresholds at -1"]
        NOCH["No notification channel exists"]
    end
    subgraph Manual["Manual response - human initiated"]
        OPEN["Engineer opens build page or report"]
        READ["Reads feature page, then step, then error message"]
        LOC["Reads failing location from rerun.txt"]
        REPLAY["Launches FailedTestRunner from an IDE"]
        FIX["Fixes locator, expectation, configuration or ERP data"]
        RERUN["Re-runs to verify"]
    end
    STEP --> RES
    RES --> HOOK
    HOOK --> FLUSH
    FLUSH --> SURE
    SURE --> BUILD
    BUILD --> PUB
    PUB --> NOCH
    NOCH -.->|"signal stops here"| OPEN
    OPEN --> READ
    READ --> LOC
    LOC --> REPLAY
    REPLAY --> FIX
    FIX --> RERUN
```

#### 6.5.4.1 Alert Routing

No alert is routed anywhere. Routing requires a signal that can fail, a threshold that fires and a channel that carries it; all three are absent by explicit configuration.

| Signal | Threshold applied | Route taken | Evidence |
|---|---|---|---|
| Scenario failed | `testFailureIgnore=true` absorbs it into a successful build | None. Recorded in the report and forgotten | `pom.xml:25` |
| Steps failed / skipped / pending / undefined, features failed | All six publish metrics set to `-1`, i.e. no threshold | None. The publish step cannot fail the build either | `Jenkins:14-16` |
| Failing location recorded | None | `target/rerun.txt`, which nothing reads unless a person launches `FailedTestRunner` from an IDE, since Surefire schedules only `CukesRunner` | `CukesRunner.java:12,27`; `FailedTestRunner.java:11` |
| Configuration file missing | None | One console line and a stack trace, on `System.out`/`System.err`, retained in no artefact | `ConfigurationReader.java:21-24` |
| Run hung | No pipeline `timeout` | Nothing. The agent stays held until a person intervenes | `Jenkins:1-17` |

The practical routing is therefore a *pull*, not a push: an engineer opens the Jenkins build page or the workspace report and discovers the failure by looking. `FailedTestRunner` exists as the recovery trigger but has no trigger of its own — it is not in the Surefire include list (`pom.xml:26-28`), so even a passing run never invokes it.

#### 6.5.4.2 Escalation Procedures

No escalation procedure is defined. There is no severity classification, no ownership field, no on-call rotation, no response-time commitment and no named contact anywhere in the repository — a search for `escalat`, `on-call`, `pager`, `incident`, `rto` and `rpo` across every tracked file returns nothing.

What can be reconstructed from artefacts is a single-step ladder, and it should be read as an inference from evidence rather than as a documented procedure:

| Stage | Actor | Action | Evidence for the stage |
|---|---|---|---|
| Detection | Whoever next opens the report or the build page | Reads `Status: Failed` on a feature or tag page | `overview-features.html`, `overview-tags.html` |
| Triage | Same person | Reads the failing step and its `error_message`; distinguishes an assertion failure from a locator or timeout failure by its shape | `report-feature_1735223818.html` |
| Replay | Same person | Launches `FailedTestRunner` against `target/rerun.txt` | `FailedTestRunner.java:11` |
| Defect escalation | Test owner | Files or updates the Jira issue identified by the scenario's `@UPGN-nnn` tag, which is the project's stated defect channel | `Login.feature`, `Logout.feature`, `EmployeeFc.feature`; `README.md:163-165` |
| Fix ownership | Application developer | Changes the ERP behaviour the locator or assertion depends on | §4.8.5 |

The single hard limit on this ladder is that the replay list is overwritten at the start of every run. Once a new run begins, the previous failing locations are gone, so escalation that is not acted on within one run cycle loses its fastest entry point.

#### 6.5.4.3 Runbooks

No runbook exists in the repository: no `RUNBOOK`, `CONTRIBUTING`, `docs/` or operational guide of any kind is tracked. The nearest material is the README, and it is procedurally incomplete and partly wrong.

| Documented step | Where recorded | Defect | Evidence |
|---|---|---|---|
| Prerequisites: JDK 1.8+, Maven, IntelliJ with Maven and Cucumber plugins, browser driver with class path set | `README.md:45-53` | The driver belongs to WebDriverManager at run time, so the manual instruction is obsolete and misleading | `README.md:53`; `Driver.java:31` |
| Clone and set up | `README.md:55-64` | Clone URL is `BalamiRR/Testinium-QA.git` while the pipeline clones `BalamiRR/Upgenix-QA.git` — two different repositories in the same project | `README.md:59,63`; `Jenkins:3` |
| Generate the HTML report | `README.md:157` | The flag is preceded by an en dash (`–plugin`) rather than `--`, so the command as printed does not parse | `README.md:157` |
| Generate the rerun report | `README.md:161` | Same en-dash defect | `README.md:161` |
| Run the suite | Not documented; inferred from the pipeline | `mvn clean test` is the only invocation the repository shows, and no note records that a `configuration.properties` must exist in the working directory for the suite to do anything | `Jenkins:6-12`; `ConfigurationReader.java:14` |

The de facto runbook, in the order the code actually requires, is: place `configuration.properties` containing `web.table.url`, `username`, `password` and `browser` in the working directory; run `CukesRunner` from an IDE or `mvn clean test`; open `target/cucumber/cucumber-html-reports/overview-features.html`; read the failing step's error, then the location in `target/rerun.txt`; launch `FailedTestRunner` from the IDE to replay. That sequence is documented here because it is recoverable only by reading `ConfigurationReader`, `CukesRunner`, `FailedTestRunner` and `Hooks` together — not because it is written down anywhere.

#### 6.5.4.4 Post-Mortem Processes

No post-mortem process exists and no incident record is retained. There is no template, no incident register, no ticket linkage beyond the Jira tags, and no artefact that survives the next run.

| Post-mortem input | Availability | Durability | Evidence |
|---|---|---|---|
| Failing step identity and duration | Yes | Until the next run overwrites the report | `target/cucumber.json` |
| Exception type and message | Yes, as text (`AssertionError: expected:<8> but was:<89>`; `NoSuchElementException` for xpath `//o_field_input_125`) | Until the next run | `report-feature_1735223818.html` |
| Screenshot of the failure moment | Produced by code, but not present in either committed report; the JSON contains no `embeddings` or `after` array and the HTML contains no base64 image | Not verifiable as delivered | `Hooks.java:14-15`; `target/cucumber.json`; `target/cucumber-reports.html` |
| Environment fingerprint | Yes: protocol 17.1.1, cucumber-jvm 7.2.3, OpenJDK `25.312-b07`, Windows 10, amd64 | Until the next run | `target/cucumber-reports.html` |
| Operator and host identity | Only the local absolute path embedded in the `source` URI (`C:/Selenium/Testinium-QA/…` versus `C:/Users/…/upgenix-qa/…`) | Until the next run | `target/cucumber-reports.html` |
| Which run a report belongs to | Only the epoch timestamps of `testRunStarted` and `testRunFinished`; no run, job, build or commit identifier | Until the next run | `target/cucumber-reports.html` |

The signature failure of this gap is visible in the repository itself: two runs from two different machines and two different checkouts were merged into one artefact around unresolved conflict markers, and nothing in the process noticed. A post-mortem over that artefact cannot even attribute the two halves to different commits, because no commit identifier was captured.

#### 6.5.4.5 Improvement Tracking

There is no tracked improvement process: no defect register, no backlog in the repository, no metrics baseline and no review cadence. Improvements are therefore traceable only through the defects that the committed evidence happens to document, which is enough to show what an improvement backlog would contain.

| Known defect visible in the artefacts | Observability impact | Evidence |
|---|---|---|
| Report artefacts committed with unresolved merge-conflict markers, making both `cucumber-reports.html` and `cucumber.json` unparseable | The single-page report throws `SyntaxError` and the Jenkins `cucumber` step finds no readable JSON; the whole dashboard tier is dead as committed | `target/cucumber-reports.html`; `target/cucumber.json` |
| No `cucumber-reporting.properties`, so every dashboard page reads `No Name (add projectName to cucumber-reporting.properties)` | Generated reports are unattributable to a project at a glance | `overview-features.html` |
| No `configuration.properties` in the repository | The suite degrades silently to `null` values instead of failing fast with a stated precondition | `ConfigurationReader.java:11-25`; absence of the file |
| `testFailureIgnore=true` and six `-1` publish thresholds | No failure can ever signal itself; the alerting gap cannot be closed without changing both | `pom.xml:25`; `Jenkins:14-16` |
| `firefox` branch provisions the Chrome driver and there is no `default` branch | A configuration-driven failure mode that reports as an unrelated `NullPointerException` | `Driver.java:29-44` |
| Failure screenshots are attached in code but absent from the committed reports | The strongest piece of failure evidence the system is designed to produce is unverified in practice | `Hooks.java:11-18`; absent `embeddings`/`base64` in `target/` |

The one improvement mechanism that does exist is implicit and effective: the `@UPGN-nnn` tag-per-requirement scheme makes a regression attributable to a tracked Jira issue without any additional tooling, which is the cheapest available path from a red report to an owned defect.


### 6.5.5 Metrics Definitions, Threshold Matrices and SLA Requirements

The three tables below define every metric the system emits, record the threshold that governs each signal (with the consequence of that threshold), and state the SLA position. They are the reference for anyone wiring this harness into an external monitoring system, and they are deliberately explicit about which numbers exist and which do not.

#### 6.5.5.1 Metric Definitions

Every row below is emitted by the current build with no instrumentation to add. "Source field" names the place the value is read from.

| Metric | Type | Source field | Evidence |
|---|---|---|---|
| Step outcome | Categorical: passed, failed, skipped, pending, undefined | `result.status` per step in `target/cucumber.json`; `testStepFinished` envelope in the HTML report | `target/cucumber.json`; `target/cucumber-reports.html` |
| Step duration | Gauge, nanoseconds | `result.duration` per step | `target/cucumber.json` |
| Scenario start time | Timestamp | `start_timestamp` per element | `target/cucumber.json` |
| Run start and end time | Timestamp, epoch | `testRunStarted.timestamp`, `testRunFinished.timestamp` | `target/cucumber-reports.html` |
| Run outcome | Boolean | `testRunFinished.success` | `target/cucumber-reports.html` |
| Feature outcome counts | Counter, five statuses plus total | `Passed`, `Failed`, `Skipped`, `Pending`, `Undefined`, `Total` columns per feature row | `overview-features.html` |
| Feature scenario counts | Counter, passed/failed/total | `Passed`, `Failed`, `Total` scenario columns | `overview-features.html` |
| Feature duration | Duration | `Duration` column per feature row, e.g. `1:40.186` | `overview-features.html` |
| Step outcome ratio | Percentage per status | Ratio row of the features and tags tables, e.g. `73.68%` passed | `overview-features.html` |
| Step implementation occurrences | Counter | `Occurrences` column of the steps table | `overview-steps.html` |
| Step implementation average duration | Duration | `Average duration` column, e.g. `9.533` for the login step | `overview-steps.html` |
| Step implementation maximum duration | Duration | `Max duration` column, e.g. `38.135` at the totals row | `overview-steps.html` |
| Step implementation pass ratio | Percentage | `Ratio` column, e.g. `0.00%` for both failing steps | `overview-steps.html` |
| Tag outcome rollup | Counter and duration per tag | Tag row of the tags table, e.g. `@Smoke`, `1:2.051`, `Failed` | `overview-tags.html` |
| Failing location count | Counter | Line count of `target/rerun.txt`, currently one entry: `file:src/main/resources/features/Crm.feature:9:24` | `target/rerun.txt` |
| Failure message | Text | `result.error_message` on a failed step | `target/cucumber.json`; `report-feature_1735223818.html` |
| Environment fingerprint | Text tuple | `meta.protocolVersion`, `meta.implementation`, `meta.runtime`, `meta.os`, `meta.cpu` | `target/cucumber-reports.html` |
| Console diagnostic values | Text | Fourteen `System.out.println` assertion lines | `Crm.java:51-52`; `Sales.java:74-75` |

Three properties are conspicuously absent from the list and would be required by any real monitoring integration: no step-level wall-clock timestamp (only the element's start), no host, run, build or commit identifier, and no machine-readable outcome summary — the counts and ratios exist only inside generated HTML.

#### 6.5.5.2 Alert Threshold Matrix

The matrix records the threshold actually in force for each signal. Every entry is a deliberate suppression, not an unconfigured default.

| Signal | Configured threshold | Resulting behaviour | Evidence |
|---|---|---|---|
| Scenario failure count | `failedScenariosNumber: -1` (no threshold) | Publish step never fails the build | `Jenkins:15` |
| Failed step count | `failedStepsNumber: -1` | Publish step never fails the build | `Jenkins:15` |
| Failed feature count | `failedFeaturesNumber: -1` | Publish step never fails the build | `Jenkins:15` |
| Pending and skipped steps | `pendingStepsNumber: -1`, `skippedStepsNumber: -1` | Incomplete coverage never surfaces as a build condition | `Jenkins:15` |
| Undefined steps | `undefinedStepsNumber: -1` | Unbound step text — the symptom of a broken glue path — never fails the build | `Jenkins:15` |
| Surefire test failure | `testFailureIgnore=true` | Build succeeds regardless of scenario outcome | `pom.xml:25` |
| Executed test class count | Include `**/CukesRunner*.java`, which matches no compiled test class in `target/` | A build that executes zero scenarios also succeeds | `pom.xml:26-28` |
| Run wall time | No `timeout` in the pipeline | A hung run holds the agent indefinitely | `Jenkins:1-17` |
| Step duration | None anywhere | A step 85× slower than the median passes silently | `overview-steps.html` |

For a signal to become actionable, each suppression has to be removed at the exact place below. These are the changes required, not changes that exist.

| Signal to make actionable | Blocking mechanism | Change required | Location |
|---|---|---|---|
| Scenario regression | `testFailureIgnore=true` | Set `false`, or add a post-step that inspects the report | `pom.xml:25` |
| Suite must actually run | Surefire include matches no test class | Move tests to `src/test/java` or widen the include to the compiled location | `pom.xml:26-28`, §5.2.7 |
| Publish-step gate | Six `-1` thresholds | Set numeric thresholds for failed features, scenarios and steps | `Jenkins:14-16` |
| Notification on red | No channel exists | Add a pipeline `post { failure { … } }` block or a webhook step | `Jenkins:1-17` |
| Hung-run detection | No `timeout` | Wrap the `node` block in `timeout(time: …, unit: 'MINUTES')` | `Jenkins:1` |
| Run-level evidence retention | No archiving | Add `archiveArtifacts` for `target/cucumber*.{html,json}` and `target/rerun.txt` | `Jenkins:1-17` |
| Report validity | Nothing validates the artefacts | Add a parse check of `cucumber.json` before publishing | `CukesRunner.java:11` |
| Latency regression | No duration threshold | Compare `overview-steps.html` totals against a stored baseline | `CukesRunner.java:13` |

#### 6.5.5.3 SLA Requirements

No SLA requirement is recorded for this system, and none can be met or breached, because nothing is served. The table states that position per property rather than inventing targets.

| SLA property | Requirement recorded | Status | Evidence |
|---|---|---|---|
| Service availability | None | Not applicable — no serving process, no listening socket, no endpoint | §6.1.1 |
| Response time | None | Not applicable — no request path; the ERP's response time is the app-under-test's SLA, not this repository's | §4.9.2 |
| Throughput | None | Not defined. `useUnlimitedThreads=true` means no target and no ceiling | `pom.xml:22-23` |
| Run completion deadline | None | Not defined and not enforced; no pipeline `timeout` | `Jenkins:1-17` |
| Defect-detection latency | None | Not defined. The signal never leaves the report, so latency to a human is unbounded | §6.5.2.4 |
| Error budget | None | Not defined; no SLI exists to consume one | §6.5.3.4 |
| Recovery objective (RTO/RPO) | None | No service state to restore; the unit of recovery is a re-run | §6.1.4.2 |

What the repository *does* provide is the measured envelope an SLA could be written against, should the team choose to define one. These are observations, not commitments.

| Quantity | Measured baseline | Source |
|---|---|---|
| Single `@Smoke` run wall time | 101.207 s for 19 steps, 4 scenarios, 1 feature | `target/cucumber-reports.html` |
| Per-scenario cost before module-specific sleeps | About 30 s of shared login plus 2.6 s to 3.3 s per module step | `overview-steps.html`; §4.9.2 |
| Slowest step implementation | 38.135 s total, 30.202 s maximum, login step over 4 occurrences | `overview-steps.html` |
| Fixed, unconditional delay per full pass | 61 s across 17 `Thread.sleep` calls plus 4 `Actions.pause` calls | §4.9.1 |
| Per-lookup floor | 10 s implicit wait; 2 s explicit wait in CRM and Calendar | `Driver.java:34,40`; `Crm.java:18` |

Two operational conclusions follow directly. Any future execution-time SLA shorter than roughly 40 s per authenticated scenario is unachievable without removing the 30 s login repetition and the 61 s of fixed sleeps, because those costs are independent of ERP responsiveness. And any SLA expressed in terms of "the build goes red" is unachievable until `pom.xml:25` and `Jenkins:15` stop suppressing the outcome.


### 6.5.6 References

| Path | What it established in this section |
|---|---|
| `pom.xml` | No logging, metrics, tracing or monitoring dependency among the eight declared; Surefire 3.0.0-M5 with `parallel=methods`, `useUnlimitedThreads=true`, commented `threadCount`, `testFailureIgnore=true` (line 25) and the `**/CukesRunner*.java` include (26-28); no `forkCount`, `argLine` or archiving configuration |
| `Jenkins` | The complete publication surface: three stages, `mvn clean test`, and the `cucumber` step reading `**/*.json` with all six thresholds at `-1` (14-16); no `post` block, no `timeout`, no `archiveArtifacts`, no notification |
| `README.md` | Documented prerequisites (45-53), the two report-invocation commands carrying the en-dash defect (157, 161), the Jenkins Cucumber Reports and Jira test-execution evidence (152-165), and the clone URLs that differ from the pipeline's (59, 63) |
| `src/main/java/com/testinium/runners/CukesRunner.java` | The whole collection configuration: `html:`, `json:`, `rerun:` and `PrettyReports:` plugins (9-14), feature path (15), glue scan (16) and the `@Smoke` selection (18) |
| `src/main/java/com/testinium/runners/FailedTestRunner.java` | The manual replay entry point, `features = "@target/rerun.txt"` (11), and its absence from the Surefire include |
| `src/main/java/com/testinium/step_definitions/Hooks.java` | The only failure-evidence capture: `@After` hook, `scenario.isFailed()` branch, PNG attach (13-15) and unconditional browser teardown (17) |
| `src/main/java/com/testinium/utilities/ConfigurationReader.java` | The silent configuration precondition: one `FileInputStream("configuration.properties")` (14), the printed-and-swallowed `IOException` path (21-24) and the `null`-returning accessor (27-29) |
| `src/main/java/com/testinium/utilities/Driver.java` | The three silent health preconditions: thread-local driver slot (17), `WebDriverManager.chromedriver().setup()` (31), the `browser` switch with no `default` and the Firefox branch provisioning Chrome (29-42), 10 s implicit wait (34, 40) |
| `src/main/java/com/testinium/step_definitions/Session.java` | The shared login step (12-18) measured at 30.202 s maximum, the dominant per-scenario cost |
| `src/main/java/com/testinium/step_definitions/Crm.java` | Fourteen-style console diagnostics at assertion sites (51-52, 63-64, 97-98, 126-127), the 2 s explicit wait (18) and the 20.4 s drag-and-drop with two 2 s `Actions.pause` calls (106-119) |
| `src/main/java/com/testinium/step_definitions/Sales.java` | Six console diagnostics (34-35, 74-75, 93-94), including two steps that print compared values without asserting them (66-78, 87-96) |
| `src/main/java/com/testinium/step_definitions/` | The full explicit-wait envelope: `Calendar.java:15` (2 s), `Crm.java:18` (2 s), `LoginSD.java:17`/`LogOutSD.java:13`/`EmployeeStage.java:14` (3 s), `Sales.java:17` (4 s), `Contacts.java:15`/`Inventory.java:13`/`Notes.java:19` (20 s) |
| `src/main/resources/features/` | The Jira-linked traceability tags `@UPGN-286` to `@UPGN-292` and `@UPGN-340` to `@UPGN-344`, plus `@Smoke`, `@Dash` and module tags, which are the basis of the per-tag outcome rollup |
| `target/cucumber-reports.html` | The raw envelope stream: `meta` fingerprint (protocol 17.1.1, cucumber-jvm 7.2.3, OpenJDK 25.312-b07, Windows 10, amd64), `testRunStarted`/`testRunFinished` epochs giving 101.207 s and `success:false`, two merged runs with unresolved conflict markers, and the absence of any embedded screenshot |
| `target/cucumber.json` | Per-step status and nanosecond duration, per-element `start_timestamp`, the `AssertionError: expected:<8> but was:<89>` and `NoSuchElementException` messages, and the absence of `embeddings`/`after` arrays |
| `target/rerun.txt` | The single failing location `file:src/main/resources/features/Crm.feature:9:24`, the complete replay queue as committed |
| `target/cucumber/cucumber-html-reports/` | The dashboard tier: four overview pages and per-feature/per-tag report pages, with the measured counts, ratios and durations used throughout 6.5.3 and 6.5.5, the four chart canvases, the vendored asset set, and the `No Name (add projectName to cucumber-reporting.properties)` metadata gap |
| `target/` | Absence of `surefire-reports/`, showing that even Surefire's console capture is not retained |
| `image/Jenkins-Cucumber-Reports.png`, `image/Jira-Test-Exectuion.png` | The only artefacts documenting the CI dashboard and the Jira defect-escalation channel, referenced from `README.md:153,165` |


## 6.6 Testing Strategy

### 6.6.1 Testing Approach

#### 6.6.1.1 Applicability Determination

**A Detailed Testing Strategy for this system's own source code is not applicable.** The deliverable of `org.example:testinium-qa:1.0-SNAPSHOT` (`pom.xml:7-9`) is not an application that needs to be tested — it *is* the regression test suite. Its 25 Java files (1,643 lines) and 10 Gherkin specifications (479 lines) contain a Cucumber/Selenium harness whose entire purpose is to exercise an external ERP web application (§1.2, §5.1). There is no domain model, no business rule, no service, no persistence layer and no state machine of its own to unit-test, and the repository contains no `src/test` tree, no `@Test` method, no mocking library, no coverage tool and no test-data fixture of any kind.

What the section therefore documents is the testing strategy the repository **implements** for the ERP under test, at the fidelity the repository evidences — plus an explicit record of the internal-code testing that would be required before the harness itself could be trusted as an oracle. Where a conventional practice has no implementation here, that absence is stated rather than inferred.

| Layer | Implementation in this repository | Evidence |
|---|---|---|
| Unit testing | None. JUnit 4.13.2 is on the classpath only as the runner host and assertion library | `pom.xml:71-75`; zero `@Test` declarations repo-wide |
| Integration testing | None as an internal practice. The suite integrates only through the browser against the live ERP | `Driver.java:21-45`; §6.6.1.3 |
| End-to-end testing | The substantive practice: 87 browser-driven scenarios across 10 features | `src/main/resources/features/`; §6.6.1.4 |
| Performance testing | None. No load tool; only per-step durations emitted by the Cucumber formatters | `pom.xml:34-81`; §6.6.3.3 |
| Security testing | Informal and negative-path only: three credential-rejection scenarios, a password-masking check and a post-logout back-navigation check | `Login.feature:58-99`; `Logout.feature:44-60`; §6.6.1.6 |
| Contract / API testing | None. No HTTP client, no `RestAssured`, no schema validation | zero grep hits for `restassured`, `HttpClient`, `okhttp` |
| Accessibility testing | None. No axe, no `Pa11y`, no screenshot differencing | repository census |

**Toolchain in force.** Every tool below is declared in `pom.xml` and reachable from the harness; the versions are exactly as written, none of them managed by a parent POM (there is no `<parent>`).

| Tool | Version | Role in the suite | Evidence |
|---|---|---|---|
| Cucumber-JVM (`cucumber-java`) | 7.2.3 | Parses Gherkin, binds step text to glue, drives execution, raises formatter events | `pom.xml:53-58` |
| Cucumber-JUnit | 7.2.3 (`test`) and 7.3.4 (compile) | `@RunWith(Cucumber.class)` bridge that makes a feature set look like a JUnit 4 test class | `pom.xml:59-65,76-80` |
| JUnit | 4.13.2 | Runner host and the suite's only assertion API (`org.junit.Assert`, 28 call sites) | `pom.xml:71-75` |
| Selenium WebDriver (`selenium-java`) | 3.141.59 | All browser interaction: `By` locators, `Actions`, `WebDriverWait`, `TakesScreenshot` | `pom.xml:36-40`; `Driver.java:4-9` |
| WebDriverManager | 5.1.0 | Resolves and caches the browser driver binary at run time | `pom.xml:41-46`; `Driver.java:31,37` |
| PrettyReports (`me.jvt.cucumber:reporting-plugin`) | 7.2.0 | Multi-page HTML report site under `target/cucumber` | `pom.xml:66-70`; `CukesRunner.java:13` |
| Maven Surefire | 3.0.0-M5 | Test-class scanning, thread policy, failure policy | `pom.xml:17-32` |
| JavaFaker | 1.0.2 | Declared for synthetic data generation; **zero references** in any source file | `pom.xml:47-52`; no `Faker` import repo-wide |

Two anomalies in that table are load-bearing, not cosmetic. `io.cucumber:cucumber-junit` is declared twice — 7.2.3 with `<scope>test</scope>` and 7.3.4 with no scope — so Maven resolves one version for the coordinate and the harness runs a 7.3.4 JUnit bridge against a 7.2.3 `cucumber-java` engine, while the committed report's `meta` envelope records `cucumber-jvm 7.2.3`; the effective pairing is therefore ambiguous and version-dependent. And JavaFaker, the only dependency whose purpose is test-data generation, is dead weight: every value the suite feeds the ERP is a literal in Gherkin or in Java.

#### 6.6.1.2 Unit Testing

**Frameworks and tools.** There is no unit-test framework in use. JUnit appears in two roles only: `@RunWith(Cucumber.class)` on the two runner classes (`CukesRunner.java:7`, `FailedTestRunner.java:8`), and `org.junit.Assert` as the oracle inside step definitions 28 times. No `@Test`, `@Before`, `@BeforeClass` or `@Rule` exists anywhere; the single `org.junit.After` usage is Cucumber's hook annotation imported from JUnit in `Hooks.java:5`.

**Test organization structure.** The suite is organized in the classic three-layer BDD shape, but every layer sits under `src/main`, which has a direct mechanical consequence: Maven compiles the harness on every `compile` phase, and Surefire — which scans `target/test-classes` — has no test tree to scan.

| Layer | Location | Size | Responsibility |
|---|---|---|---|
| Feature specifications | `src/main/resources/features/` | 10 files, 479 lines | Gherkin scenarios, tags, `Background`, inline `Examples` data |
| Step definitions (glue) | `src/main/java/com/testinium/step_definitions/` | 10 classes + `Hooks`, 92 methods | Translate steps into page-object calls and assertions |
| Page objects | `src/main/java/com/testinium/pages/` | 10 classes | `@FindBy` locators, `PageFactory` binding, two ad-hoc `login()` helpers |
| Runners | `src/main/java/com/testinium/runners/` | 2 classes | Execution entry points and formatter configuration |
| Utilities | `src/main/java/com/testinium/utilities/` | 2 classes | `ConfigurationReader` (properties) and `Driver` (browser lifecycle) |

The glue scan is `glue = "com/testinium/step_definitions"` (`CukesRunner.java:16`), one flat package with no shared-steps module, so all 92 step phrases live in a single global namespace and reuse happens by textual coincidence: `Contact.feature:13` and `Notes.feature:25` both resolve `User clicks save button`, which is implemented once in `Notes.java:44`. A `{string}` wildcard in `Contacts.java:36` (`User enters {string}`) sits in the same namespace as the more specific `User enters {string} and {string}` (`Contacts.java:41`) and `User enters {string} username` (`LoginSD.java:26`); today the phrases stay disjoint, but any new step phrased as `User enters "..."` resolves ambiguously.

**Mocking strategy.** None exists, and none is possible without refactoring. Every page object binds its locators to the live driver in its constructor (`PageFactory.initElements(Driver.getDriver(), this)` in all 10 page classes), and `Driver` is a private-constructor static singleton over an `InheritableThreadLocal<WebDriver>` (`Driver.java:13-17`) with no setter for an alternative driver. There is no interface, no injection point and therefore no seam at which a stub browser or a stub configuration could be substituted. The one attempt at a data seam is defective: `EmployeeP.java:65-69` declares `login(String inputLogin, String inputPass)` but sends the hardcoded `posmanager50@info.com` / `posmanager` in both parameters' place, so its arguments are inert.

**Code coverage requirements.** None are configured or measured. `pom.xml:15-32` declares exactly one build plugin (Surefire); there is no JaCoCo, Cobertura or PIT plugin, no `jacoco.exec`, and no coverage threshold in the build or the pipeline. Measured coverage of the harness's own classes is therefore 0%. The only coverage concept the repository does implement is *requirement* coverage through Jira-linked tags — 12 distinct requirement tags (`@UPGN-286` to `@UPGN-292`, `@UPGN-340` to `@UPGN-344`) attached to 11 of the 34 scenario declarations; the remaining 23 declarations (all of Calendar, Contact, CRM, Inventory, Notes, Sales and Session) carry no requirement identity at all.

**Test naming conventions.** Three conventions coexist, and they are the de facto standard because nothing enforces them.

| Artefact | Convention observed | Examples |
|---|---|---|
| Feature file name | `Module.feature`, title-cased; two exceptions | `Crm.feature`, `Inventory.feature`; exceptions `EmployeeFc.feature`, and `Contact.feature` whose `Feature:` title reads `Testinium app Inventory feature` (`Contact.feature:1-2`) |
| Scenario title | Behaviour sentence, usually prefixed `Verify that` or `User can` | `Verify that the user can create a new contact` (`Contact.feature:8`); `User can drag and drop the pipeline` (`Crm.feature:26`) |
| Step-definition method | `snake_case` in 5 classes, `camelCase` in 5 | `user_should_see_the_dashboard()` (`LoginSD.java:41`); `userCanSeeTheTotalPrice()` (`Crm.java:46`) |
| Page-object field | UI-derived noun, `camelCase` | `createPipeline` (`CrmP.java:35`), `bulletPass` (`LoginP.java:32`) |

Step text itself follows no controlled vocabulary: 92 independently worded phrases cover roughly 40 distinct interactions, so `User click on day button` (`Calendar.java:23`), `User clicks create button` (`Inventory.java:31`) and `User clicks the create button` (`Contacts.java:23`) are three spellings of one action.

**Test data management.** Data is authored inline and is never generated, seeded or cleaned up.

| Data class | Where it lives | Lifecycle | Evidence |
|---|---|---|---|
| Account credentials | `Examples` tables — 48 rows in `Login.feature`, 12 in `Logout.feature`, plus one hardcoded pair in `EmployeeP.login()` | Committed in plaintext; reused across every run | `Login.feature:20-54,65-81`; `Logout.feature:22-33`; `EmployeeP.java:59-63` |
| Business inputs | Literal arguments in glue or Gherkin tables: `Lucas`, `IBM`, `Albania`, `Test`, `&Dustin`, `Sterling`, `Hello My Friends` | Fixed per run; no randomization, no uniqueness token | `Sales.java:44-51`; `Inventory.java:49`; `EmployeeStage.java:102`; `Calendar.java:192` |
| Pre-existing tenant records | Assumed present in the ERP: pipeline records `data-id='1'`/`'2'`, customer `&CC`, note `BDD Approach Framework with Cucumber`, state option `ui-id-30`, the 29th calendar cell | Must exist before the run; created by no code in the repository | `CrmP.java:37-43,64-70,88`; `NotesP.java:35-41`; `SalesP.java:47`; `CalendarP.java:40` |
| Configuration | `configuration.properties` in the JVM working directory: `browser`, `web.table.url`, `url`, `username`, `password`, `EmplTitle` | Not committed; read once into a static `Properties`; a missing file yields `null` for every key | `ConfigurationReader.java:11-25`; keys at `Driver.java:27`, `LoginSD.java:22`, `Session.java:14-16`, `EmployeeStage.java:24,31` |

#### 6.6.1.3 Integration Testing

**Service integration test approach.** The suite has no in-process integration layer. Its only integration is the browser-to-ERP channel, and every functional area is reached exclusively through that channel. The table records what each feature actually integrates with.

| Feature | ERP surface exercised | Scenarios authored | Requirement tag |
|---|---|---|---|
| `Login.feature` | Authentication form, dashboard landing, field validation messages | 48 | `@UPGN-286` to `@UPGN-290` |
| `Logout.feature` | User menu, session termination, browser-history guard | 12 | `@UPGN-291`, `@UPGN-292` |
| `Calendar.feature` | Calendar module, day/week/month views, event CRUD | 4 | none |
| `Contact.feature` | Contacts module, create/edit/delete, print-to-PDF | 4 | none |
| `Crm.feature` | CRM pipeline, kanban drag-and-drop, customer creation, print | 4 | `@Smoke` |
| `EmployeeFc.feature` | Employees, Badges, Challenges, Goals History, Departments stages | 4 | `@UPGN-340` to `@UPGN-344` |
| `Inventory.feature` | Products list, product form, required-field rejection | 4 | none |
| `Notes.feature` | Notes module, tag capture, stage move | 3 | none |
| `Sales.feature` | Customers form, state/country sub-form, search, required-field rejection | 3 | none |
| `Session.feature` | Shared login precondition used by 9 other features | 1 | none |

**API testing strategy.** None. No project code issues an HTTP request: there is no `HttpClient`, `okhttp`, `RestAssured` or WebSocket client, and no schema or contract assertion anywhere. The ERP's own RPC endpoints are exercised only indirectly, by whatever the browser emits when a page action is performed. As a result no test can distinguish an ERP service-layer defect from a presentation-layer defect, and no response payload is ever inspected.

**Database integration testing.** None, and impossible as structured: no JDBC driver, no connection string, no ORM and no SQL in the repository. Data assertions are made only against rendered DOM values, for example `Integer.parseInt(crm.totalPrice.getText()) + 8` compared to a literal `89` (`Crm.java:48-54`). Because the assertion re-derives its expectation from the screen it is checking, it cannot detect a persisted-data defect that renders consistently — which is precisely the class of failure it returned: `expected:<8> but was:<89>`.

**External service mocking.** None is used, and the design leaves no place to insert one. Three external dependencies are hard-required at run time, each failing late and opaquely: the ERP itself at the URL in `configuration.properties` (`Session.java:14`), the browser driver binary that WebDriverManager downloads on first use (`Driver.java:31,37`), and a graphical display, since no `ChromeOptions` headless flag is ever set. There is no WireMock, no stub server, no record/replay proxy and no service virtualization tier, so the suite is a pure live-system regression harness: it cannot run offline, in a pipeline without network access, or against a recorded baseline.

**Test environment management.** The environment is a single execution host, and its preconditions are implicit.

| Precondition | Required value or source | Failure symptom | Evidence |
|---|---|---|---|
| Configuration file present | `configuration.properties` in the JVM working directory with `browser`, `web.table.url`, `url`, `username`, `password`, `EmplTitle` | One console line, `File is not found in the ConfigurationReader class`, then `null` keys and a `NullPointerException` in the `Driver` switch | `ConfigurationReader.java:11-25`; `Driver.java:27-29` |
| Browser selectable | `browser` set to `chrome` or `firefox`; no `default` branch exists | `getDriver()` returns `null` and the first page-object constructor throws | `Driver.java:29-44` |
| Driver binary available | WebDriverManager cache, or outbound HTTPS on first run | `WebDriverException` inside the first step | `Driver.java:31,37` |
| Display available | A real graphical session | Browser launch failure; no headless fallback exists | `Driver.java:32`; absence of `ChromeOptions` |
| ERP reachable and pre-seeded | Live tenant containing customer `&CC`, pipeline records `data-id='1'`/`'2'`, note titles, `ui-id-30` state option | `NoSuchElementException` on a locator, indistinguishable from a product regression | `CrmP.java:25,37,88`; `NotesP.java:35-41`; `SalesP.java:47` |

No per-environment profiles, no YAML, no container image, no Selenium Grid and no capability matrix exist; `pom.xml` carries only `browser` as an indirect switch and `Jenkins` carries no environment parameters (`Jenkins:1-17`). **Figure 6.6-1** shows the resulting architecture: one host, one JVM, one browser per thread, and a live tenant behind it.

**Figure 6.6-1 — Test environment architecture: the single-host execution envelope and its external dependencies.**

```mermaid
flowchart TB
    subgraph Host["Execution host: developer workstation or Jenkins agent"]
        MVN["Maven 3 + Surefire 3.0.0-M5<br/>JVM 8+"]
        CFG["ConfigurationReader<br/>reads configuration.properties from CWD"]
        GLUE["Step definitions + Hooks"]
        DRV["Driver singleton<br/>InheritableThreadLocal WebDriver"]
        BR["Chrome or Firefox<br/>real window, no headless mode"]
        WDM["WebDriverManager 5.1.0<br/>driver binary cache"]
        ART["target artefacts<br/>cucumber-reports.html, cucumber.json,<br/>rerun.txt, cucumber/"]
    end
    ERP["ERP under test<br/>web.table.url, Odoo web UI"]
    SEED[("Pre-seeded tenant records<br/>customers, pipelines, notes, employees")]
    MVN --> CFG
    MVN --> GLUE
    CFG --> DRV
    GLUE --> DRV
    DRV --> BR
    WDM -.->|"provisions binary on first lookup"| DRV
    GLUE --> ART
    BR <-->|"HTTPS DOM interaction"| ERP
    ERP --- SEED
```

#### 6.6.1.4 End-to-End Testing

**E2E test scenarios.** The authored scope is 87 executable scenarios derived from 34 scenario declarations and 21 `Examples` blocks. The executed scope is far smaller: `CukesRunner` filters on `tags = "@Smoke"` (`CukesRunner.java:18`) and `@Smoke` appears on exactly one feature (`Crm.feature:1`), so an ordinary, unfiltered run of the project's only wired runner executes 4 of the 87 scenarios. The committed evidence confirms both halves of that statement — the `@Smoke` run recorded 4 scenarios and 19 steps across one feature, and the second merged run recorded 1 scenario and 5 steps against `Contact.feature`.

| Coverage dimension | Authored | Notes |
|---|---|---|
| Features | 10 | One per functional area plus a shared-login feature |
| Executable scenarios | 87 | Login 48, Logout 12, Calendar 4, Contact 4, Crm 4, Employee 4, Inventory 4, Notes 3, Sales 3, Session 1 |
| Scenarios selected by the wired runner | 4 | `@Smoke` on `Crm.feature` only |
| Requirement-tagged declarations | 11 of 34 | 23 carry no Jira identity |
| Negative-path scenarios | 5 | Invalid credentials ×2 declarations, empty field, blank product name, blank customer |

**UI automation approach.** A page-object model with `PageFactory`-annotated locators is the whole interaction strategy. Synchronization is layered but inconsistent: a 10-second implicit wait applied once per driver (`Driver.java:34,40`), an explicit `WebDriverWait` constructed per glue class at 2 s (`Calendar.java:15`, `Crm.java:18`), 3 s (`LoginSD.java:17`, `LogOutSD.java:13`, `EmployeeStage.java:14`), 4 s (`Sales.java:17`) or 20 s (`Contacts.java:15`, `Inventory.java:13`, `Notes.java:19`), plus 17 unconditional `Thread.sleep` calls and 4 `Actions.pause` calls. Synchronization cost is therefore neither uniform nor observable per step (§6.5.3.2).

| Interaction concern | Implementation | Consequence | Evidence |
|---|---|---|---|
| Locator stability | 12 Odoo-generated `o_field_input_NNN` ids, 28 ordinal-indexed xpath fragments, 3 absolute `/html/body/...` paths, 8 `data-id` snapshots | A DOM regeneration changes the id and the step fails as `NoSuchElementException`; observed in the committed run | `CrmP.java:52,55`; `CalendarP.java:61,67`; `EmployeeP.java:56`; `CrmP.java:94`; committed failure on `//input[@id='o_field_input_125']` |
| Oracle strength | 28 `Assert` calls across 8 of 10 glue classes; `Inventory.java` asserts nothing (results of `isDisplayed()` and `getTitle().equals()` discarded); two `Sales.java` steps print compared values without asserting | Steps that cannot fail silently report pass; `Inventory.feature` is effectively smoke-only | `Inventory.java:28,44,54,59`; `Sales.java:66-78,87-96` |
| Failure evidence | `@After` hook attaches a PNG when `scenario.isFailed()` | Designed correctly, but neither committed report contains an embedding | `Hooks.java:11-18`; absent `embeddings` in `target/cucumber.json` |
| Assertion deriving its own expectation | `Crm.java:48` adds 8 to the on-screen total and compares to a literal | Expectation and actual come from the same source; the recorded failure was `expected:<8> but was:<89>` | `Crm.java:46-56` |
| Order dependence | `Contact` delete/edit and `Employee` edit reuse records created by earlier scenarios; `EmployeeStage.java:98` opens the first kanban card and renames it to `Sterling` | Scenarios cannot be reordered, retried in isolation or run in parallel without data collisions | `Contact.feature:8-36`; `EmployeeStage.java:91-105` |

**Test data setup and teardown.** There is no `@Before` hook of any kind. Setup is performed inside each feature's `Background`, which either navigates and logs in through the UI (`Login.feature:10`, `Logout.feature:10`) or calls the shared `Session.user_login_to_test_other_features()` step (`Crm.feature:7`, `Calendar.feature` Background, `Contact.feature:5`, `Inventory.feature` Background, `Notes.feature` Background, `Sales.feature` Background). Teardown is a single `@After` method that screenshots a failed scenario and quits the browser (`Hooks.java:11-18`). No ERP record created by a test is ever deleted, no database is reset, and no run-level fixture is provisioned — so the tenant accumulates residue on every execution, and the "pre-existing record" assumptions listed in §6.6.1.2 decay as it does.

**Figure 6.6-2** traces where test data actually comes from and where it ends up.

**Figure 6.6-2 — Test data flow: from committed literals and tenant seed state to assertions, with no cleanup path.**

```mermaid
flowchart LR
    subgraph Authored["Authored data, committed to git"]
        EX["Examples tables<br/>60 credential rows"]
        LIT["Literal arguments in glue<br/>Lucas, IBM, Albania, Sterling"]
        UTIL["EmployeeP.login()<br/>hardcoded posmanager50@info.com"]
    end
    subgraph Env["Environment-provided data"]
        CFGP["configuration.properties<br/>url, username, password, browser"]
        SEED["Pre-seeded ERP records<br/>data-id 1 and 2, '&CC', note titles"]
    end
    subgraph Consume["Consumed by"]
        STEP["Step definitions and page objects"]
        ORACLE["28 Assert call sites"]
    end
    NEW["Records created through the UI<br/>pipeline, contact, product, employee, note, customer"]
    RESIDUE[("Residual tenant data<br/>no cleanup hook exists")]
    EX --> STEP
    LIT --> STEP
    UTIL --> STEP
    CFGP --> STEP
    STEP --> NEW
    SEED --> ORACLE
    NEW --> ORACLE
    NEW --> RESIDUE
```

**Performance testing requirements.** No performance, load, stress, soak or scalability test exists or can exist in this architecture: there is no JMeter, Gatling, k6 or Locust artefact, no thread-ramp configuration, and no target to load. What the suite does measure is per-step wall time, emitted by the Cucumber formatters and aggregated by PrettyReports, and those numbers are the only performance baseline available.

| Measured quantity | Committed value | Where recorded |
|---|---|---|
| `@Smoke` run wall time | 101.207 s for 4 scenarios, 19 steps (report row `1:40.186`) | `target/cucumber-reports.html`; `overview-features.html` |
| Dominant per-scenario cost | Shared login step: 4 occurrences, average 9.533 s, maximum 30.202 s | `overview-steps.html` |
| Slowest single step | `Crm.userCanDragAndDropThePipeline`: 20.400 s, driven by two 2 s `Actions.pause` calls plus a 2 s `Thread.sleep` | `overview-steps.html`; `Crm.java:106-119` |
| Fixed, unconditional delay | 61 s per full pass: 17 `Thread.sleep` calls plus 4 `Actions.pause` calls | §4.9.1 |
| Per-lookup latency floor | 10 s implicit wait; 2 s explicit wait in CRM and Calendar; 20 s in three glue classes | `Driver.java:34,40`; `Crm.java:18`; `Contacts.java:15` |

Any performance threshold written against this harness would have to be a *harness* threshold (total run time, login-step cost), not an application threshold, because scenario duration is dominated by fixed waits: a run cannot complete meaningfully faster than roughly 40 s per authenticated scenario even if the ERP answered instantly.

**Cross-browser testing strategy.** Only two browsers are contemplated and only one is functional.

| Browser | Support in code | Status | Evidence |
|---|---|---|---|
| Chrome | `WebDriverManager.chromedriver().setup()` then `new ChromeDriver()` | Functional; the only configuration exercised in the committed evidence (`chrome=105.0.5195.102`) | `Driver.java:29-35`; `overview-failures.html` |
| Firefox | `new FirefoxDriver()` guarded by a branch that provisions the **Chrome** driver and never calls `geckodriver` | Broken: selecting `firefox` produces a driver/browser mismatch | `Driver.java:36-41` |
| Edge, Safari, headless, remote | Absent | Not selectable; no `ChromeOptions`, no `Capabilities`, no Grid or `RemoteWebDriver` | repository census; `Driver.java:29-45` |

There is no browser matrix in the build, no capability parameters, and no parallel cross-browser execution. A "cross-browser strategy" therefore does not exist in this repository beyond a `switch` with two branches, one of which is defective; the honest statement is that only Chrome has ever been shown to work.

#### 6.6.1.5 Test Strategy Matrix

The matrix maps each functional area to the layer that actually covers it, the oracle it relies on and its automation status. "Oracle" names what would fail if behaviour regressed, which is the property that distinguishes a test from a script.

| Functional area | Layer reachable | Oracle in force | Automation status |
|---|---|---|---|
| Authentication (`Login.feature`) | End-to-end only | Page title equals `Odoo`; `.alert` visible on rejection; `validationMessage` equals `Veuillez renseigner ce champ.`; password field `type` equals `password` | Automated, untagged by runner |
| Session termination (`Logout.feature`) | End-to-end only | Login page title after logout; warning dialog after back-navigation | Automated, untagged by runner |
| CRM (`Crm.feature`) | End-to-end only | Total-price arithmetic; pipeline title equality; drag-and-drop target title | Automated, the only `@Smoke` area |
| Calendar (`Calendar.feature`) | End-to-end only | Rendered `Meetings (Month D, YYYY)` header string built from `data-month`/`data-year` attributes | Automated |
| Contacts (`Contact.feature`) | End-to-end only | `Deleted` text; print action executed with no assertion | Automated, one step without oracle |
| Employees (`EmployeeFc.feature`) | End-to-end only | `Employee created` message visible; stage titles | Automated |
| Inventory (`Inventory.feature`) | End-to-end only | **None** — `isDisplayed()` results discarded | Automated but non-asserting |
| Notes (`Notes.feature`) | End-to-end only | `Note created` message; `Today` column text | Automated |
| Sales (`Sales.feature`) | End-to-end only | One title assertion in `userClickCustomersButton`; search and error steps print only | Automated, two steps without oracle |
| Harness utilities (`Driver`, `ConfigurationReader`) | Unit-testable in principle | None | Untested |

Two structural consequences follow. First, every module is covered at exactly one layer, so a failure is always reported as an end-to-end failure regardless of whether the defect is in the ERP's presentation, service or data layer — triage cost is paid in every failure (§6.5.4.2). Second, the two utility classes are the only code in the repository with real branch logic (`Driver.java:29-42` has a two-branch `switch` and a thread-local lifecycle; `ConfigurationReader.java:11-25` has an I/O error path), and they are the only code that no test executes deliberately — which is why the Firefox defect and the missing-configuration path were never caught.

#### 6.6.1.6 Security Testing Requirements

No security testing tool is present: no OWASP ZAP, no dependency vulnerability scanner, no static analysis, no secret scanner, no TLS or header assertion. Security coverage is limited to what five negative-path scenarios happen to touch, and the suite itself introduces a security exposure.

| Security concern | Coverage that exists | Gap | Evidence |
|---|---|---|---|
| Credential rejection | Two declarations (10 example rows) assert an error alert for wrong username or wrong password | No lockout, throttling, timing or audit-log assertion | `Login.feature:57-81`; `LoginSD.java:49-52` |
| Empty-field handling | One declaration asserting the browser's own `validationMessage` | Client-side only; server-side validation is never exercised | `Login.feature:84-99`; `LoginSD.java:54-58` |
| Credential masking | One declaration asserting the password input's `type` is `password` | No assertion on autocomplete, no check in any other form | `Login.feature:105-118`; `LoginSD.java:60-63` |
| Session invalidation | One declaration asserting a warning after browser back-navigation post-logout | No cookie, token or session-fixation check | `Logout.feature:37-60`; `LogOutSD.java:29-33` |
| Role authorization | `@SalesManager` and `@PosManager` tags parameterise credentials for two roles | Roles are never used as an authorization oracle: no scenario asserts that a PosManager is denied a SalesManager action | `Login.feature:20,37`; `Logout.feature:22,29` |
| Secret handling in the repository | None | 60 credential rows are committed in plaintext across `Login.feature` and `Logout.feature`, and `EmployeeP.java:59-69` hardcodes a further account; `configuration.properties` (correctly uncommitted) is the only externalized secret | `Login.feature:20-54`; `Logout.feature:22-33`; `EmployeeP.java:59-68` |

The requirement that follows is a precondition rather than an existing capability: before this suite is pointed at any tenant holding real data, its credential material must move out of Gherkin into `configuration.properties` or a secret store, because the 60 committed rows are a working set of tenant logins, and the pipeline clones a public repository to obtain them (`Jenkins:3`).

#### 6.6.1.7 Example Test Patterns

The three patterns below are the repository's own conventions, reproduced as they are so new work matches what exists rather than an ideal the codebase does not follow.

**Pattern 1 — Feature with a shared login background and one module tag.** This is the shape of every module feature (`Crm.feature:1-14`, `Calendar.feature:1-9`, `Contact.feature:1-14`).

```gherkin
@Smoke
Feature: Testinium app CRM Module
  Background:
    Given User login to test other features
  Scenario: User can create pipeline in the displayed dashboard
    When User click on the crm dashboard
```

**Pattern 2 — `Scenario Outline` with role-tagged `Examples`.** Two example tables under one outline, each carrying the role tag, is how role variation is expressed (`Login.feature:14-54`; the same outline in `Logout.feature:16-33`).

```gherkin
@UPGN-286
Scenario Outline: Users log in with valid credentials
  When User enters "<username>" username
  @SalesManager
  Examples: SalesManager's username and password
    |salesmanager7@info.com |salesmanager|
```

**Pattern 3 — Glue method: wait, act, assert, with the diagnostic print retained.** Every asserting step follows this order; `Crm.java:58-68` and `LoginSD.java:41-47` are the two cleanest instances.

```java
@Then("User can see new pipeline")
public void userCanSeeNewPipeline() {
    String actualName = crm.findTitleTest.getText();
    Assert.assertEquals("test", actualName);
}
```

The pattern a new step should *not* copy is the non-asserting one that pervades `Inventory.java:42-60` and `Sales.java:87-96`: a `then` step whose body evaluates `isDisplayed()` or `getText()` and discards the result cannot fail, so it inflates the pass count without testing anything. Adding `Assert.assertTrue(...)` at those four `Inventory` sites and two `Sales` sites is the single highest-value change available to the suite's oracle strength.

### 6.6.2 Test Automation

#### 6.6.2.1 Execution Pipeline and Automated Test Triggers

Three invocation paths exist and only one of them is defined in the repository. The Jenkins script contributes `stage('Clone code')` → `stage('Run tests')` → `stage('Generate report')` (`Jenkins:2-16`); nothing else — no `triggers` block, no `cron`, no `pollSCM`, no GitHub webhook and no pull-request job — so the repository does not define *when* a run starts, only what a run does once started.

| Trigger | What executes | Selection applied | Evidence |
|---|---|---|---|
| `mvn clean test` on the Jenkins agent | Surefire 3.0.0-M5 over the compiled tree | None reaches Cucumber: the include `**/CukesRunner*.java` names a `.java` suffix, while Surefire matches compiled class files under `target/test-classes`, a directory the build never creates because no `src/test` tree exists | `Jenkins:6-12`; `pom.xml:26-28`; `target/` contents |
| IDE run of `CukesRunner` | Cucumber-JVM 7.2.3 over all 10 feature files | `tags = "@Smoke"`, i.e. `Crm.feature` only | `CukesRunner.java:15-18` |
| IDE run of `FailedTestRunner` | Cucumber-JVM replay of the locations in `target/rerun.txt` | Whatever failed last run; no tag filter and no plugins | `FailedTestRunner.java:9-12` |

The first path is the intended continuous-integration path and the one the repository cannot currently demonstrate: because the include pattern cannot match a class file, a Surefire-driven run selects zero tests, and `testFailureIgnore=true` (`pom.xml:25`) ensures the empty selection still produces a successful build. The consequence is recorded in §3.6.2 and §6.5.5.2 and is a testing concern here as well — the pipeline that is supposed to gate the ERP regression has no path to actually executing a scenario as configured. **Figure 6.6-3** traces both outcomes.

**Figure 6.6-3 — Test execution flow: the three entry points, the Surefire selection fork, and the per-scenario path with its hook and formatter stages.**

```mermaid
flowchart TD
    CLONE["Jenkins stage: Clone code<br/>git clone Upgenix-QA.git"]
    MVN["Jenkins stage: Run tests<br/>mvn clean test"]
    COMPILE["Maven compile<br/>25 Java files to target/classes"]
    SURE{"Surefire scans target/test-classes<br/>for include **/CukesRunner*.java"}
    NOTEST["Zero test classes selected<br/>build succeeds, no scenario runs"]
    IDE["IDE direct run<br/>CukesRunner or FailedTestRunner"]
    CR["CukesRunner<br/>@RunWith(Cucumber.class)"]
    GATE{"Gherkin tag filter<br/>tags = @Smoke"}
    OUT["82 scenarios never resolved<br/>9 of 10 features idle"]
    subgraph PerScenario["Per-scenario execution"]
        BG["Background: shared login step<br/>GET web.table.url, post credentials"]
        STEPS["Step definition to page object<br/>implicit 10 s, explicit 2-20 s, Thread.sleep"]
        ASSERT{"Assertion in the step body"}
        PASS["Step passed"]
        FAIL["Step failed<br/>remaining steps skipped"]
        HOOK["@After hook: PNG attach if failed<br/>Driver.closeDriver"]
    end
    REP["Four formatters flush<br/>html, json, rerun.txt, PrettyReports"]
    JENK["Jenkins stage: Generate report<br/>cucumber step reads **/*.json, all thresholds -1"]
    GREEN["Build result SUCCESS"]
    ART["Workspace artefacts only<br/>nothing archived"]
    CLONE --> MVN
    MVN --> COMPILE
    COMPILE --> SURE
    SURE -->|"no match"| NOTEST
    NOTEST --> GREEN
    IDE --> CR
    CR --> GATE
    GATE -->|"excluded"| OUT
    GATE -->|"4 CRM scenarios"| BG
    BG --> STEPS
    STEPS --> ASSERT
    ASSERT -->|"true"| PASS
    ASSERT -->|"false"| FAIL
    PASS --> HOOK
    FAIL --> HOOK
    HOOK --> REP
    REP --> JENK
    JENK --> GREEN
    REP --> ART
```

#### 6.6.2.2 Parallel Execution and Resource Requirements

The build *declares* parallelism and the suite does not *achieve* it. `pom.xml:22-24` sets `parallel=methods` with `useUnlimitedThreads=true` and leaves `<threadCount>4</threadCount>` commented out, but Surefire's method-level parallelism applies to JUnit test methods, and the harness exposes one runner class containing zero test methods. Scenario concurrency is governed instead by Cucumber-JVM, which runs scenarios serially unless `cucumber.execution.parallel.enabled` is set — and no `junit-platform.properties`, system property or runner argument sets it. The `InheritableThreadLocal<WebDriver>` slot in `Driver.java:17` is the only thread-aware piece of the harness, and nothing generates a second thread to use it.

| Concurrency lever | Declared | Effective | Evidence |
|---|---|---|---|
| Surefire thread policy | `parallel=methods`, `useUnlimitedThreads=true`, `threadCount` commented out | No effect: no JUnit test method exists to parallelise | `pom.xml:22-24` |
| Cucumber scenario parallelism | Not configured | Serial: one scenario at a time | absence of `junit-platform.properties`; no `cucumber.execution.*` property anywhere |
| Per-thread browser | `InheritableThreadLocal` slot, lazily built and quit per scenario | One browser at a time | `Driver.java:17-55`; `Hooks.java:17` |
| Fork policy | No `forkCount`, `reuseForks` or `argLine` | One default fork at default heap | `pom.xml:15-32` |
| Job-level concurrency | No Jenkins throttle, lock or `timeout` | Concurrent builds would share the tenant and the account set | `Jenkins:1-17` |

Resource requirements are therefore those of a single graphical browser session per run, and the practical constraint is not CPU but the shared tenant.

| Resource | Requirement for a run | Declared anywhere | Evidence |
|---|---|---|---|
| JVM | Java 8 or newer; default heap (no `argLine`) | README prerequisite only | `README.md:47`; `pom.xml:11-14` |
| Browser | A Chrome (or nominally Firefox) installation and a graphical display | README prerequisite; no headless mode | `README.md:53`; `Driver.java:29-45` |
| Driver binary | WebDriverManager cache, else outbound HTTPS on first run | Implicit in code | `Driver.java:31,37` |
| Network | HTTPS to the ERP at `web.table.url` | Via `configuration.properties`, uncommitted | `Session.java:14`; `LoginSD.java:22` |
| Tenant capacity | One account per role, both reused by every scenario; `posmanager50@info.com` hardcoded in `EmployeeP` | Nowhere | `EmployeeP.java:59-68`; `Login.feature:20-54` |
| Wall-clock budget | ~101 s for the `@Smoke` subset; a full 87-scenario pass is unmeasured | Nowhere | `target/cucumber-reports.html` |

That last row is the operationally important one: the suite has never been run unfiltered in any evidence the repository retains, so the cost and stability of a full regression are unknown. Extrapolating from the measured per-scenario cost — roughly 30 s of login plus module steps — a full pass is on the order of an hour, serial, on one browser.

#### 6.6.2.3 Test Reporting Requirements

Reporting is the harness's strongest implemented capability and its least trustworthy as delivered. Four formatters are wired in one place (`CukesRunner.java:9-14`), and the pipeline adds a fifth, aggregation surface.

| Artefact | Formatter | Consumer | State as committed |
|---|---|---|---|
| `target/cucumber-reports.html` | `html:` | A human opening one file | Invalid: two runs stored around unresolved `<<<<<<< HEAD` markers, so the page throws `SyntaxError` |
| `target/cucumber.json` | `json:` | Jenkins `cucumber` step via `fileIncludePattern: '**/*.json'` | Invalid: same conflict markers; not parseable as JSON |
| `target/rerun.txt` | `rerun:` | `FailedTestRunner` | Valid but stale: one location, `file:src/main/resources/features/Crm.feature:9:24` |
| `target/cucumber/` site | `me.jvt.cucumber.report.PrettyReports` | A human browsing overview, tag, step and failure pages | Renderable, but carries both merged runs and prints `No Name (add projectName to cucumber-reporting.properties)` |
| Jenkins build page | `cucumber` step (`Jenkins:14-16`) | Across-build history | The only cross-run view; thresholds all `-1` |

Requirements the current setup does **not** satisfy, each with its blocking cause: no JUnit XML (`junit` step absent, no `*.xml` formatter configured), no artefact archiving (`archiveArtifacts` absent, so reports live only in the transient workspace), no project identity in the reports (no `cucumber-reporting.properties`), no run identity (no build number, commit SHA or job name in any report), no machine-readable summary (counts and ratios exist only inside generated HTML), and no validation that a produced report can be parsed. Adding `archiveArtifacts` for `target/cucumber*` plus a parse check of `cucumber.json` before the publish step would close three of those six at negligible cost.

#### 6.6.2.4 Failed Test Handling

Failure handling is a complete capture path followed by a configured suppression path. Capture works; escalation does not.

| Failure stage | Mechanism | Effect |
|---|---|---|
| In-step | Exception or `AssertionError` thrown by JUnit `Assert` | Step recorded `failed` with `result.error_message`; remaining steps in the scenario recorded `skipped` |
| Scenario hook | `@After teardownScenario` attaches a PNG when `scenario.isFailed()`, then always quits the browser | Evidence designed in; the committed reports contain no embedding, so it is unverified |
| Scenario boundary | Cucumber continues with the next scenario | One failure does not abort the feature; the run continues to completion |
| Replay queue | `rerun:target/rerun.txt` records `file:line:column` per failing scenario | `FailedTestRunner` can replay exactly those locations, but nothing invokes it — it is outside the Surefire include |
| Build | `testFailureIgnore=true` (`pom.xml:25`) | Build stays green |
| Publish | Six metrics at `-1` (`Jenkins:14-16`) | Publish step cannot fail the build either |
| Notification | No channel of any kind | Nobody is told |

The committed run demonstrates the whole path: 2 failed and 3 skipped steps across 2 failed scenarios (`AssertionError: expected:<8> but was:<89>` and `NoSuchElementException` on `//input[@id='o_field_input_125']`), one entry written to `rerun.txt`, and a build that this configuration would report as successful. Two specific handling defects compound it. Skipped steps are recorded but never surfaced to any consumer, so a scenario that fails on its second step hides three unexecuted assertions behind one red line. And `rerun.txt` is overwritten at the start of every run, so the replay queue has the lifetime of a single execution.

#### 6.6.2.5 Flaky Test Management

There is no flaky-test management: no retry policy, no quarantine tag, no stability metric and no triage register. `rerunFailingTestsCount` is absent, no `junit-platform.properties` exists, the Cucumber `rerun:` plugin is used only as a manual replay queue rather than a retry loop, and no tag in any feature marks a known-unstable scenario. What does exist is an abundant supply of flake sources.

| Flake source | Evidence | Failure shape it produces |
|---|---|---|
| Unconditional sleeps | 17 `Thread.sleep` calls (2 s to 7 s) plus 4 `Actions.pause` calls | Passes locally, fails under load when the ERP is slower than the sleep |
| Short explicit waits against a 30 s login | 2 s waits in `Calendar.java:15` and `Crm.java:18`; login step measured at 9.5 s average and 30.2 s maximum | Intermittent `TimeoutException` on the second scenario of a run |
| Volatile locators | 12 generated `o_field_input_NNN` ids, 28 ordinal-indexed xpath fragments, 3 absolute `/html/...` paths | `NoSuchElementException` whenever the ERP re-renders — the exact shape of the committed CRM failure |
| Order dependence and shared state | Contact delete/edit and Employee edit consume records created earlier in the same feature; `EmployeeStage.java:98` renames the first kanban card | Any reordering, retry in isolation or parallel execution breaks the data chain |
| Single shared tenant and account | Every run mutates one tenant as `posmanager50@info.com` and the two role accounts | A concurrent build, or residue from a previous run, changes the starting state |
| Gesture and download steps | `clickAndHold`/`moveToElement` pairs in `Crm.java:106-119` and `Notes.java:76-80`; print-to-PDF in `Contacts.java:95-104` | Silent no-ops that pass because the following step asserts nothing |

The practical mitigations available today are narrow: replay through `FailedTestRunner` to distinguish a flake from a regression, and rely on the `@Smoke` subset (4 scenarios) as the only frequently executed gate. Neither produces a signal anyone can trend. A minimal flake-management capability would need, in this order of value: assertions in the six non-asserting steps (§6.6.1.5), replacement of the 2 s waits with condition-based waits sized to the measured 30 s login, isolation of the generated locators, and only then a retry policy — retrying a step with no oracle or a locator that shifts every release converts a real defect into a green build, which is worse than the current signal.

### 6.6.3 Quality Metrics

#### 6.6.3.1 Code Coverage Targets

No code-coverage target exists because no coverage is measured. There is no JaCoCo, Cobertura or PIT plugin in `pom.xml`, no coverage report in `target/`, and no threshold in the build or the pipeline. Coverage of the harness's own 25 Java files is therefore 0% by construction: no unit test executes any branch of `Driver`, `ConfigurationReader`, `Hooks` or the 10 page objects, which is why the Firefox driver defect (`Driver.java:36-41`) and the missing-configuration path (`ConfigurationReader.java:21-24`) have never been detected by the suite itself.

The coverage the project *does* model is requirement coverage, expressed through Jira tags. The authored scope reconciles as follows, and this table is the authoritative count for the section (§6.6.2.1 Figure 6.6-3 annotates the excluded set as 82; the exact figure is 83).

| Scope quantity | Count | Derivation |
|---|---|---|
| Authored executable scenarios | 87 | 34 scenario declarations across 10 features, expanded through 21 `Examples` blocks |
| Scenarios selected by the wired runner | 4 | `tags = "@Smoke"` selects `Crm.feature` only (`CukesRunner.java:18`) |
| Scenarios excluded by that filter | 83 | Login 48, Logout 12, Calendar 4, Contact 4, Employee 4, Inventory 4, Notes 3, Sales 3, Session 1 |
| Scenario declarations carrying a requirement tag | 11 of 34 | `@UPGN-286` to `292` on Login and Logout; `@UPGN-340` to `344` on EmployeeFc |

| Coverage target | Current state | Status |
|---|---|---|
| Internal line/branch coverage of harness code | 0% measured; no tooling configured | Not applicable as delivered; requires a first unit-test layer and a JaCoCo binding |
| Requirement coverage by Jira tag | 12 requirement tags; 11 of 34 declarations tagged; 23 untagged | Partial |
| Functional-area coverage | 9 ERP areas exercised plus a shared-login feature | Complete at the end-to-end layer only |
| Negative-path coverage | 5 scenarios: 2 credential-rejection declarations, empty field, blank product, blank customer | Minimal |
| Browser coverage | Chrome functional; Firefox branch broken | Incomplete |

The target worth setting first is not a percentage of lines but the number of *untagged* declarations, currently 23, and the number of *non-asserting* `then` steps, currently 6 (`Inventory.java:28,44,54,59`; `Sales.java:66-78,87-96`). Both are directly measurable from the repository and both gate whether a coverage percentage would mean anything.

#### 6.6.3.2 Test Success Rate Requirements

No success-rate requirement, threshold or SLO is recorded. The publish step's six thresholds are all `-1` (`Jenkins:14-16`) and `testFailureIgnore=true` (`pom.xml:25`), so no success rate — including zero — can fail a build. What the repository provides instead is a measured baseline from the only two runs it retains.

| Metric | Committed value | Source |
|---|---|---|
| `@Smoke` scenario success rate | 50% — 2 passed, 2 failed of 4 | `overview-features.html` |
| `@Smoke` step success rate | 73.68% — 14 passed, 2 failed, 3 skipped of 19 | `overview-features.html` |
| `@Dash` scenario success rate (Contact print path) | 100% — 1 passed, 0 failed of 1 | `overview-features.html` |
| Tag rollup | `@Smoke` status Failed, 1:2.051; `@Dash` status Passed, 5.668 | `overview-tags.html` |
| Failing-location queue length | 1 entry | `target/rerun.txt` |

Two properties of those numbers matter more than their value. They are **not reproducible**: `@Dash` appears in no feature file in the working tree, so the tag rollup cannot be regenerated from the committed source. And they are **stale**: both runs are dated 07 Sep 2022, on Chrome 105, from operator paths `C:/Selenium/Testinium-QA` and a second checkout. A success-rate requirement introduced today would need a green baseline first, and none exists.

A defensible requirement set, stated as absent rather than as implemented: 100% pass on the `@Smoke` subset before any ERP release candidate, zero undefined and zero pending steps in every run, and a run-level success flag (`testRunFinished.success`) published as the build result. The last of those is the only one that needs no new test work — it needs `pom.xml:25` to stop suppressing the outcome.

#### 6.6.3.3 Performance Test Thresholds

No performance threshold exists, because no performance test exists (§6.6.1.4). The suite emits per-step durations but nothing compares them to a target, a baseline or a previous run. The table records the measured baselines a threshold could be written against, and the threshold currently in force for each.

| Measure | Committed baseline | Threshold in force | Evidence |
|---|---|---|---|
| `@Smoke` run wall time | 101.207 s for 4 scenarios, 19 steps (row value `1:40.186`) | None | `target/cucumber-reports.html`; `overview-features.html` |
| Per-step average | 5.272 s across 19 occurrences | None | `overview-steps.html` |
| Slowest step implementation | Login step: 9.533 s average, 30.202 s maximum over 4 occurrences | None | `overview-steps.html`; `Session.java:12-18` |
| Slowest single execution | 20.400 s (`Crm.userCanDragAndDropThePipeline`) | None | `overview-steps.html`; `Crm.java:106-119` |
| Fixed delay per full pass | 61 s from 17 `Thread.sleep` plus 4 `Actions.pause` calls | None | §4.9.1 |
| Per-lookup latency floor | 10 s implicit wait; 2 s explicit in CRM and Calendar; 20 s in three glue classes | None | `Driver.java:34,40`; `Crm.java:18`; `Contacts.java:15` |

The one threshold that would be both meaningful and cheap is a **harness** ceiling rather than an application ceiling: fail the run if the login step's maximum duration exceeds a stored baseline by a set margin, since that step accounts for 38.1 s of the 100.2 s run and is the dominant, ERP-independent cost of every scenario. An application-latency threshold cannot be written against this design, because a step's duration is composed of fixed sleeps and waits that do not vary with ERP responsiveness.

#### 6.6.3.4 Quality Gates

No quality gate is enforced anywhere in the chain. Each potential gate is disabled at a specific, identifiable line, and the disabled state is deliberate rather than default.

| Gate | Configured state | Effect on a red run | Evidence |
|---|---|---|---|
| Scenario outcome fails the build | `testFailureIgnore=true` | Build remains SUCCESS | `pom.xml:25` |
| Publish-step thresholds | Six metrics set to `-1` | Publish step cannot fail the build | `Jenkins:14-16` |
| Suite actually executes | Include `**/CukesRunner*.java`; no `target/test-classes` exists | A build that runs zero scenarios also succeeds | `pom.xml:26-28` |
| Undefined or pending steps block release | Not configured | Unbound step text, the symptom of a broken glue path, passes silently | `Jenkins:15` |
| Run completes within a bound | No `timeout` in the pipeline | A hung run holds the agent indefinitely | `Jenkins:1-17` |
| Report is valid | Nothing validates the artefacts | Conflict-marked `cucumber.json` would be published without complaint | `target/cucumber.json` |
| Evidence retained | No `archiveArtifacts`, no `junit` step | Nothing to audit after the workspace is reclaimed | `Jenkins:1-17` |

Two additional gates are available inside Cucumber itself and are currently unset: `dryRun` is `false` (`CukesRunner.java:17`), so a missing step binding is reported during execution rather than at a dedicated binding check, and no `strict` equivalent is declared to promote undefined steps to failures. For this harness the gate sequence that matters, in dependency order, is: a gate that the suite runs at all, a gate that undefined steps fail, a gate that scenario failures fail the build, and only then a threshold on failure counts. Setting the last three while the first is broken would still produce a green build, which is the current outcome.

#### 6.6.3.5 Documentation Requirements

No test-documentation standard exists. There is no `CONTRIBUTING`, no `docs/` tree, no test-case template, no runbook and no definition of what a scenario must carry. The README is the only documentation and it is procedurally incomplete and partly incorrect.

| Documented item | Where | Defect | Evidence |
|---|---|---|---|
| Prerequisites: JDK 1.8+, Maven, IntelliJ with Maven and Cucumber plugins, manually installed browser driver | `README.md:45-53` | The driver instruction is obsolete: WebDriverManager provisions it at run time | `README.md:53`; `Driver.java:31` |
| Clone and setup | `README.md:55-64` | Clone URL `BalamiRR/Testinium-QA.git` differs from the pipeline's `BalamiRR/Upgenix-QA.git` | `README.md:59,63`; `Jenkins:3` |
| Runner snippet | `README.md:68-93` | Shows `tags = "@LogOut"`, while the committed runner uses `@Smoke` | `README.md:87`; `CukesRunner.java:18` |
| Report commands | `README.md:155-161` | Both use an en dash (`–plugin`) where `--plugin` is required, so neither parses | `README.md:157,161` |
| Mandatory prerequisite of the suite | Documented nowhere | `configuration.properties` with six keys must exist in the working directory or every key resolves to `null` | `ConfigurationReader.java:11-25` |
| How to run, triage and replay | Documented nowhere | Recoverable only by reading four classes together | §6.5.4.3 |

The documentation requirement that would pay for itself immediately is a stated test-case contract, because the two defects that dominate this suite are both documentation failures: a scenario must name the requirement it verifies (23 of 34 declarations do not) and a `then` step must state its oracle (6 steps have none). Those two rules are checkable in review, need no tooling, and would raise the suite's diagnostic value more than any added scenario.

#### 6.6.3.6 Consolidated Test Requirement Matrix

The matrix maps each requirement identity and functional area to the test that covers it, the layer reached and the gate that would catch a regression.

| Requirement / area | Covering test | Layer | Gate that catches a regression |
|---|---|---|---|
| `@UPGN-286` valid credential login | `Login.feature:14-54`, 28 example rows | E2E | None active; excluded by `@Smoke` filter |
| `@UPGN-287` invalid credential rejection | `Login.feature:59-81`, 10 rows | E2E | None active |
| `@UPGN-288` empty-field validation message | `Login.feature:86-99`, 2 rows | E2E | None active |
| `@UPGN-289` password masking | `Login.feature:106-118`, 2 rows | E2E | None active |
| `@UPGN-290` keyboard Enter submits login | `Login.feature:123-142`, 6 rows | E2E | None active |
| `@UPGN-291` logout returns to login page | `Logout.feature:16-33`, 6 rows | E2E | None active |
| `@UPGN-292` back-navigation blocked after logout | `Logout.feature:39-59`, 6 rows | E2E | None active |
| `@UPGN-340` to `@UPGN-343` employee stage and CRUD | `EmployeeFc.feature:6-38` | E2E | None active |
| `@UPGN-344` employees feature scope | `EmployeeFc.feature:1` (feature-level tag) | E2E | None active |
| CRM pipeline and customers | `Crm.feature:9-34` | E2E | `@Smoke` only — the sole active regression gate, and it was red at commit time |
| Calendar views and event CRUD | `Calendar.feature:12-47` | E2E | None active |
| Contacts CRUD and print | `Contact.feature:8-41` | E2E | None active |
| Inventory products and required-field rejection | `Inventory.feature:12-39` | E2E | None active, and 4 steps have no oracle |
| Notes creation, edit and stage move | `Notes.feature:12-29` | E2E | None active |
| Sales customers and required-field rejection | `Sales.feature:12-33` | E2E | None active, and 2 steps have no oracle |
| Harness utilities and driver lifecycle | No test | None | None; defects reachable only in production runs |

Every row resolves to the same conclusion, which is the honest summary of the quality-metric position: the repository holds a substantial body of authored end-to-end coverage (87 scenarios, 9 functional areas, 12 Jira-linked requirements) behind a gate that selects 4 scenarios, cannot fail a build, and produces reports that cannot be parsed as committed. Nothing in the metric layer needs to be invented — the counts, ratios, durations and traceability tags are all emitted today — but every one of them currently terminates in a file that nothing reads and no threshold consumes.

### 6.6.4 References

| Path | What it established in this section |
|---|---|
| `pom.xml` | Java 8 compiler properties (11-14); the single build plugin `maven-surefire-plugin` 3.0.0-M5 with `parallel=methods`, `useUnlimitedThreads=true`, commented `threadCount`, `testFailureIgnore=true` (25) and the `**/CukesRunner*.java` include (26-28); eight dependency declarations with versions, including the duplicate `io.cucumber:cucumber-junit` at 7.2.3 (`test`) and 7.3.4 (76-80) and the unreferenced JavaFaker 1.0.2 (47-52) |
| `Jenkins` | The only pipeline definition: `Clone code` from `BalamiRR/Upgenix-QA.git` (3), `Run tests` as `mvn clean test` (6-12), `Generate report` with `fileIncludePattern: '**/*.json'` and all six metrics at `-1` (14-16); no trigger, timeout, archive or notification step |
| `README.md` | Prerequisites (45-53), clone URLs differing from the pipeline's (59, 63), runner snippet with `tags = "@LogOut"` (68-93), report commands carrying the en-dash defect (157, 161), Jenkins and Jira evidence sections (152-165) |
| `src/main/java/com/testinium/runners/CukesRunner.java` | The whole execution configuration: four formatters (9-14), feature path (15), glue scan (16), `dryRun = false` (17) and `tags = "@Smoke"` (18) |
| `src/main/java/com/testinium/runners/FailedTestRunner.java` | The manual replay entry point and `features = "@target/rerun.txt"` (11); absent from the Surefire include |
| `src/main/java/com/testinium/step_definitions/Hooks.java` | The only hook in the suite: `@After` teardown, `scenario.isFailed()` screenshot attach (13-15), unconditional `closeDriver()` (17); no `@Before` data setup |
| `src/main/java/com/testinium/step_definitions/Session.java` | The shared login step used by nine features' backgrounds (12-18), the dominant per-scenario cost |
| `src/main/java/com/testinium/step_definitions/LoginSD.java` | Assertion oracles for dashboard title (41-47), error alert (49-52), field validation message (54-58) and password masking (60-63); 3 s wait (17) |
| `src/main/java/com/testinium/step_definitions/LogOutSD.java` | Logout and post-logout back-navigation assertions (22-33); 3 s wait (13) |
| `src/main/java/com/testinium/step_definitions/Crm.java` | The suite's cleanest act-assert pattern (58-68); the self-derived price oracle (46-56) behind the recorded `expected:<8> but was:<89>`; the gesture step with two `Actions.pause` calls (106-119); 2 s wait (18) |
| `src/main/java/com/testinium/step_definitions/Contacts.java` | The `{string}` wildcard steps (29-45), order-dependent delete/edit flows (54-88) and the print step with no oracle (95-104); 20 s wait (15) |
| `src/main/java/com/testinium/step_definitions/Calendar.java` | Data-attribute-derived expected strings (49-158), assertion pattern for date headers, and the largest concentration of `Thread.sleep` calls (99, 155) |
| `src/main/java/com/testinium/step_definitions/EmployeeStage.java` | Hardcoded title assertions (32, 52, 88), the 7 s sleep (48) and the order-dependent rename to `Sterling` (91-105); 3 s wait (14) |
| `src/main/java/com/testinium/step_definitions/Inventory.java` | The four non-asserting steps that discard `isDisplayed()` and `getTitle().equals()` results (28, 44, 54, 59); zero `Assert` usage |
| `src/main/java/com/testinium/step_definitions/Notes.java` | The only real assertion in the module (49-54), reused by `Contact.feature`, and the cross-page-object import from `InventoryP` (6, 16, 65) |
| `src/main/java/com/testinium/step_definitions/Sales.java` | The two steps that print compared values without asserting (66-78, 87-96) and the single title assertion (25-38) |
| `src/main/java/com/testinium/step_definitions/` | The flat, single-namespace glue package scanned by `glue = "com/testinium/step_definitions"`; 92 step methods across 10 classes plus `Hooks` |
| `src/main/java/com/testinium/pages/CrmP.java` | Twelve `data-id`/record-specific locators (37-70, 88) and one of the 12 Odoo-generated field ids (52) whose regeneration caused the committed failure |
| `src/main/java/com/testinium/pages/NotesP.java` | Environment-seeded data assumptions: the note titled `BDD Approach Framework with Cucumber` (35) and stage ids `1193`/`1194` (38, 41) |
| `src/main/java/com/testinium/pages/CalendarP.java` | Generated field ids (61, 67) and the ordinal-indexed grid cell `(//td[@class='fc-widget-content'])[29]` (40) |
| `src/main/java/com/testinium/pages/ContactsP.java` | Ordinal-indexed locators for checkbox 12, sidebar item 2 and the first kanban card (38, 41, 47) |
| `src/main/java/com/testinium/pages/SalesP.java` | Six generated `o_field_input` ids (26-44) and the `ui-id-30` dropdown assumption (47) |
| `src/main/java/com/testinium/pages/EmployeeP.java` | The hardcoded credentials in both `login()` overloads (59-69), the ignored parameters, and the absolute `/html/body/...` paths (50, 53) |
| `src/main/java/com/testinium/pages/LoginP.java` | The authentication oracles: `#oe_main_menu_navbar`, `.alert`, and the password field reused as the masking probe (23-32) |
| `src/main/java/com/testinium/pages/LogOutP.java` | The user-menu, logout-link and post-logout warning locators (15-22) |
| `src/main/java/com/testinium/pages/InventoryP.java` | The product-form locators, including generated id `o_field_input_479` (29) and the `isDisplayed()`-only targets |
| `src/main/java/com/testinium/pages/SessionP.java` | The shared-login locators used by nine features' backgrounds (13-21) |
| `src/main/java/com/testinium/utilities/Driver.java` | The browser lifecycle that defines the environment: private constructor and `InheritableThreadLocal` slot (13-17), `browser` switch with `chrome`/`firefox` branches and no default (29-42), Chrome driver provisioned in the Firefox branch (37), 10 s implicit wait (34, 40), no options, headless mode or Grid |
| `src/main/java/com/testinium/utilities/ConfigurationReader.java` | The unstated run precondition: CWD-relative `configuration.properties` (14), swallowed `IOException` (21-24), `null`-returning accessor (27-29) |
| `src/main/resources/features/` | The ten Gherkin specifications: 34 scenario declarations, 21 `Examples` blocks, 87 executable scenarios, 12 requirement tags, and the `@Smoke`, `@Login`, `@LogOut`, `@Calendar`, `@SalesManager`, `@PosManager` tags |
| `src/main/resources/features/Login.feature` | The 48-row credential matrix across five outlines, `@UPGN-286` to `@UPGN-290`, and the encrypted-looking but plaintext negative-path data (20-142) |
| `src/main/resources/features/Logout.feature` | 12 credential rows and the session-termination scenarios `@UPGN-291`, `@UPGN-292` (16-59) |
| `src/main/resources/features/Crm.feature` | The sole `@Smoke` feature (line 1), its four scenarios and the `Background` that depends on the shared login step (7) |
| `src/main/resources/features/Contact.feature` | Scenario-title mislabelling against the module (`Inventory feature` title for the Contacts module, 1-2), order-dependent CRUD, and the print scenario (38-41) |
| `src/main/resources/features/Calendar.feature`, `Inventory.feature`, `Notes.feature`, `Sales.feature`, `Session.feature`, `EmployeeFc.feature` | The remaining module specifications: scenario counts, the requirement tags `@UPGN-340` to `@UPGN-344`, the shared-login `Background`s and the `Examples` blocks that expand to the authored 87 |
| `target/cucumber.json` | The committed run in machine-readable form: 14 passed / 2 failed / 3 skipped steps for the `@Smoke` CRM run, the `AssertionError` and `NoSuchElementException` messages, the second merged Contact run, the unresolved `<<<<<<< HEAD` / `=======` / `>>>>>>> feature/Contact` markers, and the absence of any `embeddings` array |
| `target/rerun.txt` | The complete replay queue as committed: `file:src/main/resources/features/Crm.feature:9:24` |
| `target/cucumber-reports.html` | The run envelope: 101.207 s wall time, `testRunFinished.success` false for the CRM run, the `meta` fingerprint (protocol 17.1.1, cucumber-jvm 7.2.3, OpenJDK 25.312-b07, Windows 10, amd64), the operator paths `C:/Selenium/Testinium-QA` and a second checkout |
| `target/cucumber/cucumber-html-reports/` | The four overview pages and per-feature/per-tag report pages supplying every count, ratio and duration in §6.6.3 — including the `@Smoke` 50% scenario rate, the 73.68% step rate, the `@Dash` tag that no longer exists in the source, and the `No Name (add projectName to cucumber-reporting.properties)` metadata gap |
| `target/` | Absence of `test-classes/` and `surefire-reports/`, which establishes that Surefire has no compiled test tree to scan and that console output is not retained |

No external or web sources were consulted for this section; every statement rests on the repository files listed above.

# 7. User Interface Design

## 7.1 Core UI Technologies

This repository authors no end-user interface of its own. It contains no view templates, no CSS, no JavaScript source and no front-end framework — `git ls-files` lists only Java, ten `.feature` files, `pom.xml`, `README.md`, `.gitattributes`, the `Jenkins` pipeline and two PNG screenshots under `image/`. A UI is nevertheless required, because the product this repository delivers is browser-mediated verification: every scenario opens a real Chrome or Firefox window and drives the web client of an Odoo-based ERP (the "Testinium" / "Upgenix" application). Two distinct UI surfaces therefore matter to this specification:

| Surface | Owner | Role for this repository | Evidence |
|---|---|---|---|
| The ERP web client under test | External system | The application UI whose screens, forms, kanban boards, modals and notifications the suite occupies and inspects | 131 `@FindBy` locators across ten page classes in `src/main/java/com/testinium/pages/` |
| The generated test-report site | This repository | The only visual artefact the project produces for its own users (developers, QA, Jenkins, Jira reviewers) | `target/cucumber-reports.html`, `target/cucumber/cucumber-html-reports/`, `image/Jenkins-Cucumber-Reports.png` |

Everything in sections 7.2 through 7.7 documents the first surface — the UI the suite occupies — because that is where the repository's UI decisions live. Section 7.7 also covers the report surface, which is the project's own visual output.

### 7.1.1 Technology Stack of the UI Layer

| Layer | Technology | Version | Where it appears |
|---|---|---|---|
| Application UI under test | Odoo web client — server-rendered HTML with hash routing (`/web#menu_id=274&action=365`), `o_`-prefixed CSS classes, `accesskey` form buttons, kanban/list/form/calendar views | Not pinned by this repository; page titles assert the product name `Odoo` (`LoginSD.java:44`) | `src/main/java/com/testinium/pages/*.java` |
| Client-side widgets inside that UI | jQuery UI datepicker (`ui-state-highlight`, `ui-datepicker-days-cell-over`, `ui-id-30`), FullCalendar cells (`fc-widget-content`), a rich-text editable panel (`note-editable panel-body`), Bootstrap-era button styling (`btn btn-primary btn-sm`) | Not pinned | `CalendarP.java:31-41`, `SalesP.java:47`, `NotesP.java:26`, `CrmP.java:16-59` |
| Browser automation | Selenium WebDriver `selenium-java` | 3.141.59 | `pom.xml:36-41`; imported by every page class and glue class |
| Driver provisioning | `io.github.bonigarcia:webdrivermanager` | 5.1.0 | `Driver.java:3,31,37` |
| Page-object binding | Selenium `PageFactory` + `@FindBy` field annotations | 3.141.59 | Ten constructors of the form `PageFactory.initElements(Driver.getDriver(), this)` |
| UI behaviour specification | Cucumber-JVM Gherkin (`io.cucumber:cucumber-java`) | 7.2.3 | Ten `.feature` files under `src/main/resources/features`; 92 annotated step methods in `step_definitions` |
| Interaction synthesis | `Actions` (`clickAndHold`, `moveToElement`, `release`, `pause`), `Keys` (ENTER), `WebDriverWait` + `ExpectedConditions` | 3.141.59 | `Crm.java:106-119`, `Notes.java:76-80`, 27 `WebDriverWait` field initialisers |
| Report UI | Cucumber `html:`, `json:`, `rerun:` plugins plus `me.jvt.cucumber:reporting-plugin` PrettyReports | 7.2.0 | `CukesRunner.java:9-14`; Bootstrap 3 CSS, jQuery, Chart.js, moment.js and jquery.tablesorter shipped inside `target/cucumber/cucumber-html-reports/` |

Absent by design: no `JavascriptExecutor`, no `switchTo()` frames or alerts, no `Select` helper class, no `cssSelector` locators, no headless or remote/Grid configuration, no screenshot-diff or visual-regression tooling, and no client-side build chain of any kind. `grep` over `src/main/java` returns zero imports for `JavascriptExecutor`, `Select`, `Alert` or `ChromeOptions`.

### 7.1.2 The Two UI Layers That Govern Every Screen

The suite's UI model has three tiers, and a defect in any tier breaks a test independently of the others.

```mermaid
flowchart TB
    subgraph SpecTier["Intent tier - Gherkin text"]
        GH["10 .feature files<br/>92 step phrases<br/>tags @Login @Smoke @Calendar @UPGN-*"]
    end
    subgraph CodeTier["Automation tier - Java"]
        GLUE["step_definitions<br/>92 @Given/@When/@Then/@And methods"]
        PO["pages: 10 classes<br/>131 @FindBy element proxies"]
        WS["Waits and Actions<br/>2 s to 20 s explicit, 10 s implicit"]
    end
    subgraph DriverTier["Transport tier"]
        PF["PageFactory proxy<br/>re-resolves locator on every read"]
        WD["WebDriver session<br/>W3C JSON over localhost HTTP"]
        BR["Chrome 105 or Firefox window<br/>maximized, 10 s implicit wait"]
    end
    subgraph UITier["Application UI tier - external ERP"]
        DOM["DOM: o_* classes, accesskey buttons,<br/>kanban cards, modal dialogs"]
        NOTIFY["Notification banners and alerts"]
        TITLE["Browser title as screen identity"]
        DOWNLOAD["Browser download for print actions"]
    end
    GH --> GLUE
    GLUE --> PO
    GLUE --> WS
    PO --> PF
    WS --> WD
    PF --> WD
    WD --> BR
    BR --> DOM
    DOM --> NOTIFY
    DOM --> TITLE
    DOM --> DOWNLOAD
```

The tiers explain a property that recurs throughout this section: the suite holds no element handles. Each `@FindBy` field is a lazy proxy that re-runs its locator against the live DOM every time a step reads it, so a screen may re-render freely between steps — and equally, a locator that no longer matches fails at the moment of use, not at page construction.

### 7.1.3 Where the UI Layer Enters the Code

| Concern | Concrete artefact |
|---|---|
| Screen identity | Browser-title assertions: `"Login \| Best solution for startups"` (`LogOutSD.java:25`), `"Odoo"` (`LoginSD.java:44`), `"Meetings - Odoo"` (`Calendar.java:44`), `"Employees - Odoo"` / `"Departments - Odoo"` (`EmployeeStage.java:32,52`), `"New - Odoo"` (`EmployeeStage.java:71`), `"Products - Odoo"` (`Inventory.java:28`), `"Customers - Odoo"` (`Sales.java:31`) |
| Navigation | `partialLinkText` menu clicks (`"CRM"`, `"Sales"`, `"Inventory"`, `"Contacts"`, `"Notes"`, `"Calendar"`, `"Employees"`, `"Badges"`, `"Challenges"`, `"Goals History"`, `"Departments"`) and absolute menu-hash anchors such as `//a[@href='/web#menu_id=274&action=365']/span` (`CrmP.java:61`) |
| Screen readiness | `WebDriverWait.until(ExpectedConditions.visibilityOf(...))` before 25 element reads and `titleIs(...)` before two transitions (`EmployeeStage.java:31,71,87`) |
| Visual proof of a defect | `Hooks.java:11-18` captures a `TakesScreenshot` PNG through `OutputType.BYTES` and attaches it to a failed scenario as `image/png` |
| Human-readable output | Four report artefacts written to `target/` (`CukesRunner.java:9-14`), styled by the Bootstrap, jQuery and Chart.js assets bundled with the PrettyReports plugin |


## 7.2 UI Use Cases

The suite defines 24 distinct UI use cases across seven ERP modules plus authentication. Every one is expressed as Gherkin text, bound to a glue method, and executed in a real browser window; none is a headless API call.

### 7.2.1 Actors

| Actor | Represents | Credentials used | Screens owned |
|---|---|---|---|
| `PosManager` | Point-of-sale manager of the ERP tenant | `posmanager5@info.com` … `posmanager19@info.com`, password `posmanager`; also `posmanager50@info.com` hard-coded in `EmployeeP.login()` (`EmployeeP.java:59-69`) | CRM, Sales, Inventory, Contacts, Calendar, Notes, Employees |
| `SalesManager` | Sales manager of the ERP tenant | `salesmanager6@info.com` … `salesmanager19@info.com`, password `salesmanager` | Login and Logout flows only |
| Anonymous visitor | Unauthenticated browser session | None | Login screen; HTML5 validation message |
| Configured user | Whoever `username`/`password` name in `configuration.properties` | Externalised (`Session.java:15-16`) | The shared `Given User login to test other features` background used by seven features |

Two login entry points coexist: `LoginSD`/`LogOutSD` authenticate from a `Scenario Outline` data table, while the `Session` background reads credentials from configuration. `EmployeeStage` bypasses both and calls `EmployeeP.login()` with literals.

### 7.2.2 Use-Case Catalog

| ID | Use case | Actor | Screen | Gherkin trace | Page object | Verification |
|---|---|---|---|---|---|---|
| UC-01 | Sign in with valid credentials and land on the dashboard | SalesManager, PosManager | Login → Dashboard | `Login.feature:13-54` (@UPGN-286), 28 `Examples` rows | `LoginP` | Title equals `Odoo` plus nav-bar visibility (`LoginSD.java:41-47`) |
| UC-02 | Sign in with wrong username or password and see the error alert | both | Login | `Login.feature:57-81` (@UPGN-287) | `LoginP` | `alert` element displayed (`LoginSD.java:49-52`) |
| UC-03 | Submit with a missing username and read the field-level validation message | both | Login | `Login.feature:84-99` (@UPGN-288) | `LoginP` + `By.name("login")` | `validationMessage` attribute equals `Veuillez renseigner ce champ.` (`LoginSD.java:54-58`) |
| UC-04 | Confirm the password field masks input | both | Login | `Login.feature:105-118` (@UPGN-289) | `LoginP.bulletPass` | `type` attribute equals `password` (`LoginSD.java:60-63`) |
| UC-05 | Submit the form with the ENTER key instead of the button | both | Login | `Login.feature:122-142` (@UPGN-290) | `LoginP.button` | Title equals `Odoo` |
| UC-06 | Log out through the user menu and return to the login screen | both | Dashboard → user menu → Login | `Logout.feature:13-33` (@UPGN-291) | `LogOutP` | Title equals `Login \| Best solution for startups` (`LogOutSD.java:23-28`) |
| UC-07 | Fail to restore the session with the browser Back button after logout | both | Login | `Logout.feature:37-59` (@UPGN-292) | `LogOutP.warningMess` | Warning dialog displayed after `navigate().back()` (`LogOutSD.java:30-34`) |
| UC-08 | Create a CRM opportunity in the pipeline and read its total | PosManager | CRM pipeline kanban | `Crm.feature:9-14` | `CrmP` | Parsed total + 8 equals 89 (`Crm.java:46-56`) |
| UC-09 | Edit an opportunity's title, expected revenue and probability | PosManager | CRM form view | `Crm.feature:16-24` | `CrmP` | Card title equals `Test2` (`Crm.java:89-104`) |
| UC-10 | Drag an opportunity card to the next pipeline stage | PosManager | CRM pipeline kanban | `Crm.feature:26-29` | `CrmP` | Destination card title equals `test` (`Crm.java:121-130`) |
| UC-11 | Register a CRM customer and print their profile | PosManager | CRM customers kanban | `Crm.feature:31-34` | `CrmP` | None — flow ends on a print-menu click (`Crm.java:145-153`) |
| UC-12 | Create a sales customer, creating a new state inline, then find it by search | PosManager | Sales → Customers | `Sales.feature:12-17, 25-32` | `SalesP` | Title comparison only (`Sales.java:25-38`); search result printed, not asserted |
| UC-13 | Submit a blank customer name and trigger the required-field warning | PosManager | Sales customer form | `Sales.feature:19-23` | `SalesP.warning` | None — message text printed (`Sales.java:87-96`) |
| UC-14 | Reach the new-product form through Inventory → Products → Create | PosManager | Inventory products kanban → form | `Inventory.feature:11-16` | `InventoryP` | None — `getTitle().equals(...)` result discarded (`Inventory.java:26-29`) |
| UC-15 | Create a product and confirm it is listed | PosManager | Inventory products | `Inventory.feature:18-24, 33-40` | `InventoryP` | `isDisplayed()` without `Assert` (`Inventory.java:52-60`) |
| UC-16 | Submit a blank product name and see the invalid-fields notification | PosManager | Inventory product form | `Inventory.feature:26-31` | `InventoryP.fieldError` | None — `isDisplayed()` discarded (`Inventory.java:42-45`) |
| UC-17 | Create a contact with name, street, phone and e-mail | PosManager | Contacts create form | `Contact.feature:8-17` | `ContactsP` | Re-opens the module and clicks `Ok` (`Contacts.java:47-52`) |
| UC-18 | Delete a contact from the list-section Action menu | PosManager | Contacts list view | `Contact.feature:19-24` | `ContactsP` | Action-menu label equals `Deleted` (`Contacts.java:72-77`) |
| UC-19 | Edit an existing contact | PosManager | Contacts form view | `Contact.feature:26-36` | `ContactsP` | None — step re-opens Contacts (`Contacts.java:85-88`) |
| UC-20 | Print a contact's due payments | PosManager | Contacts print dropdown | `Contact.feature:38-41` | `ContactsP` | None — click only; the download is never inspected (`Contacts.java:95-104`) |
| UC-21 | Switch the calendar between Day, Week and Month and read the period label | PosManager | Calendar day/week/month | `Calendar.feature:11-21` | `CalendarP` | Title `Meetings - Odoo`; computed `Meetings (Month Day, Year)` label (`Calendar.java:41-47, 49-158`) |
| UC-22 | Create an event by clicking a time box, then edit it | PosManager | Calendar event modal | `Calendar.feature:23-41` | `CalendarP` | Event text equals the expected string (`Calendar.java:166-175`) |
| UC-23 | Create a note with a tag and description, edit it, then drag it from New to Today | PosManager | Notes kanban | `Notes.feature:10-29` | `NotesP` | Flash message equals `Note created`; destination column text equals `Today` (`Notes.java:49-54, 82-88`) |
| UC-24 | Create and edit an employee, walking Badges → Challenges → Goals History → Departments | PosManager | Employees kanban / Departments | `EmployeeFc.feature:8-39` (@UPGN-340…344) | `EmployeeP` | Titles `Employees - Odoo` and `Departments - Odoo`; `Employee created` paragraph displayed (`EmployeeStage.java:28-56, 76-82`) |

### 7.2.3 Use Cases Documented but Not Automated

| Documented intent | Location | State |
|---|---|---|
| Land on the reset-password page after clicking "Reset Password" | `Login.feature:102` — a comment only | No scenario, no step. The locator exists and is never used: `LoginP.resetPass` (`LoginP.java:22-23`) |
| Delete a contact by going directly to the profile as well as through the list | `Contact.feature:22-23` — two commented-out steps | Glue method `user_clicks_and_goes_directly_to_the_profile` is likewise commented out (`Contacts.java:90-93`) |
| Change the colour of a new contact | `Contact.feature:4` background prose | No locator, no step |
| Set prices, barcode and product picture for an inventory product | `Inventory.feature:4-7` background prose | No locator, no step; only the product name is exercised |
| Set customer telephone, address details and picture | `Sales.feature:5-8` background prose | Address is typed; picture and phone are not |
| Re-run only failed scenarios | `FailedTestRunner` + `target/rerun.txt` | Works, but Surefire includes only `**/CukesRunner*.java` (`pom.xml:30-32`), so the replay runner is IDE-only |

Six further locators are declared and never referenced by any step: `CalendarP.title`, `LoginP.resetPass`, `SalesP.warningButton`, `SalesP.allCustomers`, `SalesP.link` and `SalesP.details`. They document screens the suite does not yet visit — the calendar page title, and the customer-details card and link.

### 7.2.4 Verification Depth

Use-case coverage and assertion strength diverge sharply. Counting `Assert` calls per glue class: Calendar 7, EmployeeStage 6, Crm 4, LoginSD 4, Notes 3, LogOutSD 2, Contacts 1, Sales 1, Inventory 0, Session 0. A use case whose final step performs no assertion cannot fail for a wrong result — only for a missing element or an exhausted wait. UC-11, UC-13, UC-14, UC-15, UC-16, UC-19 and UC-20 therefore verify "the UI responded" rather than "the UI is correct", which matters when reading a green report.


## 7.3 UI and Backend Interaction Boundaries

The UI is the only channel through which this project touches the system under test. There is no ERP API client, no database driver, no message queue, and no fixture loader in the codebase: `grep` over `src/main/java` finds no HTTP client, no JDBC usage and no JSON serializer in application code. Everything the suite knows, it learns from the DOM, the browser title, an element attribute, a notification banner, or a downloaded file it never opens.

### 7.3.1 Interaction Boundary Model

```mermaid
flowchart LR
    subgraph Inside["Inside the repository"]
        FEAT["Gherkin features<br/>intent, tags, Examples data"]
        GLUE["Glue methods<br/>92 step bindings"]
        PAGE["Page objects<br/>131 locators"]
        WAIT["Waits<br/>2 s to 20 s explicit"]
        ASSERT["JUnit Assert<br/>28 sites"]
        HOOK["Hooks @After<br/>screenshot on failure, quit"]
    end
    subgraph Seam["The seam - utilities"]
        DRV["Driver.getDriver()<br/>one WebDriver per thread"]
        CFG["ConfigurationReader<br/>configuration.properties"]
    end
    subgraph Browser["Browser process"]
        DOM2["Rendered DOM"]
        TITLE2["Document title"]
        MENU["Menu and hash routes"]
        FILE["Download target"]
    end
    subgraph ERP["ERP server - outside"]
        MODEL["Business rules and<br/>record persistence"]
        I18N["Validation messages<br/>English and French"]
    end
    FEAT --> GLUE
    GLUE --> PAGE
    GLUE --> WAIT
    GLUE --> ASSERT
    PAGE --> DRV
    DRV --> CFG
    DRV --> DOM2
    DOM2 --> TITLE2
    DOM2 --> MENU
    DOM2 --> FILE
    MENU --> ERP
    ERP --> MODEL
    ERP --> I18N
    I18N --> DOM2
    HOOK --> FILE
```

### 7.3.2 What Crosses the Boundary and in Which Direction

| Direction | Payload | Mechanism | Evidence |
|---|---|---|---|
| UI → ERP | Menu clicks and hash-route navigation (`/web#menu_id=274&action=365`) | Selenium `click()` on an `<a>` element | `CrmP.java:61,73`, `SalesP.java:20,71` |
| UI → ERP | Form submissions (create, save, edit, delete, print) | `click()` on `accesskey` buttons and `btn-primary` save buttons | `//button[@accesskey='c']`, `//button[@accesskey='s']`, `//button[@accesskey='a']` in `CrmP.java:16,46,58` |
| UI → ERP | Typed field values | `sendKeys(...)`, frequently followed by `Keys.ENTER` to commit an Odoo many2one or autocomplete field | `Crm.java:36-41`, `Sales.java:44-51` |
| UI → ERP | Drag-and-drop stage transitions | `Actions.clickAndHold(...).moveToElement(...).release()` | `Crm.java:106-119`, `Notes.java:76-80` |
| ERP → UI | Kanban cards, list rows, form widgets | DOM mutation rendered by the ERP client | `o_kanban_view`, `oe_kanban_details`, `o_group` classes in page objects |
| ERP → UI | Validation and success banners | `o_notification_manager`, `alert` class, `o_dialog_warning modal-body` | `InventoryP.java:26-27`, `LoginP.java:28-29`, `LogOutP.java:20-21` |
| ERP → UI | Browser title as the screen name | Document `title` | Seven distinct titles asserted across five glue classes |
| ERP → UI | Native HTML5 constraint message | `getAttribute("validationMessage")` on the login field | `LoginSD.java:56` implies a French browser or ERP locale |
| UI → filesystem | Print and report output | Browser download; the suite never opens the file | `Contacts.java:95-104`, `Crm.java:145-153` |
| Harness → report | Failure screenshot | `TakesScreenshot.getScreenshotAs(OutputType.BYTES)` attached as `image/png` | `Hooks.java:11-18` |

### 7.3.3 Navigation Boundary

Only six navigations bypass the ERP menu, and all six are legitimate entries rather than deep links into a module: `Session.java:14` opens the login URL before the shared background, `LoginSD.java:23` opens it for `@Login`, and `EmployeeStage.java:19,24,60,93` re-opens it inside four employee scenarios. Every subsequent screen change is a click on a rendered element, which is why a renamed menu label breaks a test while a changed URL structure does not.

One boundary inconsistency is worth recording: the login URL is read under two different keys. `Session.java:14` and `LoginSD.java:22-23` use `web.table.url`, while `EmployeeStage.java:24,60,93` use `url`. If the two keys disagree, the shared background and the employee flows authenticate against different tenants while the `@Login` scenarios do not.

### 7.3.4 Session and State Boundary

No state crosses the boundary except the browser session itself.

| Boundary asset | Lifetime | Reset by |
|---|---|---|
| ERP session cookie established at login | One scenario only | `Hooks.teardownScenario` → `Driver.closeDriver()` (`Driver.java:50-55`) quits the browser and clears the thread-local |
| `WebDriver` instance per thread | One scenario | Same hook |
| In-memory `Properties` cache of six keys | Whole JVM | Nothing; loaded once in a static block (`ConfigurationReader.java:11-25`) |
| Business records created by scenarios (customers, opportunities, employees, products, notes, contacts) | Permanent, in the ERP database | Nothing — no cleanup, no teardown delete, no rollback |

That last row is the project's most consequential UI/backend boundary decision: the suite writes real data into the system under test and leaves it there. Because each scenario starts a fresh browser and a fresh login, it cannot rely on state it created earlier, which is why `NotesP` targets a note titled `BDD Approach Framework with Cucumber` that must already exist in the tenant, and why `SalesP` creates the state `Albania` inline through the `Create and Edit...` autocomplete entry.

### 7.3.5 Timing Boundary

Three synchronisation mechanisms overlap, and all three are part of the UI contract:

| Mechanism | Value | Where |
|---|---|---|
| Implicit wait | 10 s per element lookup, set once per browser | `Driver.java:34,40` |
| Explicit wait | 2 s (`Calendar.java:15`, `Crm.java:18`), 3 s (`LoginSD.java:17`, `LogOutSD.java:13`, `EmployeeStage.java:14`), 4 s (`Sales.java:17`), 20 s (`Contacts.java:15`, `Inventory.java:13`, `Notes.java:19`) | One `WebDriverWait` field per glue class |
| Unconditional sleep | 17 calls totalling 53 s — fourteen of 3 s, two of 2 s, one of 7 s (`EmployeeStage.java:48`) | Scattered before navigation and before label reads |

A UI reaction that takes longer than the class's own explicit timeout fails the step even though the 10-second implicit wait is still pending, because `ExpectedConditions` polls with the explicit timeout. This is the most common shape of a timing failure in this suite.

### 7.3.6 Failure Boundary

Failures leave the browser through exactly one route. `Hooks.teardownScenario` (`Hooks.java:11-18`) inspects `scenario.isFailed()`, attaches a full-page PNG under the scenario name, then quits. The four Cucumber plugins (`CukesRunner.java:9-14`) then serialise every step result to `target/cucumber-reports.html`, `target/cucumber.json`, `target/rerun.txt` and the PrettyReports site. The committed reference run shows both shapes this boundary produces: an `AssertionError: expected:<8> but was:<89>` from the CRM total-price check and an `org.openqa.selenium.NoSuchElementException` from a missing pipeline form control, both recorded against `Crm.feature`. The environment of that run is captured in the same file — Chrome 105.0.5195.102 with chromedriver 105.0.5195.52 — which is the only browser version this suite is known to have exercised.

### 7.3.7 Boundary Rules the Code Enforces

- **No server-side shortcut.** Every assertion reads what a human would see: rendered text, a title, a class, an attribute, or `isDisplayed()`.
- **No view-layer assumptions beyond the DOM contract.** The suite never inspects JavaScript state, localStorage, cookies or network traffic.
- **No retry at the boundary.** There is no `WebDriverWait` inside a retry loop and no page-refresh strategy; a single failed lookup ends the step, and `testFailureIgnore=true` (`pom.xml:24`) ensures the build still succeeds.
- **No visual assertion.** Nothing compares pixels; the failure screenshot exists for a human to read, not for the suite to evaluate.


## 7.4 UI Schemas

Because the project ships no views of its own, its UI schema is the contract it holds with the ERP client: which DOM conventions identify a screen, which locator addresses each control, which fields accept which values, and which data are typed into them. All four parts are declarative and live in `src/main/java/com/testinium/pages/` (131 locators) and `src/main/resources/features/` (fixtures).

### 7.4.1 DOM Contract Conventions

Every locator in the page layer addresses a naming convention of the Odoo client rather than an application-specific identifier. These conventions are the schema's vocabulary.

| Convention | Meaning in the UI | Example locator | Used by |
|---|---|---|---|
| `o_` class prefix | Odoo web-client component (Odoo 10/11-era views) | `.o_calendar_container`, `.o_kanban_view`, `.o_searchview`, `.oe_title` | `CalendarP.java:19`, `ContactsP.java:47`, `SalesP.java:56`, `ContactsP.java:50` |
| `accesskey='<letter>'` | Keyboard shortcut on a view button: `c` create, `a` edit/action, `s` save, `l` list | `//button[@accesskey='c']` | `CrmP.java:16,76`, `ContactsP.java:17,20`, `CrmP.java:46,58` |
| `data-id='<n>'` | Kanban column or card position in the current board | `//div[@data-id='1']/div[2]` | `CrmP.java:37-70`, `NotesP.java:38-42` |
| `o_field_input_<n>` | Server-generated widget id inside a form view | `id = "o_field_input_470"` | twelve ids across `SalesP`, `CrmP`, `CalendarP`, `InventoryP`, `EmployeeP` |
| `o_notification_manager` | Toast container for success and validation banners | `//div[@class='o_notification_manager']` | `InventoryP.java:26`, `SalesP.java:65` |
| `alert` class | Login error banner | `className = "alert"` | `LoginP.java:28` |
| `o_dialog_warning modal-body` | Modal warning, used for the post-logout Back-button guard | `//div[@class= 'o_dialog_warning modal-body']` | `LogOutP.java:20` |
| `/web#menu_id=<id>&action=<id>` | Hash route of a menu entry | `//a[@href='/web#menu_id=274&action=365']/span` | `CrmP.java:61,73` (`274/365`, `272/48`), `SalesP.java:20,71` (`447/48`) |
| `o-kanban-button-new` | "Create" control on a kanban board | `className = "o-kanban-button-new"` | `InventoryP.java:20`, `NotesP.java:20`, `SalesP.java:23`, `EmployeeP.java:38` |
| `o_form_button_save` / `o_form_button_edit` | Form-view Save and Edit buttons | `//button[@class='btn btn-primary btn-sm o_form_button_save']` | `InventoryP.java:23`, `NotesP.java:32`, `SalesP.java:53`, `EmployeeP.java:44`, `ContactsP.java:53` |
| `o_required_modifier` | Marks a mandatory field | `//input[@class='o_field_char o_field_widget o_input o_required_modifier']` | `EmployeeP.java:41`, `InventoryP.java:35` |
| jQuery UI / FullCalendar classes | Date-picker and calendar widgets inside the Odoo shell | `.ui-state-highlight`, `.fc-widget-content`, `#ui-id-30` | `CalendarP.java:31,40`, `SalesP.java:47` |
| Document title | Screen identity, `<Module> - Odoo` | `"Products - Odoo"` | `Inventory.java:28` and six further sites |

### 7.4.2 Locator Strategy Distribution

| Strategy | Count | Share | Representative expression |
|---|---|---|---|
| `xpath` | 96 | 73.3 % | `//button[@accesskey='c']`, `(//td[@class='fc-widget-content'])[29]` |
| `partialLinkText` | 12 | 9.2 % | `"CRM"`, `"Contacts"`, `"Goals History"` |
| `id` | 8 | 6.1 % | `oe_main_menu_navbar`, `o_field_input_479` |
| `name` | 8 | 6.1 % | `login`, `password`, `street`, `email`, `name` |
| `className` | 7 | 5.3 % | `o_user_menu`, `o_notification_manager`, `o-kanban-button-new` |
| `cssSelector`, `linkText`, `tagName` | 0 | — | Not used anywhere in the page layer |

Three consequences follow from this distribution. First, XPath dominance means every locator is bidirectional — an ancestor class change invalidates a descendant path even when the target element is untouched. Second, 25 of the 96 XPath expressions are absolute or index-based (`/html/body/div[1]/...`, `(//div[@class='o_checkbox']/input)[12]`, `(//td[@class='fc-widget-content'])[29]`), so they depend on DOM order rather than on identity. Third, two pages address the same three login fields through different strategies — `LoginP` uses `name` (`LoginP.java:13-17`) while `SessionP` and `EmployeeP` use `id` (`SessionP.java:14-21`, `EmployeeP.java:14-21`) — which is why a change to the login form can break some flows and not others.


### 7.4.3 Element Schema: Authentication, Session and Logout Objects

Three page objects address the pre-authentication and post-authentication chrome: the login form, the shared session login, and the user menu used to leave the application.

#### 7.4.3.1 `LoginP` — login form schema (7 elements)

| Field | Locator | Screen role |
|---|---|---|
| `inputEmail` | `name = "login"` | E-mail / username field of the login form |
| `inputPassword` | `name = "password"` | Password field |
| `button` | `xpath = "//button[.='Log in']"` | Submit button; also the target of the ENTER-key scenario, which clicks it |
| `resetPass` | `xpath = "//a[.='Reset Password']"` | Reset-password link — declared, never used |
| `dashboard` | `id = "oe_main_menu_navbar"` | Signed-in main navigation bar; its visibility is the post-login readiness signal |
| `alertErrorMessage` | `className = "alert"` | Error banner shown for wrong credentials |
| `bulletPass` | `name = "password"` | Duplicate address of the password field, read only for its `type` attribute |

#### 7.4.3.2 `SessionP` — shared session login schema (3 elements)

| Field | Locator | Screen role |
|---|---|---|
| `inputLogin` | `id = "login"` | Username field addressed by `id` rather than `name` |
| `inputPass` | `id = "password"` | Password field addressed by `id` |
| `loginButton` | `xpath = "//button[.='Log in']"` | Submit button |

This object is the schema variant used by the `Given User login to test other features` background that seven features depend on (`Session.java:12-18`). It carries no assertion of its own: a rejected login surfaces only when the following step fails to find a module link.

#### 7.4.3.3 `LogOutP` — user menu and warning schema (3 elements)

| Field | Locator | Screen role |
|---|---|---|
| `popUpButton` | `className = "o_user_menu"` | Account avatar that opens the user menu popup |
| `logOutButton` | `xpath = "//a[.='Log out']"` | "Log out" entry inside the popup |
| `warningMess` | `xpath = "//div[@class= 'o_dialog_warning modal-body']"` | Warning modal displayed when the browser Back button is pressed after logout |

The logout screen contract is therefore three interactions — open the avatar menu, choose "Log out", and (for the Back-button case) observe a warning modal — closing with a title assertion of `Login | Best solution for startups` (`LogOutSD.java:25`).


### 7.4.4 Element Schema: CRM and Sales Objects

The two revenue-facing modules hold the largest schemas — 48 of the 131 locators — and both mix stable semantic addresses (menu links, `accesskey` buttons, `name` fields) with environment-specific ones (server-generated input ids, kanban `data-id` positions).

#### 7.4.4.1 `CrmP` — CRM pipeline and customers schema (28 elements)

| Field | Locator | Screen role |
|---|---|---|
| `crmLink` | `partialLinkText = "CRM"` | CRM entry in the main menu |
| `createButton` | `xpath = "//button[@accesskey='c']"` | Create opportunity |
| `opportunityTitle` | `name = "name"` | Opportunity title field on the create form |
| `customer` | `xpath = "//table[@class='o_group o_inner_group o_group_col_6']//div//div//input"` | Customer field of the opportunity form |
| `customerId` | `xpath = "//a[.='&CC']"` | Autocomplete suggestion for the customer |
| `expectedRevenue` | `xpath = "//div[@class='o_row']//input"` | Expected-revenue field |
| `priority` | `xpath = "//table[@class='o_group o_inner_group o_group_col_6']//tr[4]//a[3]"` | Priority star in the fourth form row |
| `createPipeline` | `xpath = "//button[@name='close_dialog']"` | Save-and-close of the create dialog |
| `findTitleTest` | `xpath = "//div[@data-id='1']/div[2]//strong//span"` | Card title in kanban column 1 |
| `totalPrice` | `xpath = "//div[@data-id='1']//b"` | Total of kanban column 1 |
| `buttonPipeline` | `xpath = "//div[@data-id='1']/div[2]"` | Card body in column 1, used to open the record |
| `editButton` | `xpath = "//button[@accesskey='a']"` | Edit the open opportunity |
| `opportunityTitleEdit` | `xpath = "//input[@name='name']"` | Title field in edit mode |
| `expectedRevenueEdit` | `xpath = "//input[@id='o_field_input_125']"` | Revenue field in edit mode (generated id) |
| `probabilityEdit` | `xpath = "//input[@id='o_field_input_127']"` | Probability field in edit mode (generated id) |
| `saveEdit` | `xpath = "//button[@accesskey='s']"` | Save the edit |
| `pipelineSideButton` | `xpath = "//a[@href='/web#menu_id=274&action=365']/span"` | Sidebar route back to the pipeline view |
| `progressPipeline` | `xpath = "//div[@data-id='1']/div[2]"` | Drag source — card in column 1 |
| `progressPipeline2` | `xpath = "//div[@data-id='2']/div[2]"` | Drop target — card area of column 2 |
| `testVerify` | `xpath = "//div[@data-id='2']//div[2]//strong//span"` | Card title in column 2 after the drag |
| `customerSideButton` | `xpath = "//a[@href='/web#menu_id=272&action=48']"` | Sidebar route to CRM customers |
| `createCustomer` | `xpath = "//button[@accesskey='c']"` | Create customer |
| `inputName` | `xpath = "//input[@name='name']"` | Customer name field |
| `createCustomerButton` | `xpath = "//button[@name='close_dialog']"` | Save-and-close of the customer dialog |
| `searchingText` | `xpath = "//input[@class='o_searchview_input']"` | Search bar |
| `nameCustomer` | `xpath = "//span[.='&CC']"` | Customer card bearing the fixed name |
| `duePaymentButton` | `xpath = "//a[@data-section='print']"` | Print section of the action menu |
| `printButton` | `xpath = "/html/body/div[1]/div[2]/div[1]/div[2]/div[2]/div/div[1]/button"` | Print dropdown, addressed by absolute page path |

#### 7.4.4.2 `SalesP` — sales customers schema (20 elements)

| Field | Locator | Screen role |
|---|---|---|
| `salesPartial` | `partialLinkText = "Sales"` | Sales entry in the main menu |
| `customersButton` | `xpath = "//a[@href='/web#menu_id=447&action=48']/span"` | Customers submenu route |
| `createButton` | `xpath = "//button[@class='btn btn-primary btn-sm o-kanban-button-new btn-default']"` | Create customer on the kanban |
| `customerName` | `id = "o_field_input_470"` | Customer name (generated id) |
| `address` | `id = "o_field_input_474"` | Street address (generated id) |
| `stateOptions` | `id = "o_field_input_477"` | State many2one field (generated id) |
| `createAndEditState` | `xpath = "//li[.='Create and Edit...']"` | Inline-create entry of the state autocomplete |
| `stateName` | `id = "o_field_input_516"` | New state name in the inline dialog |
| `stateCode` | `id = "o_field_input_517"` | New state code |
| `countryStateButton` | `id = "o_field_input_518"` | Country field of the inline state dialog |
| `countrySelection` | `xpath = "//li[@id='ui-id-30']/a"` | Autocomplete row at jQuery UI id `ui-id-30` |
| `saveButton` | `xpath = "//button[@class='btn btn-sm btn-primary']/span"` | Save inside the inline dialog |
| `createCustomer` | `xpath = "//button[@class='btn btn-primary btn-sm o_form_button_save']"` | Save the customer form |
| `searchBar` | `xpath = "//div[@class='o_searchview']/input"` | Search bar of the customers kanban |
| `nameCheck` | `xpath = "//strong[@class='o_kanban_record_title oe_partner_heading']/span"` | First kanban card title after a search |
| `warningButton` | `xpath = "//button[@class='btn btn-sm btn-primary']"` | Dialog confirm button — declared, never used |
| `warning` | `xpath = "//div[@class='o_notification_manager']"` | Required-field warning banner |
| `allCustomers` | `xpath = "//div[@class='oe_kanban_global_click o_res_partner_kanban o_kanban_record"]"` | Every customer card, as `List<WebElement>` — declared, never used |
| `link` | `xpath = "//a[@href='/web#menu_id=447&action=48']"` | Customers route without the `span` child — declared, never used |
| `details` | `xpath = "//div[@class=\"oe_kanban_details\"]//span"` | Card detail span — declared, never used |

The Sales schema deserves note for its inline-creation chain: creating a customer requires creating a state record inside the same modal, so `stateOptions → createAndEditState → stateName/stateCode/countryStateButton → countrySelection → saveButton` is a nested form flow expressed entirely as locators, with no intermediate screen.


### 7.4.5 Element Schema: Inventory and Contacts Objects

Inventory and Contacts carry the two clearest required-field interactions in the suite: a mandatory product name guarded by `o_required_modifier`, and a contact form whose fields are addressed by their stable `name` attributes.

#### 7.4.5.1 `InventoryP` — products schema (8 elements)

| Field | Locator | Screen role |
|---|---|---|
| `inventoryModule` | `partialLinkText = "Inventory"` | Inventory entry in the main menu |
| `products` | `partialLinkText = "Products"` | Products submenu entry |
| `createBtn` | `className = "o-kanban-button-new"` | Create product on the kanban |
| `saveBtn` | `xpath = "//button[@class='btn btn-primary btn-sm o_form_button_save']"` | Save the product form |
| `fieldError` | `className = "o_notification_manager"` | Notification container that reports `The following fields are invalid:` |
| `productName` | `id = "o_field_input_479"` | Product name field (generated id) |
| `productsList` | `xpath = "//span[.='EY']"` | Product card with a fixed name in the listing |
| `createdProduct` | `xpath = "//span[@class='o_field_char o_field_widget o_required_modifier']"` | The mandatory char field showing the saved value |

The product schema is internally inconsistent in a way that matters to maintenance: the flow types `IBM` into `productName` (`Inventory.java:49`) but verifies the listing through a span whose text must be `EY` (`InventoryP.java:32-33`), a value the suite never enters. The check can only pass against a tenant that already contains a product called `EY`.

#### 7.4.5.2 `ContactsP` — contacts schema (16 elements)

| Field | Locator | Screen role |
|---|---|---|
| `contactModule` | `partialLinkText = "Contacts"` | Contacts entry in the main menu |
| `createContact` | `xpath = "//button[@accesskey='c']"` | Create contact |
| `callList` | `xpath = "//button[@accesskey='l']"` | Switch the kanban to list view |
| `nameInput` | `name = "name"` | Contact name |
| `streetInput` | `name = "street"` | Street |
| `phoneNoInput` | `name = "phone"` | Phone number |
| `emailInput` | `name = "email"` | E-mail address |
| `okBtn` | `xpath = "//span[.='Ok']"` | Confirmation control after saving |
| `newContact` | `xpath = "(//div[@class='o_checkbox']/input)[12]"` | Twelfth row checkbox in the list view |
| `actionInput` | `xpath = "(//div[@class='o_cp_sidebar']/div/div)[2]"` | Action dropdown in the control-panel sidebar |
| `deleteInput` | `xpath = "//a[@data-index='3']"` | Fourth entry of the Action menu, read for the label `Deleted` |
| `firstUser` | `xpath = "(//div[@class='o_kanban_view o_res_partner_kanban o_kanban_ungrouped']/div)[1]"` | First kanban card |
| `editTitle` | `xpath = "//div[@class='oe_title']"` | Title block of the opened contact |
| `editBtn` | `xpath = "//button[@class='btn btn-primary btn-sm o_form_button_edit']"` | Edit the contact |
| `printInput` | `xpath = "//div[@class='btn-group o_dropdown open']"` | Open print dropdown |
| `duePayment` | `xpath = "(//div[@class='btn-group o_dropdown open']/button)"` | First button of the open print dropdown — the due-payments report |

Contacts is the only schema that spans both view types (kanban card and list row) and the only one that reaches a browser download, and its two position-based locators (`[12]` checkbox, `[1]` card) make record selection depend on list size and ordering rather than on the record created by the scenario.


### 7.4.6 Element Schema: Calendar and Notes Objects

Calendar and Notes are the two widgets whose schema mixes Odoo view chrome with third-party widget internals, which makes them the most layout-sensitive part of the page layer.

#### 7.4.6.1 `CalendarP` — calendar and event schema (21 elements)

| Field | Locator | Screen role |
|---|---|---|
| `title` | `xpath = "//title[.='Meetings - Odoo']"` | Document-title element — declared, never used |
| `calendarButton` | `partialLinkText = "Calendar"` | Calendar entry in the main menu |
| `calendarModule` | `className = "o_calendar_container"` | Calendar container; readiness signal for the module |
| `day` | `xpath = "//button[.='Day']"` | Day-view button |
| `week` | `xpath = "//button[.='Week']"` | Week-view button |
| `month` | `xpath = "//button[.='Month']"` | Month-view button |
| `dayCalendar` | `className = "ui-state-highlight"` | Highlighted day in the date picker |
| `monthAndYearCalendar` | `xpath = "//td[@class=' ui-datepicker-days-cell-over  ui-datepicker-current-day ui-datepicker-today']"` | Today cell; read for its `data-month` and `data-year` attributes |
| `dateActual` | `xpath = "//div[@class='o_control_panel']/ol/li"` | Breadcrumb label that renders `Meetings (Month Day, Year)` or `Meetings (Month Year)` |
| `dateBox` | `xpath = "(//td[@class='fc-widget-content'])[29]"` | Twenty-ninth FullCalendar cell — the click target for creating an event |
| `createNote` | `xpath = "//div[@class='modal-header']"` | Event modal header; presence proves the modal opened |
| `summaryBox` | `xpath = "//input[@name='name']"` | Summary field of the event modal |
| `createButton` | `xpath = "//button[@class='btn btn-sm btn-primary']"` | Create button of the modal |
| `getNote` | `xpath = "//div[@class='o_field_name o_field_type_char']"` | Created event's name in the grid |
| `createdNote` | `className = "o_field_name"` | Any event name element; used as an existence check |
| `editButton` | `xpath = "//button[@class='btn btn-sm btn-primary']"` | Guaranteed distinct collapsed expression (`//button[.='Save']`) | Open event view; then Save the edit |
| `createdModele` | `xpath = "//div[@class='modal-content']"` | Event modal body |
| `tagsCheckbox` | `id = "o_field_input_59"` | Tag checkbox in the event form (generated id); `isSelected()` called and discarded |
| `saveButton` | `xpath = "//span[.='Save']"` | Save control |
| `selectNote` | `xpath = "//div[@class='o_field_name o_field_type_char']"` | Same expression as `getNote`; used to select the event |

#### 7.4.6.2 `NotesP` — notes kanban schema (10 elements)

| Field | Locator | Screen role |
|---|---|---|
| `tabindex` | `xpath = "//a[. = 'Create and Edit...']"` | Inline "Create and Edit..." entry of the tag autocomplete |
| `notesModule` | `partialLinkText = "Notes"` | Notes entry in the main menu |
| `creatingNotes` | `xpath = "//button[@class='btn btn-primary btn-sm o-kanban-button-new']"` | Create note |
| `tagsN` | `xpath = "//input[@class='o_input ui-autocomplete-input']"` | Tag autocomplete input |
| `description` | `xpath = "//div[@class='note-editable panel-body']"` | Rich-text description editor |
| `createdMessage` | `xpath = "//p[.='Note created']"` | Success banner text |
| `saveBtn` | `xpath = "//button[@class='btn btn-primary btn-sm o_form_button_save']"` | Save the note |
| `appK` | `xpath = "//span[.='BDD Approach Framework with Cucumber']"` | Card title of a note that must pre-exist in the tenant |
| `newTable` | `xpath = "(//div[@data-id='1193']/div)[2]"` | Card in the `New` kanban column (record id 1193) |
| `todayTable` | `xpath = "(//div[@data-id='1194']/div)[1]"` | Header area of the `Today` column (record id 1194) |

Two schema traits are specific to these widgets. `CalendarP.editButton` shares its expression with `createButton`, and `selectNote` shares its expression with `getNote`, so the same element is addressed under two semantic names — a reader can no longer tell which control a step means from the field name alone. And both Notes column locators embed database record ids (`1193`, `1194`), which exist only in the tenant where the suite was authored; against any other database the drag source and target do not resolve.


### 7.4.7 Element Schema: Employee Object

The employee module is the only schema that reaches four side-menu stages and the only one that carries its own credentials.

#### 7.4.7.1 `EmployeeP` — employees schema (15 elements)

| Field | Locator | Screen role |
|---|---|---|
| `inputLogin` | `id = "login"` | Username field, third variant of the login schema |
| `inputPass` | `id = "password"` | Password field |
| `loginButton` | `xpath = "//button[.='Log in']"` | Submit button |
| `emplStage` | `partialLinkText = "Employees"` | Employees stage of the side menu |
| `badgesBtn` | `partialLinkText = "Badges"` | Badges stage |
| `challengesBtn` | `partialLinkText = "Challenges"` | Challenges stage |
| `goalsHistoryBtn` | `partialLinkText = "Goals History"` | Goals History stage |
| `departmentsBtn` | `partialLinkText = "Departments"` | Departments stage |
| `createBtn` | `xpath = "//button[@class='btn btn-primary btn-sm o-kanban-button-new btn-default']"` | Create employee on the kanban |
| `employeesName` | `xpath = "//input[@class='o_field_char o_field_widget o_input o_required_modifier']"` | Mandatory employee name field |
| `savedMessage` | `xpath = "//button[@class='btn btn-primary btn-sm o_form_button_save']"` | Save control, named for the message it produces |
| `createdMessage` | `xpath = "//p[.='Employee created']"` | Success banner text |
| `chooseEmployee` | `xpath = "//html/body/div[1]/div[2]/div[2]/div/div/div/div[1]"` | First employee card, absolute body path |
| `editEmployee` | `xpath = "//html/body/div[1]/div[2]/div[1]/div[2]/div[1]/div/div[1]/button[1]"` | First button of the record toolbar, absolute body path |
| `nameEdit` | `xpath = "//*[@id=\"o_field_input_678\"]"` | Name field in edit mode, wildcard on a generated id |

The class also carries behaviour, not only locators: `login()` and `login(String, String)` both type the literal account `posmanager50@info.com` / `posmanager` and click submit, ignoring the parameters of the two-argument overload (`EmployeeP.java:59-69`). The employee flow therefore re-authenticates with a credential that appears nowhere in the feature files, on top of the credentials the scenario already used.


### 7.4.8 Form Field and Validation Schema

A field in this UI is defined less by its widget than by the way the suite must address it and the feedback it produces. The following schema is the one the glue layer actually depends on.

#### 7.4.8.1 Field-Type Schema

| Field type | How the suite addresses it | Behaviour it relies on | Evidence |
|---|---|---|---|
| Named text input | `name = "login" \| "password" \| "name" \| "street" \| "phone" \| "email"` | Value accepted directly; `clear()` used before overwrite on contacts and CRM edits | `LoginP.java:13-17`, `ContactsP.java:23-33`, `Contacts.java:29-45` |
| Id-addressed text input | `id = "login" \| "o_field_input_<n>"` | Same field reached through the second schema variant | `SessionP.java:14-18`, `SalesP.java:26-32` |
| Masked password | `name = "password"`, `getAttribute("type")` | Browser masks the value, so the attribute equals `password` | `LoginSD.java:60-63` |
| Mandatory char field | class token `o_required_modifier` | Save is rejected while empty and a notification appears | `EmployeeP.java:41`, `InventoryP.java:35` |
| Many2one autocomplete | input class `o_input ui-autocomplete-input` or the field's own input, then a `li` suggestion | Selection commits on `Keys.ENTER` or on clicking the suggestion element | `NotesP.java:23-24`, `CrmP.java:22-26`, `Notes.java:33-37`, `Crm.java:36-38` |
| Inline record creation | `li` text `Create and Edit...` inside the autocomplete | Opens a nested dialog whose fields are then typed before the outer form is saved | `SalesP.java:35-51`, `NotesP.java:14-15` |
| Checkbox | generated id or `o_checkbox input`, read with `isSelected()` | Selection state is queried, never asserted | `CalendarP.java:67-68`, `ContactsP.java:38-39` |
| Rich-text editor | `div.note-editable.panel-body` | `sendKeys` and `clear()` work on a `contenteditable` panel as on an input | `NotesP.java:26-27`, `Notes.java:39-43, 61-67` |
| Calendar cell | `td.fc-widget-content` at a fixed index | Clicking an empty cell opens the create-event modal | `CalendarP.java:40-41`, `Calendar.java:160-164` |
| Date-picker attribute | `data-month`, `data-year` on the current-day cell | Month name is derived by a 12-branch `switch` and formatted into the expected label | `Calendar.java:54-98` |
| Action buttons | `@accesskey` letter, visible text, or `o_form_button_*` class | Create/save/edit are located by keyboard shortcut rather than by label | `CrmP.java:16,46,58`, `ContactsP.java:17,20,53` |
| Kanban card | `div[data-id='<column>']/div[2]`, `strong span` title, `b` total | Card position determines both drag source and drop target | `CrmP.java:37-70`, `NotesP.java:38-42` |
| Browser-native constraint | `getAttribute("validationMessage")` on the login input | The message is supplied by the browser, in the browser's locale | `LoginSD.java:54-58` |

#### 7.4.8.2 Feedback and Message Schema

| Message or signal | Where it appears | Read through | Verified |
|---|---|---|---|
| `Veuillez renseigner ce champ.` | Native tooltip of the empty required login field | `validationMessage` attribute | Asserted equal to the Gherkin string (`LoginSD.java:54-58`) |
| Login error banner | `div.alert` under the form | `isDisplayed()` | Asserted (`LoginSD.java:49-52`) |
| `The following fields are invalid:` | `o_notification_manager` toast | `getText()` | Printed only; Inventory discards `isDisplayed()` (`Sales.java:87-96`, `Inventory.java:42-45`) |
| `Note created` | Success banner paragraph | `getText()` | Asserted (`Notes.java:49-54`) |
| `Employee created` | Success banner paragraph | `isDisplayed()` | Asserted (`EmployeeStage.java:76-82`) |
| `Deleted` | Action-menu entry label | `getText()` | Asserted, but the label is static — it does not prove deletion (`Contacts.java:72-77`) |
| `Today` | Kanban column header | `getText()` | Asserted, but proves the column exists rather than that a card moved (`Notes.java:82-88`) |
| Post-logout warning modal | `o_dialog_warning modal-body` | `isDisplayed()` | Asserted after `navigate().back()` (`LogOutSD.java:30-34`) |
| Screen titles | Document title | `getTitle()` | Asserted at seven points; one comparison in `Sales.java:31-37` is order-dependent because it builds the expected value from the live title |

#### 7.4.8.3 Value Formatting Schema

Two screens require the expected value to be computed rather than copied. The calendar breadcrumb must read `Meetings (September 27, 2022)` in day view and `Meetings (September 2022)` in month view, assembled from `data-month + 1`, `data-year` and the highlighted cell text (`Calendar.java:49-158`). The CRM pipeline total must satisfy `Integer.parseInt(totalPrice.getText()) + 8 == 89`, i.e. the on-screen figure must parse to exactly `81` (`Crm.java:46-56`). Both are formatting assumptions: a thousands separator, a currency symbol, a percentage or a non-Gregorian month name changes the parse and fails the step without any product defect.


### 7.4.9 Data Fixture Schema

Every value typed into the UI is a literal, either in a `.feature` file or in a glue method. `com.github.javafaker:javafaker` 1.0.2 is declared in `pom.xml:48-53` and imported nowhere in `src/main/java`, so no data is generated, no value is randomised, and repeated runs re-enter the same strings against the same tenant.

| Fixture | Values | Declared in | Typed at |
|---|---|---|---|
| Valid accounts (SalesManager) | `salesmanager7@info.com` … `salesmanager19@info.com`, password `salesmanager` | `Login.feature:20-35` | `LoginSD.java:26-39` |
| Valid accounts (PosManager) | `posmanager5@info.com` … `posmanager19@info.com`, password `posmanager` | `Login.feature:37-54` | as above |
| Invalid accounts | `salesmanager6` / `saLesManager`; `salesm27aners@info.com`; `salesmanager8` / `sale@g@0fz8r`; `salesmanage28` / `saleSM2na2er`; `salesmanager10` / `SaLeSMaNaGeR`; `posmanager5` / `posmanager1`; `posmanagerr6@info.com`; `posmanger8` / `posmager`; `posmanager8` / `po2sm232ger`; `posmanager9` / `posFkc@ma#$` | `Login.feature:65-81` | `LoginSD.java:26-39` |
| Password-masking samples | `saLesManager`, `posmanager` | `Login.feature:110-118` | `LoginSD.java:31-34` |
| Employee-flow account | `posmanager50@info.com` / `posmanager` | `EmployeeP.java:59-69` | `EmployeeP.login()` |
| Customer state record | name `Albania`, code `78`, country chosen at `#ui-id-30` | `Sales.java:48-51` | inline state dialog |
| Customer record | name `Lucas`, address `1 boulevard auguste rodin 75000` | `Sales.java:44-45` | customer form |
| Contact record | name `&Dustin`, street `Haussman`, phone `+99999999999`, e-mail `abcd@info.com` | `Contact.feature:16-17, 35-36` | contact form |
| CRM opportunity | title `test` with ENTER, revenue `8`, priority star; edit to `Test2` / `30` / `2` | `Crm.feature:23-24`, `Crm.java:36-41, 75-80` | opportunity form |
| CRM customer | name `Test`, search string `aa`, card name `&CC` | `Crm.java:138-141` | customer dialog |
| Product | name `IBM`; listing check looks for `EY` | `Inventory.java:49`, `InventoryP.java:32` | product form |
| Note | tag `New Tag`, description `This note is an example for the Testinium App`, edit text `FKASDFGASDFADSFADS`, pre-existing card `BDD Approach Framework with Cucumber` | `Notes.java:35-64`, `NotesP.java:35` | notes kanban |
| Calendar event | summary `Test test` (outline) and `Test`; edited summary `Hello My Friends` | `Calendar.feature:29-31, 37`, `Calendar.java:192` | event modal |
| Employee | `Cristiano Ronaldo`, `Lionel Messi`, renamed to `Sterling` | `EmployeeFc.feature:21-33`, `EmployeeStage.java:102` | employee form |

Three fixture decisions shape the UI test design:

- **Data is not unique.** Names such as `Test`, `Lucas`, `IBM` and `New Tag` are reused on every run, so a second execution against the same tenant competes with the records the first run created. No assertion distinguishes the new record from the old one.
- **Two fixtures are preconditions the suite does not create.** The CRM customer `&CC`, the note `BDD Approach Framework with Cucumber` and the product `EY` must already exist in the target tenant; a fresh database fails those steps regardless of application quality.
- **One credential is duplicated.** `EmployeeP.login()` re-authenticates mid-scenario with `posmanager50@info.com`, a value absent from all ten feature files, so the employee flow's identity differs from every other flow's.


### 7.4.10 Schema Fragility Rules

The schema is conventional rather than contractual, and the conventions it leans on are the ones most likely to change. The rules below are the maintenance contract a reader should assume when a locator stops resolving.

| Fragility class | Occurrences | Example | What breaks it |
|---|---|---|---|
| Absolute body path | 3 | `/html/body/div[1]/div[2]/…/button` (`CrmP.java:94`), `//html/body/div[1]/div[2]/…/div[1]` (`EmployeeP.java:50,53`) | Any added wrapper, banner or toolbar above the target shifts every index |
| Fixed positional index | 15 | `(//div[@class='o_checkbox']/input)[12]`, `(//td[@class='fc-widget-content'])[29]`, `//tr[4]//a[3]` | Record count, month length or row order changes which element matches |
| Server-generated field id | 12 distinct ids | `o_field_input_125`, `o_field_input_470`, `o_field_input_678` | Any change to the form layout renumbers the fields |
| Environment record id | 2 | `data-id='1193'` (New), `data-id='1194'` (Today) in `NotesP.java:38-42` | Pointing the suite at another tenant, or re-creating the stage records |
| Hard-coded menu and action ids | 3 routes | `menu_id=274&action=365`, `menu_id=272&action=48`, `menu_id=447&action=48` | Menu re-organisation, or a different database seeded with different ids |
| Visual style class in the locator | 21 | `btn btn-primary btn-sm o_form_button_save`, `btn btn-primary btn-sm o-kanban-button-new btn-default` | A theme or Bootstrap version change that drops or reorders a class token |
| Third-party widget internals | 4 | `ui-state-highlight`, `ui-id-30`, `fc-widget-content`, `note-editable panel-body` | Upgrading jQuery UI, FullCalendar or the rich-text editor inside the ERP |
| Visible text as identity | 9 | `//a[.='Log out']`, `//span[.='EY']`, `//p[.='Note created']`, `partialLinkText = "Goals History"` | A locale switch, a label reword or a translated tenant |
| Duplicate expression under two names | 5 pairs | `CalendarP.createButton` ≡ `CalendarP.editButton`; `CalendarP.getNote` ≡ `CalendarP.selectNote`; `CrmP.createButton` ≡ `CrmP.createCustomer`; `CrmP.createPipeline` ≡ `CrmP.createCustomerButton`; `CrmP.opportunityTitle` ≡ `CrmP.inputName` | Nothing breaks, but the field name stops describing the control, so a fix applied to one name silently affects the other screen |
| Two schemas for one screen | login form | `LoginP` uses `name`; `SessionP` and `EmployeeP` use `id` | A change to the login form breaks some flows and not others, masking the regression |

Two numbers stated earlier in this section are corrected here for accuracy. The count of absolute or index-based XPath expressions is **15**, not the 25 given in section 7.4.2. The role cell of the `editButton` row in section 7.4.6.1 should read: *primary button inside the opened event view; shares its expression with `createButton` and commits the edit together with `saveButton`.*

Taken together, the schema means a maintenance change to any ERP screen arrives as a locator change in one page class — the intended benefit of the page-object layer — but the same change can arrive from a pure styling upgrade, a locale switch, a seeded-id difference or a course of records, none of which is a product defect.


## 7.5 Screens Required

Twenty-three screens must exist and behave as described for the suite to run. Every one belongs to the ERP application; the project builds none of them. The "required" column states how each screen is proven to exist — by an asserted title, or only by the presence of an element.

### 7.5.1 Screen Inventory

| ID | Screen | Identity evidence | Reached by | Page object | Used by |
|---|---|---|---|---|---|
| S-01 | Login | Asserted title `Login \| Best solution for startups` (`LogOutSD.java:25`); fields `name=login`, `name=password`, button `Log in` | Direct `get(url)` | `LoginP`, `SessionP`, `EmployeeP` | UC-01…UC-07 |
| S-02 | Dashboard / Home with top navigation bar | Asserted title `Odoo`; nav bar `#oe_main_menu_navbar` (`LoginP.java:25`) | Valid login | `LoginP.dashboard` | UC-01, UC-05, all module backgrounds |
| S-03 | User menu popup and warning modal | Element presence: `.o_user_menu`, `//a[.='Log out']`, `.o_dialog_warning.modal-body` | Click on the account avatar | `LogOutP` | UC-06, UC-07 |
| S-04 | CRM pipeline kanban | Element presence: columns `div[data-id='1']`, `div[data-id='2']`, card titles `strong span` | Menu `CRM` / route `menu_id=274&action=365` | `CrmP` | UC-08, UC-09, UC-10 |
| S-05 | CRM opportunity form (create and edit) | Element presence: `button[accesskey='c']` / `[accesskey='a']` / `[accesskey='s']`, fields `name`, `o_field_input_125`, `o_field_input_127` | Create or open a card | `CrmP` | UC-08, UC-09 |
| S-06 | CRM customers kanban with search | Element presence: `.o_searchview_input`, route `menu_id=272&action=48` | Sidebar customers entry | `CrmP` | UC-11 |
| S-07 | CRM customer print dropdown | Element presence: `a[data-section='print']`, absolute-path print button | Toolbar print control | `CrmP` | UC-11 |
| S-08 | Sales customers kanban | Asserted title `Customers - Odoo` (`Sales.java:31`); `.o_searchview`, kanban cards | Menu `Sales` → `Customers` / route `menu_id=447&action=48` | `SalesP` | UC-12, UC-13 |
| S-09 | Sales customer form with inline state dialog | Element presence: `o_field_input_470/474/477`, `li` `Create and Edit...`, save control | Create on the kanban | `SalesP` | UC-12, UC-13 |
| S-10 | Inventory products kanban | Asserted title `Products - Odoo` (comparison result discarded, `Inventory.java:26-29`); `.o-kanban-button-new` | Menu `Inventory` → `Products` | `InventoryP` | UC-14, UC-15 |
| S-11 | Inventory product form | Element presence: `o_required_modifier` name field `o_field_input_479`, `o_form_button_save` | Create on the kanban | `InventoryP` | UC-14, UC-15, UC-16 |
| S-12 | Contacts kanban | Element presence: `.o_kanban_view.o_res_partner_kanban.o_kanban_ungrouped` | Menu `Contacts` | `ContactsP` | UC-17, UC-19 |
| S-13 | Contacts list view | Element presence: `button[accesskey='l']`, row checkboxes `.o_checkbox input` | List toggle | `ContactsP` | UC-18 |
| S-14 | Contact form (create and edit) | Element presence: `name`, `street`, `phone`, `email`, `.oe_title`, `o_form_button_edit` | Create or open a card | `ContactsP` | UC-17, UC-18, UC-19 |
| S-15 | Contacts Action menu and print dropdown | Element presence: `.o_cp_sidebar`, `a[data-index='3']`, `.btn-group.o_dropdown.open` | Sidebar Action control | `ContactsP` | UC-18, UC-20 |
| S-16 | Calendar module in Day, Week and Month views | Asserted title `Meetings - Odoo` (`Calendar.java:44`); `.o_calendar_container`, `Day`/`Week`/`Month` buttons | Menu `Calendar` | `CalendarP` | UC-21 |
| S-17 | Calendar event modal | Element presence: `.modal-header`, `input[name='name']`, `.modal-content`, `Save` | Click a `td.fc-widget-content` cell | `CalendarP` | UC-22 |
| S-18 | Notes kanban with New and Today columns | Element presence: columns `data-id='1193'`, `data-id='1194'`, `.o-kanban-button-new` | Menu `Notes` | `NotesP` | UC-23 |
| S-19 | Note form (tag autocomplete, rich-text description) | Element presence: `.o_input.ui-autocomplete-input`, `.note-editable.panel-body`, `o_form_button_save` | Create on the kanban | `NotesP` | UC-23 |
| S-20 | Employees kanban | Asserted title `Employees - Odoo` (`EmployeeStage.java:32`) | Menu `Employees` | `EmployeeP` | UC-24 |
| S-21 | Employee form (new and edit) | Asserted title `New - Odoo` (`EmployeeStage.java:71`); `o_required_modifier` name field, `o_field_input_678` | Create or open a card | `EmployeeP` | UC-24 |
| S-22 | Departments stage, plus Badges, Challenges and Goals History | Asserted title `Departments - Odoo` (`EmployeeStage.java:52`) | Side-menu stages | `EmployeeP` | UC-24 |
| S-23 | Notification and toast surfaces (cross-cutting) | Element presence: `.o_notification_manager`, `div.alert`, `.o_dialog_warning.modal-body` | Any save, delete or validation failure | `InventoryP`, `SalesP`, `LoginP`, `LogOutP` | UC-02, UC-03, UC-13, UC-16, UC-23 |

### 7.5.2 Navigation Map

```mermaid
flowchart TB
    S01["S-01 Login<br/>title: Login | Best solution for startups"]
    S02["S-02 Dashboard<br/>title: Odoo, nav bar oe_main_menu_navbar"]
    S03["S-03 User menu and warning modal"]
    subgraph CRMGroup["CRM screens"]
        S04["S-04 Pipeline kanban"]
        S05["S-05 Opportunity form"]
        S06["S-06 Customers kanban and search"]
        S07["S-07 Customer print dropdown"]
    end
    subgraph SalesGroup["Sales screens"]
        S08["S-08 Customers kanban"]
        S09["S-09 Customer form and inline state dialog"]
    end
    subgraph InvGroup["Inventory screens"]
        S10["S-10 Products kanban"]
        S11["S-11 Product form"]
    end
    subgraph ConGroup["Contacts screens"]
        S12["S-12 Contacts kanban"]
        S13["S-13 Contacts list view"]
        S14["S-14 Contact form"]
        S15["S-15 Action menu and print dropdown"]
    end
    subgraph CalGroup["Calendar screens"]
        S16["S-16 Day, Week, Month views"]
        S17["S-17 Event modal"]
    end
    subgraph NoteGroup["Notes screens"]
        S18["S-18 Notes kanban New and Today"]
        S19["S-19 Note form"]
    end
    subgraph EmpGroup["Employees screens"]
        S20["S-20 Employees kanban"]
        S21["S-21 Employee form"]
        S22["S-22 Departments and side stages"]
    end
    S01 --> S02
    S02 --> S03
    S03 --> S01
    S02 --> S04
    S04 --> S05
    S04 --> S06
    S06 --> S07
    S02 --> S08
    S08 --> S09
    S02 --> S10
    S10 --> S11
    S02 --> S12
    S12 --> S13
    S12 --> S14
    S14 --> S15
    S02 --> S16
    S16 --> S17
    S02 --> S18
    S18 --> S19
    S02 --> S20
    S20 --> S21
    S20 --> S22
```

### 7.5.3 Which Screens a Run Actually Touches

Screen coverage is not the same as suite coverage. `CukesRunner` filters on `tags = "@Smoke"` (`CukesRunner.java:18`), and only `Crm.feature:1` carries that tag, so a default `mvn test` visits S-01, S-02 and S-04 to S-07 and nothing else. The other eighteen screens run only after the tag filter is changed or a feature is launched directly — which is why the committed report contains just two features, `Testinium app CRM Module` (19 steps, 2 failed) and `Testinium app Inventory feature` (5 steps, passed), a pairing produced by two different runs whose outputs were merged.

Five screens are never proven by a title assertion: S-03, S-04, S-06, S-12 and S-18. For those, an element-presence check is the only evidence that the screen loaded, so a wrong-screen load can pass a step that a title assertion would have caught.


## 7.6 User Interactions

The suite synthesises twelve kinds of user gesture. Their distribution is narrow by design — no hover, no keyboard navigation, no scrolling, no file upload — which bounds both what the UI scenarios can prove and what a green run means.

### 7.6.1 Interaction Catalogue

| Interaction | Selenium mechanism | Count | Representative site |
|---|---|---|---|
| Click a menu or sidebar link | `WebElement.click()` on `partialLinkText` or a menu-hash anchor | 11 distinct menu links | `EmployeeStage.java:30,37-47`, `Crm.java:23,91,134` |
| Click an action button | `click()` on `@accesskey` or `o_form_button_*` | 12 create/save/edit sites | `Crm.java:29,74,86`, `Notes.java:30,42,47` |
| Click a kanban card to open a record | `click()` on a card body | 4 | `Crm.java:72`, `Contacts.java:81`, `EmployeeStage.java:98` |
| Type text | `sendKeys(String)` | 32 | `LoginSD.java:28,33`, `Contacts.java:33-44` |
| Overwrite an existing value | `clear()` then `sendKeys(...)` | 6 | `Crm.java:75-80`, `Notes.java:63`, `EmployeeStage.java:101-102` |
| Commit with the keyboard | `sendKeys(..., Keys.ENTER)` | 9 | `Crm.java:36,40,76-80`, `Sales.java:68` |
| Select from an autocomplete | `click()` on a `li` suggestion | 5 | `Crm.java:38`, `Sales.java:47,51`, `Notes.java:36` |
| Drag a card between columns | `Actions.clickAndHold(...).pause(2000).moveToElement(...).pause(2000).release()` | 2 | `Crm.java:106-119`, `Notes.java:76-80` |
| Open the account menu and log out | `click()` twice through the popup | 1 | `LogOutSD.java:16-21` |
| Navigate back in browser history | `navigate().back()` | 1 | `LogOutSD.java:30-34` |
| Trigger a print/download | `click()` on the print section of an action menu | 2 | `Crm.java:145-153`, `Contacts.java:95-104` |
| Read state for verification | `getText()`, `isDisplayed()`, `isSelected()`, `getAttribute("type" \| "validationMessage" \| "data-month" \| "data-year")`, `getTitle()` | 39 reads plus 28 assertions | `LoginSD.java:45-62`, `Calendar.java:53-56` |

The only raw locator used outside the page layer is `By.name("login")` in `LoginSD.java:56`, needed because the native validation message belongs to the input itself rather than to any element the page object exposes.

### 7.6.2 Representative Interaction Sequence

The sales customer flow shows the interaction vocabulary in combination — menu navigation, a nested inline record creation, ENTER-committed autocompletes, two saves, and a search.

```mermaid
sequenceDiagram
    participant G as "Gherkin step"
    participant S as "Sales glue"
    participant P as "SalesP locators"
    participant W as "WebDriver session"
    participant E as "ERP web client"
    G->>S: "User click on the sales dashboard"
    S->>P: salesPartial
    P->>W: click menu link
    W->>E: hash route navigation
    G->>S: "User click customers button"
    S->>P: customersButton
    P->>W: click submenu
    S->>W: getTitle
    W-->>S: "Odoo or Customers - Odoo"
    S->>S: assertEquals built from the live title
    G->>S: "User can create the customer"
    S->>P: createButton, customerName, address
    S->>W: sendKeys Lucas and street
    S->>P: stateOptions, createAndEditState
    S->>W: click autocomplete entry
    S->>P: stateName, stateCode, countryStateButton, countrySelection
    S->>W: type Albania and 78, pick country row
    G->>S: "User can save the customer"
    S->>P: saveButton, createCustomer
    S->>W: click save twice
    G->>S: "User can find his name from search bar"
    S->>P: searchBar, nameCheck
    S->>W: sendKeys name plus ENTER
    W-->>S: card title text
    S->>S: print values to stdout, no assertion
```

### 7.6.3 Interaction Conventions and Their Failure Modes

| Convention | Appearance in code | Consequence |
|---|---|---|
| Wait for the element that was just clicked | `crm.crmLink.click()` then `wait.until(visibilityOf(crm.crmLink))` (`Crm.java:23-24`, repeated in `Calendar.java:19-20`, `Sales.java:21-22`, `Notes.java:24`) | The wait proves nothing about the next screen, so the following step races the view transition |
| Fixed sleep before navigation | `Thread.sleep(3000)` before 14 clicks, `Thread.sleep(7000)` before departments (`EmployeeStage.java:48`) | Adds 53 s per pass but still does not guarantee the ERP has rendered |
| Type, then press ENTER to commit | `sendKeys("8" + Keys.ENTER)` (`Crm.java:40`) | Commits many2one and monetary fields without checking the value was accepted |
| Drag with fixed pauses | two 2 s `pause` calls and a 2 s sleep around the drop | Position-sensitive; no assertion on the dragged card, only on the destination column or the other card |
| Verify by reading then discarding | `inventory.fieldError.isDisplayed()` (`Inventory.java:44`), `calendarP.tagsCheckbox.isSelected()` (`Calendar.java:194`), `getTitle().equals(...)` (`Inventory.java:28`) | The step passes whatever the UI showed |

### 7.6.4 Interactions the Suite Never Performs

No code path presses `Keys.TAB`, uses an `accesskey` letter as a keystroke, hovers with `moveToElement` outside a drag, scrolls, resizes the window below `maximize()`, switches frames, accepts a native alert, uploads a file, reads the clipboard, or interacts with two browser windows. Every `accesskey` locator therefore exercises the button by click, not by shortcut, so the keyboard-shortcut behaviour those attributes advertise is untested. Downloads are triggered but never inspected: no download directory, timeout or file assertion exists anywhere in `src`.


## 7.7 Visual Design Considerations

This project designs no screen of the ERP it tests, so its visual design considerations fall into three groups: the visual assumptions it imposes on the application under test, the rendering conditions its runs require, and the design of the one interface it does own — the generated report site.

### 7.7.1 Visual Assumptions Imposed on the Application Under Test

| Assumption | Where it is baked in | Visual change that breaks the suite |
|---|---|---|
| Control styling stays as styled | 21 locators embed full Bootstrap class strings such as `btn btn-primary btn-sm o_form_button_save` and `btn btn-primary btn-sm o-kanban-button-new btn-default` | A theme refresh that drops one token invalidates the locator even though the button still works |
| Kanban column order is fixed | `data-id='1'` is the drag source and `data-id='2'` the drop target (`CrmP.java:64-68`); `data-id='1193'` is `New` and `1194` is `Today` (`NotesP.java:38-42`) | Re-ordering stages, or any second database where those ids differ, silently changes what the drags do |
| A calendar cell holds its position | Event creation clicks `(//td[@class='fc-widget-content'])[29]` (`CalendarP.java:40`) | A month starting on a different weekday, or a different cell count per week, moves the target |
| A list row keeps its index | The twelfth checkbox selects the record for deletion (`ContactsP.java:38`) | Any change in the number of contacts on screen selects a different record or nothing |
| Labels and copy are stable and English | Nine text-based locators and six expected strings: `Log out`, `Save`, `Ok`, `Day`, `Week`, `Month`, `Deleted`, `Note created`, `Employee created`, `Employees`, `Badges`, `Challenges`, `Goals History`, `Departments`, `Products`, `Customers` | A translation or copy edit turns a passing scenario into `NoSuchElementException` |
| Button and menu ordering is stable | `//tr[4]//a[3]` for priority (`CrmP.java:31`), `a[data-index='3']` for delete (`ContactsP.java:37`) | Adding a field or menu entry shifts the target |

### 7.7.2 Locale and Branding Observations

The UI under test presents two distinct visual identities, and the suite asserts both. The login screen's title is `Login | Best solution for startups` (`LogOutSD.java:25`) while every authenticated screen ends in `- Odoo` (`Odoo`, `Meetings - Odoo`, `Employees - Odoo`, `Departments - Odoo`, `Products - Odoo`, `Customers - Odoo`, `New - Odoo`). For a green run, both titles must be present exactly.

Language is mixed. Application labels are English (`Log in`, `Save`, `Ok`, `Day`), one assertion expects the French browser constraint message `Veuillez renseigner ce champ.` (`Login.feature:89`, asserted in `LoginSD.java:54-58`), and one Gherkin sentence is Spanish (`Introduzca el nombre del empleado`). Because `validationMessage` is supplied by the browser, not the ERP, that scenario passes only in a French-language browser profile — an environment property that appears in no configuration file and in no setup documentation.

### 7.7.3 Rendering Conditions the Screens Depend On

| Condition | Value in code | Implication |
|---|---|---|
| Window size | `manage().window().maximize()` at driver creation (`Driver.java:33,39`) | No fixed viewport, no responsive breakpoint and no explicit size — a small screen changes the layout the positional locators rely on |
| Browsers | `chrome` and `firefox` cases only; the firefox branch still downloads the Chrome driver (`Driver.java:36-41`) | Only Chrome is actually exercised; the recorded run used Chrome 105.0.5195.102 with chromedriver 105.0.5195.52 |
| Headless mode | Not configured — no `ChromeOptions`, no `--headless` | A graphical session is mandatory, so rendering matches a real desktop browser |
| Failure visual evidence | One full-page PNG per failed scenario, attached to the report (`Hooks.java:11-18`) | Defects are read by a human from an image; nothing in the suite evaluates pixels |
| Visual regression testing | None | Layout drift is caught only where it breaks a locator |

### 7.7.4 Visual Design of the Report Surface

The one interface the repository produces is a static report site, and its visual design is inherited wholesale from the Cucumber reporting plugins rather than authored here.

| Artefact | Visual construction | Design semantics |
|---|---|---|
| `target/cucumber-reports.html` (1.4 MB) | Cucumber's single-file HTML formatter: embedded CSS, collapsible scenario list, `<title>Cucumber</title>` | Status colour-coding per step; attachments rendered inline |
| `target/cucumber/cucumber-html-reports/` | Bootstrap 3 stylesheet plus FontAwesome icon font, jQuery, Chart.js, moment.js and jquery.tablesorter shipped with the plugin; pages `overview-features`, `overview-tags`, `overview-steps`, `overview-failures` and per-feature and per-tag reports | Donut charts for pass/fail proportion, sortable statistics tables, breadcrumb navigation between overview and detail |
| `target/cucumber.json`, `target/rerun.txt` | Machine-readable, not designed for viewing; consumed by the Jenkins Cucumber Reports plugin and by `FailedTestRunner` | Partitioning into a work queue |
| `image/Jenkins-Cucumber-Reports.png` | A rendered Jenkins build page: a green donut titled `Features` over a statistics table colour-coded green/red/blue/yellow/orange for passed, failed, skipped, pending and undefined | The visual target the pipeline is configured to produce |
| `image/Jira-Test-Exectuion.png` | A Jira test-execution table with columns Rank, Key, Summary, Test Type, #Req, #Def, Test Sets, Assignee, Dataset and Status, showing `UPGN-343`, `UPGN-342` and `UPGN-341` as `PASS` in green pills, assignee `Fuat Kara` | Manual traceability surface — no code in this repository writes to it |

Two defects constrain this surface today. The committed `target/cucumber-reports.html` and `target/cucumber.json` are in unresolved git-conflict state — both contain `<<<<<<< HEAD`, `=======` and `>>>>>>> feature/Contact` lines — so the checked-in HTML report does not render reliably and the JSON does not parse; the PrettyReports pages beside them are intact and describe the run of 07 Sep 2022. And `.gitattributes` sets `*.html linguist-detectable=false`, so the report's HTML never appears in the repository's language statistics.

### 7.7.5 Accessibility and Responsiveness

Neither is tested. No assertion covers contrast, focus order, ARIA attributes, alt text or keyboard operability; the `accesskey` attributes are used only as locators, never as shortcuts. Nothing checks behaviour at a reduced viewport, and the suite never resizes the window. Any accessibility or responsive requirement for the application under test must therefore be verified outside this repository.


### 7.7.6 Copy Inventory and Locale Correction

**Correction to section 7.7.2.** The sentence stating that one Gherkin line is Spanish is wrong, and no such line exists. A search of all ten feature files returns exactly one non-English string, `Veuillez renseigner ce champ.` at `Login.feature:89`. The rest of the locale analysis stands: application labels are English, and the single French string is produced by the browser rather than the ERP.

The complete set of quoted literals in the feature layer — the copy a reader should treat as part of the UI contract — is smaller than the glue layer suggests:

| Quoted string | Location | Role |
|---|---|---|
| `Veuillez renseigner ce champ.` | `Login.feature:89` | Expected native validation message; the only non-English literal |
| `The following fields are invalid:` | `Sales.feature:19`, `Inventory.feature:26` | Expected required-field notification, described in prose and never asserted as a string |
| `Employee created` | `EmployeeFc.feature:16` | Expected success banner, asserted through element presence |
| `Lucas` | `Sales.feature:17, 32` | Search term and stated customer name |
| `Test` | `Calendar.feature:37` | Event summary typed into the modal |
| `Reset password`, `Wrong login/password`, `Please fill out this field` | `Login.feature:57, 102, 130` | Documentation inside comments; none is executed — the third names the English wording that the French assertion replaced |

Everything else the suite compares against is a literal inside Java: the seven `- Odoo` titles, `Note created`, `Deleted`, `Today`, `&CC`, `EY`, `New Tag`, `IBM`, `Albania`, `Sterling`, `Hello My Friends` and the CRM total `89`. Those strings are the real copy contract, and they are invisible to anyone reading the acceptance criteria.


## 7.8 References

- `pom.xml` — Selenium 3.141.59, WebDriverManager 5.1.0, Cucumber 7.2.3 / 7.3.4, JUnit 4.13.2, reporting-plugin 7.2.0, Java 8, Surefire `parallel=methods` with `@Smoke`-only runner include and `testFailureIgnore=true`; unused `javafaker` 1.0.2 declaration
- `README.md` — declared tool stack, canned `CukesRunner` options, sample login feature, HTML/Txt/JSON report commands, embedded report screenshots
- `Jenkins` — pipeline stages that clone, run `mvn clean test` and publish Cucumber Reports from `**/*.json`
- `.gitattributes` — `*.html linguist-detectable=false`, which excludes the report HTML from language statistics
- `src/main/java/com/testinium/pages/` — the page-object layer holding all 131 UI locators across ten classes
- `src/main/java/com/testinium/pages/LoginP.java` — login form locators (`name=login`, `name=password`, `Log in` button, `alert`, `oe_main_menu_navbar`, unused `resetPass`)
- `src/main/java/com/testinium/pages/SessionP.java` — id-based variant of the login locators used by the shared session background
- `src/main/java/com/testinium/pages/LogOutP.java` — `o_user_menu` popup, `Log out` entry and `o_dialog_warning` modal
- `src/main/java/com/testinium/pages/CrmP.java` — 28 CRM locators: pipeline columns `data-id='1'`/`'2'`, opportunity and customer forms, print dropdown, absolute-path print button
- `src/main/java/com/testinium/pages/SalesP.java` — 20 sales locators including generated ids `o_field_input_470/474/477/516/517/518`, `Create and Edit...` inline state flow, `ui-id-30` country row and four unused locators
- `src/main/java/com/testinium/pages/InventoryP.java` — eight product locators, `o_notification_manager` error container, `EY` listing span
- `src/main/java/com/testinium/pages/ContactsP.java` — 16 contact locators across kanban and list views, positional checkbox `[12]`, Action menu `a[data-index='3']`
- `src/main/java/com/testinium/pages/CalendarP.java` — 21 calendar locators, jQuery UI and FullCalendar classes, `data-month`/`data-year` attributes, fixed cell index 29, duplicate expression under two field names
- `src/main/java/com/testinium/pages/NotesP.java` — ten note locators, rich-text editor, kanban columns bound to record ids 1193 and 1194
- `src/main/java/com/testinium/pages/EmployeeP.java` — 15 employee locators, absolute-path card and toolbar locators, hard-coded `posmanager50@info.com` login helper
- `src/main/java/com/testinium/step_definitions/` — 92 step bindings translating Gherkin text into browser gestures and assertions
- `src/main/java/com/testinium/step_definitions/LoginSD.java` — title assertion `Odoo`, `alert` check, `validationMessage` read, password-masking assertion
- `src/main/java/com/testinium/step_definitions/Session.java` — shared login background reading `web.table.url`, `username`, `password`
- `src/main/java/com/testinium/step_definitions/LogOutSD.java` — logout interaction, login-title assertion and post-logout Back-button guard
- `src/main/java/com/testinium/step_definitions/Crm.java` — pipeline creation, total-price arithmetic, `Actions` drag-and-drop, print flow
- `src/main/java/com/testinium/step_definitions/Sales.java` — customer creation with inline state, title comparison and printed-only warning checks
- `src/main/java/com/testinium/step_definitions/Inventory.java` — product flow whose verification calls discard their results; zero assertions
- `src/main/java/com/testinium/step_definitions/Contacts.java` — contact create/edit/delete/print interactions with five 3-second sleeps
- `src/main/java/com/testinium/step_definitions/Calendar.java` — day/week/month label computation, event create/edit interactions
- `src/main/java/com/testinium/step_definitions/Notes.java` — note creation, edit and kanban drag with column assertion
- `src/main/java/com/testinium/step_definitions/EmployeeStage.java` — stage navigation, employee create/edit, three title assertions
- `src/main/java/com/testinium/step_definitions/Hooks.java` — failure screenshot attachment and browser teardown
- `src/main/java/com/testinium/runners/CukesRunner.java` — four report plugins, feature path, glue package, `@Smoke` tag filter
- `src/main/java/com/testinium/runners/FailedTestRunner.java` — replay runner reading `@target/rerun.txt`
- `src/main/java/com/testinium/utilities/Driver.java` — single WebDriver seam, chrome/firefox switch, `maximize()`, 10-second implicit wait, thread-local lifecycle
- `src/main/java/com/testinium/utilities/ConfigurationReader.java` — CWD-relative `configuration.properties` loader whose keys supply browser, URLs and credentials
- `src/main/resources/features/` — the ten Gherkin files defining every UI use case
- `src/main/resources/features/Login.feature` — five login outlines (@UPGN-286…290) with 28 valid accounts, ten invalid pairs and the French validation expectation
- `src/main/resources/features/Logout.feature` — logout and post-logout Back-button scenarios (@UPGN-291, @UPGN-292)
- `src/main/resources/features/Crm.feature` — the only `@Smoke` feature; four pipeline and customer scenarios
- `src/main/resources/features/EmployeeFc.feature` — five employee scenarios (@UPGN-340…344)
- `src/main/resources/features/Sales.feature` — three customer scenarios including the required-field case
- `src/main/resources/features/Inventory.feature` — four product scenarios
- `src/main/resources/features/Contact.feature` — four contact scenarios, two of them commented out
- `src/main/resources/features/Calendar.feature` — three calendar scenarios and one event outline (@Calendar)
- `src/main/resources/features/Notes.feature` — three note scenarios including the New-to-Today drag
- `src/main/resources/features/Session.feature` — the single shared login scenario
- `target/cucumber-reports.html` — committed single-file HTML report, 1.4 MB, in unresolved git-conflict state
- `target/cucumber.json` — committed JSON results in conflict state; records the `AssertionError: expected:<8> but was:<89>` and `NoSuchElementException` failures and the Chrome 105.0.5195.102 environment
- `target/rerun.txt` — failure queue containing `file:src/main/resources/features/Crm.feature:9:24`
- `target/cucumber/cucumber-html-reports/` — PrettyReports site with Bootstrap 3, FontAwesome, jQuery, Chart.js, moment.js and tablesorter assets, four overview pages and per-feature and per-tag reports dated 07 Sep 2022
- `image/Jenkins-Cucumber-Reports.png` — rendered Jenkins Cucumber Reports page: donut chart plus statistics table for "Upgenix app logout feature", 90 steps and 12 scenarios passed in 49.955 s
- `image/Jira-Test-Exectuion.png` — Jira test-execution table showing `UPGN-341`, `UPGN-342` and `UPGN-343` with `Cucumber` test type, assignee `Fuat Kara` and `PASS` status
- Cross-references inside this specification: section 5.1 (architecture and page-object layering) and section 4.4 (per-module regression flows), used to keep terminology and flow descriptions consistent without duplicating them


### 7.3.8 Renderable Form of the Boundary Diagram

The diagram in section 7.3.1 names its ERP boundary subgraph `ERP` and then draws edges from that identifier, a form some Mermaid renderers reject as a self-reference. This version carries the same information with every node defined explicitly and no subgraph identifier used as an edge endpoint.

```mermaid
flowchart LR
    subgraph Inside["Inside the repository"]
        FEAT["Gherkin features<br/>intent, tags, Examples data"]
        GLUE["Glue methods<br/>92 step bindings"]
        PAGE["Page objects<br/>131 locators"]
        WAIT["Waits<br/>2 s to 20 s explicit"]
        ASSERT["JUnit Assert<br/>28 sites"]
        HOOK["Hooks @After<br/>screenshot on failure, quit"]
    end
    subgraph Seam["The seam - utilities"]
        DRV["Driver.getDriver()<br/>one WebDriver per thread"]
        CFG["ConfigurationReader<br/>configuration.properties"]
    end
    subgraph BrowserSurface["Browser process"]
        DOM2["Rendered DOM"]
        TITLE2["Document title"]
        MENU["Menu and hash routes"]
        FILE["Download target"]
    end
    subgraph ErpSurface["ERP server - outside the repository"]
        MODEL["Business rules and<br/>record persistence"]
        I18N["Validation messages<br/>English and French"]
    end
    FEAT --> GLUE
    GLUE --> PAGE
    GLUE --> WAIT
    GLUE --> ASSERT
    PAGE --> DRV
    DRV --> CFG
    DRV --> DOM2
    DOM2 --> TITLE2
    DOM2 --> MENU
    DOM2 --> FILE
    MENU --> MODEL
    MODEL --> I18N
    I18N --> DOM2
    HOOK --> FILE
```


# 8. Infrastructure

## 8.1 Deployment Environment

**Detailed Infrastructure Architecture is not applicable for this system.** `org.example:testinium-qa:1.0-SNAPSHOT` is a single-module Maven build of a Cucumber/Selenium acceptance-test harness (`pom.xml:7-9`). Its complete runtime is one JVM process that starts, drives an installed browser against an external ERP web application, writes four report files into `target/`, and exits (`Driver.java:21-45`; `CukesRunner.java:9-14`). It opens no listening socket, registers no endpoint, owns no datastore, schedules no background work and deploys no service. There is therefore no server estate, no network topology between components, no capacity to autoscale and no availability objective to defend.

What does exist — and what this section documents in full — is the **execution estate**: the hosts that run the suite, the toolchain and browser they must provide, the configuration they must be given, the network egress they require, the pipeline that drives them, and the cost and monitoring position that follows. Every one of those elements is evidenced below.

### 8.1.1 Applicability Determination

| Infrastructure element | What exists in this repository | Evidence |
|---|---|---|
| Deployable service | None. Jar packaging by default, no `Main-Class`, no `distributionManagement`, version never published | `pom.xml:7-9`; repository census |
| Execution host (developer) | Operator workstation with JDK, Maven, IntelliJ and a browser; committed reports record Windows 10 on host `FURKAN`, JDK `1.8.0_312`, Chrome `105.0.5195.102`, project at `C:/Selenium/Testinium-QA` | `README.md:45-53`; `target/cucumber.json` (Selenium session info) |
| Execution host (CI) | A Jenkins executor running the scripted `node` block; no agent label, no container, no toolchain declaration | `Jenkins:1-17` |
| Build toolchain | JDK 8 bytecode target, Maven with no wrapper committed, single module | `pom.xml:11-32`; absence of `.mvn`/`mvnw` |
| Browser supply | Chrome or Firefox installed on the host; the matching driver binary is downloaded at first use by `WebDriverManager` | `Driver.java:29-42`; `README.md:53` |
| Runtime configuration | `configuration.properties` in the JVM working directory — not committed, so every host supplies its own | `ConfigurationReader.java:14` |
| Artefact store | `target/` in the workspace, with 45 of its files committed to Git | `git ls-files target` |
| Cloud platform | None (§8.2) | repository census |
| Containers | None (§8.3) | repository census |
| Orchestration | None (§8.4) | repository census |
| Infrastructure as Code | None (§8.1.4) | repository census |

**Figure 8.1-1 — Infrastructure architecture: the two execution hosts, their toolchain, and the external systems they reach.**

```mermaid
flowchart LR
    subgraph WS["Developer workstation - on-premises desktop"]
        IDE["IntelliJ IDEA<br/>runs CukesRunner / FailedTestRunner"]
        JDK["JDK 8 runtime"]
        MVN["Apache Maven 3<br/>no wrapper committed"]
        CFG["configuration.properties<br/>browser, web.table.url, url,<br/>username, password, EmplTitle"]
        BR["Chrome or Firefox<br/>graphical session"]
        WD["chromedriver<br/>fetched by WebDriverManager 5.1.0"]
        TGT["target/ artefacts<br/>cucumber-reports.html, cucumber.json,<br/>rerun.txt, cucumber/"]
    end
    subgraph CI["Jenkins - self-managed executor"]
        NODE["node block, no agent label"]
        CLONE["stage: Clone code"]
        RUN["stage: Run tests<br/>mvn clean test"]
        PUB["stage: Generate report<br/>cucumber step"]
        PAGE["Build page<br/>Cucumber reports"]
    end
    subgraph EXT["External systems"]
        GH["GitHub remote<br/>BalamiRR/Upgenix-QA.git"]
        MC["Maven Central<br/>8 dependency coordinates"]
        DL["Driver download endpoint<br/>used by WebDriverManager"]
        ERP["ERP under test<br/>HTTPS UI"]
    end
    IDE --> JDK
    JDK --> MVN
    MVN --> CFG
    MVN --> BR
    CFG --> BR
    BR --> WD
    MVN --> TGT
    GH --> CLONE
    CLONE --> RUN
    RUN --> PUB
    PUB --> PAGE
    RUN --> TGT
    RUN --> BR
    MC -.->|"dependency resolution"| MVN
    DL -.->|"driver binary"| WD
    BR -->|"HTTP + UI automation"| ERP
```

### 8.1.2 Target Environment Assessment

| Dimension | Finding for this system | Evidence |
|---|---|---|
| Environment type | On-premises / hosted-desktop. Suite is executed from a developer workstation or from a self-managed Jenkins executor; no cloud runtime, no managed service, no hybrid split | `README.md:45-64`; `Jenkins:1-17` |
| Environment count | One. A single `configuration.properties` per host selects browser and URLs, and the pipeline has one run stage with no environment parameter — there is no dev/staging/prod separation | `ConfigurationReader.java:14`; `Jenkins:6-12` |
| Geographic distribution | None. One site, one host per run; the committed run records a private-LAN address (`ip: '192.168.0.12'`) reaching the ERP in the same network | `target/cucumber.json` (Selenium session info) |
| Multi-tenancy | None. Every thread and every build drives the same ERP instance with the same shared accounts and no data partition | `Session.java:12-18`; `Login.feature` `Examples` tables |

**Compute.** The unit of work is one browser session per scenario: `Driver.getDriver()` lazily creates one browser per thread in an `InheritableThreadLocal` slot (`Driver.java:17,21-45`) and `Hooks` quits it after every scenario (`Hooks.java:17`). Because `pom.xml:22-23` sets `parallel=methods` with `useUnlimitedThreads=true` and the `threadCount` element is commented out (`pom.xml:24`), the browser count is bounded only by the host, not by the build. Surefire declares no `forkCount`, `reuseForks` or `argLine` (`pom.xml:15-32`), so the JVM runs as one default fork at the default heap.

**Memory and display.** No `ChromeOptions`, `FirefoxOptions`, `--headless`, `RemoteWebDriver` or Grid URL exists anywhere in the sources; `Driver.java:29-42` constructs `ChromeDriver`/`FirefoxDriver` directly and calls `manage().window().maximize()`. The host must therefore provide a **graphical desktop session**, not merely a browser binary, and each concurrent scenario consumes a full browser process plus its rendering footprint.

**Storage.** One complete run writes `target/cucumber-reports.html` (1.4 MB), `target/cucumber.json` (12 KB), `target/rerun.txt` (50 B) and the `target/cucumber/cucumber-html-reports/` site with vendored fonts, CSS and JS; the measured size of the whole `target/` tree is 3.3 MB. The Maven dependency set is eight coordinates (`pom.xml:34-81`) and the WebDriverManager cache holds one driver binary per browser/version.

**Network.** Outbound only, from the execution host: HTTPS to the ERP URL supplied through `web.table.url` and `url`, HTTPS to Maven Central for dependency resolution, HTTPS to the driver-download endpoint used by `WebDriverManager.chromedriver().setup()` (`Driver.java:31`), and Git access to the remote the pipeline clones (`Jenkins:3`). No inbound port is opened by the suite.

**Sizing guidelines.** The figures below are planning guidance derived from the mechanisms above and from the measured step durations in §6.5.3.2 (average 5.272 s per step, 100.2 s for a 19-step run), not from a capacity test; the repository contains no capacity measurement.

| Sizing scenario | vCPU | Memory | Notes |
|---|---|---|---|
| Single developer, IDE run, 1 browser | 2 | 4 GiB | One Chrome instance plus one Maven JVM; 5 GB free disk for `~/.m2` and the driver cache |
| CI executor, 4 concurrent browsers | 4 (recommended cap) | 8 GiB | Restore the commented `threadCount` at `pom.xml:24` to 4 before sizing to this row |
| CI executor as configured today | Unbounded | Unbounded | `useUnlimitedThreads=true` opens one browser per method in parallel; size the host to the ERP tenant's tolerance, not to the CPU count |

**Compliance and regulatory requirements.** No compliance framework, data-handling policy, residency requirement or audit control is declared anywhere in the repository. Three observed properties determine what a compliance review would find:

- **Credential material is committed in plaintext.** `Login.feature` carries working ERP accounts in `Examples` tables (e.g. `salesmanager7@info.com`), and `EmployeeP.java:60-61,66-67` hard-codes `posmanager50@info.com` / `posmanager`. There is no secret manager, vault, environment-injection or masking anywhere in the build or pipeline.
- **Failure screenshots can capture authenticated ERP pages.** `Hooks.java:13-15` attaches a PNG of the current screen when a scenario fails, and the harness has no redaction step.
- **No scanning or attestation exists in the pipeline.** The single pipeline has three stages and no security, licence or dependency-vulnerability step (`Jenkins:1-17`) — the only repository-level policy is `.gitattributes` setting `*.html linguist-detectable=false`, which is a reporting preference, not a control.

### 8.1.3 Environment Management

**Infrastructure as Code.** There is none. No Terraform, CloudFormation, Pulumi, Ansible, Chef, Puppet, Dockerfile, compose file, Kubernetes manifest or `*.yml` file is tracked; the repository census returns 87 tracked files, of which the only automation is the 17-line scripted pipeline `Jenkins`. Hosts are provisioned by hand to the prerequisites the README lists — JDK 1.8+, Maven, IntelliJ with its Maven and Cucumber plugins, and a browser driver (`README.md:45-53`) — and rebuilt the same way when lost. The single artefact that behaves like an environment definition is the pipeline file itself.

**Configuration management strategy.** Configuration is externalised to exactly one file, read once into a static `Properties` object by `ConfigurationReader` using a path relative to the JVM working directory:

```java
FileInputStream file = new FileInputStream("configuration.properties");
properties.load(file);
```

| Key | Consumer | Purpose |
|---|---|---|
| `browser` | `Driver.java:27` | Selects the `chrome` or `firefox` branch; any other value falls through the `switch`, which has no `default` |
| `web.table.url` | `Session.java:14`, `LoginSD.java:22`, `EmployeeStage.java:18` | Login page and shared background navigation |
| `url` | `EmployeeStage.java:24,60,93` | Employees-module navigation |
| `username`, `password` | `Session.java:15-16` | Shared login used by every non-login feature |
| `EmplTitle` | `EmployeeStage.java:31` | Expected page title for the Employees stage |

Three consequences follow for environment management. The file is **not in the repository**, so a fresh checkout has no configuration at all and every key resolves to `null`. The loader **swallows the failure**: it prints `File is not found in the ConfigurationReader class`, prints the stack trace, and then returns `null` for every key (`ConfigurationReader.java:21-29`), so a misconfigured host fails later as a `NullPointerException` inside `Driver`'s `switch` rather than at startup. And because the path is relative, the working directory of the Maven process — not the project, not a profile, not an environment variable — decides which file is read; `mvn clean test` from the module root and an IDE run of `CukesRunner` therefore resolve the same file only when both use the same directory.

There is no Maven profile, no property filtering, no `.env` handling and no CI credential injection: the pipeline's test stage is `mvn clean test` with no `-D` arguments and no environment block (`Jenkins:8,10`).

**Environment promotion strategy.** No promotion path exists, in the sense that no artefact is promoted between environments. What the pipeline does promote implicitly is the **tag selection compiled into the runner**: `CukesRunner` is annotated `tags = "@Smoke"` (`CukesRunner.java:18`), and `@Smoke` appears on exactly one feature, `Crm.feature:1`, so the CI run exercises the CRM module and nothing else. Selecting a different module is a source change and a commit, not an environment decision.

| Stage a team would expect | What exists instead | Evidence |
|---|---|---|
| Development | Operator workstation, IDE run of `CukesRunner` or `FailedTestRunner` against a local `configuration.properties` | `README.md:68-93`; `ConfigurationReader.java:14` |
| Staging / UAT | No distinct environment; the target is whatever `web.table.url` names on the host that runs | `Session.java:14` |
| Production | Same — one pipeline, one run stage, no environment parameter | `Jenkins:6-12` |
| Release | No Git tag has ever been created and the version is a `1.0-SNAPSHOT` that is never published | `git tag` (empty) ; `pom.xml:9` |

**Backup and disaster recovery.** There is no server state to back up, so recovery is a repository clone plus a host rebuild. The position is:

| Asset | Backup mechanism | Recovery time | Evidence |
|---|---|---|---|
| Source, features, pipeline | GitHub remote (the pipeline clones it each build) | One clone | `Jenkins:3` |
| Runtime configuration | None — `configuration.properties` exists only on the host that created it | Manual recreation, and only if the six keys are known | `ConfigurationReader.java:14` |
| Toolchain | None pinned; JDK, Maven, IntelliJ, browser and driver are whatever the host has | Manual reinstall | `README.md:45-53` |
| Run evidence | None — four artefacts are overwritten by the next run and never archived by the pipeline | Lost on rebuild or on the next run | `CukesRunner.java:10-13`; `Jenkins:1-17` |
| Datastore | None owned; ERP test data created by a run is never cleaned up | Not applicable | §1.3.1 (data domains) |

The practical recovery runbook is therefore: rebuild a host with JDK 8, Maven and Chrome plus a desktop session; clone the repository; recreate `configuration.properties`; run `mvn clean test`. Nothing in the repository performs, checks or documents that sequence — the README stops at prerequisites and clone (`README.md:45-64`).

### 8.1.4 Network Architecture and External Dependencies

The suite is a network client only. Every connection is outbound from the execution host, and no component listens.

**Figure 8.1-2 — Network architecture: outbound-only egress from the execution host and the loopback channel between the suite and its driver.**

```mermaid
flowchart LR
    subgraph HOST["Execution host - no inbound listener"]
        JVM["Suite JVM<br/>Maven Surefire or IDE"]
        LOCAL["ChromeDriver process<br/>ephemeral loopback port"]
        CACHE["WebDriverManager driver cache<br/>on local disk"]
        OUT["target/ report files<br/>local filesystem"]
    end
    subgraph NET["Outbound HTTPS 443"]
        ERP["ERP application<br/>web.table.url and url"]
        GH["GitHub remote"]
        MC["Maven Central"]
        DRV["Driver download endpoint"]
        JENK["Jenkins controller<br/>UI reachable by operator only"]
    end
    JVM -->|"WebDriver W3C protocol"| LOCAL
    LOCAL -->|"HTTP + UI actions"| ERP
    JVM -->|"resolution"| MC
    JVM -->|"first-run driver fetch"| DRV
    CACHE -.->|"reused on later runs"| LOCAL
    JVM -->|"writes"| OUT
    GH -->|"clone by pipeline"| JVM
    JVM -->|"publish JSON via pipeline step"| JENK
```

| Dependency | Protocol and direction | Configuration surface | Failure symptom |
|---|---|---|---|
| ERP under test | HTTPS, outbound, browser-driven only | `web.table.url`, `url` in `configuration.properties` | 10 s implicit wait expires, then `NoSuchElementException`/`TimeoutException` on the first element lookup (`Driver.java:34`) |
| Maven Central | HTTPS, outbound at build time | Eight coordinates declared, no mirror, no repository override (`pom.xml:34-81`) | Build stops with unresolvable dependencies |
| Driver download endpoint | HTTPS, outbound at first browser launch | None exposed; `WebDriverManager.chromedriver().setup()` takes no argument (`Driver.java:31`) | `WebDriverException` inside the first step that needs a browser |
| GitHub remote | HTTPS, outbound at clone | Hard-coded URL (`Jenkins:3`); README names a different repository (`README.md:59`) | Clone stage fails; no run |
| Jenkins controller | Operator-initiated UI access | Pipeline definition in-repo; job configuration not in-repo | No build history or published report |

Two network facts are worth stating plainly because they are the ones that break runs in practice. The **driver download requires live HTTPS access to an external host on the first run on any machine**, and no repository, mirror, proxy, version pin or checksum is configured, so a locked-down agent can fail before a browser ever opens. And the **ERP must be reachable from every host that runs the suite**, because the URL is supplied per host through a file that is not version-controlled — an agent with a stale or absent `configuration.properties` will drive a browser to no address at all, and will report it as a `NullPointerException` rather than as a configuration error.


## 8.2 Cloud Services

**This system does not use cloud services.** No cloud SDK, managed-service client, object-storage driver, serverless runtime, queue client or cloud-hosted datastore appears in `pom.xml:34-81` or in the Java sources, and no cloud resource definition of any kind is tracked in the repository. Nothing in the suite authenticates to a provider, provisions a resource, or reads a provider endpoint.

### 8.2.1 Why No Cloud Service Is Applicable

| Reason | Detail | Evidence |
|---|---|---|
| Nothing to host | The deliverable is a JVM that drives a local browser and writes files to `target/`; it has no listener, no API, no worker and no datastore, so there is no managed compute, database or queue role to fill | `Driver.java:21-45`; `CukesRunner.java:9-14` |
| The workload is a desktop workload | Chrome and Firefox are constructed with no `--headless` flag, no `RemoteWebDriver` and no Grid URL, so the target must present a graphical session — the opposite of the ephemeral, headless profile cloud runners are priced and designed for | `Driver.java:29-42` |
| Provider selection would be arbitrary | Nothing in the repository states a hosting requirement, region, budget or provider; choosing one would document a decision the code never made | repository census |
| Scale is one host | `useUnlimitedThreads=true` fans out browsers inside one JVM on one machine; there is no sharding, queue or distributed executor to place on managed infrastructure | `pom.xml:22-24` |
| The external dependency is not ours | The only remote system the suite talks to is the ERP under test, addressed through `web.table.url`; whether that ERP is hosted in a cloud is outside this repository | `Session.java:14`; `LoginSD.java:22` |

Consequently the cloud-service concerns in this section's checklist resolve as follows: **provider selection and justification** — none made; **core services with versions** — none consumed; **high-availability design** — not applicable, because availability of the harness is only the ability to start another run; **cost optimisation** — no cloud spend to optimise (§8.6.3 gives the host-cost position instead); **cloud security and compliance** — no cloud control surface exists to configure.

### 8.2.2 The Indirect Cloud Touchpoints That Do Exist

Three dependencies are cloud-hosted in practice, and each is external to the system rather than part of its infrastructure.

| Touchpoint | Role | Configuration surface in this repository |
|---|---|---|
| GitHub | Hosts the remote the pipeline clones at build start | Hard-coded `git 'https://github.com/BalamiRR/Upgenix-QA.git'` (`Jenkins:3`), which names a different repository from the clone URL in `README.md:59` |
| Maven Central | Serves the eight dependency coordinates at build time | Declared coordinates only (`pom.xml:34-81`); no mirror, proxy or repository override |
| Driver distribution host | Serves the browser driver binary that `WebDriverManager` fetches before the first launch | None — the provisioning call takes no arguments (`Driver.java:31`) |

### 8.2.3 What Adopting Cloud Execution Would Require

The position above is a statement about the present, and the gap between it and cloud execution is narrow enough to state as requirements rather than opinion. A cloud-hosted executor could run this suite only if all four conditions held:

- **A graphical or virtual display exists**, or `Driver.java:29-42` is changed to pass `--headless` through `ChromeOptions` — no configuration-driven switch for displayless execution exists today.
- **The workspace carries a valid `configuration.properties`**, injected by the executor, because the file is not in the repository and every key resolves to `null` without it (`ConfigurationReader.java:14,21-29`).
- **Egress is open to the ERP, Maven Central and the driver-download endpoint**, since all three are contacted at run time with no proxy or mirror configuration available.
- **Interactive-login-free browser execution is possible** — the ERP login is a form submission through the UI (`LoginSD.java:26-39`), so the account used must authenticate without MFA prompts that need a person.

None of the four is met by the repository as committed. Any of them that is missing produces the same observable outcome: a run that ends in a `NullPointerException` or a `WebDriverException` rather than a test result.


## 8.3 Containerization

**This system does not use containers.** No `Dockerfile`, `.dockerignore`, `docker-compose.yml`, `buildkit` target, Jib/Gradle container task or OCI image reference is tracked, and the pipeline runs on a bare executor with no image pull (`Jenkins:1-17`). The build produces a plain jar and stops there: `pom.xml:7-9` declares no `<packaging>` override, no assembly, no shade step and no container plugin, so `mvn clean test` leaves nothing that could be pushed to a registry.

### 8.3.1 Container Artefact Inventory

| Container artefact | Present | What exists instead |
|---|---|---|
| `Dockerfile` / `Containerfile` | No | Host prerequisites documented as manual installs (`README.md:45-53`) |
| Compose file, image build target | No | Single Maven lifecycle invocation (`Jenkins:8,10`) |
| Registry coordinates, tags, digests | No | Version `1.0-SNAPSHOT` never published (`pom.xml:9`) |
| Kubernetes/Helm manifests, `.dockerignore` | No | Not applicable — no cluster exists (§8.4) |
| Base-image or runtime-image policy | No | Whatever JDK, Maven and browser the host has |

### 8.3.2 Why Containerisation Is Not in Place

| Constraint | Detail | Evidence |
|---|---|---|
| The workload needs a browser and a display | `Driver` constructs `ChromeDriver`/`FirefoxDriver` directly, with no `ChromeOptions`, no `--headless` and no remote-executor path, and calls `manage().window().maximize()` | `Driver.java:29-42` |
| The browser is provisioned at run time from the network | `WebDriverManager.chromedriver().setup()` downloads the driver inside the first step that needs a browser, so an image cannot pin it and an offline container fails mid-test | `Driver.java:31,37` |
| Configuration lives outside the artefact | `configuration.properties` is read from the working directory and is not committed, so an image would have to receive it at run time | `ConfigurationReader.java:14` |
| Parallelism multiplies processes | `useUnlimitedThreads=true` opens one browser per parallel method inside one JVM, which inside a container means an unbounded memory footprint against a fixed memory limit | `pom.xml:22-24`; `Driver.java:17` |

### 8.3.3 Requirements If Containerisation Were Introduced

Recorded as requirements, not as present state. A container image for this suite would need four properties to reproduce what a host currently supplies:

- **A JDK 8-capable base**, because `maven.compiler.source`/`target` are both `8` (`pom.xml:12-13`), plus Maven, since no wrapper is committed.
- **A browser plus a virtual display**, or a `--headless` switch added to `Driver`, because the suite cannot drive a browser without one.
- **Network access at run time** to Maven Central, the driver-download endpoint and the ERP, or a pre-seeded `~/.m2` and driver cache baked into the image.
- **A mounted `configuration.properties`** and a writable `target/` volume, since reports are the only output a run produces.

Image versioning and scanning would start from zero as well: no registry, tag scheme, digest pinning, CVE scan, SBOM or signature step exists in the pipeline (`Jenkins:1-17`), and the only artefact that is versioned at all is the Maven coordinate `org.example:testinium-qa:1.0-SNAPSHOT`.


## 8.4 Orchestration

**This system does not require orchestration.** There is no cluster, no scheduler, no service mesh, no replica set and no desired-state controller to manage, because there is no long-running service to keep running. A run is a bounded batch: Maven starts a JVM, the JVM opens and closes browsers, writes reports, and exits (`Driver.java:21-45`; `Hooks.java:11-18`; `CukesRunner.java:9-14`).

| Orchestration concept | Actual state | Evidence |
|---|---|---|
| Orchestration platform | None. No Kubernetes, Nomad, Swarm, Mesos or ECS configuration is tracked | repository census |
| Cluster architecture, nodes, namespaces | None. The only scheduling concept in the estate is a Jenkins executor with no agent label, so any available executor picks up the build | `Jenkins:1` |
| Service deployment strategy, replicas, rolling update | Not applicable — no service is deployed; the unit of change is a source commit | `pom.xml:7-9` |
| Auto-scaling configuration | None. The nearest analogue is unbounded in-JVM browser fan-out, which scales concurrency inside one JVM rather than adding capacity | `pom.xml:22-24` |
| Resource allocation policies | None. No `threadCount` cap (the element is commented out at `pom.xml:24`), no `forkCount`/`reuseForks`/`argLine`, no memory limit, no queueing policy | `pom.xml:15-32` |

### 8.4.1 The Concurrency Mechanism That Stands In for Orchestration

Two static settings and one code pattern are what govern how much work runs at once, and they are worth stating precisely because they are the only levers an operator has.

| Lever | Value | Effect on load |
|---|---|---|
| Surefire parallelism | `parallel=methods`, `useUnlimitedThreads=true` | Every method the runner exposes is eligible to run in parallel, with no thread cap in force |
| Thread cap | `threadCount` present but commented out (`pom.xml:24`) | Nothing bounds concurrency; the bound is the host and the ERP tenant |
| Driver allocation | `InheritableThreadLocal<WebDriver>` (`Driver.java:17`) | One browser per thread, created lazily and quit after each scenario (`Hooks.java:17`) |
| Suite selection | `tags = "@Smoke"` (`CukesRunner.java:18`) | Only `Crm.feature` is selected, which is the de-facto limit on how many scenarios can run at once |
| Execution host | One Jenkins executor, no label, no matrix | Two builds on the same executor would compete for the same ERP tenant and the same display |

Two consequences matter operationally. Because there is no cap, a host sized for two browsers and configured for unlimited threads will open as many browsers as the selected suite has methods, which is the most common way this harness exhausts a machine. And because nothing shards the workload, "scaling out" today means running a second Jenkins job against a second ERP account set — a manual act that the pipeline does not express, since it clones a fixed repository and runs a fixed command (`Jenkins:3,8`).


## 8.5 CI/CD Pipeline

The delivery pipeline is one 17-line scripted Jenkins pipeline stored as the extension-less root file `Jenkins`. It has three stages and no post-processing: clone, run `mvn clean test`, publish the Cucumber JSON. There is no separate build stage, no artefact archive, no deployment target and no gate.

### 8.5.1 Build Pipeline

**Source control triggers.** The pipeline declares none: no `triggers` block, no `pollSCM`, no `webhook`, no `cron`, no branch condition and no `when` clause (`Jenkins:1-17`). Trigger configuration therefore lives entirely in the Jenkins job definition, which is **not** in the repository — so the only version-controlled part of the trigger is the clone URL. That URL is hard-coded to `https://github.com/BalamiRR/Upgenix-QA.git` (`Jenkins:3`) while the README instructs developers to clone `https://github.com/BalamiRR/Testinium-QA.git` (`README.md:59`); the two names disagree, and the pipeline's is the one that governs CI.

Branching offers no protection either: `main` is the default, and the remote carries a long tail of stale branches (`2703_01`, `branch_1_` … `branch_5_`, `tech-spec-generate-6`, `tech-spec-generate-27`, plus unrelated names), with no required-check, protected-branch or review rule expressed anywhere in the repository.

Repository hygiene compounds this. There is **no `.gitignore`**, and 45 files under `target/` are committed, including four stale `.class` files, ten copies of the feature files, and the generated reports. The only repository attribute file is `.gitattributes`, whose single line is `*.html linguist-detectable=false` — a GitHub language-statistics preference, not a build or policy control.

**Build environment requirements.**

| Requirement | Value observed | Source |
|---|---|---|
| JDK | 1.8 or newer; bytecode target 8 | `README.md:47`; `pom.xml:12-13` |
| Build tool | Apache Maven, installed — no `mvnw`/`.mvn` wrapper is committed | `pom.xml:15-32`; repository census |
| Source control client | Git, to clone the remote in the first stage | `Jenkins:2-3` |
| Shell | Either Unix `sh` or Windows `bat`; the pipeline branches on `isUnix()` | `Jenkins:7-11` |
| Browser and display | Chrome or Firefox plus a graphical session, for the test stage to do anything | `Driver.java:29-42` |
| Jenkins plugins | The `cucumber` step must resolve, i.e. the Cucumber Reports plugin is installed | `Jenkins:14-16` |
| Network egress | HTTPS to Maven Central, the driver-download endpoint and the ERP | `pom.xml:34-81`; `Driver.java:31` |
| JVM sizing | Nothing declared: no `forkCount`, `reuseForks` or `argLine`, so one fork at default heap | `pom.xml:15-32` |

**Dependency management.** Resolution is direct from Maven Central with no intervening control: no wrapper, no lockfile, no checksum verification, no mirror or repository manager, no enforcer rule, no version property and no `dependency:tree` check.

| Coordinate | Version | Note |
|---|---|---|
| `org.seleniumhq.selenium:selenium-java` | 3.141.59 | Browser automation; predates Selenium 4 |
| `io.github.bonigarcia:webdrivermanager` | 5.1.0 | Runtime driver provisioning |
| `io.cucumber:cucumber-java` | 7.2.3 | Step annotations |
| `io.cucumber:cucumber-junit` | 7.2.3 **and** 7.3.4 | Declared twice; 7.3.4 also declared without `<scope>test</scope>`, so it resolves to 7.3.4 and the 7.2.3 test-scoped entry is defeated |
| `me.jvt.cucumber:reporting-plugin` | 7.2.0 | PrettyReports formatter |
| `junit:junit` | 4.13.2 | JUnit 4 runner |
| `com.github.javafaker:javafaker` | 1.0.2 | Declared but unused — no source imports it |

**Artefact generation and storage.** `mvn clean` deletes `target/` and `mvn test` compiles `src/main/java` into `target/classes`, then a run writes four artefacts: `target/cucumber-reports.html`, `target/cucumber.json`, `target/rerun.txt` and `target/cucumber/cucumber-html-reports/` (`CukesRunner.java:9-14`). Storage is the Jenkins workspace and nothing else — the pipeline contains **no `archiveArtifacts`, no `junit` step, no stash/unstash and no retention rule** (`Jenkins:1-17`), so each build overwrites the previous one's evidence and a workspace wipe destroys it.

The committed evidence also shows that a "clean" checkout of this commit cannot publish a report even before a run: `target/cucumber.json` and `target/cucumber-reports.html` were committed carrying unresolved `<<<<<<< HEAD` / `>>>>>>> feature/Contact` conflict markers (3 each; 27 and 24 in the PrettyReports pages), so the JSON the `cucumber` step reads with `fileIncludePattern: '**/*.json'` is not parseable as delivered.

**Quality gates.** There are none, and three independent mechanisms ensure a run cannot fail the build:

| Gate that would normally exist | Actual configuration | Effect |
|---|---|---|
| Fail the build on test failure | `testFailureIgnore=true` (`pom.xml:25`) | Scenario failures never change the build result |
| Fail the publish step on bad results | Six thresholds all `-1` (`Jenkins:15`) | The `cucumber` step cannot fail the build either |
| Guarantee the suite actually executed | Include `**/CukesRunner*.java` (`pom.xml:26-28`) with no `src/test` tree | Compiled classes land in `target/classes`, not `target/test-classes`, so the include can match nothing and a build that executes zero scenarios still succeeds (§3.6.3) |
| Bound the run duration | No `timeout` in the pipeline | A hung browser holds the executor until a person intervenes |

**Figure 8.5-1 — Deployment (execution and publication) workflow: what a build actually does, with the absent gate and archive steps shown.**

```mermaid
flowchart TD
    TRIG["Trigger - configured in the Jenkins job,<br/>not in the repository"]
    subgraph PIPE["Jenkins node block - Jenkins lines 1-17"]
        CLONE["stage Clone code<br/>git clone BalamiRR/Upgenix-QA.git"]
        RUN["stage Run tests<br/>sh or bat: mvn clean test"]
        REPORT["stage Generate report<br/>cucumber fileIncludePattern **/*.json"]
    end
    subgraph MAVEN["Maven lifecycle inside the run stage"]
        CLEAN["clean<br/>deletes target/"]
        COMPILE["compile<br/>src/main/java to target/classes"]
        SURE["surefire 3.0.0-M5<br/>no matching test class in target/test-classes"]
        ART["four Cucumber artefacts written to target/"]
    end
    GATE{"Failure threshold<br/>any in force?"}
    ARCH["archiveArtifacts<br/>absent"]
    PAGE["Jenkins build page<br/>Cucumber reports"]
    GREEN["Build result SUCCESS<br/>regardless of scenario outcome"]
    TRIG --> CLONE
    CLONE --> RUN
    RUN --> CLEAN
    CLEAN --> COMPILE
    COMPILE --> SURE
    SURE --> ART
    RUN --> REPORT
    ART --> REPORT
    REPORT --> GATE
    GATE -->|"no - testFailureIgnore true,<br/>six thresholds at -1"| GREEN
    ART -.->|"never archived"| ARCH
    REPORT --> PAGE
```

### 8.5.2 Deployment Pipeline

The deployment pipeline, in the conventional sense, does not exist: nothing is packaged, shipped or released. What is delivered on each successful build is the **report set**, published to the Jenkins build page by the `cucumber` step (`Jenkins:14-16`) and left in the workspace.

| Concern | Actual position | Evidence |
|---|---|---|
| Deployment strategy (blue-green, canary, rolling) | Not applicable — there is no running version to route traffic between, and no environment to deploy into | `pom.xml:7-9` |
| Environment promotion workflow | None; one environment, one run stage, no parameterisation | `Jenkins:6-12` |
| Rollback procedure | Restore the previous commit and re-run; nothing else is reversible, because reports are overwritten rather than versioned | `CukesRunner.java:10-13` |
| Post-deployment validation | None. Nothing parses the JSON the publish step consumes, which is why the committed conflict-marked artefacts were never detected | `Jenkins:15`; `target/cucumber.json` |
| Release management | No Git tag has ever been created, the version is `1.0-SNAPSHOT` and is never published, and commit subjects are `Add files via upload` | `git tag` (empty); `pom.xml:9`; `git log` |
| What a team would call a release | A commit that changes `CukesRunner`'s `tags` value, which changes which module CI exercises | `CukesRunner.java:18` |

**Figure 8.5-2 — Environment promotion flow: the three states a change passes through, and the single environment it is validated in.**

```mermaid
flowchart LR
    subgraph DEV["Development - per operator host"]
        LOCAL["Local checkout<br/>IDE run of CukesRunner"]
        CFGL["configuration.properties<br/>host-local, not versioned"]
    end
    subgraph SCM["Source control - GitHub"]
        BR["Feature or stale branch<br/>no protection, no required checks"]
        MAIN["main<br/>3 commits, no tags"]
    end
    subgraph CIENV["CI - the only shared environment"]
        JOB["Jenkins job<br/>clone, mvn clean test, publish"]
        PUB["Build page and workspace reports"]
    end
    VERIFY["Manual verification<br/>open the report, read failures"]
    LOCAL --> CFGL
    LOCAL -->|"push"| BR
    BR -->|"merge, no gate"| MAIN
    MAIN -->|"trigger configured outside the repo"| JOB
    JOB --> PUB
    PUB --> VERIFY
    VERIFY -.->|"no promotion step exists"| MAIN
```

The flow above is the whole promotion story, and its shape is the finding: a change is validated on one operator's machine and then in one shared CI run, with no staging environment, no gate that can fail the build, and no artefact that carries an approved version forward. Because the target ERP is chosen by the host's `configuration.properties`, two hosts can validate the same commit against two different ERP instances without anything recording which instance a given build exercised.

### 8.5.3 Required Changes to Make the Pipeline a Gate

Stated as requirements for the pipeline to enforce anything, each anchored to the exact line that suppresses it today.

| Requirement | Blocking mechanism | Change required | Location |
|---|---|---|---|
| A failed scenario must fail the build | `testFailureIgnore=true` | Set to `false`, or add a post-build step that inspects the report | `pom.xml:25` |
| The suite must actually execute | Include matches no compiled test class | Move the runner to `src/test/java` or retarget Surefire at `target/classes` | `pom.xml:26-28` |
| Publish thresholds must exist | Six values at `-1` | Set numeric limits for failed features, scenarios and steps | `Jenkins:15` |
| Runs must not hang the executor | No `timeout` | Wrap the `node` block in `timeout(time: 30, unit: 'MINUTES')` | `Jenkins:1` |
| Evidence must survive the build | No archiving | Add `archiveArtifacts` for `target/cucumber*.{html,json}` and `target/rerun.txt` | `Jenkins:14-17` |
| Reports must be validated | Nothing parses the output | Parse `target/cucumber.json` before publishing | `Jenkins:15` |
| Hosts must be configurable without editing files on disk | `configuration.properties` is host-local | Inject the six keys from Jenkins credentials/environment at run time | `ConfigurationReader.java:14` |
| Builds must be reproducible | Committed `target/`, no `.gitignore`, no wrapper | Add `.gitignore` for `target/`, remove the committed build output, commit a Maven wrapper | repository root |


## 8.6 Infrastructure Monitoring

No monitoring agent, exporter, collector or dashboard exists in this repository: no SLF4J/Log4j binding, no Micrometer, no OpenTelemetry, no Prometheus endpoint, no health probe and no notification channel is declared or configured anywhere (§6.5). What infrastructure monitoring there can be is manual and host-level, and the run-level telemetry that does exist is the four Cucumber report files.

### 8.6.1 Resource Monitoring Approach

Because nothing reports on the host from inside the suite, the operator's own tooling is the only source of resource data. The quantities worth watching are fixed by the two mechanisms that can exhaust a host.

| Signal to watch | Why it matters here | Where the pressure comes from |
|---|---|---|
| Browser process count | One browser exists per active thread with no cap, so process count is the earliest sign of over-subscription | `pom.xml:22-24`; `Driver.java:17,21-45` |
| Host memory | Every parallel scenario holds a full browser session plus the JVM; no memory limit is declared | `Driver.java:29-42`; `pom.xml:15-32` |
| Graphical session availability | Without a display no browser can start at all, and the failure appears inside the first step rather than at launch | `Driver.java:32,38` |
| Workspace disk growth | Each run writes 3.3 MB of reports into `target/` and nothing prunes them; committed `target/` content accumulates in Git as well | `CukesRunner.java:9-14`; `git ls-files target` |
| Executor occupancy | No pipeline timeout exists, so a hung run holds the Jenkins executor indefinitely | `Jenkins:1-17` |
| Driver-cache growth | Each browser/version combination adds a binary to the WebDriverManager cache on the host | `Driver.java:31` |

The suite itself offers no in-flight visibility: nothing prints a run-level progress line, no scenario name reaches a log, and the only diagnostic output is 15 `System.out.println` calls, most of them assertion-site values (§6.5.2.2). An operator watching a build therefore sees a silent console until the run ends.

### 8.6.2 Performance Metrics Collection

Collection is push-once and file-based: at the end of a run the four formatters flush their artefacts and the process exits, so the collection window is exactly one run.

| Metric set | Where it is produced | Retention |
|---|---|---|
| Per-step status and nanosecond duration | `target/cucumber.json` (`result.status`, `result.duration`) | Overwritten by the next run |
| Per-implementation occurrences, average, maximum, total | `target/cucumber/cucumber-html-reports/overview-steps.html` | Overwritten by the next run |
| Per-feature and per-tag outcome rollups | `overview-features.html`, `overview-tags.html` | Overwritten by the next run |
| Cross-run history | Jenkins build page via the `cucumber` step (`fileIncludePattern: '**/*.json'`) | Jenkins build retention only |
| Environment fingerprint per run | `meta` envelope in `target/cucumber-reports.html` — protocol 17.1.1, cucumber-jvm 7.2.3, runtime, OS, CPU | Overwritten by the next run |

Two operational limits follow. No metric exists for the host — CPU, memory, browser count and run wall time outside Cucumber are unmeasured — and nothing archives or trends the metrics that are produced, so there is no baseline against which a regression in duration could be judged (§6.5.3.2, §6.5.3.5).

### 8.6.3 Cost Monitoring and Optimization

No cloud consumption exists to monitor, so there is no billing surface, no budget alert and no cost-allocation tag in this estate. Cost is the execution host and the people who operate it. The position and the options are:

| Cost element | Present position | Basis |
|---|---|---|
| Cloud compute, storage, managed services | USD 0 — no cloud resource is provisioned | §8.2 |
| CI licence | USD 0 — Jenkins is MIT-licensed open source; only infrastructure and operations cost money | `Jenkins:1-17` |
| Build toolchain | USD 0 licence — JDK, Maven and the eight libraries are free, but unpinned and unmanaged | `pom.xml:34-81` |
| Execution host | The only real cost: an existing workstation, or a host dedicated to runs | `README.md:45-53` |

**Estimated hosting cost.** The figures below are indicative list prices for a 2 vCPU / 8 GiB host, combined with a workload estimate derived from this repository: about 104 scenario executions and ~422 step executions across the ten feature files, at the measured average of 5.272 s per step (§6.5.3.2), which is roughly **37 minutes single-threaded** per full pass — about 9–12 minutes with four parallel browsers, before ERP-tenant contention is counted. They are planning estimates, not measurements.

| Hosting option | Sizing | Indicative unit price | Indicative monthly cost |
|---|---|---|---|
| Existing developer workstation | Adequate for a single browser | No incremental spend | USD 0, at the cost of occupying a desktop |
| Dedicated Linux VM, run-on-demand | 2 vCPU / 8 GiB; ~5 h of runs per month (20 runs × 15 min) | ~USD 0.083/h | Under USD 1 of compute; ~USD 61 if left always-on |
| Dedicated Windows VM with graphical session | 2 vCPU / 8 GiB; same run profile | ~USD 0.111/h (t3.large-class) to ~USD 0.193/h (m7i-class) | ~USD 1–2 of compute on demand; ~USD 81–141 if left always-on |
| GitHub-hosted Windows runner | 2-core standard runner | ~USD 0.016/min | ~USD 0.24 per 15-minute run, ~USD 5 at 20 runs; requires the headless and configuration rework in §8.2.3 |

**Optimisation levers**, each tied to a mechanism in the code rather than to a hosting choice:

- **Run only what is selected.** `CukesRunner` is hard-wired to `tags = "@Smoke"` (`CukesRunner.java:18`), so CI executes one feature while a full pass carries 104 scenario executions. Selecting suites through a property instead of a source edit would let a nightly job carry the full set and a per-commit job carry the smoke set.
- **Cap concurrency before sizing the host.** Restoring `threadCount` (`pom.xml:24`) at least bounds spend and memory to a known number of browsers.
- **Remove the fixed wait cost.** 17 `Thread.sleep` calls totalling 53 s per pass plus explicit waits of 2–20 s dominate short scenarios; the shared login step alone averages 9.5 s over four occurrences (§6.5.3.2). Host time is the billable quantity either way.
- **Do not run the suite with no test class in scope.** A build in which Surefire matches nothing still consumes an executor, a clone and a publish step while proving nothing (§3.6.3).

### 8.6.4 Security Monitoring and Compliance Auditing

There is no security monitoring: no scanner, no agent, no credential store, no audit pipeline and no policy check runs against a change or a run. The only audit surfaces that exist are the Git history and the Jenkins build history.

| Control a review would ask for | Actual state | Evidence |
|---|---|---|
| Secret management and rotation | Absent. ERP credentials are committed in `Login.feature` `Examples` rows and hard-coded in `EmployeeP.java:60-61,66-67`; the shared-account keys sit in an unversioned host file | `Login.feature:23-25`; `EmployeeP.java:60-61`; `ConfigurationReader.java:14` |
| Dependency and vulnerability scanning | Absent. No OWASP Dependency-Check, Snyk, Dependabot configuration or SCA step; versions are unpinned to any policy and one coordinate is declared twice | `pom.xml:34-81`; `Jenkins:1-17` |
| Artefact and evidence handling | Weak. Failure screenshots may show authenticated ERP pages, and generated reports are committed to the repository, including two invalid conflict-marked copies | `Hooks.java:13-15`; `target/cucumber-reports.html` |
| Access control and audit trail | Only incidental: GitHub repository permissions and Jenkins job permissions, neither expressed in the repository; commit history is 3 commits with subjects `Add files via upload` | `git log` |
| Change approval | Absent. No protected branch, review rule, CODEOWNERS or required status check is tracked | repository census |
| Compliance reporting | Absent. No control mapping, evidence export or attestation exists; the single policy file is `.gitattributes` | `.gitattributes` |

Environments are equally unaudited from an infrastructure standpoint: because the ERP target is chosen by whichever `configuration.properties` a host holds, and no run records which instance it exercised beyond the plan-based absolute path in the Cucumber `source` URI, a build cannot be tied to an environment after the fact.

### 8.6.5 Maintenance Procedures

Every maintenance task this system needs is manual, because nothing is pinned, scanned or automated. The schedule below reflects the failure modes the configuration actually creates.

| Task | Trigger | Procedure | Evidence of need |
|---|---|---|---|
| Browser/driver refresh | Browser auto-update on the host | Let `WebDriverManager` re-resolve the matching driver, or pin a browser version on the host; the last recorded run used Chrome `105.0.5195.102` with driver `105.0.5195.52` | `Driver.java:31`; `target/cucumber.json` |
| JDK and Maven upkeep | Host rebuild or toolchain change | Keep a JDK that can compile to bytecode 8 and run the stack; recorded runs used both `1.8.0_312` and a newer OpenJDK build | `pom.xml:12-13`; `target/cucumber.json`; `target/cucumber-reports.html` |
| Dependency upgrades | Locator or engine breakage | Bump versions in `pom.xml` by hand — no BOM, no properties, no automated update exists — and note the duplicated `cucumber-junit` coordinate that must be resolved first | `pom.xml:53-80` |
| Configuration upkeep | ERP URL, browser or account change | Edit `configuration.properties` on each host individually; there is no central copy to update | `ConfigurationReader.java:14` |
| Credential rotation | Erp password policy change | Update the committed `Examples` tables and the hard-coded page-object values as well as each host file | `Login.feature`; `EmployeeP.java:60-61` |
| Workspace and artefact cleanup | Disk growth | Delete `target/` between runs; it is regenerated by `mvn clean` and no retention policy prunes it | `CukesRunner.java:9-14` |
| Repository hygiene | Before any release attempt | Add `.gitignore` for `target/` and stop committing build output, which currently includes 45 files and invalid reports | `git ls-files target` |
| Report validation | After any report change | Open the generated pages and confirm they parse; nothing in the build does this | `target/cucumber-reports.html` |

The two maintenance risks worth naming explicitly are the driver/browser pairing, which fails inside a running step rather than at startup, and the per-host configuration file, which is the one piece of environment state that is neither versioned nor backed up — a host rebuild silently loses it.


## 8.7 References

- `pom.xml` — Coordinates and jar packaging (`7-9`), Java 8 source/target (`12-13`), the sole Surefire 3.0.0-M5 plugin with `parallel=methods`, `useUnlimitedThreads=true`, commented `threadCount` (`22-24`), `testFailureIgnore=true` (`25`) and the `**/CukesRunner*.java` include (`26-28`); all eight dependency coordinates and versions (`34-81`), including the duplicated `cucumber-junit` declaration (`60-80`).
- `Jenkins` — The entire CI definition (17 lines): `node` with no agent label (`1`), `git 'https://github.com/BalamiRR/Upgenix-QA.git'` (`3`), `isUnix()`/`sh`/`bat` branch around `mvn clean test` (`6-12`), and the `cucumber` publish step with six `-1` thresholds and `fileIncludePattern '**/*.json'` (`14-16`); no triggers, timeout, archive or notification step.
- `README.md` — Documented prerequisites and toolchain (`45-53`), clone paths naming `Testinium-QA` (`59,63`), the IDE-run snippet with `tags = "@LogOut"` (`68-93`), report invocation commands with the en-dash defect (`157,161`), and the Jenkins/Jira evidence screenshots (`152-165`).
- `.gitattributes` — The single repository attribute `*.html linguist-detectable=false`, establishing that the only policy file in the tree is a language-statistics preference.
- `src/main/java/com/testinium/utilities/ConfigurationReader.java` — The host-local configuration contract: `new FileInputStream("configuration.properties")` resolved against the working directory (`14`), the swallowed `IOException` path (`21-24`) and the `null`-returning accessor (`27-29`).
- `src/main/java/com/testinium/utilities/Driver.java` — Per-thread browser provisioning via `InheritableThreadLocal` (`17,21-45`), `browser` key switch with no `default` (`29-42`), `WebDriverManager.chromedriver().setup()` at first use (`31,37`), 10 s implicit wait and window maximise (`33-34,39-40`) — establishing the graphical-session and driver-download requirements.
- `src/main/java/com/testinium/runners/CukesRunner.java` — The four report outputs and their paths (`9-14`), the fixed feature and glue paths (`15-16`) and the hard-wired `tags = "@Smoke"` selection (`18`).
- `src/main/java/com/testinium/runners/FailedTestRunner.java` — Replay entry point reading `@target/rerun.txt` (`10-11`), the only re-execution mechanism.
- `src/main/java/com/testinium/step_definitions/Hooks.java` — `@After` teardown: failure screenshot attach (`13-15`) and unconditional `Driver.closeDriver()` (`17`), establishing per-scenario browser lifecycle and the screenshot-handling exposure.
- `src/main/java/com/testinium/step_definitions/Session.java` — The shared login step reading `web.table.url`, `username` and `password` (`12-18`), the consumer of three of the six configuration keys.
- `src/main/java/com/testinium/step_definitions/LoginSD.java` — UI login and form-based authentication (`19-39`), establishing that no interactive-login-free path exists.
- `src/main/java/com/testinium/step_definitions/EmployeeStage.java` — Consumers of `web.table.url`, `url` and `EmplTitle` (`18,24,31,60,93`).
- `src/main/java/com/testinium/pages/EmployeeP.java` — Hard-coded ERP credentials `posmanager50@info.com` / `posmanager` (`60-61,66-67`), a compliance finding.
- `src/main/resources/features/` — Ten feature files and their tags (`@Smoke` only in `Crm.feature:1`, Jira tags `@UPGN-286`…`@UPGN-344`), 34 scenario declarations, 158 step lines and 88 table rows, the basis of the workload estimate and of the CI selection gap.
- `target/cucumber.json` — The Selenium session fingerprint (host `FURKAN`, `ip: 192.168.0.12`, Windows 10 amd64, `java.version: '1.8.0_312'`, Chrome `105.0.5195.102`, chromedriver `105.0.5195.52`) and the three unresolved conflict markers making it unparseable.
- `target/cucumber-reports.html` — `meta` envelopes (protocol 17.1.1, cucumber-jvm 7.2.3, OpenJDK 64-Bit Server VM `25.312-b07` and `25.332-b08`, Windows 10, amd64) and the source URI `file:///C:/Selenium/Testinium-QA/...`, evidencing the two execution environments.
- `target/rerun.txt` — The single committed replay entry `file:src/main/resources/features/Crm.feature:9:24`.
- `target/cucumber/cucumber-html-reports/` — `overview-steps.html` per-step averages used for the workload and cost estimate, plus `overview-features.html`/`overview-tags.html` with 27 and 24 conflict markers respectively.
- `target/` — Build output tracked in Git (45 files, four `.class` files, ten feature copies, 3.3 MB total) and absence of `surefire-reports/`, evidencing the missing `.gitignore` and absent console capture.
- `image/Jenkins-Cucumber-Reports.png`, `image/Jira-Test-Exectuion.png` — The only artefacts showing the published CI report page and the manual Jira execution channel.
- [web] Amazon EC2 On-Demand price list, US East (N. Virginia), Linux and Windows — $0.0832/h t3.large Linux and $0.1108/h Windows, $0.1008/h and $0.1928/h m7i.large, used as hosting cost anchors.
- [web] Azure Retail Prices API (Standard_B2ms and Standard_D2s_v3, East US) — Linux/Windows hourly comparisons corroborating the VM cost range.
- [web] Google Cloud general-purpose VM pricing (n2-standard-2 plus Windows Server image premium) — the 2 vCPU Windows comparison figure.
- [web] GitHub Actions runner pricing and the GitHub-hosted runners reference — Linux 2-core $0.008/min, Windows $0.016/min, Windows 4-core larger runner $0.032/min, free on public repositories.
- [web] Jenkins project licence page — confirms Jenkins is MIT-licensed with no licence fee, supporting the zero CI-licence cost statement.


# 9. Appendices

## 9.1 Additional Technical Reference

This sub-section collects the reference registers that earlier sections cite in prose but never present as tables a reader can work from directly: the full artefact inventory, the configuration contract the code depends on, the locator and glue census, the tag vocabulary, the dependency resolution matrix, the register of hard-coded expected values, and a census of the generated artefacts. Each register names the section that analyses its subject, so this is an index into the specification as much as a reference in its own right, and every value below is measured from the baseline commit `c16cae2`.

```mermaid
flowchart LR
    subgraph Registers["Appendix registers"]
        R1["9.1.1 Artefact inventory"]
        R2["9.1.2 Property contract"]
        R3["9.1.3 Locator census"]
        R4["9.1.4 Glue census"]
        R5["9.1.5 Tag register"]
        R6["9.1.6 Dependency matrix"]
        R7["9.1.7 Literal register"]
        R8["9.1.8 Generated artefacts"]
    end
    subgraph Indexed["Artefacts indexed"]
        E1["pom.xml, Jenkins, README.md, image/, .gitattributes"]
        E2["Six property keys and their consumers"]
        E3["10 page objects, 131 FindBy locators"]
        E4["11 glue classes, 92 bindings"]
        E5["10 feature files, 34 scenarios"]
        E6["Eight dependency blocks, one build plugin"]
        E7["28 Assert calls and their constants"]
        E8["target/: 45 files, 3.3 MB"]
    end
    R1 --> E1
    R2 --> E2
    R3 --> E3
    R4 --> E4
    R5 --> E5
    R6 --> E6
    R7 --> E7
    R8 --> E8
```

### 9.1.1 Repository Artefact Inventory

The checkout tracks 42 project files outside `target/`: 25 Java sources, 10 feature files, and 7 root-level files and media. The build output in `target/` adds a further 45 untracked-but-committed files (§9.1.8).

| Path | Kind | Size / shape | Role |
|---|---|---|---|
| `pom.xml` | Build definition | 82 lines | Single-module Maven build, coordinates `org.example:testinium-qa:1.0-SNAPSHOT`, Java 8, one declared plugin and eight dependency blocks (§3.2, §3.3) |
| `Jenkins` | CI pipeline | 17 lines, no file extension | Scripted pipeline: clone, `mvn clean test`, `cucumber` report step (§3.6.3, §8.5) |
| `README.md` | Documentation | 172 lines | Prerequisites, clone instructions, canned runner, sample Gherkin, report commands, two embedded screenshots (§1.1, §3.6.1) |
| `.gitattributes` | Configuration | 1 line | `*.html linguist-detectable=false`, excluding HTML from GitHub Linguist language detection |
| `image/Jenkins-Cucumber-Reports.png` | Media | 42,319 bytes | Jenkins Cucumber report screenshot, referenced at `README.md:153` |
| `image/Jira-Test-Exectuion.png` | Media | 27,167 bytes | Jira test-execution screenshot, referenced at `README.md:165` (filename misspelt in the repository) |
| `Hello_World Blitzy AI Technical Specification (1).pdf` | Media | 47,283 bytes, 2 pages | Cover-only title and logo pages with a 2025-07-04 timestamp; no technical content and referenced by no code, build file or document |

| Source root | Files | Lines | Contents |
|---|---|---|---|
| `src/main/java/com/testinium/pages` | 10 | 549 | Page objects, one per ERP module plus login/logout, holding all 131 `@FindBy` locators (§5.2) |
| `src/main/java/com/testinium/step_definitions` | 11 | 968 | Glue classes, 92 step bindings, the single `@After` hook and the shared session step (§4.4, §4.6) |
| `src/main/java/com/testinium/runners` | 2 | 40 | `CukesRunner` (tag-filtered entry point) and `FailedTestRunner` (rerun replay) (§2.1 F-011, F-013) |
| `src/main/java/com/testinium/utilities` | 2 | 86 | `Driver` browser factory (57 lines) and `ConfigurationReader` properties loader (29 lines) (§9.1.2) |
| `src/main/resources/features` | 10 | 479 | Gherkin specifications: 34 scenarios and outlines across 8 modules plus session bootstrap (§2.1) |
| **Total** | **35** | **2,122** | 1,643 lines of Java and 479 lines of Gherkin |

### 9.1.2 Configuration Property Contract

`ConfigurationReader` loads exactly one file — `configuration.properties`, resolved against the JVM working directory, once per class load (`ConfigurationReader.java:11-25`). Six keys are read from it. The default `main` branch does not carry the file, so the values below are the ones recovered from the setup commit `d56b0d0` that exists on non-default remote branches; they are the only authoritative record of the contract.

| Key | Read at | Recovered value | Behaviour when `null` |
|---|---|---|---|
| `browser` | `Driver.java:27` | `chrome` | No `switch` case matches and no `default` exists, so `Driver.getDriver()` returns `null` and every page-object constructor and step fails with `NullPointerException` |
| `web.table.url` | `LoginSD.java:22`, `Session.java:14` | `https://qa.upgenix.net/web_table` | `driver.get(null)` throws inside the first step of every authenticated scenario |
| `url` | `EmployeeStage.java:24,60,93` | `https://qa.upgenix.net/` | The employees module navigates to `null`; the module's four scenarios fail on their first step |
| `username` | `Session.java:15` | Redacted; a `salesmanager*` mailbox | `sendKeys(null)` throws `IllegalArgumentException` in the shared login step used by seven feature files |
| `password` | `Session.java:16` | Redacted | Same failure as `username` |
| `EmplTitle` | `EmployeeStage.java:31` | `Employees - Upgenix` | The explicit wait never matches and times out after 3 s |

Four constants that the properties were meant to externalise remain compiled into Java, and two of them now contradict the property values:

| Constant in code | Literal | Property counterpart | Effect of the divergence |
|---|---|---|---|
| Employees page title | `"Employees - Odoo"` (`EmployeeStage.java:32,88`) | `EmplTitle` = `Employees - Upgenix` | The wait on line 31 waits for the Upgenix title, then the assertion compares the same title to `Odoo`, so the two lines cannot both succeed against one instance |
| Post-login dashboard title | `"Odoo"` (`LoginSD.java:44`) | None | The tenant's product name is assumed, not configured |
| Post-logout title | `"Login \| Best solution for startups"` (`LogOutSD.java:27`) | None | The marketing site title is assumed |
| Employee credentials | `posmanager50@info.com` / `posmanager` (`EmployeeP.java:60-61,66-67`) | `username`, `password` | A third credential path bypasses the properties file entirely; the two-argument `login(String, String)` overload ignores both arguments |

The two URL keys are also inconsistent by design: `url` addresses the tenant root and `web.table.url` the `web_table` path, so a single tenant change requires two edits with no validation that they agree.

### 9.1.3 Locator Strategy Census

All 131 element bindings live in the ten page objects and are initialised by `PageFactory.initElements(Driver.getDriver(), this)` in each constructor. XPath carries 73% of them.

| Page object | Locators | Strategy mix | Notable coupling |
|---|---|---|---|
| `CrmP` | 28 | 26 xpath, 1 name, 1 partialLinkText | Generated field ids `o_field_input_125`/`127`; kanban columns `@data-id='1'`/`'2'`; literal customer text `&CC` |
| `CalendarP` | 21 | 15 xpath, 3 className, 2 id, 1 partialLinkText | Positional cell `(//td[@class='fc-widget-content'])[29]`; generated ids `o_field_input_46`/`59`; one `//button[@class='btn btn-sm btn-primary']` reused for both create and edit |
| `SalesP` | 20 | 19 xpath, 1 partialLinkText | Generated ids `o_field_input_470` through `518`; jQuery UI id `ui-id-30` for the country picker |
| `ContactsP` | 16 | 11 xpath, 4 name, 1 partialLinkText | Index selectors `(//div[@class='o_checkbox']/input)[12]` and `(//div[@class='o_cp_sidebar']/div/div)[2]` that assume list ordering |
| `EmployeeP` | 15 | 8 xpath, 5 partialLinkText, 2 id | Absolute `/html/body/...` paths; generated id `o_field_input_678`; hard-coded credential methods |
| `NotesP` | 10 | 9 xpath, 1 partialLinkText | Stage record ids `@data-id='1193'`/`'1194'`; note title literal `BDD Approach Framework with Cucumber` |
| `InventoryP` | 8 | 3 xpath, 2 partialLinkText, 2 className, 1 id | Product-name id `o_field_input_479`; listing asserted through the literal product code `EY` |
| `LoginP` | 7 | 3 name, 2 xpath, 1 id, 1 className | `name=login`/`name=password`; `#oe_main_menu_navbar`; `resetPass` declared but referenced by no glue |
| `LogOutP` | 3 | 2 xpath, 1 className | `.o_user_menu`, `//a[.='Log out']`, and the post-logout warning dialog |
| `SessionP` | 3 | 2 id, 1 xpath | Duplicate login form addressed by `id=login`/`id=password` instead of `name=`, so a markup change breaks one of the two login paths |
| **Total** | **131** | 96 xpath, 12 partialLinkText, 8 name, 8 id, 7 className | 20 locators depend on server-generated `o_field_input_*` ids and 4 on record ids, none of which is stable across a tenant restore |

### 9.1.4 Glue and Feature Binding Census

The ten feature files contain 158 step lines. Normalising the `{string}` and quoted parameters reduces them to 90 distinct step texts, all 90 of which are bound; the 92 declared bindings therefore leave exactly two unreferenced — `Contacts.user_clicks_and_goes_directly_to_the_profile` (its body commented out at `Contacts.java:79-83`) and `EmployeeStage.user_is_on_upgenix_login_page` (a near-duplicate of `LoginSD.user_is_on_the_upgenix_login_page`). Two further step texts each match one binding through a parameterised variant (`"Test"`/`"<test>"` and `"Lucas"`/`"<name>"`), which is why the raw literal count is 93.

| Glue class | Lines | Bindings | `Assert` calls | `Thread.sleep` | Console prints |
|---|---|---|---|---|---|
| `Calendar` | 204 | 13 | 7 | 2 (6 s) | 0 |
| `Crm` | 154 | 12 | 4 | 1 (2 s) | 8 |
| `EmployeeStage` | 113 | 12 | 6 | 8 (28 s) | 0 |
| `Contacts` | 105 | 15 | 1 | 5 (15 s) | 0 |
| `Sales` | 99 | 7 | 1 | 0 | 6 |
| `Notes` | 89 | 11 | 3 | 1 (2 s) | 0 |
| `LoginSD` | 69 | 9 | 4 | 0 | 0 |
| `Inventory` | 64 | 9 | 0 | 0 | 0 |
| `LogOutSD` | 35 | 3 | 2 | 0 | 0 |
| `Hooks` | 20 | 0 | 0 | 0 | 0 |
| `Session` | 19 | 1 | 0 | 0 | 0 |
| **Total** | **968** | **92** | **28** | **17 (53 s)** | **14** |

`Inventory` is the one module class with no assertion at all: its four scenarios end in `isDisplayed()` calls whose booleans are discarded or in a title comparison whose result is unused (`Inventory.java:26-29,42-60`).

| Feature file | Scenarios | Glue class | Page object |
|---|---|---|---|
| `Login.feature` | 5 outlines | `LoginSD` | `LoginP` |
| `Logout.feature` | 2 outlines | `LogOutSD` | `LogOutP` |
| `Session.feature` | 1 | `Session` | `SessionP` |
| `Crm.feature` | 4 | `Crm` | `CrmP` |
| `Sales.feature` | 3 | `Sales` | `SalesP` |
| `Inventory.feature` | 4 | `Inventory` | `InventoryP` |
| `Contact.feature` | 4 | `Contacts` | `ContactsP` |
| `Calendar.feature` | 4 | `Calendar` | `CalendarP` |
| `Notes.feature` | 3 | `Notes` | `NotesP`, plus `InventoryP.saveBtn` reused |
| `EmployeeFc.feature` | 4 | `EmployeeStage` | `EmployeeP` |
| **Total** | **34** | 11 classes | 10 classes |

Every module feature additionally depends on `Session` for its `Background` login and on `Hooks` for teardown, so the effective glue surface of a module run is three classes, not one. No glue class imports another; the only cross-module dependency is `Notes` reusing `InventoryP`.

### 9.1.5 Tag and Requirement Register

Five feature-level tags, twelve Jira issue tags and two persona tags exist; five of the ten feature files carry no tag at all and are reachable only by running the whole feature directory.

| Tag | Kind | Declared in | Selection effect |
|---|---|---|---|
| `@Smoke` | Suite level | `Crm.feature:1` | The only tag the default runner selects (`CukesRunner.java:18`), so a default run reaches the 4 CRM scenarios and nothing else |
| `@Login` | Suite level | `Login.feature:1` | Selects the 5 login outlines when used as a filter |
| `@LogOut` | Suite level | `Logout.feature:1` | Selects the 2 logout outlines |
| `@Calendar` | Suite level | `Calendar.feature:1` | Selects the 4 calendar scenarios |
| `@UPGN-286` … `@UPGN-290` | Requirement (Jira) | `Login.feature`, one per outline | Selects a single login requirement; supplies the per-issue rollup in `overview-tags.html` |
| `@UPGN-291`, `@UPGN-292` | Requirement (Jira) | `Logout.feature` | Selects one logout requirement each |
| `@UPGN-340`, `@UPGN-341`, `@UPGN-342`, `@UPGN-343` | Requirement (Jira) | `EmployeeFc.feature`, one per scenario | Per-scenario traceability for the employees module |
| `@UPGN-344` | Requirement (Jira) | `EmployeeFc.feature:1` | Feature-level tag, so it applies to all four employee scenarios as well as to the issue it names |
| `@SalesManager` | Persona / example | 5 `Examples` blocks in `Login.feature`, 2 in `Logout.feature` | Selects example rows, not scenarios; carries no permission semantics (§6.4.3.1) |
| `@PosManager` | Persona / example | The alternate `Examples` block of each of those 7 outlines | Same selection behaviour for the PosManager rows |

Requirement coverage is uneven by construction: the 12 issue keys cover 3 of the 10 feature files (`Login`, `Logout`, `EmployeeFc`), so 7 features — CRM, Sales, Inventory, Contact, Calendar, Notes, Session — contribute no per-requirement traceability, even though `Login.feature:102` records a sixth login requirement ("reset password") as a comment with no scenario beneath it.

### 9.1.6 Dependency and Plugin Resolution Matrix

Eight dependency blocks resolve seven distinct coordinates. Cucumber's JUnit integration is declared twice, and Maven applies nearest-wins resolution, so the effective version depends on declaration order rather than on intent.

| Coordinate | Version | Declared scope | Observed use |
|---|---|---|---|
| `org.seleniumhq.selenium:selenium-java` | 3.141.59 | compile | `WebDriver`, `@FindBy`, `PageFactory`, `Actions`, `TakesScreenshot`, `WebDriverWait`, `ExpectedConditions`, `Keys`, `By`, `OutputType` |
| `io.github.bonigarcia:webdrivermanager` | 5.1.0 | compile | `WebDriverManager.chromedriver().setup()` in both the chrome and firefox branches |
| `com.github.javafaker:javafaker` | 1.0.2 | compile | None — no import anywhere in `src`, so the synthetic-data capability is provisioned and unused |
| `io.cucumber:cucumber-java` | 7.2.3 | compile | `io.cucumber.java.en.*` annotations on all 92 bindings |
| `io.cucumber:cucumber-junit` | 7.2.3 | `test` | Superseded by the second declaration for any runtime that resolves the nearer copy |
| `io.cucumber:cucumber-junit` | 7.3.4 | compile (default) | Supplies `@RunWith(Cucumber.class)` and `@CucumberOptions` to both runners, and mixes 7.3.4 JUnit integration with the 7.2.3 Java bindings |
| `me.jvt.cucumber:reporting-plugin` | 7.2.0 | compile | Provides `me.jvt.cucumber.report.PrettyReports`, referenced by fully qualified string in the runner plugin array |
| `junit:junit` | 4.13.2 | compile | `@RunWith`, `Assert`, `@After` |
| `org.apache.maven.plugins:maven-surefire-plugin` | 3.0.0-M5 | build plugin | `parallel=methods`, `useUnlimitedThreads=true`, `threadCount` commented out, `testFailureIgnore=true`, include `**/CukesRunner*.java` |

No parent POM, `<dependencyManagement>`, BOM, wrapper (`mvnw`) or lockfile pins this set; the eight version literals in `pom.xml` are the whole version policy, and there is no dependency-vulnerability or license check in the build.

### 9.1.7 Literal Expectation Register

The suite asserts against 28 literal comparisons. The register below lists every expected value that a run depends on, and whether the comparison can actually fail — the distinction that separates coverage from decoration.

| Expected value | Where asserted | Can fail? |
|---|---|---|
| `"Odoo"` (floating dashboard title) | `LoginSD.java:44-46` | Yes — `Assert.assertEquals` |
| `"Login \| Best solution for startups"` (post-logout title) | `LogOutSD.java:25-27` | Yes |
| `"Employees - Odoo"` | `EmployeeStage.java:32,88` | Yes, but contradicts the `EmplTitle` = `Employees - Upgenix` wait that precedes it |
| `"Departments - Odoo"` | `EmployeeStage.java:52` | Yes |
| `"Meetings - Odoo"` and the assembled `Meetings (<Month> <day>, <year>)` label | `Calendar.java:44-46,98-101,154-157` | Yes — calendar DOM attributes drive the expected string |
| `"Customers - Odoo"` vs `"Customers - " + getTitle()` | `Sales.java:31-37` | No — the expression cannot equal the constant for any title |
| `"Products - Odoo"` | `Inventory.java:26-29` | No — the boolean result is discarded |
| `"Note created"` | `Notes.java:49-54` | Yes |
| `"Employee created"` (visibility only) | `EmployeeStage.java:76-82` | Partly — `isDisplayed()` throws if the element is absent, but the text is never compared |
| `"Deleted"` (action-menu label) | `Contacts.java:72-77` | Yes, against a menu label rather than a record state |
| `"Today"` (post-drag column text) | `Notes.java:85-88` | Yes |
| `"Veuillez renseigner ce champ."` (browser validation) | `Login.feature:89` → `LoginSD.java:54-58` | Yes — reads the DOM `validationMessage` of the `login` input |
| `"The following fields are invalid:"` | `Sales.java:87-96` | No — printed, never compared |
| Aggregate total price `89` | `Crm.java:46-56` | Yes — `Integer.parseInt(totalPrice) + 8 == 89` |
| `"test"` / `"Test2"` opportunity names | `Crm.java:58-68,89-104,121-130` | Yes — three text comparisons |
| `"type" == "password"` masking | `LoginSD.java:60-63` | Yes |

Data fixtures are literals in the same way and are not configurable: `&CC` (customer), `EY` (product), `BDD Approach Framework with Cucumber` (note), `Cristiano Ronaldo` and `Lionel Messi` (employees), `Sterling` (edited name), `Lucas` and `1 boulevard auguste rodin 75000` (customer), `Albania`/`78` (inline state), `IBM` (product), `New Tag`, `Hello My Friends` and `FKASDFGASDFADSFADS` (edit payloads). Each requires a matching record or permissive field in the tenant, and none is generated — `javafaker` is on the classpath but unused (§9.1.6).

### 9.1.8 Generated Artefact Census

`target/` is committed and holds 45 files totalling 3.3 MB. Two of the primary report artefacts carry unresolved merge-conflict markers, so they are not parseable as delivered.

| Artefact | Size / shape | Validity | Consumer |
|---|---|---|---|
| `target/cucumber.json` | 12,042 bytes, one array plus `<<<<<<< HEAD`, `=======`, `>>>>>>> feature/Contact` | Invalid JSON — cannot be parsed by any reader | The Jenkins `cucumber` step via `fileIncludePattern: '**/*.json'` |
| `target/cucumber-reports.html` | 1,440,365 bytes, React viewer over an inline envelope stream | Invalid JavaScript — `window.CUCUMBER_MESSAGES` sits between conflict markers | Humans opening the single-page report |
| `target/rerun.txt` | 1 line: `file:src/main/resources/features/Crm.feature:9:24` | Valid — the only intact machine-readable artefact | `FailedTestRunner` through `features = "@target/rerun.txt"` |
| `target/cucumber/cucumber-html-reports/` | 28 files: 4 overview pages, 2 feature pages, 2 tag pages, 7 CSS/JS assets, 12 fonts and one favicon | Structurally valid but merged from two unrelated runs (07 Sep 2022, 15:39 and 18:28) | Humans reviewing overview, feature, step, tag and failure pages |
| `target/classes/com/testinium/**` | 4 `.class` files (`ContactsP`, `CukesRunner`, `Contacts`, `Notes`) | Partial build — no `test-classes/` and no classes for the other 21 sources | Nothing; Surefire's include matches no loadable test class |
| `target/classes/features/*.feature` | 10 resource copies | Current | Cucumber discovery, since `features` is given as a source path |

The report content also records environment facts that no other artefact holds: Cucumber protocol 17.1.1, `cucumber-jvm` 7.2.3, OpenJDK `25.312-b07`, Windows 10 on amd64, a driver session id, `debuggerAddress: localhost:57740`, and the operator's absolute workspace path. Neither artefact contains the `embeddings` array that a captured failure screenshot would produce, so the committed runs predate the `Hooks` attachment path (§6.5.2.1).


## 9.2 Glossary

The definitions below cover every term the specification uses in a specialised sense. Each is grounded in this repository, and where a word carries two meanings inside the project — "pipeline", "POM", "stage" — the entry names both.

### 9.2.1 Product and Domain Terms

| Term | Definition in this system |
|---|---|
| Acceptance-test harness | The system itself: a Maven project whose output is test execution and reports rather than a deployable application (§1.1). It drives an external application through a browser and owns no server, database or endpoint. |
| ERP | Enterprise resource planning application under test — an Odoo-family web client exposing the CRM, Sales, Inventory, Contacts, Calendar, Notes and Employees modules the suite exercises. |
| Testinium, Upgenix, Odoo | Three names for the same subject under test, each used by a different layer: feature titles say "Testinium app <module>"; the login step and the Jenkins clone URL say "Upgenix"; dashboard title assertions say "Odoo" (§1.2.1). The names are not interchangeable in code — several assertions match the literal `Odoo`. |
| Tenant | The deployed ERP instance the suite authenticates against, addressed by `web.table.url` and `url`. It holds the accounts, records and stage definitions every scenario depends on (§9.1.2). |
| Module | One ERP application area covered by one feature file — CRM, Sales, Inventory, Contact, Calendar, Notes, Employees — plus the session bootstrap in `Session.feature`. |
| Persona | A business role whose account a scenario authenticates with. Two exist: `PosManager` (point-of-sale manager) and `SalesManager`. A persona is represented only by a Gherkin tag on an `Examples` block and by the credential rows beneath it; it grants nothing programmatically (§6.4.3.1). |
| Pipeline (CRM) | A kanban board of sales opportunities in the CRM module, whose cards have stages and an aggregate expected-revenue total. Asserted arithmetically at `Crm.java:46-56`. |
| Pipeline (CI) | The three-stage Jenkins scripted definition in the root file `Jenkins`: clone, run tests, generate report (§3.6.3). Context distinguishes the two senses throughout. |
| Stage | In Gherkin-free module prose, one ERP side-menu view (`Employees`, `Challenges`, `Departments`); in the CRM and Notes modules, one kanban column a card can be dragged between (`New` → `Today`); in Jenkins, one pipeline step. |
| Smoke suite | The subset executed by the default runner because of `tags = "@Smoke"` (`CukesRunner.java:18`). Today that tag exists on `Crm.feature` alone, so the smoke suite is the four CRM scenarios. |
| Requirement tag | A Jira issue key used as a Cucumber tag (`@UPGN-286` … `@UPGN-292`, `@UPGN-340` … `@UPGN-344`). It links a scenario to tracked work and is the basis of the per-issue outcome rollup (§9.1.5). |
| Traceability | The chain from requirement tag to tag rollup to feature page to failing step to assertion message. It is manual beyond the tag itself: no Jira API call exists in the code (§6.4.3.5). |
| Fixture | A literal value a scenario depends on — a customer name, product code, employee name, stage record id, or credential pair. Fixtures are hand-written in Gherkin or Java, never generated (§9.1.7). |
| Evidence artefact | Any file a run leaves behind that a person can inspect: the single-page HTML report, the JSON report, the rerun list, the PrettyReports site, and the PNG attached to a failed scenario. |
| Working directory | The process directory against which `ConfigurationReader` resolves `configuration.properties`. Maven invoked from the project root resolves it at the root; an IDE run resolves it at whatever directory the run configuration sets (§9.1.2). |

### 9.2.2 Behaviour-Driven Execution Terms

| Term | Definition in this system |
|---|---|
| BDD | Behaviour-Driven Development: writing executable specifications in business language first, then binding each sentence to automation code. Realised here as Gherkin feature files plus a Java glue layer. |
| Gherkin | The keyword language of the `.feature` files — `Feature`, `Background`, `Scenario`, `Scenario Outline`, `Examples`, `Given`, `When`, `Then`, `And`. Ten files, 479 lines, 34 scenarios. |
| Feature file | One `.feature` document under `src/main/resources/features`, conventionally one ERP module. Its path is the `features` root the runner scans. |
| Background | A `Background` block whose steps run before every scenario in its file. Six files use `Given User login to test other features`; the two auth files use `Given User is on the upgenix login page`. |
| Scenario | A single executable example, identified by its name and line number — the coordinate the rerun list records. |
| Scenario Outline with Examples | A scenario template executed once per row of each `Examples` table. All multi-credential login, logout and several module scenarios are outlines, which is why 34 authored scenarios expand to far more executions. |
| Step | One `Given`/`When`/`Then`/`And` line in a feature file: 158 in total. |
| Step text normalisation | The rule that makes a parameterised step match a binding: `User enters "<username>" username` and `User enters "salesmanager7@info.com" username` both reduce to `User enters {string} username`. Applying it reduces 93 literal step texts to 90 distinct ones (§9.1.4). |
| Step definition (glue) | A Java method annotated `@Given`, `@When`, `@Then` or `@And` whose annotation text is the step pattern. 92 exist across 11 classes, all in package `com.testinium.step_definitions`, which is the `glue` package the runners scan. |
| Binding | The link between a step text and its step definition. All 90 distinct step texts are bound; two declared bindings are never invoked, and an unbound step would be reported as *undefined* rather than failing. |
| Tag expression | The filter that decides which scenarios a run attempts. The only expression in the repository is `tags = "@Smoke"`; the persona and issue tags are usable as filters but are not combined into one. |
| Runner | A JUnit class annotated `@RunWith(Cucumber.class)` and `@CucumberOptions(...)` that launches Cucumber. Two exist: `CukesRunner` (feature directory plus tag filter) and `FailedTestRunner` (rerun list). |
| Dry run | Cucumber's parse-and-bind-only mode, disabled here (`dryRun = false`), so every matched step executes. |
| Rerun list | `target/rerun.txt`, written by the `rerun:` plugin, holding the `file:line:column` coordinates of failing scenarios for replay by `FailedTestRunner`. It is overwritten at the start of each run. |
| Formatter / plugin | A Cucumber output adapter selected in the runner's `plugin` array: `html:`, `json:`, `rerun:` and the fully qualified `me.jvt.cucumber.report.PrettyReports:`. |
| PrettyReports | The community reporting plugin (`me.jvt.cucumber:reporting-plugin` 7.2.0) that renders the multi-page static site under `target/cucumber/`, including overview-features, overview-steps, overview-tags and overview-failures. |
| Envelope stream | Cucumber's message-protocol event stream (meta, testRunStarted, testCase, testStepFinished, testRunFinished), embedded as `window.CUCUMBER_MESSAGES` inside `cucumber-reports.html` and rendered client-side. |
| Hook | A method that runs outside a step's own logic. Exactly one exists: `Hooks.teardownScenario`, annotated `@After`, which attaches a PNG when the scenario failed and then quits the browser. There is no `@Before`. |
| Undefined / pending / skipped | Cucumber outcome classes: *undefined* means no binding matched the step text, *pending* means a binding threw `PendingException`, *skipped* means the step never ran because an earlier step failed. Records report all five statuses (passed, failed, skipped, pending, undefined). |

### 9.2.3 Browser Automation and Build Terms

| Term | Definition in this system |
|---|---|
| WebDriver | Selenium's browser-control interface (`org.openqa.selenium.WebDriver`), the only automation API the project uses apart from `Actions`, `WebDriverWait` and `TakesScreenshot`. |
| Browser driver | The executable (ChromeDriver here) that translates WebDriver commands into browser actions. It is never vendored; `WebDriverManager.chromedriver().setup()` downloads or locates it at first use (`Driver.java:31`). |
| WebDriver session | The browser process and its server-side session created per thread and destroyed at teardown. The suite keeps exactly one per scenario and reuses no session across scenarios (§6.4.2.3). |
| Thread-local driver | The storage pattern in `Driver`: an `InheritableThreadLocal<WebDriver>` slot, so each Surefire thread gets its own browser and cannot share another's (§9.1.4 for the wait budget it implies). |
| Locator | The selector that identifies a DOM element. 131 exist, declared as `@FindBy` annotations: 96 xpath, 12 `partialLinkText`, 8 `name`, 8 `id`, 7 `className`. |
| Page object | A class under `com.testinium.pages` that declares one field per element a module needs and holds no flow logic. Page objects are constructed as fields of glue classes, so constructing one creates the browser if it does not exist. |
| PageFactory | Selenium's reflection helper that resolves each `@FindBy` into a lazy element proxy. Called in every page-object constructor as `PageFactory.initElements(Driver.getDriver(), this)`. |
| Implicit wait | A global per-lookup timeout applied once to the driver — 10 seconds here (`Driver.java:34,40`). It also sets the floor on the cost of proving an element is absent. |
| Explicit wait | A `WebDriverWait` bound to a specific condition, declared per glue class with timeouts from 2 s (Calendar, CRM) to 20 s (Contacts, Inventory, Notes). |
| Expected condition | A `ExpectedConditions` predicate passed to an explicit wait: `visibilityOf`, `titleIs`. It is the only condition-based synchronisation in the suite. |
| Fixed sleep | An unconditional `Thread.sleep` — 17 calls totalling 53 seconds — used instead of, or in addition to, a condition. It is spent whether or not the UI has settled (§4.9.1). |
| Generated field id | An `o_field_input_<n>` identifier assigned by the ERP's form renderer rather than authored in markup. Twenty locators depend on such ids, and four more on record ids (`data-id='1193'`/`'1194'`), so they break on re-render or tenant restore (§9.1.3). |
| DOM | The browser's live document object model, the only interface the harness has to the application: every assertion reads a title, a text node, an attribute or a visibility state. |
| Headless | Browser execution with no display. Not configured anywhere, so a graphical session is required on the executing host (§3.6.2). |
| Surefire include | The build's test-class filter `**/CukesRunner*.java`. Because all classes compile from `src/main` into `target/classes` and no `test-classes` tree exists, the filter currently matches no loadable class (§2.1 F-011). |
| `testFailureIgnore` | The Surefire flag set to `true` (`pom.xml:25`) that decouples build result from test outcome: a run in which every scenario fails still reports `BUILD SUCCESS`. |
| Build gate | Any condition that can fail a pipeline. None is effective here: `testFailureIgnore=true` plus six `-1` thresholds in the Jenkins `cucumber` step mean no scenario outcome can fail the build (§6.5.5.2). |
| POM | Ambiguous by convention and both senses are used: *Project Object Model* in `pom.xml`, the Maven build descriptor; *Page Object Model* as the code-organization pattern behind `com.testinium.pages`. References to "no parent POM" mean the Maven sense. |
| Conflict marker | The `<<<<<<< HEAD` / `=======` / `>>>>>>> feature/Contact` lines left by an unresolved Git merge. Both committed primary report artefacts contain them and are therefore unparseable as delivered (§9.1.8). |
| Commit `c16cae2` | The baseline commit of the `main` branch from which every figure in this specification is measured. The repository history holds three commits, all "Add files via upload". |


## 9.3 Acronyms

Every acronym used in this specification is expanded below. Two naming conventions sit outside the tables because they are project identifiers rather than acronyms: `UPGN` is the issue-tracker project key prefixed to Jira requirement tags (`@UPGN-286` … `@UPGN-344`), and `testinium` / `upgenix` are product names, not abbreviations.

### 9.3.1 Domain, Product and Role Acronyms

| Acronym | Expansion | Where it appears in this specification |
|---|---|---|
| BDD | Behaviour-Driven Development | The development approach of the whole suite: Gherkin specifications bound to Java step definitions (§9.2.2) |
| CRM | Customer Relationship Management | The ERP module behind `Crm.feature` and `CrmP` — pipelines, opportunities, customers |
| ERP | Enterprise Resource Planning | The class of application under test; the Odoo-family suite covering eight modules (§1.2.1) |
| POM | Project Object Model; Page Object Model | Two distinct meanings, both live: the Maven build descriptor `pom.xml`, and the page-object pattern in `com.testinium.pages` (§9.2.3) |
| QA | Quality Assurance | The discipline the project serves; also the tenant hostname `qa.upgenix.net` in the recovered configuration |
| SUT | System Under Test | The ERP instance whose behaviour the scenarios assert; not a class or package in the repository |
| UI | User Interface | The browser-rendered ERP screens — the harness's only integration surface (§1.3.2) |

### 9.3.2 Security and Compliance Acronyms

| Acronym | Expansion | Where it appears in this specification |
|---|---|---|
| 2FA | Two-Factor Authentication | Absent from the suite; named in the credential-handling analysis (§6.4.2.2) |
| ASVS | Application Security Verification Standard (OWASP) | Referenced as a coverage yardstick for authentication, session and access-control testing (§6.4.6.2) |
| CA | Certificate Authority | Named where trust-store and private-CA configuration is found absent (§6.4.4.2, §6.4.4.4) |
| GDPR | General Data Protection Regulation (EU 2016/679) | Assessed for personal data held in fixtures and failure screenshots (§6.4.6.2) |
| HIPAA | Health Insurance Portability and Accountability Act | Named in the repository-wide compliance-term sweep; no control exists (§6.4.4.5) |
| JWT | JSON Web Token | Absent from the harness — no token is created, stored or validated (§6.4.2.4) |
| KVKK | Kişisel Verilerin Korunması Kanunu (Turkish personal data protection law) | Assessed alongside GDPR, reflecting the Turkish-locale ERP instance (§6.4.6.2) |
| MFA | Multi-Factor Authentication | Absent: the login form exposes exactly two fields and no challenge step (§6.4.2.2) |
| mTLS | mutual Transport Layer Security | Named as an absent secure-communication control (§6.4.4.4) |
| NIST | National Institute of Standards and Technology | Named in the compliance-term sweep; no framework is claimed (§6.4.4.5) |
| OIDC | OpenID Connect | Absent: no identity provider or token flow exists (§6.4.2.2) |
| OTP | One-Time Password | Absent: no step can satisfy a second-factor challenge (§6.4.2.2) |
| OWASP | Open Worldwide Application Security Project (formerly Open Web Application Security Project) | Source of the ASVS and WSTG references used to frame the security assessment (§6.4.6.2) |
| PCI DSS | Payment Card Industry Data Security Standard | Assessed as not determinable, given unconditional failure screenshots (§6.4.6.2) |
| PDP | Policy Decision Point | Absent: every authorisation decision belongs to the ERP tenant (§6.4.3.4) |
| PEP | Policy Enforcement Point | Absent inside the harness; the term is used to show the harness never enforces a policy (§6.4.1.2, §6.4.3.4) |
| PIP | Policy Information Point | Absent alongside PDP; the harness holds no policy data (§6.4.3.4) |
| RBAC | Role-Based Access Control | Absent: personas exist only as Gherkin tags, granting nothing (§6.4.3.1) |
| SAML | Security Assertion Markup Language | Absent: no federated identity or assertion parsing exists (§6.4.2.2) |
| SBOM | Software Bill of Materials | Absent: no dependency-inventory artefact is produced by the build (§6.4.4.5) |
| SOC 2 | System and Organization Controls 2 | Named in the compliance-term sweep; no attestation or control mapping exists (§6.4.4.5) |
| SSO | Single Sign-On | Explicitly out of scope: authentication is form-based UI login only (§1.3.2) |
| TLS | Transport Layer Security | Delegated entirely to the browser; no scheme check, pinning or trust store (§6.4.4.4) |
| TOTP | Time-based One-Time Password | Absent: named in the second-factor sweep (§6.4.2.2) |
| WSTG | Web Security Testing Guide (OWASP) | Referenced as a coverage yardstick, not implemented as a test suite (§6.4.6.2) |

`SSL` is used only as the legacy synonym of TLS in the sweep of absent configuration settings (`ssl`, `webdriver.ssl`) and carries no separate meaning in this system.

### 9.3.3 Technology, Data and Protocol Acronyms

| Acronym | Expansion | Where it appears in this specification |
|---|---|---|
| API | Application Programming Interface | Absent from the harness: no HTTP client, no Jira client, no ERP API call (§1.3.2) |
| CI | Continuous Integration | The Jenkins pipeline that clones the repository and runs `mvn clean test` (§3.6.3) |
| CD | Continuous Delivery / Continuous Deployment | Paired with CI; no deployment exists because the harness ships no runnable artefact (§3.6.3) |
| CPU | Central Processing Unit | Recorded in the report `meta` fingerprint used for run attribution (§6.5.4.4) |
| CSS | Cascading Style Sheets | Vendored report assets (`bootstrap.min.css`, `cucumber.css`) under `target/cucumber/` (§9.1.8) |
| DOM | Document Object Model | The browser document the harness reads through locators and assertions (§9.2.3) |
| HTML | HyperText Markup Language | One of the four report formats (`cucumber-reports.html`) and the report site's page type |
| HTTP | HyperText Transfer Protocol | Transport for the ERP and for WebDriver's loopback channel (§6.4.4.4) |
| HTTPS | HTTP Secure | Scheme of the recovered tenant URLs; never validated by the harness (§9.1.2) |
| IDE | Integrated Development Environment | IntelliJ IDEA, the documented way to launch runners directly (§3.6.1) |
| ISO/IEC 27001 | International Organization for Standardization / International Electrotechnical Commission information security management standard | Referenced for access-control and logging expectations the repository does not meet (§6.4.6.2) |
| JAR | Java ARchive | The packaging of every dependency resolved by Maven; also the module's default packaging (§9.1.6) |
| JDK | Java Development Kit | Version 1.8 or newer, the documented prerequisite and the compile target (§3.6.1) |
| JSON | JavaScript Object Notation | The machine-readable report format (`cucumber.json`) consumed by the Jenkins `cucumber` step (§9.1.8) |
| JVM | Java Virtual Machine | The single process in which the whole harness runs, including the once-per-JVM properties load (§9.2.3) |
| OS | Operating System | Recorded in the report `meta` fingerprint; also decides the pipeline's `sh`/`bat` branch (§3.6.3) |
| PDF | Portable Document Format | The format of the unreferenced cover-only file in the repository root (§9.1.1) |
| PNG | Portable Network Graphics | Failure-screenshot format attached by `Hooks`, plus the two `image/` screenshots (§2.1 F-012) |
| SQL | Structured Query Language | Absent: no database access of any kind exists in the harness (§1.3.2) |
| URI | Uniform Resource Identifier | Appears in the report's `source` field, which embeds the operator's absolute file path (§6.5.2.1) |
| URL | Uniform Resource Locator | The tenant addresses `web.table.url` and `url`, and the clone URLs in `README.md` and `Jenkins` (§9.1.2) |
| XML | Extensible Markup Language | The format of `pom.xml` and of the Surefire/plugin configuration inside it (§9.1.6) |
| XSD | XML Schema Definition | The schema `http://maven.apache.org/xsd/maven-4.0.0.xsd` that `pom.xml` declares for validation |

### 9.3.4 Delivery, Measurement and Governance Acronyms

| Acronym | Expansion | Where it appears in this specification |
|---|---|---|
| KPI | Key Performance Indicator | Scenario pass rate, module coverage, failure concentration and rerun backlog — all emitted, none with a target (§1.2.3) |
| RPO | Recovery Point Objective | Recorded as not defined, because no service state exists to restore (§6.5.5.3) |
| RTO | Recovery Time Objective | Recorded as not defined, for the same reason; the unit of recovery is a re-run (§6.5.5.3) |
| SLA | Service Level Agreement | Recorded as absent; the measured envelope a future SLA could be written against is documented instead (§4.9, §6.5.5.3) |
| SLI | Service Level Indicator | Absent: no indicator is defined or measured against a target (§6.5.3.4) |
| SLO | Service Level Objective | Absent: no objective, error budget or threshold is recorded (§6.5.3.4) |

Three abbreviations that appear in repository content are deliberately omitted above because they are identifiers, not general acronyms: `WDM` (unused shorthand for WebDriverManager; the code calls the library by class name), `UPGN` (the issue-tracker project key, stated at the head of this sub-section), and the Java package prefix `com.testinium`, which is a reversed domain name rather than an abbreviation.


## 9.4 References

### 9.4.1 Corrections Recorded During Final Review

Two statements in this appendix were refined after re-checking against the artefacts. The corrected values are authoritative.

| Statement as first written | Corrected value | Evidence |
|---|---|---|
| §9.1.8: `target/cucumber/cucumber-html-reports/` comprises "4 overview pages, 2 feature pages, 2 tag pages, 7 CSS/JS assets, 12 fonts and one favicon" | **28 files: 8 HTML pages (4 overview, 2 feature, 2 tag), 8 CSS/JS assets (3 stylesheets — `bootstrap.min.css`, `cucumber.css`, `font-awesome.min.css`; 5 scripts — `Chart.min.js`, `bootstrap.min.js`, `jquery.min.js`, `jquery.tablesorter.min.js`, `moment.min.js`), 11 font files (`FontAwesome.otf`, five `fontawesome-webfont.*`, five `glyphicons-halflings-regular.*`) and 1 favicon** | `target/cucumber/cucumber-html-reports/` full file listing |
| §9.3.4 closing paragraph names `WDM` as an omitted shorthand | **`WDM` appears nowhere in the repository or in this specification**; only `UPGN` and the `com.testinium` package prefix require the identifier clarification | repository-wide search for `WDM` |

### 9.4.2 Repository Sources

- `pom.xml` — module coordinates, Java 8 properties, the eight dependency blocks and their versions and scopes, the duplicate `cucumber-junit` declarations, and the Surefire configuration (`parallel=methods`, `useUnlimitedThreads=true`, commented `threadCount`, `testFailureIgnore=true`, `**/CukesRunner*.java` include).
- `Jenkins` — the three-stage scripted pipeline (clone of `BalamiiRR/Upgenix-QA.git`, `mvn clean test` via `sh`/`bat`, and the `cucumber` step with `fileIncludePattern: '**/*.json'`, `sortingMethod: 'ALPHABETICAL'` and six `-1` thresholds).
- `README.md` — the tool badges, prerequisites, the canned `CukesRunner` sample, the sample login feature, the two report commands carrying the en-dash defect, and the Jenkins/Jira screenshots at lines 153 and 165.
- `.gitattributes` — the single `*.html linguist-detectable=false` attribute that excludes generated reports from GitHub language detection.
- `image/Jenkins-Cucumber-Reports.png` — the CI report dashboard screenshot referenced by the README.
- `image/Jira-Test-Exectuion.png` — the Jira test-execution screenshot showing that issue traceability is a manual step.
- `Hello_World Blitzy AI Technical Specification (1).pdf` — a two-page, cover-only PDF confirming that the file carries no technical content and is referenced by nothing in the repository.
- `src/main/java/com/testinium/utilities/ConfigurationReader.java` — the single `FileInputStream("configuration.properties")` resolved against the working directory, the once-per-JVM static load, the swallowed `IOException` and the `null`-returning accessor.
- `src/main/java/com/testinium/utilities/Driver.java` — the `InheritableThreadLocal<WebDriver>` slot, lazy browser creation, `WebDriverManager.chromedriver().setup()` in both the chrome and firefox branches, the absent `default` case, the 10 s implicit wait and `closeDriver()`.
- `src/main/java/com/testinium/runners/CukesRunner.java` — the four plugins, the feature and glue paths, `dryRun = false` and `tags = "@Smoke"`.
- `src/main/java/com/testinium/runners/FailedTestRunner.java` — the `features = "@target/rerun.txt"` replay entry point and its absence from the Surefire include.
- `src/main/java/com/testinium/step_definitions/Hooks.java` — the single `@After` hook that attaches a PNG on failure and quits the driver.
- `src/main/java/com/testinium/step_definitions/Session.java` — the shared login step consuming `web.table.url`, `username` and `password`.
- `src/main/java/com/testinium/step_definitions/LoginSD.java` — credential entry, the `"Odoo"` title assertion, the alert assertion, the DOM `validationMessage` assertion and the password-masking assertion.
- `src/main/java/com/testinium/step_definitions/LogOutSD.java` — the post-logout title assertion and the back-button session-invalidation probe.
- `src/main/java/com/testinium/step_definitions/Crm.java` — the aggregate price assertion, three text assertions, eight console prints, the 2 s explicit wait and the `Actions` drag-and-drop.
- `src/main/java/com/testinium/step_definitions/Contacts.java` — five `Thread.sleep(3000)` calls, the `"Deleted"` comparison and the commented-out binding at lines 79-83.
- `src/main/java/com/testinium/step_definitions/EmployeeStage.java` — the `EmplTitle` wait, the `"Employees - Odoo"` and `"Departments - Odoo"` assertions, eight sleeps and the unreferenced `User is on upgenix login page` binding.
- `src/main/java/com/testinium/step_definitions/Inventory.java` — the discarded `getTitle()` comparison and the assert-free `isDisplayed()` calls.
- `src/main/java/com/testinium/step_definitions/Sales.java` — the unsatisfiable `"Customers - " + getTitle()` comparison and the two print-only validation steps.
- `src/main/java/com/testinium/step_definitions/Notes.java` — the `"Note created"` and `"Today"` assertions, the drag between `data-id='1193'`/`'1194'` and the reuse of `InventoryP.saveBtn`.
- `src/main/java/com/testinium/step_definitions/Calendar.java` — the `"Meetings - Odoo"` assertion, the assembled date label and the two 3 s sleeps.
- `src/main/java/com/testinium/pages/` — the ten page objects holding all 131 `@FindBy` locators, the strategy mix and the generated `o_field_input_*` and `data-id` couplings.
- `src/main/java/com/testinium/pages/EmployeeP.java` — the hard-coded `posmanager50@info.com` / `posmanager` pair in both `login()` overloads, the second ignoring its parameters.
- `src/main/resources/features/` — the ten feature files: 479 lines, 158 step lines, 34 scenarios, five feature-level tags, twelve issue tags and seven persona-tagged `Examples` blocks.
- `src/main/resources/features/Login.feature` — `@Login`, `@UPGN-286` … `@UPGN-290`, the persona `Examples` tables, the French validation message and the comment-only reset-password requirement.
- `src/main/resources/features/Logout.feature` — `@LogOut`, `@UPGN-291`, `@UPGN-292` and the back-button scenario.
- `src/main/resources/features/EmployeeFc.feature` — the feature-level `@UPGN-344` and per-scenario `@UPGN-340` … `@UPGN-343` tags.
- `src/main/resources/features/Crm.feature` — the sole `@Smoke` tag that shapes the default run.
- `src/main/resources/features/Calendar.feature`, `Inventory.feature`, `Notes.feature`, `Sales.feature`, `Contact.feature`, `Session.feature` — the five untagged module files plus the tagged calendar file, establishing which features no tag expression can reach.
- `target/cucumber.json` — the conflict-marked, unparseable JSON report and its recorded step statuses and durations.
- `target/cucumber-reports.html` — the 1,440,365-byte single-page report whose `window.CUCUMBER_MESSAGES` sits between conflict markers.
- `target/rerun.txt` — the single failing location `file:src/main/resources/features/Crm.feature:9:24`.
- `target/cucumber/cucumber-html-reports/` — the 28-file PrettyReports site merged from two unrelated runs, including the overview, feature, tag and failure pages and the vendored assets.
- `target/classes/` — the partial compile output (four `.class` files and ten feature copies) that shows the Surefire include matches no loadable test class.
- Git commit `c16cae2` — the baseline commit (`main`, "Add files via upload") from which every figure in this appendix is measured.
- Git commit `d56b0d0` (present only on non-default remote branches) — the sole record of the `configuration.properties` contract: `browser=chrome`, `url=https://qa.upgenix.net/`, `web.table.url=https://qa.upgenix.net/web_table`, `EmplTitle=Employees - Upgenix`, and the redacted credential pair under the comment "Test credentials (should be moved to environment variables)".

### 9.4.3 External Sources

No external source was consulted for this section. Every table in §9.1 to §9.3 is measured from the repository at commit `c16cae2`; where earlier sections of this specification cite vendor documentation for library behaviour, those citations are recorded in their own References sub-sections (for example §6.4.7.2 for ChromeDriver, WebDriverManager and Maven behaviour).


### 9.4.4 Restatements and Citation Correction

Two items from §9.1.4 and §9.4.2 are restated here in corrected form. Both restatements carry the same data as the originals and are authoritative where the two differ.

| As first written | Corrected form | Evidence |
|---|---|---|
| §9.4.2 cites the pipeline clone of `BalamiiRR/Upgenix-QA.git` | The pipeline at `Jenkins:3` clones **`BalamiRR/Upgenix-QA.git`**; the README at `README.md:59` cites the sibling repository `BalamiRR/Testinium-QA.git` | `Jenkins:3`; `README.md:59` |

The glue census in §9.1.4 was first presented in a six-column table. The four-column restatement below is the version to read, with the three per-class metrics consolidated into one column.

| Glue class | Lines | Bindings | Assert calls · fixed sleeps · console prints |
|---|---|---|---|
| `Calendar` | 204 | 13 | 7 · 2 (6 s) · 0 |
| `Crm` | 154 | 12 | 4 · 1 (2 s) · 8 |
| `EmployeeStage` | 113 | 12 | 6 · 8 (28 s) · 0 |
| `Contacts` | 105 | 15 | 1 · 5 (15 s) · 0 |
| `Sales` | 99 | 7 | 1 · 0 · 6 |
| `Notes` | 89 | 11 | 3 · 1 (2 s) · 0 |
| `LoginSD` | 69 | 9 | 4 · 0 · 0 |
| `Inventory` | 64 | 9 | 0 · 0 · 0 |
| `LogOutSD` | 35 | 3 | 2 · 0 · 0 |
| `Hooks` | 20 | 0 | 0 · 0 · 0 |
| `Session` | 19 | 1 | 0 · 0 · 0 |
| **Total** | **968** | **92** | **28 · 17 (53 s) · 14** |


### 9.4.5 Correction to the Locator Coupling Counts

Two locator-coupling counts were overstated on first writing. The counts below are exact, and they are the figures to cite.

| Statement as first written | Corrected value | Evidence |
|---|---|---|
| §9.1.3: "20 locators depend on server-generated `o_field_input_*` ids and 4 on record ids" | **12 locators use a server-generated `o_field_input_*` id; 8 anchor on a kanban `data-id` value — `'1'`, `'2'`, `'1193'` and `'1194'` — two of which are duplicate pairs on the same column** | `grep` over the 131 `@FindBy` declarations in `src/main/java/com/testinium/pages/` |
| §9.2.3: "Twenty locators depend on such ids, and four more on record ids" | **The same 12 and 8, with `'1193'`/`'1194'` being the two Notes stage records** | as above |

Three further brittleness classes complete the picture, and none was counted before:

| Selector class | Count | Example |
|---|---|---|
| Absolute `/html/body/...` paths | 3 | `EmployeeP.java:50,53-54`; `CrmP.java:94` |
| Index-based `(//...)[n]` selectors | 7 | `ContactsP.java:38,41,47`; `CalendarP.java:40`; `NotesP.java:38,41`; `SalesP.java:47` |
| Locators duplicated within one page object | 3 pairs | `CalendarP.java:49`/`58` (create and edit share one class selector); `CrmP.java:43`/`64`; `CalendarP.java:52`/`73` |


### 9.4.6 Correction to Two Line References and the Binding Count

Two line references were stated imprecisely on first writing; this restatement closes the appendix's correction set. All other figures in §9.1 to §9.4 were re-verified against `c16cae2` and stand as written.

| Statement as first written | Corrected form | Evidence |
|---|---|---|
| §9.1.4 and §9.4.2 place the commented-out annotation at `Contacts.java:79-83` | The commented block is at **`Contacts.java:90-93`**; the surrounding code at 79-88 is the live `User selects the profile` binding and the `User sees the updated contact details at dashboard` binding | `Contacts.java:78-95` |
| §9.4.5 lists `SalesP.java:47` among the seven index-based selectors | `SalesP.java:47` is the country-picker locator `//li[@id='ui-id-30']/a`; the seventh index-based selector is **`ContactsP.java:60`**, `(//div[@class='btn-group o_dropdown open']/button)`. The set of seven is `CalendarP:40`, `ContactsP:38,41,47,60`, `NotesP:38,41` | `grep` over the 131 `@FindBy` declarations |

One consequence follows for how the binding count should be read, and it is stated here so no later reader has to reconcile the figures independently:

| Count | Value | Reading |
|---|---|---|
| Cucumber annotations found textually in the glue package | 92 | Includes the commented-out annotation at `Contacts.java:90-93`, which is not compiled and therefore never registered |
| Active bindings compiled into the test run | 91 | 90 distinct step texts, all bound, plus one active binding no feature invokes — `EmployeeStage.user_is_on_upgenix_login_page` |
| Unbound step texts | 0 | Every one of the 90 normalised feature step texts resolves to a binding |


