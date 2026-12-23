---
report: 2
title: Project Management Plan
campus: Ho Chi Minh City
date: December 2026
---

<!-- Nguồn viết: git log (origin/main), gh pr list, gh run list, gh api, docs/superpowers/specs và plans, docs/BAN-GIAO-V1.md, docs/BAN-GIAO-V2.md, docs/TRIEN-KHAI.md. Giờ là giờ Việt Nam (UTC+7); GitHub ghi UTC. -->

## Record of Changes

| Date | A*M, D | In charge | Change Description |
|---|---|---|---|
| 15/12/2026 | A | Lê Thành Minh Trung | First version, written from the history of the repository up to 15/12/2026 |
| 15/12/2026 | M | Lê Thành Minh Trung | Added the AI service used by the product (slice 32) |
| 15/12/2026 | M | Lê Thành Minh Trung | Slice 20e: sizes, work packages, iteration 5 and CI figures up to PR #58; estimated AI share of each activity; tag of the defence version |
| 16/12/2026 | M | Lê Thành Minh Trung | CI runs again on a public repository (risk R-04, sections 5, 7 and 9) |
| 20/12/2026 | M | Lê Thành Minh Trung | AI service: model claude-opus-5-5, cost about 0.02 USD a room, AI-01 checked on 19/12/2026 (sections 5 and 8) |
| 20/12/2026 | M | Lê Thành Minh Trung | Tag v3.0.0 set on 20/12/2026 on commit 85c5591, the merge of PR #73 (sections 3 and 9) |
| 20/12/2026 | M | Lê Thành Minh Trung | Checked against the course guideline, the repository and Reports 1, 3–6: work up to PR #76 in sections 2 and 3, iteration 5 to 20/12/2026 with the review of the reports, report milestones in the Gantt chart, CI figures up to run 50589457056, separate AI review in section 4, app build 1.3.0+5 in section 5, review of the reports in section 7, meeting records and slides in sections 10 and 11; decisions named as the Leader's |
| 21/12/2026 | M | Lê Thành Minh Trung | Tag v3.0.0 set again on 21/12/2026 on the merge commit of PR #81; iteration 5 extended to 21/12/2026 with the review of Reports 2 and 7, the backup demo video and the slides (PR #77–#80) (sections 3 and 9); AI-01 milestone of the Gantt chart refers to PR #63 |
| 23/12/2026 | M | Lê Thành Minh Trung | Work after tag v3.0.0: demonstration script fixes and thirteen modules (PR #82–#95) as iteration 6 and work package WP7; sizes and CI figures up to PR #95; second use of the AI service |

## 1. Project Objectives

The project objectives are OBJ-01 to OBJ-05 of Report 1 section 6. The team also follows the quality objectives below; each is read from a tool, not reported by hand.

| ID | Quality objective | Threshold | Data source |
|---|---|---|---|
| QO-01 | Automated checks of every part pass before a change is merged | Backend `./mvnw verify`, web lint, tests and build, app analysis, tests and build: all jobs pass | GitHub Actions workflow `CI` on pull requests and on `main`; local runs written in the pull request when CI cannot run (section 7) |
| QO-02 | The demonstration runs from fresh demonstration data | `DemoScriptIT` passes | Backend test suite (part of QO-01) |
| QO-03 | No place sold beyond the quota and no server error at the registration peak | 0 oversold, 0 HTTP 5xx at 1,000 virtual students (OBJ-01) | k6 report `docs/k6/BAO-CAO-DANG-KY.md` |
| QO-04 | The security test script finds no failure on a development backend | 0 failed cases | `docs/bao-mat/KET-QUA-KIEM-THU.md` |
| QO-05 | Known defects are recorded and triaged at each release | Every known defect has a row with a priority in the handover record of the release | `docs/BAN-GIAO-V1.md`, `docs/BAN-GIAO-V2.md`, `docs/nghiep-vu/xep-loai-ton-dong.md` |
| QO-06 | Reports are generated, consistent and complete | Report tool tests pass; Report 3 traceability check passes; no placeholder marker left in any Word file | `npm test` and `npm run build` in `docs/ho-so/build` |

Table: Quality objectives

## 2. Tasks & Estimation

**Method.** Work is cut into *slices*. A slice is a vertical piece that can be shown working: a short specification approved by the Leader, an implementation plan, code with tests, and one or more pull requests. Slices are sized so that one working session of the AI coding assistant (section 8) can finish one, and the plan counts work in slices per iteration, not in person-days. The estimates therefore assume AI-assisted coding. No per-function man-day table was made.

**Actual size.** Up to 23/12/2026 the work took 51 slices, 95 merged pull requests and 633 commits (merges not counted). Up to 20/12/2026 the work took 38 slices, 76 merged pull requests and 493 commits, from 09/12/2026. By 15/12/2026 the work had taken 37 slices and 58 pull requests: the product and the first versions of Reports 1–6. After that came slice 20e, the corrections after the AI-01 measurement (#62, #63), fixes of CI and of a test (#60, #72) and the review of the reports.
<!-- src (lấy 20/12/2026, origin/main d96819f): gh pr list --state merged --limit 200 → 76 PR (#1–#76); git rev-list --count --no-merges origin/main → 493; 38 lát = cộng cột Slices của bảng dưới, chưa tính WP7. Lấy 23/12/2026, origin/main a08c28d: 95 PR (#1–#95); --no-merges 633; --count 744 -->

| Work package | Slices (pull requests) | Estimate | Method | Owner |
|---|---|---|---|---|
| WP1 Registration and payment | 3 Registration (#3); 4 VietQR payment (#4); 23 Money fixes, no deposit (#37, #38) | 3 slices, 4 PRs | Slices per iteration | Lê Thành Minh Trung |
| WP2 Allocation | 6 Allocation (#6); 32 AI explanation of a room match (#56), with the corrections after the AI-01 measurement: meaning of each answer sent to the AI service, default model `claude-opus-5-5` (#62, #63) | 2 slices, 4 PRs | Slices per iteration | Lê Thành Minh Trung |
| WP3 Stay and check-out | 7 Check-in, check-out, transfer (#7); 13 Self-service (#14); 14 Damage, disputes, overstay, refunds (#15–#18); 17 Check-in and check-out in the app (#25–#27) | 4 slices, 9 PRs | Slices per iteration | Lê Thành Minh Trung |
| WP4 Utilities and debt | 8 Utilities (#8); 9 Dashboard, debts, demo script (#9); 24 Utilities per term (#39) | 3 slices, 3 PRs | Slices per iteration | Lê Thành Minh Trung |
| WP5 Platform and operation | 0 Project skeleton (commits before #1); 1 Buildings, rooms, terms (#1); 2 Students and OTP (#2); 5 Demo clock and jobs (#5); 10 Server and hardening (#10, #13); 11 Fixes of 1.0.0 (#11); 15 Audit log (#19); 16 Android app (#20–#24); 18 Push notifications (#28, #29); 19 Connection fix, app 1.2.1 (#30–#33); 22 Staff accounts and security tests (#35, #36); 25 Credit score (#40); 26 Remaining fixes, infrastructure (#41, #42); 27–30 Design system, staff and student screens, app 1.3.0 (#43–#49); fewer CI minutes (#60); fix of the intermittent test `TermPriceIT` (#72) | 17 slices, 32 PRs | Slices per iteration | Lê Thành Minh Trung |
| WP6 Demonstration and reports | 12 Load test of registration (#12); 21 Business rule catalogue (#34); 31 Demonstration script (#50); 20a Report tool and Report 3 (#51, #52); 20d Reports 1, 2 and 6 (#53); 20b Report 4 (#54); 20c Report 5 (#55); 33 Load tests of check-in day and student import (#57, #58); 20e Final Report and defence slides (#59, #61); review of Reports 1, 3–6 against the course guideline and the code, with the operation guide and demonstration script (#64–#71, #73–#77, #79, #80); backup video (#78); tag (#81); script fixes (#82) | 9 slices, 30 PRs | Slices per iteration | Lê Thành Minh Trung |
| WP7 Modules after `v3.0.0` | Repair (#83); room change and swap (#84); announcements (#85); termination (#86); asset register (#87); room checks (#88); second round and late check-in (#89); transfer reports (#90); personal data (#91); family day (#92); staff buildings and shifts (#93); forecast (#94); bank reconciliation (#95) | 13 slices, 13 PRs | Slices per iteration | Lê Thành Minh Trung |

Table: Tasks and estimation

The review of the reports is not a slice: Reports 1 and 3–6 were reviewed in PR #64–#71 and #73–#76, from 19/12/2026 to 20/12/2026.

**Capacity.** The register plans a team of four over 09/2026 – 03/2027. Most of the product was built in seven calendar days (09/12 – 15/12/2026) with AI-assisted coding; 16/12 – 20/12/2026 went to the AI-01 measurement with its two corrections and to the review of the reports, 21/12/2026 closed the defence version. On 22/12 and 23/12/2026 two AI sessions, working in separate copies of the repository, added thirteen modules on `main`. The demonstration stays on `v3.0.0`, so these modules do not change what is rehearsed.

## 3. Schedule & Iterations

The iterations are the releases of the product. Each ends with something that can be shown working; the gate is a tag with a handover record, or the Leader's approval of the design and of the reports.

| Iteration | Dates | Demo goal | Main items | Gate |
|---|---|---|---|---|
| It1 Version 1 | 09/12 – 10/12/2026 | WF-01 to WF-04 run end to end on a development machine with demonstration data | Slices 0–9, PR #1–#9 | Tag `v1.0.0` (10/12) and handover record `docs/BAN-GIAO-V1.md` |
| It2 Version 2 | 11/12 – 13/12/2026 | The system runs at `https://campusstay.bid`; students check in and out themselves and use the Android app | Slices 10–19, PR #10–#33 | Tag `v2.0.0` with app 1.2.1 (13/12) and handover record `docs/BAN-GIAO-V2.md` |
| It3 Version 3, phase 1 | 13/12 – 14/12/2026 | The business rules follow the FPT Dormitory Handbook: no deposit, utilities per term, refunds by leave reason, credit score, staff accounts | Slices 21–26, PR #34–#42 | Phase 1 design approved by the Leader; all PRs merged |
| It4 Version 3, phase 2 | 14/12 – 15/12/2026 | New staff and student screens; app 1.3.0 tested on a real phone | Slices 27–30, PR #43–#49 | Phase 2 design approved; app test record `docs/demo/thu-app-1.3.0.md` |
| It5 Version 3, phase 3 | 15/12 – 21/12/2026 | A checked demonstration script, the AI explanation of roommate matching that meets AI-01, new load measurements and Reports 1–7 with the defence slides | Slices 31, 20a–20e, 32 and 33 (PR #50–#61); corrections after the AI-01 measurement (PR #62, #63); review of Reports 1–7 and the slides (PR #64–#71, #73–#77, #79, #80); test fix (PR #72); backup demo video (PR #78); tag set again (PR #81) | AI-01 met on 19/12/2026; reviewed reports merged by the Leader; tag `v3.0.0` on 21/12/2026 |
| It6 After version 3 | 21/12 – 23/12/2026 | Daily operation between check-in and check-out: repair, room checks, changes during the term, money checks, personal data, staff shifts and a forecast | Fixes of the demonstration script (PR #82); thirteen modules (PR #83–#95) | Specification of each module approved by the Leader; CI passed on each pull request; merged to `main`. No tag, not deployed |

Table: Iterations

![Iterations and milestones | Each iteration ended with something that can be shown working; the reports reached the main branch from 15/12/2026, and Reports 1 and 3–6 were reviewed on 19/12 and 20/12/2026.](../diagrams/r2-gantt.png)

The Gantt chart shows only milestones that exist in the repository: release tags, merged pull requests and the AI-01 measurement. The report milestones are the dates each report reached `main`. Report deadlines of the Student Guide are not recorded in the repository and are not drawn.

## 4. Team & Responsibilities

The Leader decided on 15/12/2026 that every person cell of the reports names Lê Thành Minh Trung, the Leader. The AI assistant drafts most of the work (section 8); the person below is accountable for it and reviews it. The first review of most branches is made by a separate AI session (section 7), so the code is not reviewed only by the session that wrote it.

| Work item | Responsible (does) | Reviewer | Merges |
|---|---|---|---|
| WP1 Registration and payment (WF-01) | Lê Thành Minh Trung | Lê Thành Minh Trung | Lê Thành Minh Trung |
| WP2 Allocation (WF-02) | Lê Thành Minh Trung | Lê Thành Minh Trung | Lê Thành Minh Trung |
| WP3 Stay and check-out (WF-03) | Lê Thành Minh Trung | Lê Thành Minh Trung | Lê Thành Minh Trung |
| WP4 Utilities and debt (WF-04) | Lê Thành Minh Trung | Lê Thành Minh Trung | Lê Thành Minh Trung |
| WP5 Platform, server and Android releases | Lê Thành Minh Trung | Lê Thành Minh Trung | Lê Thành Minh Trung |
| WP6 Demonstration script and load tests | Lê Thành Minh Trung | Lê Thành Minh Trung | Lê Thành Minh Trung |
| Reports 1–7 | Lê Thành Minh Trung | Lê Thành Minh Trung | Lê Thành Minh Trung |

Table: Responsibilities

## 5. Resources, Tools & Infrastructure

| Category | Tool / resource | Purpose | Version / plan |
|---|---|---|---|
| AI assistant | Claude Code (Anthropic) | Writes specifications, plans, code, tests, diagrams and reports under review (section 8) | Desktop application |
| Languages and build | Java with Maven wrapper; Node.js; Flutter | Backend; web application and report tool; Android application | JDK 21; Node.js 22 (CI); Flutter 3.50.2 |
| Database | PostgreSQL | System data, with Flyway migrations | 16 (`postgres:16-alpine`) |
| Local services | Docker Desktop, Mailpit | Database and test mail on development machines; Testcontainers in backend tests | — |
| Repository, review, CI | GitHub: one repository (public since 16/12/2026), pull requests, GitHub Actions | Source control, review and automated checks | Free plan |
| Hosting | Cloudzone VPS | Production server running the demonstration | 2 vCPU, 4 GB RAM, Ubuntu 24.04 |
| Network and backup | Cloudflare Tunnel, Cloudflare R2 | Public HTTPS without open ports; nightly off-site backups kept 30 days | — |
| External services | SePay, VietQR image service, Gmail SMTP, Firebase Cloud Messaging | Bank transfer reports, QR images, email, push notifications | — |
| AI service in the product | Claude API (Anthropic), model `claude-opus-5-5` | Explains a room match in the allocation preview; after `v3.0.0` also comments on the forecast of the next term | Pay per use, about 0.02 USD a room (measured 19/12/2026); the cost of a forecast comment is not measured |
| Testing | JUnit with Testcontainers, Vitest, Flutter test, k6 | Automated tests and load tests | k6 from a development machine |
| Device | Samsung Galaxy A12 | Test of the Android app on a real phone | Android app 1.3.0 (`1.3.0+5`) |
| Reports | pandoc, PlantUML, Word templates v2 of the course | Generate the reports and diagrams | pandoc 3.14, PlantUML 1.2026.10 |

Table: Resources and tools

## 6. Risks

| ID | Risk | Likelihood | Impact | Mitigation | Signal |
|---|---|---|---|---|---|
| R-01 | A request holds two database connections at once and the whole backend stalls under concurrent use | Occurred in slice 19 (12/12): `GET /me/room` held two of the 10 pooled connections; at 10 concurrent calls every request waited 30 s and failed | High | Fixed in PR #30; a load test of check-in day was added to find the same kind of fault | HTTP 500 for unrelated requests; connection timeout in the backend log |
| R-02 | A change of the server interface breaks the Android app already installed, which cannot update itself | Medium | High | Since app 1.2.1 the interface only gains fields; removed concepts (deposit) keep their fields with neutral values (C-04) | App screens fail after a backend release; field removed in a diff of the API |
| R-03 (AI) | Code or text written by the AI assistant looks right but breaks a business rule, especially on money | Occurred in version 1: slice 11 fixed 11 defects of 1.0.0, 7 of them about money | High | Every slice starts from a specification the Leader approves; tests cover the rules of the slice; an independent review of the whole branch before the pull request; check on the screens | Defects found in review or in the handover lists |
| R-04 | Automated checks cannot run, so a change is merged without them | Occurred on 15/12 – 16/12/2026: GitHub Actions jobs were not started because of a failed account payment, and PR #51 to #59 were merged that way. Solved on 16/12/2026, when the repository was made public; CI then passed on the product code (Report 5 RUN-19, RUN-20) | Medium | Run the checks of the changed parts locally and write the result in the pull request; run CI on `main` as soon as it starts again | Jobs ended "not started" in the Actions list |
| R-05 | The registration step is too slow at the peak | Measured: at 1,000 virtual students the 95th percentile was 1,658 ms against 1,000 ms (NFR-01) | Medium | Capacity known (600 students within threshold); no place is oversold; improvement planned after the defence | k6 thresholds failed |
| R-06 | A demonstration payment moves real money or is not reported | Medium | Medium | The demonstration uses the "simulated transfer" button; the account is a real one linked to SePay, and SePay only reports content starting with `SEVQR` | Invoice still unpaid after a real transfer; no webhook in the SePay history |
| R-07 | The demonstration clock is not at the expected date on the day | Medium | Medium | Reset the demonstration within two days before; `demo-mark.sh` moves the clock back to the mark when nobody pressed "advance" | The demo bar does not show 03/11/2026 08:00 |
| R-08 | The single production server or its data is lost | Low | High | Nightly backup to R2 with alert email; restore rehearsed on 10/12 and 11/12/2026 (20 s from a dropped database to a working sign-in) | Error in `backups/backup.log` or the alert email |

Table: Risks

## 7. Verification & Validation

**Definition of Done of a slice, as practised.**

1. The specification of the slice is approved by the Leader (status line at the top of each file in `docs/superpowers/specs`).
2. The code has tests, and a fixed defect comes with a test that covers it.
3. The whole branch gets an independent review (most branches did; not every pull request records it), and the findings are fixed in the same pull request or a follow-up one (for example PR #17 after review of slice 14, PR #47 after review of slice 29).
4. The change is checked on the screens with demonstration data; the Android app is checked on a real phone before a release (`docs/demo/thu-app-1.3.0.md`).
5. A pull request to `main` describes what changed and how it was checked; the Leader merges it.

**Automated gates.** The workflow `.github/workflows/ci.yml` runs on every pull request and on every push to `main`, except for changes only in `docs/` outside `docs/demo/` (since PR #60; before, it ran on every push), and can be started by hand: backend `./mvnw -B verify` (unit tests and integration tests on a real PostgreSQL through Testcontainers), web `npm run lint`, `npm test`, `npm run build`, and app `flutter analyze`, `flutter test`, `flutter build apk --debug`. Of 256 runs up to 20/12/2026, 207 passed, 42 were not started because the GitHub account payment failed, and 7 failed on backend tests: 2 before 15/12/2026, fixed before merging, and 5 on 19/12 and 20/12/2026 because the test `TermPriceIT` sometimes created two students with the same code, fixed in PR #72. While CI was blocked, the checks of the changed parts were run locally and the result was written in the pull request; PR #51 to #59 were merged that way. Pull requests with only documents ran only the tests of the report tool. Since 16/12/2026 the repository is public and CI starts again: all three jobs passed on `main` with the product code of 16/12/2026, in run `49601536480` (commit `97ec5fe`) and again in run `49606618597` (commit `ca85916`). After the AI-01 corrections (PR #62, #63), all three jobs passed on the final product code in run `50399788926` (commit `be8375c`, 19/12/2026; Report 5 RUN-20). The latest run on `main` is `50589457056` (commit `dbbc669`, 20/12/2026): all three jobs passed; the commits after it up to tag `v3.0.0` change only `docs/`. Up to 23/12/2026 there are 286 finished runs, of which 236 passed; the one failure since the count above was on the pull request of the backup video. The pull request of the last module passed all three jobs in run `51222471556` (commit `dd77a68`, 23/12/2026; Report 5 RUN-22). The report tool adds its own gate: `npm test` and the Report 3 traceability check in `npm run build`.
<!-- src (lấy 20/12/2026): gh run list --limit 1000 --json conclusion → success 207, failure 49 (256 lần); gh run view --json jobs → 42 lần không có bước nào ("The job was not started because recent account payments have failed"), 7 lần lỗi test backend: 48624719665, 48877969395 (trước 15/12) và 50394475938, 50549503818, 50549860801, 50549930508, 50550754371 (TermPriceIT DuplicateKey); lần cuối trên main: 50589457056 dbbc669 success -->

**Validation.** The Leader reviews each release through its handover record and each report as a Word file (Report 3 was reviewed on 15/12/2026 and the format of all reports changed as a result). On 19/12 and 20/12/2026 Reports 1 and 3–6 were checked against the course guideline, the code and the other reports in PR #64–#71 and #73–#76. A separate AI review is recorded in PR #65 and #69, and the Leader's approval of images of the changed pages in PR #66, #73, #74 and #75. Reviews with the supervisor are not recorded in the repository. The demonstration script is run automatically by `DemoScriptIT` and by hand before the defence (`docs/demo/chay-thu-lat-31.md`).

## 8. AI Usage & Verification Policy

The team uses an AI coding assistant for most of the writing. The table states what it is used for, how much of the work it does and how each output is checked before it is merged. The percentages are estimates by the team, not measurements; they are the same as in the AI Usage Statement of the Final Report (section VIII.3).

| Activity | AI tool | Used for | Estimated AI share | Verified by | Verification method |
|---|---|---|---|---|---|
| Requirements writing | Claude Code | Drafts specifications of each slice and the business rule catalogue from the Leader's notes and the FPT Dormitory Handbook | 70% | Lê Thành Minh Trung | Specification approved before coding; each rule has a source column (`docs/nghiep-vu/quy-tac.md`) |
| System and database design | Claude Code | Proposes the design options of each slice and writes the chosen one | 85% | Lê Thành Minh Trung | Option chosen and specification approved before coding |
| Code generation | Claude Code | Writes the backend, web and Android code of each slice | 95% | Lê Thành Minh Trung | Automated tests and CI (section 7); independent review of the branch; check on the screens; pull request review and merge |
| Test generation | Claude Code | Writes unit, integration, load and security tests | 95% | Lê Thành Minh Trung | Tests are run and reviewed with the code; load and security results are written to `docs/k6`, `docs/bao-mat` |
| Diagrams / documents | Claude Code | Writes PlantUML diagrams, report text and slides from the code and the rules | 90% | Lê Thành Minh Trung | Numbers carry their source command in a comment of the Markdown; the build checks traceability of Report 3; the Word files are reviewed by the Leader |
| Code review | Claude Code, in a session separate from the one that wrote the code | Reviews the whole branch before the pull request | 90% | Lê Thành Minh Trung | Findings fixed or recorded; a person decides to merge |
| Deployment and operation | Claude Code | Writes the deployment files and scripts, runs an update after permission | 70% | Lê Thành Minh Trung | Each server update is permitted by a person and checked afterwards |
| Product feature | Claude API | Explains a room match to the dorm manager; never decides it | Not applicable | Lê Thành Minh Trung | Automated tests with a local stand-in for the service: no identifying data is sent, and allocation works when the AI fails; the quality threshold AI-01 of Report 3 was checked by hand on 10 rooms on 19/12/2026 and is met with `claude-opus-5-5` |
| Product feature after `v3.0.0` | Claude API | Comments on the forecast of the next term; the figures come from a formula | Not applicable | Lê Thành Minh Trung | Automated tests with the same stand-in: only totals are sent, and a comment with a number that is not in the data is dropped. The real service has not been checked for this use |

Table: AI usage and verification

**Not done with AI.** Business decisions (rules, thresholds, scope) are taken by the Leader. Merging pull requests and approving specifications are done by a person. Secrets, API keys, bank and server credentials are entered by a person; the assistant never types them.

## 9. Version Control Strategy

- **Repository.** One GitHub repository, `tisou47/campusstay-fpt`, public since 16/12/2026: `backend/` (Spring Boot), `frontend/` (React), `mobile/` (Flutter), `deploy/` and `docker-compose.prod.yml` (server), `loadtest/` (k6), `docs/` (designs, plans, rules, operation guide, reports). Report sources are in `docs/ho-so/`, diagram sources in `docs/diagrams/`, generated Word files in `docs/ho-so/xuat/`.
- **Branches.** `main` holds released work. Each slice works on its own branch, named after the slice, for example `claude/lat-20a-ho-so-r3-b7680f` or `claude/lat-23-tien`, and reaches `main` only through a pull request.
- **Protection of `main`.** GitHub does not protect `main`. While the repository was private, the free plan did not offer branch protection; it has been available since the repository became public, but no rule has been set (checked on 20/12/2026). Protection is the team's rule: every change goes through a pull request, and only the Leader merges.
- **Commits.** Short messages with a type and scope, for example `feat(demo): …`, `fix(mail): …`, `docs(lat-20): …`; all commits are made with one account, `tisou47`.
- **Tags.** `v1.0.0` (10/12/2026) and `v2.0.0` (13/12/2026) mark the first two releases, each with its handover record. The defence version is tagged `v3.0.0` (21/12/2026) on the merge commit of PR #81, the last change to the reports. The tag was first set on 20/12/2026 on `85c5591`, the merge of PR #73; the project Leader moved it once Reports 1, 2 and 7 and the slides were reviewed, so that the tag holds the reports as submitted. The product code is the same in both. Reports 6 and 7 take the place of its handover record. Single report submissions are not tagged. The thirteen modules merged after it have no tag.
- **Backup.** The code is on GitHub and on the development machines; the production database and photos are backed up every night to Cloudflare R2.

## 10. Deliverables & Delivery Instructions

| Deliverable | Due | Format | Delivery channel |
|---|---|---|---|
| Report 1–7 | Before the defence | Word (`.docx`) generated from Markdown | `docs/ho-so/xuat/` in the repository; submitted to the course as required |
| Defence slides | Before the defence | PowerPoint (`.pptx`) on the course template | `docs/ho-so/xuat/SEP490_Presentation.pptx` in the repository |
| Release package | Before the defence | Source code tagged `v3.0.0`, Docker Compose deployment, Android APK | Repository tag; https://campusstay.bid; https://campusstay.bid/app/campusstay.apk |

Table: Deliverables and delivery

## 11. Project Records

| Record | Tool | Link |
|---|---|---|
| Progress status | GitHub pull requests; release handover records | https://github.com/tisou47/campusstay-fpt/pulls?q=is%3Apr ; `docs/BAN-GIAO-V1.md`, `docs/BAN-GIAO-V2.md` |
| Meeting records | No meeting record is kept in the repository; decisions are recorded in the slice specifications and the rule catalogue | `docs/superpowers/specs/`; `docs/nghiep-vu/quy-tac.md` |
| Change requests | Slice specifications approved by the Leader; decisions in the rule catalogue | `docs/superpowers/specs/`; `docs/nghiep-vu/quy-tac.md` |
| Defect register | Handover records and the triage list (the GitHub issue tracker is not used) | `docs/BAN-GIAO-V2.md` section 7; `docs/nghiep-vu/xep-loai-ton-dong.md` |
| CI history | GitHub Actions | https://github.com/tisou47/campusstay-fpt/actions |

Table: Project records
