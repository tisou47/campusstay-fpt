---
report: 5
title: Test Documentation
campus: Ho Chi Minh City
date: December 2026
---

<!-- Nguồn viết: hai workbook sinh từ docs/ho-so/du-lieu (r5-*.csv, r5-*.json); lần chạy 15/12/2026 trên main a49b8ce (backend ./mvnw -B verify, web npm test, app flutter test); lần chạy lại RUN-16 đến RUN-18 đêm 15/12 rạng 16/12/2026 ở code sản phẩm của main 8a9b986; test thủ công và kịch bản demo do agent AI chạy qua trình duyệt trên stack cục bộ dựng từ a49b8ce; docs/k6/BAO-CAO-DANG-KY.md, BAO-CAO-NHAN-PHONG.md, BAO-CAO-NHAP-SINH-VIEN.md; docs/bao-mat/KET-QUA-KIEM-THU.md; docs/nghiep-vu/xep-loai-ton-dong.md; Report 1 mục 6, Report 2 mục 1, Report 3 mục 3, 4.3, 4.4, 7, 9. Số trong bảng ngưỡng đọc từ sheet Test Statistics sau khi Excel tính lại công thức. -->

## Record of Changes

| Date | A*M, D | In charge | Change Description |
|---|---|---|---|
| 15/12/2026 | A | Lê Thành Minh Trung | First version, with the test runs of 15/12/2026 on main at a49b8ce |
| 15/12/2026 | A | Lê Thành Minh Trung | Round 2: manual system tests of F-13 and F-16, own tests for TR-20 and TR-35, reason for F-05 and F-06 |
| 15/12/2026 | M | Lê Thành Minh Trung | Slice 32: four test cases of the AI explanation (TC-221 to TC-224), runs RUN-10 and RUN-11 |
| 15/12/2026 | M | Lê Thành Minh Trung | Slice 33: import time and check-in day load measured on the production server (TC-225, TC-226), runs RUN-12 to RUN-15; H12 closed |
| 16/12/2026 | M | Lê Thành Minh Trung | Slice 20e: the three suites run again on the product code of main 8a9b986 (RUN-16 to RUN-18); last successful CI run named in section 1.1; OBJ-05 set to partly met until the demonstration is timed; number of business rules corrected in section 7 |
| 16/12/2026 | M | Lê Thành Minh Trung | CI run of the final product code added (RUN-19) |
| 20/12/2026 | M | Lê Thành Minh Trung | Review for version 3: CI run of main at be8375c (RUN-20); AI-01 measured on the production server with the real Claude service (RUN-21, section 5), model claude-opus-5-5 meets the threshold; the "not tested" row of AI-01 replaced; new test case TC-227 for AI-01; the eleven business rules that had no test case now have one (TC-228 to TC-237, TC-130, TC-131; 237 test cases); Record of Changes made wider in the date column |
| 23/12/2026 | M | Lê Thành Minh Trung | The separate accountant role is removed; the dorm manager takes over all its functions: TC-083, TC-098, TC-106, TC-178, TC-219, TC-220 and TC-234 and the tests behind them now use the manager or another role |

Two workbooks are delivered with this report and kept in the repository: SEP490_Report5_Test_Cases.xlsx, the register of every committed test case with its results, and SEP490_Report5_Unit_Test.xlsx, the component test design of the functions that implement business rules. Both are generated from the data files of the report tool. Every test case ID in this report is the same as in the Test Cases workbook, and the source code of each automated test carries its ID in a comment line // R5: TC-xxx above the test, except TC-228 to TC-237, which name the existing tests by class and method in the Procedure column.
| 23/12/2026 | M | Lê Thành Minh Trung | Modules added after tag v3.0.0: 33 test cases (TC-238 to TC-270), runs RUN-22 and RUN-23, 63 new business rules and 30 Should requirements in section 7; the 98 committed items are unchanged |
| 24/12/2026 | M | Lê Thành Minh Trung | TC-141, TC-142 and TC-144 follow the four-student demonstration script; TC-245 covers the check of the old room; CI run of the version on the production server added (RUN-24) |

## 1. Test Environment & Test Data

### 1.1 Environment and tools

| Part | Tools and versions | Command that runs all its tests |
|---|---|---|
| Backend | Java 21, Spring Boot 4.2, JUnit 5, AssertJ, Spring MockMvc; Testcontainers starts PostgreSQL 16 (`postgres:16-alpine`) in Docker for each integration test class | `cd backend; ./mvnw -B verify` (unit tests by Surefire, integration tests by Failsafe) |
| Web application | Node.js 26, Vitest 5.1.2, Testing Library | `cd frontend; npm test` |
| Android application | Flutter 3.50.2, `flutter_test` with a fake API client | `cd mobile; flutter test` |
| Manual system tests and demonstration scenarios | The full stack on one computer: PostgreSQL 16 and Mailpit in Docker, the backend with the `demo` profile, the web application on `localhost:5173`; Chromium-based browser pane driven by an AI agent | Steps in the Test Cases workbook (column Procedure) and in `docs/demo/kich-ban-demo.md` |
| Load test (NFR-01, NFR-02) | k6 2.4.0 from a home connection, through Cloudflare, to the production server (2 vCPU, 4 GB RAM) | k6 script `loadtest/registration.js`, run and results in `docs/k6/BAO-CAO-DANG-KY.md` |
| Import time (NFR-07) and check-in day load (NFR-08) | curl and k6 2.4.0 from one computer on a mobile phone connection, through Cloudflare, to the production server; times read from the nginx log of the server | `loadtest/run-import.sh`, results in `docs/k6/BAO-CAO-NHAP-SINH-VIEN.md`; `loadtest/run-checkin.sh`, results in `docs/k6/BAO-CAO-NHAN-PHONG.md` |
| Security test (NFR-03) | Bash and curl script against a development backend and the production server | `scripts/security/run.sh`, results in `docs/bao-mat/KET-QUA-KIEM-THU.md` |

Table: Test environment and tools

The automated runs RUN-01 to RUN-18 were made on a Windows 11 development machine with Docker Desktop. The CI workflow of the repository runs the same three commands. On 15/12/2026 GitHub Actions did not start any job because of a failed account payment (Report 2, risk R-04), so these runs have no CI link. CI started again on 16/12/2026 and all three jobs passed on the product code of that day: run 49601536480 on `main` at `97ec5fe` (RUN-19), and once more in run 49606618597 at `ca85916`. After the AI-01 changes (a new default model and a label next to each survey answer), which are the final product code, all three jobs passed again: run 50399788926 on `main` at `be8375c` (RUN-20).

### 1.2 Test levels and types applied

| Level | What it tests | Where | Count |
|---|---|---|---|
| Component | One pure function: money rules, utility and damage splits, dates, codes, allocation score | Backend unit tests; the Unit Test workbook | 23 |
| Integration | One API endpoint with the database: data rules, wrong input, permissions, state transitions, the end-to-end API script of the demonstration | Backend integration tests on PostgreSQL in Testcontainers; web and app widget tests with a fake API | 200 |
| System | A use case through the user interface, an end-to-end workflow, a non-functional requirement | Manual tests in the browser (34), the load and security tests (5), the AI-01 check by hand on the production server (1), automated end-to-end and NFR tests (7) | 47 |
| Acceptance | Demonstration scenarios of each workflow, main and exception; not counted as test cases | Manual, on the local stack with demonstration data | 8 scenarios |

Table: Test levels applied

The types of testing are functional testing of each mandatory feature, state transition testing of every transition and forbidden transition in Report 3 section 4.4, end-to-end workflow testing, load testing and security testing. Each test case names one design technique: use case testing (50), equivalence partitioning (56), boundary value analysis (45), decision table (17), state transition testing (68), error guessing (29), and load or security test for the measured non-functional requirements (5).

### 1.3 Test data

