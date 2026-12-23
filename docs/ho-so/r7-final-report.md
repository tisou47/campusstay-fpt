---
report: 7
title: Final Project Report
campus: Ho Chi Minh City
date: December 2026
project: CampusStay FPT – Dormitory Registration and Room-Scheduling Management System for FPT University's Tân Uyên Campus, Binh Duong
group: FA26SE260
members: Lê Thành Minh Trung|SE183752; Nguyễn Xuân Lộc|SE183782; Trần Võ Quang Duy|SE182146; Võ Minh Luân|SE182794
supervisor: Thân Thị Ngọc Vân
code: FA26SE260
---

<!-- Phần riêng của Report 7. Script ghép chương I–III, V–VII từ Report 1–6 vào trước chương VIII. Đặc tả: docs/superpowers/specs/2026-12-15-lat-20e-r7-slide.md. -->
<!-- src số liệu: Report 5 mục 3.2 (236/237), mục 5 AI-01 (RUN-21), mục 5 (NFR-01, NFR-02, NFR-07, NFR-08), mục 6 (8 kịch bản, OBJ-01..05); docs/k6/BAO-CAO-DANG-KY.md, BAO-CAO-NHAN-PHONG.md, BAO-CAO-NHAP-SINH-VIEN.md. -->

# Abstract

FPT University is opening a new campus in Tân Uyên whose dormitory has rules but no system to run them. Places, payments, room records and deadlines would be followed by hand, so a bed could be promised twice, a transfer could stay unmatched, and a charge at the end of a stay could not be explained.

CampusStay FPT is a dormitory management system for students and staff, with a web application and an Android application for students. It runs a whole term through four workflows: registering for a bed and paying the term fee, allocating rooms, checking in and out with photo records, and billing electricity and water. The system is running at campusstay.bid with demonstration data.

After the defence version, tagged v3.0.0, thirteen modules were added to the main branch for the daily running of the dormitory, among them repair, room checks, room changes, bank reconciliation and a forecast of the next term. They are tested automatically but not deployed.

The result was checked with 270 test cases, 33 of them for the added modules; 269 passed. The defence version was also checked with eight demonstration scenarios, all passed, which an artificial intelligence (AI) agent ran on a local computer. In a load test of an earlier version, when 1,000 virtual students applied for 500 places within ten seconds on the production server, exactly 500 places were sold and no request met a server error. Importing 5,000 students took at most 5.24 seconds, and 95% of check-ins took 28 milliseconds or less on the server while 300 students checked in within three minutes.

Of the five objectives, all of which concern the defence version, three were met, one was partly met and one was not met. The demonstration script runs from start to end, but it has not been timed with a presenter. With 1,000 students applying together, 95% of applications were answered within 1,658 milliseconds, against a target of 1,000; with 600 students the same measure was 329 milliseconds. No student or dormitory staff member has tested the system yet; this is the first step of future work. The written explanations that an AI service gives for room matches were checked by hand on 10 rooms of the demonstration data on 19/12/2026: with the chosen model, 10 of 10 agreed with the survey answers and each arrived within 9 seconds.

# Acknowledgement

We thank our supervisor, Thân Thị Ngọc Vân, for guiding this project.

# Definition and Acronyms

<!-- definitions -->

The chapters of this report are the final versions of Reports 1 to 6. Where the text names a report, it means the chapter below; section numbers are the same.

| Name in the text | Chapter of this report |
|---|---|
| Report 1 | I. Project Introduction |
| Report 2 | II. Project Management Plan |
| Report 3 | III. Software Requirement Specification |
| Report 4 | V. Software Design Description |
| Report 5 | VI. Software Testing Documentation |
| Report 6 | VII. Release Package & User Guides |

Table: Reports and chapters

There is no chapter IV: the template keeps it for a research component, and the project has none.

# VIII. Conclusion

## 1. Achievements vs Objectives