- **Automated tests** build their own data: each backend integration test class gets an empty PostgreSQL database from Testcontainers, runs the Flyway migrations and creates what the test needs through the API. Nothing is shared between classes, and no external service is called: the mail sender and the push client are replaced by Mockito mocks, and the Claude API by a small local web server (`FakeClaude`).
- **Manual tests and demonstration scenarios** use the demonstration data of `backend/src/main/resources/db/demo/` (buildings DOM_A and DOM_B, 41 students waiting for allocation, terms Fall2026 and Spring2027), loaded by the backend's `demo` profile into a new database. The demonstration clock starts at 03/11/2026 08:00 and is moved forward with the Demo clock control of the web application, as in the demonstration script.
- **Reset**: for the manual round of 15/12/2026 a new PostgreSQL container on a free port was created and dropped afterwards. `scripts/demo-reset.ps1` does the same on the team's usual development port; the production server uses `deploy/demo-reset.sh`.
- **No real personal data**: students, staff accounts, emails and bank accounts in the demonstration data and in the tests are invented. Mail is caught by Mailpit and never leaves the computer.

### 1.4 Not tested

| Area | Reason |
|---|---|
| Browsers other than the one used by the agent; Android versions other than those in Report 6 | No compatibility requirement in Report 3 section 7 |
| Real bank transfers through SePay | The webhook is tested with signed test requests (`WebhookIT`, `PaymentIT`); the demonstration build simulates the transfer (BR-TT-10) |
| Registration peak of 1,000 students (NFR-01, NFR-02) on the current version | Measured on 11/12/2026 on an earlier version. Four new runs on 15/12/2026 stopped at 600 students or fewer because of connection errors outside the application (RUN-15) |
| Check-in at the front desk under load | Only a few staff work there at the same time; NFR-08 covers check-in in the app |
| The real Claude service in the automated runs | The automated tests use a local stand-in, so that they need no paid key and no network. The quality and speed of the AI explanation (AI-01, Report 3 section 4.6) were measured by hand on the production server on 19/12/2026 (section 5) and are not repeated in CI |
| The AI comment on the forecast (AI-02) with the real Claude service | Added after `v3.0.0`; tested with the local stand-in only |
| A bank statement from a real bank | No real file was available; reconciliation is tested with files made by the tests and with the template of the system |
| The modules added after `v3.0.0` on the production server, under load and in the demonstration scenarios | They are not deployed; the defence uses `v3.0.0` |
| User acceptance with real students and dormitory staff | The project has no customer site; see section 6 |

Table: Areas not tested

## 2. Test Cases & Test Procedures

### 2.1 Committed items

The Commitment sheet lists 98 committed items, built from Report 3 with the formula of the course: 20 mandatory features (every use case that carries a Must functional requirement) × 7 test cases, 4 main workflows (WF-01 to WF-04), 66 state transitions (every row of the transition tables in Report 3 section 4.4, forbidden transitions included) and 8 non-functional requirements (those of Report 3 section 7 that have a result). This gives 140 + 4 + 66 + 8 = 218 committed test cases; the register holds 270. The defence version `v3.0.0` has 237 of them, more than the committed number because two features got four system tests in a second round (below) and room allocation got four tests of the AI explanation in slice 32 and one of its quality (TC-227), and ten tests of business rules that belong to no mandatory feature were registered under the nearest feature (TC-228 to TC-237, section 7). The other 33 (TC-238 to TC-270) belong to the modules added after `v3.0.0`; their requirements are Should, so they are not committed items.

| Kind | Items | Test cases required | Test cases written | Passed |
|---|---|---|---|---|
| Mandatory feature (F-01 to F-20) | 20 | 140 | 159 | 159 |
| Main workflow (WF-01 to WF-04) | 4 | 4 | 4 | 4 |
| State transition (TR-01 to TR-66) | 66 | 66 | 66 | 66 |
| Non-functional requirement (NFR-01 to NFR-08) | 8 | 8 | 8 | 7 |
| Modules after `v3.0.0`, not committed | — | 0 | 33 | 33 |
| Total | 98 | 218 | 270 | 269 |

Table: Committed items and their test cases

Every item has its required tests (Commitment sheet, column Covered: 98 of 98). Each mandatory feature has seven test cases: one for the main path and one for an alternative flow at system level, three for data and rules, and two for wrong input and permissions. Two features still have their main path and alternative flow only at integration and widget level: F-05 (check in and out with an own record) and F-06 (review and dispute the statement) run in the Android app, and no phone was available for this round, so they have no system test through the user interface. The Commitment sheet gives this reason in the item text. This is why the System level count is 47 and not the 52 of the course minimum (section 3). F-13 (decide a dispute) and F-16 (record a refund) had the same gap in the first round; in round 2 (RUN-09) their main path and alternative flow were run in the browser as TC-217 to TC-220, on data prepared through the API: a checkout with a damage charge disputed by the student, and two refunds of students who left for a school reason. Their earlier API tests (TC-085, TC-086, TC-106, TC-107) stay in the register as rule tests.

Two state transitions had no test before this report and got one in `TermIT`: TR-04, a term moved forward by hand one step at a time (`manualForward_openActiveClosed_oneStepAtATime`), and TR-05, deleting a draft term without applications (`deleteDraftWithoutApplications_removesIt`). Two transition tests covered their transition only in part in the first round, and got their own test in round 2 (RUN-08): TR-20, assigning an unpaid application (`AllocationIT.manualAssign_unpaidApplication_isRejected_noBooking`), and TR-35, transferring an overstaying booking (`TransferIT.overstayBooking_cannotBeTransferred`). When the TC IDs were assigned, each automated test case was checked to point to a test method that exists, and its name and assertions were matched to the rule in the Covers column.

### 2.2 Key test cases

The register has one row for each of the 270 test cases. The tables below show the test cases of one mandatory feature, room allocation (F-09, UC-14), with the four of the AI explanation added in slice 32 and the quality check of the AI explanation, and the seven of the checkout with an overstay (F-12, UC-18), as examples of how the seven are chosen.

| TC ID | Description | Type | Level | Technique | Auto | Result |
|---|---|---|---|---|---|---|
| TC-057 | Manager previews with group splitting on and commits the allocation | Main path | System | Use case testing | Manual | Passed |
| TC-058 | Preview without splitting lists a too-large group as exceptions | Alternative flow | System | Use case testing | Manual | Passed |
| TC-059 | Compatibility score: identical 100, opposite 0, missing 50 | Data or rule | Component | Boundary value analysis | Auto | Passed |
| TC-060 | Best fit: a group of 3 goes to the room with 3 left | Data or rule | Component | Equivalence partitioning | Auto | Passed |
| TC-061 | Never over capacity, never twice, only given beds (1,000 runs) | Data or rule | Component | Error guessing | Auto | Passed |
| TC-062 | Preview and commit while the renewal window is open are rejected | Exception or permission | Integration | Decision table | Auto | Passed |
| TC-063 | Staff cannot preview; a student sees only the own room | Exception or permission | Integration | Equivalence partitioning | Auto | Passed |
| TC-221 | AI explanation: nothing that identifies a student is sent | Data or rule | Integration | Error guessing | Auto | Passed |
| TC-222 | AI explanation: the same room previewed again uses the saved answer | Data or rule | Integration | Equivalence partitioning | Auto | Passed |
| TC-223 | AI explanation fails: nothing is saved and the allocation still commits | Exception or permission | Integration | Error guessing | Auto | Passed |
| TC-224 | Only the dorm manager can ask for an AI explanation | Exception or permission | Integration | Equivalence partitioning | Auto | Passed |
| TC-227 | AI explanation quality: 10 rooms read against the survey answers, real Claude service | Data or rule | System | Error guessing | Manual | Passed |

Table: Test cases of F-09 Run room allocation

| TC ID | Description | Type | Level | Technique | Auto | Result |
|---|---|---|---|---|---|---|
| TC-078 | Front desk checks out an overstaying student with a lost item | Main path | System | Use case testing | Manual | Passed |
| TC-079 | Overstay checkout cannot be sent without a photo and a reason | Alternative flow | System | Decision table | Manual | Passed |
| TC-080 | Overstay day rate rounded, then times the rate | Data or rule | Component | Boundary value analysis | Auto | Passed |
| TC-081 | Pro-rata rounds down to the thousand | Data or rule | Component | Boundary value analysis | Auto | Passed |
| TC-082 | Leaving for school reasons refunds all unused days by default | Data or rule | Integration | Decision table | Auto | Passed |
| TC-083 | Missing items 422; student 403 | Exception or permission | Integration | Equivalence partitioning | Auto | Passed |
| TC-084 | Clerk cannot choose the school leave reason | Exception or permission | Integration | Equivalence partitioning | Auto | Passed |

Table: Test cases of F-12 Check a student out and settle

The procedure of TC-078, as run on 15/12/2026 with the demonstration data: move the demonstration clock 15 days forward; on the front desk screen find MC170004 and open Check-out; mark every item good except the ceiling light, marked lost, with a photo; enter a reason of at least 20 characters; compute the settlement and send the statement. Expected and observed: a damage charge of 75,000 VND and 18 overstay days of 567,000 VND, with the message that the statement was sent; after moving the clock 3 more days, the scheduled job settles the checkout automatically.

### 2.3 Component test design

The Unit Test workbook has one sheet for each of 10 functions that implement a business rule or an algorithm of a mandatory feature: the refund pro-rata (UT-01), the overstay charge (UT-02), the transfer price difference (UT-03), overdue days (UT-04), the utility split (UT-05), the damage split (UT-06), student code parsing (UT-07), the SePay webhook key (UT-08), the allocation score (UT-09) and the reading months of a term (UT-10). Each sheet gives the conditions, the expected results and 3 to 5 cases, 45 in all: 16 normal, 16 boundary and 13 abnormal. All 45 passed in run RUN-01. The cases are read from the assertions of the existing unit tests; the sheets keep one result column per run, so a later run is added beside this one rather than written over it.

## 3. Test Report

### 3.1 Test runs

| Run | Date | Version | Scope | Total | Passed | Failed | Skipped |
|---|---|---|---|---|---|---|---|
| RUN-01 | 15/12/2026 | `main` `a49b8ce` | Backend unit and integration tests | 861 | 861 | 0 | 0 |
| RUN-02 | 15/12/2026 | `main` `a49b8ce` | Web tests | 172 | 172 | 0 | 0 |
| RUN-03 | 15/12/2026 | `main` `a49b8ce` | Android app tests | 305 | 305 | 0 | 0 |
| RUN-04 | 15/12/2026 | `a49b8ce` with the two new tests of this report | Backend `TermIT` | 14 | 14 | 0 | 0 |
| RUN-05 | 15/12/2026 | `main` `a49b8ce` | Manual system tests and demonstration scenarios | 38 | 38 | 0 | 0 |
| RUN-06 | 11/12/2026 | `main` after slice 11 | Load test, NFR-01 and NFR-02 | 2 | 1 | 1 | 0 |
| RUN-07 | 13/12/2026 | Development branch of slice 22; production at `1ca7a2c` | Security test, NFR-03 | 73 | 51 | 0 | 22 |
| RUN-08 | 15/12/2026 | `a49b8ce` product code with the two new tests of round 2 | Backend `AllocationIT`, `TransferIT` | 29 | 29 | 0 | 0 |
| RUN-09 | 15/12/2026 | `a49b8ce` product code | Manual system tests of F-13 and F-16, round 2 | 4 | 4 | 0 | 0 |
| RUN-10 | 15/12/2026 | Slice 32 at `3b1da8c` | Backend unit and integration tests | 915 | 915 | 0 | 0 |
| RUN-11 | 15/12/2026 | Slice 32 at `3b1da8c` | Web tests | 180 | 180 | 0 | 0 |
| RUN-12 | 15/12/2026 | Slice 33 at `c551b02` | Backend unit and integration tests | 917 | 917 | 0 | 0 |
| RUN-13 | 15/12/2026 | `main` `8d35b36` on the production server | Check-in day load, NFR-08 | 1 | 1 | 0 | 0 |
| RUN-14 | 15/12/2026 | `main` `8d35b36` on the production server | Import time, NFR-07 | 1 | 1 | 0 | 0 |
| RUN-15 | 15/12/2026 | `main` `8d35b36` on the production server | Load test repeated, NFR-01 and NFR-02, not completed | 2 | 0 | 0 | 2 |
| RUN-16 | 15/12/2026 | Product code of `main` `8a9b986` | Backend unit and integration tests | 917 | 917 | 0 | 0 |
| RUN-17 | 15/12/2026 | Product code of `main` `8a9b986` | Web tests | 180 | 180 | 0 | 0 |
| RUN-18 | 16/12/2026 | Product code of `main` `8a9b986` | Android app tests | 305 | 305 | 0 | 0 |
| RUN-19 | 16/12/2026 | `main` `97ec5fe`, same product code as RUN-16 to RUN-18 | CI: backend, web and Android app tests | 1,402 | 1,402 | 0 | 0 |
| RUN-20 | 19/12/2026 | `main` `be8375c`, with the AI-01 changes | CI: backend, web and Android app tests | 1,403 | 1,403 | 0 | 0 |
| RUN-21 | 19/12/2026 | Production server, real Claude service | AI-01 threshold check on 10 rooms, by hand | 1 | 1 | 0 | 0 |
| RUN-22 | 23/12/2026 | `dd77a68`, the thirteen modules after `v3.0.0` | CI: backend, web and Android app tests | 2,192 | 2,192 | 0 | 0 |
| RUN-23 | 23/12/2026 | RUN-22 with the warning of BR-TT-19 | Backend and web tests | 1,817 | 1,817 | 0 | 0 |
| RUN-24 | 24/12/2026 | `main` `79103ca`, the version on the production server | CI: backend, web and Android app tests | 2,211 | 2,211 | 0 | 0 |

Table: Test runs

The commands were `cd backend; ./mvnw -B verify` (07:32 to 07:38, BUILD SUCCESS, 89 unit and 772 integration tests), `cd frontend; npm test` (48 files) and `cd mobile; flutter test`. The totals are the tool's own counts of test methods; a test case of the register points to one of these methods, so the register is a subset of the automated tests. RUN-10 (115 unit and 800 integration tests) and RUN-11 (49 files) repeat the first two commands on slice 32, and RUN-12 (115 unit and 802 integration tests) repeats the first one on slice 33, after the student import was made faster. RUN-11 was run with `--testTimeout=30000`: with the default limit of 5 seconds one older test, page 2 of the room list, runs out of time when the whole web suite runs in parallel on this machine. The run of the security test on the production server first failed one case because the script expected the wrong answer; the case was split and passed (details in section 5).

RUN-15 is four attempts to repeat the registration load test on the current version. Each stopped at 100, 300 or 600 students because one or two requests failed on the network path before they reached the web server; the exact cause was not found. None reached the 1,000 students of the threshold, so both test cases count as skipped in that run and keep the result of RUN-06. After the second attempt the stop rule was changed once: a request that cannot open a connection is counted and the run goes on, up to 1% of failed requests. The thresholds of NFR-01 and NFR-02 were not changed.