The objectives are those of chapter I section 6, and the results those of chapter VI sections 5 and 6. The defence version is tagged `v3.0.0` (21/12/2026, the merge commit of PR #81; chapter I section 7). The system runs at https://campusstay.bid, on one server with 2 vCPU and 4 GB of memory, with demonstration data; it is not used by a real dormitory. The chapters of this report describe the main branch of 23/12/2026, which also holds thirteen modules merged after that tag (chapter I section 5.1); the objectives and the demonstration concern only the tagged version.

| Objective | Target | Result | Status (met / partly / not met) | Evidence |
|---|---|---|---|---|
| OBJ-01 Never sell a place beyond the quota at the registration peak | 0 places oversold and 0 server errors with 1,000 students applying together for 500 places | 500 places sold, 0 oversold, 0 server errors (11/12/2026, on the version after slice 11). On the version of 15/12/2026 (`8d35b36`) the test reached 600 students, again with exactly 500 places sold (15/12/2026) | Met | NFR-02, TC-212; `docs/k6/BAO-CAO-DANG-KY.md` |
| OBJ-02 Answer the registration step fast enough at the peak | 95th percentile ≤ 1,000 ms at 1,000 virtual students | 1,658 ms at 1,000 students and 329 ms at 600 (11/12/2026, on the version after slice 11); an earlier run of the same day gave about 2.3 s at 1,000. Four repeats on the version of 15/12/2026 (`8d35b36`) stopped before 1,000 students; at 600 the result was 332 ms | **Not met** | NFR-01, TC-211; `docs/k6/BAO-CAO-DANG-KY.md`; limitation 1 in section 2 |
| OBJ-03 Confirm payments without staff action | 100% of transfers with the right content settle their invoice; 0 recorded twice | All tests of the bank webhook pass: the invoice is settled, and a transfer reported again is not recorded twice. No real transfer is part of the tests | Met | `WebhookIT`, `PaymentIT`; DS-01a |
| OBJ-04 Make every end-of-stay charge traceable and detect tampering | All edits, deletions and changed photos found; 50,000 entries checked in < 5 s | Every change made by the tests was found; the 50,000-entry check passes its 5 s limit | Met | NFR-06, TC-216; `AuditCheckIT`, `AuditCheckPerfIT`; DS-03a, DS-03b |
| OBJ-05 Run the four core workflows end to end on their dates | All steps of the demonstration script, within 20 minutes | All steps run from fresh demonstration data; 8 of 8 scenarios passed. An AI agent went through the script in about 16 minutes without narration (15/12/2026); step 4 is only spoken and was skipped. The 20 minutes are not confirmed: with narration the script is planned for about 19 minutes and has not been timed with a presenter | Partly | `DemoScriptIT`; `docs/demo/chay-thu-lat-31.md`; chapter VI section 6 |

Table: Objectives and measured results

**Fallback for the demonstration.** If the live demonstration of OBJ-05 cannot run because the server or the network fails during the defence, a video of the demonstration script is shown instead. It was recorded on 20/12/2026 on a development computer with the demonstration data, by a script that runs all 12 steps in the browser (`scripts/demo-video/`). It lasts 16.5 minutes, has a caption for each step and no sound. It differs from the script in three places: the student steps are shown on the web application only, not on the Android app, so step 10 uses the second way of the script, advancing the clock three days; the sign-in codes are read from the test mail server of the development computer and shown in a corner of the screen; and step 5 shows no AI explanation, because the recording computer had no key for the AI service. The video file is not in the repository; the project Leader keeps a copy on Google Drive.
<!-- src: docs/demo/kich-ban-demo.md mục "Dự phòng" (PR #78); scripts/demo-video/README.md; video docs/demo/video/campusstay-demo.mp4 bị gitignore, chưa có link Drive nên không ghi link. -->

## 2. Limitations & Future Work

| Limitation | Category | Impact | Priority | Next step |
|---|---|---|---|---|
| 1. The registration step is too slow when 1,000 students apply within ten seconds (OBJ-02). The two CPU cores of the server were fully used at that load | Technology | Some students wait two seconds or more at the opening; no place is oversold and no request fails. The target holds up to 600 students | High | Move the server to 4 vCPU, count only the requested room type and gender while the quota lock is held, then repeat the 1,000-student test from a stable network |
| 2. No student or dormitory staff member has tested the system. The eight scenarios were run by an AI agent through the browser (chapter VI section 6) | Testing | The workflows are known to run as designed; it is not known whether real users find them clear, or whether a front desk could work with them at the start of a term | High | Acceptance test of the eight scenarios with dormitory staff and students, with their problems recorded as defects, before any real use |
| 3. The quality of the AI explanation was checked once, by hand, on 10 rooms of the demonstration data (AI-01, chapter III section 4.6). Only `claude-opus-5-5` met the threshold; `claude-sonnet-5-5` and `claude-haiku-5-5` did not. The automated tests use a local stand-in | Data | A change of model, prompt or survey could make explanations contradict the answers without any automated test noticing. Allocation is not affected, because the explanation is written after the result and changes nothing | Medium | Keep `AI_MODEL` at `claude-opus-5-5`, and repeat the 10-room check by hand after any change of model, prompt or survey questions |
| 4. The thirteen modules added after `v3.0.0` are not deployed and no user has tried them. Reconciliation has been tested with made-up bank statements only, and the AI comment on the forecast with a stand-in only | Testing | The layout of a real bank file may be refused, and the wording of a real comment is not known. The running system is not affected | High | Read one real statement and ask for one real comment on a test copy, then deploy the modules after the defence with a backup taken first |
| 5. The forecast is a formula on a few past terms. The new campus has no history, so its first figures are entered by hand | Data | The forecast is rough: its confidence is shown as low or medium, never high | Medium | Compare the forecast with the real figures after each term; the page already does so for past terms |

Table: Limitations and next steps

## 3. AI Usage Statement

Most of the writing in this project was done by an AI coding assistant under the direction of the team. Specifications, code, tests, diagrams and reports were written in sessions of Claude Code; people gave the sources, chose among the options, approved each specification, looked at the screens and merged. **The percentages are estimates by the team, not measurements.** They are the same as in chapter II section 8.

| Work item | AI tool | Extent of use (estimate) | Verified by |
|---|---|---|---|
| Requirements and business rules | Claude Code | 70%: drafts the text | Lê Thành Minh Trung, who supplied the sources and decided every rule, threshold and scope item |
| System and database design | Claude Code | 85%: proposes options and writes the design | Lê Thành Minh Trung, who chose the option and approved the specification |
| Backend, web and Android code | Claude Code | 95% | Lê Thành Minh Trung, who checked the screens, did three of the checks of the app on a phone and merged |
| Tests and load tests | Claude Code | 95%: writes and runs them | Lê Thành Minh Trung, who approved the thresholds before measuring and permitted each run on the server |
| Diagrams, reports and slides | Claude Code | 90% | Lê Thành Minh Trung, who set the format and read the Word files |
| Code review | Claude Code, in a separate review session | 90% | Lê Thành Minh Trung, who decided whether to merge |
| Deployment and operation | Claude Code | 70% | Lê Thành Minh Trung, who bought the server and the domain, keeps the keys and passwords, and permitted each update |

Table: AI used to build the project

AI inside the product is a separate matter:

| Product feature | AI service | What it does | What stays with people and rules |
|---|---|---|---|
| AI-01 Explain a room match | Claude API, model `claude-opus-5-5` (about 0.02 USD a room) | Writes a short explanation of why the students of one previewed room match, from anonymous survey answers | The allocation algorithm does not use AI, and the dorm manager decides whether to commit |
| AI-02 Comment on the forecast (after `v3.0.0`) | Claude API, same model | Writes a short comment on the forecast of the next term, from totals only | A formula computes every figure; a comment with a number that is not in the data is dropped. Not yet checked with the real service |

Table: AI inside the product

**Differences from the policy.** Chapter II section 8 says that the output is checked by automated checks on GitHub and by pull request review. In practice:

- No pull request has a review by a person recorded on GitHub: the 76 pull requests merged up to PR #76 (20/12/2026) have 0 reviews, and neither do the 19 merged after it up to PR #95 (23/12/2026). Most branches were reviewed by a separate AI session, but not every pull request records such a review. A person decided to merge.
- On 15/12/2026 the automated checks on GitHub did not start because of a failed account payment, and PR #51 to #59 were merged without them. Each of these pull requests records the checks run on the development machine for the parts it changed; those with only documents ran only the tests of the report tool. The checks started again on 16/12/2026 (RUN-19) and passed on the final product code (chapter VI section 3.1, RUN-20).
- The manual test cases and the demonstration scenarios of chapter VI were run by an AI agent through the browser, not by a person. Most checks of the Android app on a phone (`docs/demo/thu-app-1.3.0.md`) were also run by the AI agent over a USB cable.

**What the team must be able to explain.** Whatever the tool wrote, the team answers for it. The parts it must be able to explain without help are the business rules and their sources (chapter III section 3), the room allocation algorithm and the compatibility score (chapter V section 3.3), the way money moves from an invoice to a bank transfer, a refund or a debt (chapter III sections 4.1 and 4.4), and the data model (chapter V section 2).

## 4. Individual Contribution

The figures were taken on 20/12/2026 from `main` at `d96819f`, the merge of PR #76, the same point as chapter II section 3, with `git rev-list --count` for commits and the GitHub command line (`gh pr list`, `gh issue list`) for the rest. Every commit and pull request was made with one account, `tisou47`, so **the repository cannot separate the contribution of each member**. The table gives the figures of the account and does not divide them among the members. Chapter II section 4 names the Leader as the person accountable for each work item; it is not a record of who did the work. By 23/12/2026, at `a08c28d`, the merge of PR #95, the account had 744 commits, of which 111 are merges, and 95 merged pull requests.
<!-- src (20/12/2026): git rev-list --count d96819f → 573; --no-merges → 493; --merges → 80; gh pr list --state merged --limit 200 --json number,reviews → #1–#76 có 76 PR tới d96819f, 0 review (cả #77, #78 sau mốc cũng 0); gh issue list --state all → 0; git shortlog -sne d96819f → một tác giả. Leader 15/12/2026: không cung cấp phần việc từng người (K2). -->

| Member | Main areas | Commits | PRs merged | PRs reviewed | Issues closed |
|------------------------------|------------------|--------------|------------|-------------|----------------|
| Lê Thành Minh Trung, Nguyễn Xuân Lộc, Trần Võ Quang Duy, Võ Minh Luân (one account, `tisou47`) | Not separated by the repository | 573, of which 80 are merges (493 without merges, as in chapter II section 3) | 76 | 0 | 0 (the issue tracker is not used) |

Table: Contribution recorded by the repository

## 5. Acceptance Record

Not applicable: the project has no customer or partner who accepts the product.

# References

Sources are numbered in IEEE style; the last sentence of each entry says where this report uses it.

[1] FPT University, *Cẩm nang Ký túc xá Đại học FPT – Campus Hòa Lạc* [FPT University Dormitory Handbook, Hòa Lạc campus]. Accessed: Dec. 15, 2026. [Online]. Available: https://cdn.fpt.edu.vn/api/cdn/1996_HEuHPZksrToqmM9Gnby-qPWNPwHp7QnMQdBof-zHQm8.pdf. Used in chapter I section 3 and chapter III section 3.

[2] K. Wiegers and J. Beatty, *Software Requirements*, 3rd ed. Redmond, WA, USA: Microsoft Press, 2013. Used in chapter I section 9 and chapter III section 3.

[3] *Systems and software engineering — Systems and software Quality Requirements and Evaluation (SQuaRE) — Product quality model*, ISO/IEC 25010:2023, 2023. Used in chapter I section 9 and chapter III section 7.

[4] *Software, systems and enterprise — Architecture description*, ISO/IEC/IEEE 42010:2022, 2022. Used in chapter V section 1.

[5] Object Management Group, *OMG Unified Modeling Language (OMG UML), Version 2.5.1*, Dec. 2017. Accessed: Dec. 15, 2026. [Online]. Available: https://www.omg.org/spec/UML/2.5.1. Used in chapter I section 9 and for the diagrams of chapters III and V.

[6] International Software Testing Qualifications Board, *Certified Tester Foundation Level Syllabus*, v4.0. Accessed: Dec. 15, 2026. [Online]. Available: https://istqb.org/certifications/certified-tester-foundation-level-ctfl-v4-0/. Used in chapter I section 9 and chapter VI section 1.2.