RUN-16 to RUN-18 repeat the three commands, one after the other, on the product code of `main` `8a9b986` (115 unit and 802 integration tests; 49 web test files). All passed; the web suite passed this time with the default limit of 5 seconds. RUN-19 is the same three suites in GitHub Actions (917 backend, 180 web and 305 app tests), together with the lint, analysis and build steps. RUN-20 is the same workflow on `main` after the AI-01 changes: 918 backend tests (116 unit and 802 integration; one new unit test, `ExplanationPromptTest.answerCarriesItsLabel`), 180 web and 305 app tests. RUN-21 is not an automated run: the explanations were produced by the real service and read by hand (section 5). RUN-22 is the CI run of the last pull request of the thirteen modules (PR #95): 1,439 backend tests (198 unit and 1,241 integration), 377 web and 376 app tests. RUN-23 is a run on the development machine after one more change: 1,440 backend and 377 web tests. The first web run of that day failed one older test on a time limit while the backend suite ran on the same machine; it passed alone and in the full web run counted here. RUN-24 is the CI run of the version on the production server (198 unit and 1,257 integration tests, 380 web and 376 app tests).

### 3.2 Thresholds of Review 1.1

| Criterion | Threshold | Result | Met |
|---|---|---|---|
| Use cases completed, share of those in Report 3 | ≥ 75% | 100% (59 of 59; 31 of 31 in `v3.0.0`) | Yes |
| Use cases completed, number | ≥ 20 | 59 (31 in `v3.0.0`) | Yes |
| Open Critical defects | ≤ 1 | 0 | Yes |
| Open Major defects | ≤ 3 | 1 | Yes |
| Number of test cases | ≥ 218 committed | 237 for the committed items, 270 in the register | Yes |
| Test cases passed | ≥ 75% | 99.6% (269 of 270; the sheet rounds to 100%) | Yes |
| Mandatory features whose main-path test passes | ≥ 75% | 100% (20 of 20) | Yes |
| Test cases automated in CI | ≥ 50% | 85.2% (230 of 270; the sheet rounds to 85%) | Yes (RUN-20, RUN-22, RUN-24) |
| Main demonstration scenarios passed | ≥ 75% | 100% (4 of 4) | Yes |
| Exception demonstration scenarios passed | ≥ 50% | 100% (4 of 4) | Yes |
| Committed items covered | ≥ 75% | 100% (98 of 98) | Yes |
| Component and API tests, combined minimum | 60 + 106 = 166 | 23 + 200 = 223 | Yes |
| System tests, minimum | 2 per feature, 1 per NFR, 1 per workflow: 52 | 47 | No: F-05 and F-06 need an Android phone (section 2.1) |

Table: Thresholds of Review 1.1, from the Test Statistics sheet

All use cases of Report 3 are counted as completed because Report 3 describes the system as built: each of the 31 use cases of `v3.0.0` runs in the delivered version, and the 20 that carry a Must requirement pass their main-path test. The other 28 (UC-32 to UC-59) run on the main branch; they are checked by automated tests, not by manual system tests in the register. The 230 automated test cases are part of the commands that the CI workflow runs. They passed in CI (RUN-20, RUN-22), except TC-244, whose rule was added after RUN-22 and which passed in RUN-23.

### 3.3 Remaining failure and conclusion

One test case fails: TC-211, NFR-01, the response time of the create-application step at 1,000 virtual students (p95 1,658 ms against 1,000 ms; an earlier run of the same day gave about 2.3 s, so the value is best read as about two seconds). It is recorded as an open defect in section 4 and as not met in section 5; the same run shows no place sold beyond the quota and no server error (NFR-02).

Against the quality objectives of Report 2 section 1: QO-02 is met (`DemoScriptIT` passed in RUN-01); QO-03 is met (0 oversold, 0 server errors); QO-04 is met on the development backend (0 failed); QO-05 is met (section 4); QO-06 is met by the report tool. QO-01 is met for the final product code (RUN-20), but PR #51 to #59 were merged while CI was blocked, on the checks run on the development machine. AI-01 is met with `claude-opus-5-5` (section 5). The version is ready for the defence demonstration: every workflow passes end to end and the only failure is the response time of one step at 1,000 students at the same time.

## 4. Defect Summary

Severity is defined once for the project:

| Severity | Meaning |
|---|---|
| Critical | Show-stopper: a user cannot complete a use case, or money or data is lost |
| Major | A clear error of logic or a missed committed threshold, with a workaround |
| Minor | Wrong or unclear behaviour that does not change a result |
| Cosmetic | Layout or wording only |

Table: Defect severity

The defects come from the triage of version 2 (`docs/nghiep-vu/xep-loai-ton-dong.md`, 93 items), the handover records of versions 1 and 2, and the failed test case of this report. Of the 93 triaged items, 48 were real defects, 17 were user interface problems, 4 were errors of the documents, and the rest were behaviour that follows a rule, accepted limitations or items that disappeared when the code was rewritten.

| Group | Items | Fixed | Open |
|---|---|---|---|
| Real defects | 48 | 48, each with a test or a recorded check | 0 |
| User interface problems | 17 | 17 | 0 |
| Errors of the documents | 4 | 4 (Report 3 and the rule catalogue corrected) | 0 |
| Failed test case of this report | 1 | 0 | 1 |

Table: Defects found and fixed

| ID | Defect | Severity | Impact | Why it is accepted for now |
|---|---|---|---|---|
| NFR-01 | The create-application step answers in 1,658 ms at the 95th percentile with 1,000 virtual students, above 1,000 ms | Major | At the registration peak some students wait 2 seconds or more; no place is oversold and no request fails | The bottleneck is the CPU of the 2-vCPU server; at 600 students p95 is 329 ms. The repeat of 15/12/2026 did not reach 1,000 students. |

Table: Open defects

Accepted limitations (14 items, such as the in-memory mail queue or a single server without standby) are listed with their reasons in the triage file; none of them stops a use case.

## 5. Non-Functional Test Results

| ID | Threshold (Report 3 section 7) | Condition | Result | Met | TC |
|---|---|---|---|---|---|
| NFR-01 | p95 ≤ 1,000 ms, p99 ≤ 2,000 ms at 1,000 virtual students | k6 to the production server through Cloudflare, 11/12/2026 | p95 1,658 ms, p99 2,163 ms (an earlier run of the same day: p95 about 2.3 s); at 600 students p95 329 ms, p99 394 ms | No | TC-211 |
| NFR-02 | No place sold beyond the quota, no server error | Same run, database checked after each step | 500 places sold (250 male, 250 female), 0 oversold, 0 HTTP 5xx | Yes | TC-212 |
| NFR-03 | Every case of the security script gives the expected answer | Development backend 13/12/2026; production at `1ca7a2c` | Development: 34 passed, 0 failed, 7 skipped. Production: 16 passed, 1 failed by a wrong expectation of the script, passed after the case was split; 15 skipped (need secrets or Mailpit) | Yes | TC-213 |
| NFR-04 | OTP 5 minutes, 5 tries, 60 s between codes, 5 an hour; same answer for unknown codes | Integration tests, RUN-01 | Passed | Yes | TC-214 |
| NFR-05 | Web session 8 h, app session 30 days; lock or role change ends sessions at once | Integration tests, RUN-01 | Passed | Yes | TC-215 |
| NFR-06 | Every tampering found; 50,000 entries checked in < 5 s | Integration test on a generated chain of 50,000 rows, RUN-01 | Passed | Yes | TC-216 |
| NFR-07 | Each import of 5,000 students ≤ 30 s on the server | Five uploads to the production server, 15/12/2026, RUN-14 | Slowest 5.24 s (real import, .xlsx); the others 0.19 to 3.39 s; importing the same file again changed nothing | Yes | TC-225 |
| NFR-08 | 300 students in 3 minutes: check-in, door code and record p95 ≤ 1,000 ms on the server; no server error; all finish | k6 to the production server, 15/12/2026, RUN-13 | p95 28 ms, 23 ms and 37 ms; 300 of 300 finished; 0 HTTP 5xx | Yes | TC-226 |

Table: Non-functional test results

The conditions are those of Report 3 section 7. For NFR-08 the students also wait for the network: on the shared mobile phone connection of the test computer, check-in took 633 ms and one photo 16.9 s at the 95th percentile. The registration load test and the security test ran on earlier commits of `main` than the functional runs (RUN-06, RUN-07); later changes to registration and security are listed in the triage file and are covered by the functional runs of 15/12/2026.

The quality threshold of the AI explanation (AI-01, Report 3 section 4.6) is not an NFR of the register. It is measured by hand because it needs the real Claude service: on 19/12/2026, on the production server, with 10 rooms of the demonstration data (DOM_A 101, 102, 105, 106, 303 and DOM_B 101, 102, 103, 105, 303), each explanation was read against the survey answers of the students in the room (TC-227, RUN-21). The threshold is 10 of 10 explanations that say nothing contrary to the answers, and at least 9 of 10 within 20 seconds.

| Model | Consistent with the survey answers | Slowest answer | Cost per room | Met |
|------------------------|--------------------|-----------|-----------------|--------|
| `claude-opus-5-5` | 10 of 10 | 8.5 s | about 0.02 USD | Yes |
| `claude-sonnet-5-5` | 8 of 10 | 5.4 s | not recorded | No |
| `claude-haiku-5-5`, before PR #62 | 8 of 10 | 10.8 s | not recorded | No |
| `claude-haiku-5-5`, after PR #62 | 4 of 10 | 9.7 s | not recorded | No |

Table: AI-01 results by model

PR #62 changed the text sent to the AI so that each survey answer carries its meaning next to the number. Only `claude-opus-5-5` meets the threshold, so it is the default model of the product since PR #63. A wrong but well-formed answer cannot be detected by the system, so the pair scores stay on the screen above the explanation (Report 3 section 4.6).

## 6. Validation Results

The project has no customer site, so there was no acceptance test with real students or dormitory staff. Validation uses the demonstration scenarios of `docs/demo/kich-ban-demo.md`: one main and one exception scenario for each main workflow, run on 15/12/2026 by an AI agent through the browser on the local stack built from `a49b8ce` with fresh demonstration data. No outside participant took part, and no user feedback is quoted. This is the main limitation of this section: the scenarios show that the workflows run as designed, not that real users find them usable.

| ID | Workflow | Type | Expected and observed | Result | Objective |
|---|---|---|---|---|---|
| DS-01a | WF-01 | Main | A student renews the same bed and pays in two parts; another holds a place and pays; both applications reach "paid" | Passed | OBJ-03, OBJ-05 |
| DS-01b | WF-01 | Exception | A student with credit score 45 sees the red notice and cannot renew | Passed | OBJ-05 |
| DS-02a | WF-02 | Main | Allocation with group splitting: 41 placed, 0 exceptions, 41 bookings created and mailed | Passed | OBJ-05 |
| DS-02b | WF-02 | Exception | Without splitting: 34 placed, 7 exceptions for a group of 7 | Passed | OBJ-05 |
| DS-03a | WF-03 | Main | Check-in, transfer (+500,000 VND), 44 no-shows, overstay checkout (75,000 + 567,000 VND), automatic settlement after 3 days | Passed | OBJ-04, OBJ-05 |
| DS-03b | WF-03 | Exception | Check-in with 17 items unmarked is refused; overstay checkout without photo and reason cannot be sent | Passed | OBJ-04 |
| DS-04a | WF-04 | Main | Readings of 8 rooms, utility bill 12,382,000 VND over 30 invoices, dashboard with the overdue debts | Passed | OBJ-05 |
| DS-04b | WF-04 | Exception | A reading lower than last month is refused; the bill preview is refused while December readings are missing | Passed | OBJ-05 |

Table: Demonstration scenarios

![Allocation preview, DS-02 | The allocation preview of scenario DS-02 shows how many students will be placed, the exceptions and the score of each room before any bed is given.](../thiet-ke/chup/lat-20d/xep-phong-1366.png){width=15cm}

![Utility closing, DS-04 | Utility closing, used in scenario DS-04, opens the reading months and the billing run of a term in one place.](../thiet-ke/chup/lat-28/chot-dien-nuoc-1366.png){width=15cm}

| Objective (Report 1) | Evidence | Status |
|---|---|---|
| OBJ-01 No place sold beyond the quota at the peak | NFR-02: 0 oversold, 0 server errors at 1,000 virtual students | Met |
| OBJ-02 Registration step fast enough at the peak | NFR-01: p95 1,658 ms against 1,000 ms | Not met |
| OBJ-03 Payments confirmed without staff action | `WebhookIT`, `PaymentIT` in RUN-01; DS-01a | Met |
| OBJ-04 End-of-stay charges traceable, tampering found | NFR-06; F-18 manual test: an edited audit row is reported at its line, and passes again after restore; DS-03a, DS-03b | Met |
| OBJ-05 Four workflows run end to end on their dates | `DemoScriptIT` in RUN-01; 8 of 8 scenarios passed. The limit of 20 minutes has not been timed with a presenter | Partly |

Table: Project objectives against the validation results

## 7. Coverage & Traceability Matrix

Coverage is counted by conditions, not by tests: every Must functional requirement, every business rule, every state transition and every measured non-functional requirement is a condition, and it is covered when at least one test case of the register checks it and has a result.

| Condition | Total | Covered by the register | Covered by other tests | Not covered |
|---|---|---|---|---|
| Must functional requirements (Report 3 section 4.3) | 28 | 28 | 0 | 0 |
| Business rules in force (Report 3 section 3 lists 149, three of them withdrawn) | 146 | 114 | 32 | 0 |
| State transitions of the defence version (Report 3 section 4.4, TR-01 to TR-66) | 66 | 66 | 0 | 0 |
| State transitions added after `v3.0.0` (TR-67 to TR-101) | 35 | 9 | 26 | 0 |
| Non-functional requirements with a threshold | 8 | 8 (7 met) | 0 | 0 |
| Conditions of the component test design | 10 functions | 45 cases | 0 | 0 |

Table: Coverage by condition

Eleven business rules belong to Should or Could requirements or to the support of the demonstration, which are not committed items (BR-KY-06, BR-DK-07, BR-DK-08, BR-TT-10, BR-NP-06, BR-HOAN-10, BR-UT-01 to BR-UT-04 and BR-TK-07). Their automated tests already existed and passed; in this version they are registered as test cases TC-228 to TC-237 (BR-NP-06 by TC-130 and TC-131), so that every business rule in force has a test case with a result. BR-UT-04 is listed in Report 3 as moved to the user interface (a screen requirement); it keeps its row here because TC-236 tests that the student sees the own score. The traceability of every state transition is the Commitment sheet itself: each TR item has its test case and result in the Test Cases sheet. The rest of the path, from a business rule to its use cases and screens and from a functional requirement to its classes and tables, is in Report 3 section 9 and Report 4 section 4.

The error branches of the four sequence diagrams (Report 4 section 3.2) are tested in the same way. Most are cases of the register. Two are covered only by automated tests outside it: a transfer without a known invoice code (`WebhookIT.unmatchedContents_are200_andTheManagerMatchesByHand`) and a checkout statement that changed after the student read it (`CheckoutReviewIT.accept_withOldReviewedAt_409`). One branch has no test: the last guard of the allocation commit, when the unique index on bookings refuses a bed that the locks and the changed-data check did not catch.

| FR | UC | Feature | Test cases | Result |
|---|---|---|---|---|
| FR-01 | UC-01 | F-01 | TC-001, TC-002, TC-003 and 4 more | Passed |
| FR-02 | UC-27 | F-17 | TC-113, TC-114, TC-115 and 4 more | Passed |
| FR-03 | UC-01, UC-27 | F-01, F-17 | TC-001, TC-002, TC-003 and 12 more | Passed |
| FR-05 | UC-03, UC-04 | F-02, F-03 | TC-008, TC-009, TC-010 and 11 more | Passed |
| FR-06 | UC-03 | F-02 | TC-008, TC-009, TC-010 and 4 more | Passed |
| FR-07 | UC-04 | F-03 | TC-015, TC-016, TC-017 and 4 more | Passed |
| FR-09 | UC-04 | F-03 | TC-015, TC-016, TC-017 and 4 more | Passed |
| FR-10 | UC-06 | F-04 | TC-022, TC-023, TC-024 and 4 more | Passed |
| FR-11 | UC-06 | F-04 | TC-022, TC-023, TC-024 and 4 more | Passed |
| FR-12 | UC-06 | F-04 | TC-022, TC-023, TC-024 and 4 more | Passed |
| FR-14 | UC-14 | F-09 | TC-057, TC-058, TC-059 and 4 more | Passed |
| FR-15 | UC-14 | F-09 | TC-057, TC-058, TC-059 and 4 more | Passed |
| FR-18 | UC-16 | F-10 | TC-064, TC-065, TC-066 and 4 more | Passed |
| FR-20 | UC-08, UC-30 | F-05, F-19 | TC-029, TC-030, TC-031 and 11 more | Passed |
| FR-21 | UC-17 | F-11 | TC-071, TC-072, TC-073 and 4 more | Passed |
| FR-22 | UC-18 | F-12 | TC-078, TC-079, TC-080 and 4 more | Passed |
| FR-23 | UC-09 | F-06 | TC-036, TC-037, TC-038 and 4 more | Passed |
| FR-24 | UC-18 | F-12 | TC-078, TC-079, TC-080 and 4 more | Passed |
| FR-25 | UC-20 | F-13 | TC-085, TC-086, TC-087 and 6 more | Passed |
| FR-29 | UC-25 | F-16 | TC-106, TC-107, TC-108 and 6 more | Passed |
| FR-31 | UC-22 | F-14 | TC-092, TC-093, TC-094 and 4 more | Passed |
| FR-32 | UC-23 | F-15 | TC-099, TC-100, TC-101 and 4 more | Passed |
| FR-37 | UC-12 | F-07 | TC-043, TC-044, TC-045 and 4 more | Passed |
| FR-38 | UC-12, UC-31 | F-07, F-20 | TC-043, TC-044, TC-045 and 11 more | Passed |
| FR-39 | UC-13 | F-08 | TC-050, TC-051, TC-052 and 4 more | Passed |
| FR-40 | UC-27 | F-17 | TC-113, TC-114, TC-115 and 4 more | Passed |
| FR-42 | UC-29 | F-18 | TC-120, TC-121, TC-122 and 4 more | Passed |
| FR-44 | UC-31 | F-20 | TC-134, TC-135, TC-136 and 4 more | Passed |

Table: Must functional requirements and their test cases

| BR | FR | Test cases | Result |
|---|---|---|---|
| BR-KY-01 | FR-37 | TC-043, TC-045, TC-046 and 2 more | Passed |
| BR-KY-02 | FR-37 | TC-043, TC-045, TC-046 and 2 more | Passed |
| BR-KY-03 | FR-37 | TC-043, TC-045, TC-046 and 2 more | Passed |
| BR-KY-04 | FR-05, FR-37 | TC-044, TC-145, TC-151 and 10 more | Passed |
| BR-KY-05 | FR-38 | TC-137, TC-146, TC-147 and 4 more | Passed |
| BR-KY-06 | FR-47 | TC-228 | Passed |
| BR-DK-01 | FR-05 | TC-018, TC-019, TC-153 and 5 more | Passed |
| BR-DK-02 | FR-05 | TC-153, TC-165, TC-008 and 4 more | Passed |
| BR-DK-03 | FR-06 | TC-155, TC-166, TC-008, TC-012 | Passed |
| BR-DK-04 | FR-07, FR-48 | TC-017, TC-153, TC-015, TC-021 | Passed |
| BR-DK-05 | FR-09, FR-44 | TC-138, TC-154, TC-156 and 6 more | Passed |
| BR-DK-06 | FR-13 | TC-157, TC-161, TC-162, TC-185 | Passed |
| BR-DK-07 | FR-08 | TC-229 | Passed |
| BR-DK-08 | FR-04 | TC-230 | Passed |
| BR-TT-01 | FR-09 | TC-016 | Passed |
| BR-TT-02 | withdrawn | — | — |
| BR-TT-03 | FR-09 | TC-016 | Passed |
| BR-TT-04 | FR-10 | TC-022 | Passed |
| BR-TT-05 | FR-11, FR-30 | TC-022, TC-024, TC-025 and 3 more | Passed |
| BR-TT-06 | FR-11 | TC-183, TC-184, TC-189 and 6 more | Passed |
| BR-TT-07 | FR-12 | TC-158, TC-159, TC-023 | Passed |
| BR-TT-08 | FR-29 | TC-106, TC-107, TC-108 and 6 more | Passed |
| BR-TT-09 | FR-21, FR-32 | TC-104, TC-207, TC-209 and 4 more | Passed |
| BR-TT-10 | FR-47 | TC-231 | Passed |
| BR-XP-01 | FR-14 | TC-059, TC-192, TC-057 and 2 more | Passed |
| BR-XP-02 | FR-14 | TC-058, TC-060, TC-061 and 4 more | Passed |
| BR-XP-03 | FR-15, FR-16 | TC-160, TC-166, TC-193 and 2 more | Passed |
| BR-XP-04 | FR-17 | TC-160, TC-166 | Passed |
| BR-XP-05 | FR-21 | TC-076, TC-077, TC-171 and 3 more | Passed |
| BR-XP-06 | FR-21 | TC-073, TC-074, TC-075 and 3 more | Passed |
| BR-XP-07 | FR-07 | TC-015, TC-021 | Passed |
| BR-XP-08 | FR-49 | TC-221, TC-222, TC-223, TC-224, TC-227 | Passed in RUN-10, RUN-20 and RUN-21 |
| BR-NP-01 | FR-18 | TC-066, TC-167, TC-178 and 6 more | Passed |
| BR-NP-02 | FR-44 | TC-169, TC-178, TC-134 and 3 more | Passed |
| BR-NP-03 | FR-18, FR-19 | TC-174, TC-064, TC-065 and 4 more | Passed |
| BR-NP-04 | FR-19, FR-44 | TC-134, TC-135, TC-139, TC-140 | Passed |
| BR-NP-05 | FR-20 | TC-128, TC-129, TC-132 and 11 more | Passed |
| BR-NP-06 | FR-43 | TC-130, TC-131 | Passed |
| BR-NP-07 | FR-23, FR-44 | TC-176, TC-177, TC-036 and 6 more | Passed |
| BR-NP-08 | FR-44 | TC-080, TC-136, TC-172 and 4 more | Passed |
| BR-NP-09 | FR-22 | TC-078, TC-083 | Passed |
| BR-NP-10 | FR-44 | TC-168, TC-173, TC-134 and 3 more | Passed |
| BR-NP-11 | FR-26 | TC-170 | Passed |
| BR-NP-12 | FR-24 | TC-202, TC-078 | Passed |
| BR-BT-01 | FR-22, FR-48 | TC-198, TC-078, TC-083 | Passed |
| BR-BT-02 | FR-22 | TC-078, TC-083 | Passed |
| BR-BT-03 | FR-22 | TC-087, TC-088, TC-198 and 2 more | Passed |
| BR-BT-04 | FR-23, FR-25 | TC-038, TC-039, TC-040 and 17 more | Passed |
| BR-BT-05 | FR-25 | TC-085, TC-086, TC-091 and 2 more | Passed |
| BR-BT-06 | FR-33, FR-34, FR-44, FR-45 | TC-186, TC-187, TC-190 and 4 more | Passed |
| BR-HOAN-01 | FR-24 | TC-081, TC-078 | Passed |
| BR-HOAN-02 | withdrawn | — | — |
| BR-HOAN-03 | FR-24, FR-26 | TC-078 | Passed |
| BR-HOAN-04 | FR-24 | TC-078 | Passed |
| BR-HOAN-05 | FR-24 | TC-078, TC-082, TC-084 | Passed |
| BR-HOAN-06 | FR-44 | TC-134, TC-135, TC-139, TC-140 | Passed |
| BR-HOAN-07 | FR-22 | TC-079, TC-175, TC-078, TC-083 | Passed |
| BR-HOAN-08 | withdrawn | — | — |
| BR-HOAN-09 | FR-27, FR-29 | TC-220, TC-106, TC-107 and 6 more | Passed |
| BR-HOAN-10 | FR-28 | TC-232 | Passed |
| BR-HOAN-11 | FR-29 | TC-106, TC-107, TC-108 and 6 more | Passed |
| BR-HOAN-12 | FR-29 | TC-106, TC-107, TC-108 and 6 more | Passed |
| BR-DN-01 | FR-31 | TC-093, TC-094, TC-095 and 3 more | Passed |
| BR-DN-02 | FR-32 | TC-100, TC-206, TC-099, TC-105 | Passed |
| BR-DN-03 | FR-32 | TC-102, TC-099, TC-105 | Passed |
| BR-DN-04 | FR-32 | TC-101, TC-099, TC-105 | Passed |
| BR-DN-05 | FR-32 | TC-103, TC-206, TC-099, TC-105 | Passed |
| BR-DN-06 | FR-32 | TC-096, TC-205, TC-208 and 2 more | Passed |
| BR-DN-07 | FR-31 | TC-092, TC-097, TC-098 | Passed |
| BR-DN-08 | FR-31 | TC-092, TC-097, TC-098 | Passed |
| BR-UT-01 | FR-36 | TC-233 | Passed |
| BR-UT-02 | FR-35, FR-45 | TC-234 | Passed |
| BR-UT-03 | FR-35 | TC-235 | Passed |
| BR-UT-04 | FR-36 | TC-236 | Passed |
| BR-UT-05 | FR-05 | TC-009, TC-010, TC-153 and 5 more | Passed |
| BR-TK-01 | FR-03, FR-46 | TC-002, TC-007, TC-014 | Passed |
| BR-TK-02 | FR-01 | TC-001, TC-003, TC-004 and 2 more | Passed |
| BR-TK-03 | FR-02, FR-40 | TC-113, TC-114, TC-115 and 4 more | Passed |
| BR-TK-04 | FR-02, FR-40 | TC-113, TC-114, TC-115 and 4 more | Passed |
| BR-TK-05 | FR-39 | TC-050, TC-051, TC-052 and 4 more | Passed |
| BR-TK-06 | FR-39 | TC-050, TC-051, TC-052 and 5 more | Passed |
| BR-TK-07 | FR-41 | TC-237 | Passed |
| BR-NK-01 | FR-42 | TC-120, TC-121, TC-122 and 4 more | Passed |
| BR-NK-02 | FR-42 | TC-120, TC-121, TC-122 and 4 more | Passed |
| BR-NK-03 | FR-42, FR-44 | TC-120, TC-121, TC-122 and 8 more | Passed |
| BR-NK-04 | FR-20, FR-27 | TC-029, TC-031, TC-032 and 7 more | Passed |

Table: Business rules of the defence version and their test cases

The modules added after `v3.0.0` bring 63 business rules and the Should requirements FR-50 to FR-79. The register has room for 300 rows, headings included, so 31 of these rules have a test case there and the other 32 name the automated test that checks them. Each requirement has at least one test case. Two of the 33 new test cases check a requirement directly: FR-50 (TC-269) and FR-51 (TC-270). Most rules have more tests than the one named.

| BR | FR | Test | Result |
|---|---|---|---|
| BR-DK-09 | FR-62 | `Round2TermIT.checksTheOrder` | Passed |
| BR-DK-10 | FR-62 | TC-238: `Round2RegistrationIT.reapplyAfterLosingTheBed` | Passed |
| BR-TT-11 | FR-64 | `PaymentReportIT.threeRejections_sendTheStudentToTheOffice` | Passed |
| BR-TT-12 | FR-64 | TC-239: `PaymentReportIT.report_paysNothing_keepsThePlaceLonger_once` | Passed |
| BR-TT-13 | FR-65 | `PaymentReportIT.sepayLate_orMatchedByHand_closesTheReport` | Passed |
| BR-TT-14 | FR-65 | TC-240: `PaymentReportIT.recordByHand_paysTheInvoice_andTheSameTransferFromSepayAddsNothing` | Passed |
| BR-TT-15 | FR-78 | TC-241: `BankStatementTest.unreadableAmount_refusesTheWholeFile_withTheRow` | Passed |
| BR-TT-16 | FR-78 | TC-242: `ReconciliationIT.comparesAndKeepsOnlyTheDifferences` | Passed |
| BR-TT-17 | FR-79 | TC-243: `ReconciliationIT.whoRecordedByHand_cannotCloseTheirOwn` | Passed |
| BR-TT-18 | FR-78 | `ReconciliationIT.comparingAgain_replacesTheOpenOnes_andKeepsTheClosedOnes` | Passed |
| BR-TT-19 | FR-78 | TC-244: `ReconciliationIT.whoComparesTheTransfersTheyRecorded_isPointedOut` | Passed |
| BR-XP-09 | FR-52 | TC-245: `AdminRoomChangeIT.approvesMove`; `moveNeedsTheOldRoomRecord` | Passed |
| BR-XP-10 | FR-53 | TC-246: `AdminRoomChangeIT.approvesSwap` | Passed |
| BR-NP-13 | FR-63 | TC-247: `LateCheckInIT.approvedHoldsUntilTheDay` | Passed |
| BR-RT-01 | FR-66 | `PrivacyIT.notice_isRememberedPerVersion_andBlocksNothing` | Passed |
| BR-RT-02 | FR-66 | TC-248: `PrivacyIT.export_hasEverythingOfTheStudent_andNothingOfOthers` | Passed |
| BR-RT-03 | FR-67 | `ErasureIT.onlyTheManagerDecides_rejectNeedsAReason_andTheStudentMayAskAgain` | Passed |
| BR-RT-04 | FR-67 | `ErasureIT.everythingUnfinished_blocks_withItsReason` | Passed |
| BR-RT-05 | FR-67 | TC-249: `ErasureIT.approve_anonymises_andKeepsTheBooks` | Passed |
| BR-RT-06 | FR-67 | `ErasureIT.afterErasure_nothingWritesThePersonBack` | Passed |
| BR-RT-07 | FR-68 | TC-250: `RefundAccountPurgeIT.goesTheDayAfterTheLastDay_countedFromTheLastRefund` | Passed |
| BR-TB-01 | FR-54 | TC-251: `AnnouncementIT.managerPosts` | Passed |
| BR-TB-02 | FR-55 | TC-252: `AnnouncementIT.audienceDecidesWhoSees` | Passed |
| BR-TB-03 | FR-54, FR-55 | `AnnouncementPushIT.eachPhoneOnce` | Passed |
| BR-CD-01 | FR-56 | TC-253: `TerminationIT.managerDecides` | Passed |
| BR-CD-02 | FR-56 | TC-254: `TerminationNextTermIT.paidApplicationIsCancelled_allMoneyGoesBack` | Passed |
| BR-CD-03 | FR-52, FR-53, FR-56 | `TerminationBlocksIT.registrationAndRenewal` | Passed |
| BR-CD-04 | FR-57 | `TerminationCheckOutIT.staffCheckOutUsesTheDecisionsReason` | Passed |
| BR-CD-05 | FR-57 | TC-255: `TerminationOverdueIT.remindsOncePerDayUntilTheyLeave` | Passed |
| BR-TS-01 | FR-58 | TC-256: `RoomTypeItemsIT.applyAddsOnlyWhatIsMissing_andTwiceAddsNothing` | Passed |
| BR-TS-02 | FR-58 | `RoomAssetIT.conditionNeedsAReason` | Passed |
| BR-TS-03 | FR-59 | `RecordFromRegisterIT.eachBedSeesItsOwnThings` | Passed |
| BR-TS-04 | FR-59 | TC-257: `RecordFromRegisterIT.studentCheckInOnlyMakesThingsWorse` | Passed |
| BR-TS-05 | FR-50, FR-51 | `MaintenanceAssetIT.resolvedMakesItGood_reopenedMakesItDamaged` | Passed |
| BR-KT-01 | FR-60 | TC-258: `RoomCheckJobIT.opensOnTheDay` | Passed |
| BR-KT-02 | FR-60 | `RoomCheckJobIT.noticeTheDayBefore` | Passed |
| BR-KT-03 | FR-61 | `CheckRunIT.noteRequiredForNewDamage` | Passed |
| BR-KT-04 | FR-51, FR-61 | TC-259: `CheckRunIT.savingTellsTheRegister` | Passed |
| BR-KT-05 | FR-61 | `CheckRunIT.submitAsksFirst` | Passed |
| BR-GD-01 | FR-69 | TC-260: `FamilyDayIT.managerPublishes_slotsInOrder` | Passed |
| BR-GD-02 | FR-70 | TC-261: `FamilyDayRaceIT.theLastPlaces_goToOne` | Passed |
| BR-GD-03 | FR-71 | TC-262: `GuestDeskIT.inAndOut_onceEach_withThePaperChecked` | Passed |
| BR-GD-04 | FR-71 | `GuestJobsIT.remindsOnce_15MinutesAfter_onlyWhoseGuestsAreInside` | Passed |
| BR-GD-05 | FR-71 | `GuestJobsIT.namesGo_90DaysAfterTheDay_figuresStay` | Passed |
| BR-NV-01 | FR-72 | TC-263: `StaffingIT.theBoard_listsStaffAndManagers_withBuildingsShiftsAndWhoIsOnDutyNow` | Passed |
| BR-NV-02 | FR-72 | `StaffingIT.aWeekOfItsOwn_overridesTheTemplate_emptyMeansOff_andGoesBack` | Passed |
| BR-NV-03 | FR-72 | `ShiftsTest.aTemplateWrapsAround_sundayNightMeetsMondayMorning` | Passed |
| BR-NV-04 | FR-72 | `ShiftsTest.onDuty_fromTheStartMinute_untilTheEnd` | Passed |
| BR-NV-05 | FR-73 | TC-264: `TicketQueueIT.urgentFirst_thenOldest_eachToWhoeverHoldsFewest_thenTheLowestId` | Passed |
| BR-NV-06 | FR-74 | `TicketQueueIT.lockingAnAccount_sendsItsUnfinishedTicketsBackToTheQueue` | Passed |
| BR-NV-07 | FR-74 | TC-265: `TicketQueueIT.transferring_movesEveryUnfinishedTicket_keepingItsStatus_orSendsThemAllBack` | Passed |
| BR-NV-08 | FR-51, FR-74 | `TicketQueueIT.notFixedAfterAll_goesBackToTheHolder_onlyIfTheyStillWork` | Passed |
| BR-NV-09 | FR-72, FR-73, FR-74 | `StaffingIT.everyChange_isAudited` | Passed |
| BR-DB-01 | FR-75 | `TermHistoryIT.closedTerm_everyoneCheckedOut_stillHasItsResidents_andOnlyThoseWhoCheckedIn` | Passed |
| BR-DB-02 | FR-75 | `TermHistoryIT.closingTheTerm_snapshotsBeds_laterBedsDoNotChangeHistory` | Passed |
| BR-DB-03 | FR-76 | TC-266: `PastTermIT.create_list_update_delete_eachLogged` | Passed |
| BR-DB-04 | FR-75 | `ForecastIT.theNearestTermNotStartedYet_draftOrOpen` | Passed |
| BR-DB-05 | FR-75 | `ForecasterTest.q_sameSeasonLastYear_onlyOnceThereAreThreeValues` | Passed |
| BR-DB-06 | FR-75 | TC-267: `ForecasterTest.sixTerms_theDemoNumbers_sameSeasonForBoth` | Passed |
| BR-DB-07 | FR-75 | `ForecasterTest.check_eachTermFromTheTermsBeforeIt` | Passed |
| BR-DB-08 | FR-75 | `ForecastIT.paidApplicationsCount_holdsDoNot_andAMissingPriceIsNamed` | Passed |
| BR-DB-09 | FR-77 | TC-268: `ForecastCommentIT.madeUpNumber_showsAndSavesNothing_thenAskingAgainWorks` | Passed |
| BR-DB-10 | FR-75, FR-76 | `PastTermIT.roles_managerOnly` | Passed |

Table: Business rules added after v3.0.0 and their tests

The added modules also bring four life cycles (repair ticket, room change request, room check, difference of a reconciliation) with 35 transitions. They are not committed items. Each is checked by an automated test that passed in RUN-22 and RUN-23.

| TR | Test |
|---|---|
| TR-67 | `StudentMaintenanceIT.createsOpenTicketForOwnRoom` |
| TR-68 | `StaffTicketIT.opensOncePerAsset`, `CheckRunIT.savingTellsTheRegister` |
| TR-69 | `TicketQueueIT.aWaitingTicket_goesToWhoeverIsOnDutyInItsBuilding_butStaysOpen_andTheStudentSeesNothingOfIt` |
| TR-70 | `AdminMaintenanceIT.staffTakesOpen` |
| TR-71 | `AdminMaintenanceIT.managerAssignsAndReassigns` |
| TR-72 | `AdminMaintenanceIT.onlyHolderOrManagerResolves` |
| TR-73 | `StaffTicketIT.resolvingClosesAtOnce` |
| TR-74 | `MaintenanceConfirmIT.reporterConfirms` |
| TR-75 | `MaintenanceConfirmIT.autoCloseIsIdempotent` |
| TR-76 | `MaintenanceConfirmIT.reopenClearsDeadline` |
| TR-77 | `CheckRunIT.ticketWaitingForTheStudentIsReopened` |
| TR-78 | `TicketQueueIT.lockingAnAccount_sendsItsUnfinishedTicketsBackToTheQueue` |
| TR-79 | `StudentMaintenanceIT.cancelOnlyWhileOpen` |
| TR-80 | `AdminMaintenanceIT.managerCancelsWithReason` |
| TR-81 | `StudentRoomChangeIT.sendsMoveRequest` |
| TR-82 | `StudentRoomChangeIT.inviteAndAccept` |
| TR-83 | `StudentRoomChangeIT.inviteAndAccept` |
| TR-84 | `StudentRoomChangeIT.declineAndCancel` |
| TR-85 | `StudentRoomChangeIT.declineAndCancel` |
| TR-86 | `RoomChangeExpireIT.expiresUnansweredInvite` |
| TR-87 | `RoomChangeExpireIT.staleRequestClosesAndFreesStudent` |
| TR-88 | `AdminRoomChangeIT.approvesMove` |
| TR-89 | `AdminRoomChangeIT.approvesSwap` |
| TR-90 | `AdminRoomChangeIT.rejectNeedsNote` |
| TR-91 | `RoomCheckJobIT.opensOnTheDay` |
| TR-92 | `CheckRunIT.savingTellsTheRegister` |
| TR-93 | `CheckRunIT.unreachableThenDone` |
| TR-94 | `CheckRunIT.everythingChecked_noFollowUp` |
| TR-95 | `CheckRunIT.submitAsksFirst` |
| TR-96 | `CheckRunIT.followUpHasNoFollowUp` |
| TR-97 | `ReconciliationIT.comparesAndKeepsOnlyTheDifferences` |
| TR-98 | `ReconciliationIT.comparingAgain_replacesTheOpenOnes_andKeepsTheClosedOnes` |
| TR-99 | `ReconciliationIT.recordingAMissingTransfer_paysTheInvoice_andSepayLaterAddsNothing` |
| TR-100 | `ReconciliationIT.whoRecordedByHand_cannotCloseTheirOwn` |
| TR-101 | `ReconciliationIT.comparingAgain_replacesTheOpenOnes_andKeepsTheClosedOnes` |

Table: State transitions added after v3.0.0 and their tests
