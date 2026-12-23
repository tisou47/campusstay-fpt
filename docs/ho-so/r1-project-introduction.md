---
report: 1
title: Project Introduction
campus: Ho Chi Minh City
date: December 2026
---

<!-- Nguồn viết: phiếu đăng ký FA26SE260 (docs/SEP490_template/Phieu_FA26SE260.docx ở checkout chính, không commit), thiết kế tổng thể docs/superpowers/specs/2026-12-09-campusstay-fpt-design.md, thiết kế v2 và giai đoạn 1–3 của phiên bản 3, docs/BAN-GIAO-V1.md, docs/BAN-GIAO-V2.md, Report 3. Không ghi email, số điện thoại. -->

## Record of Changes

| Date | A*M, D | In charge | Change Description |
|---|---|---|---|
| 15/12/2026 | A | Lê Thành Minh Trung | First version, written from the approved register and the system as built (CampusStay 3.0) |
| 15/12/2026 | M | Lê Thành Minh Trung | Added the AI explanation of room matches (EI-10) |
| 15/12/2026 | M | Lê Thành Minh Trung | Tag of the defence version in section 7; Spring Boot version corrected in section 9 |
| 16/12/2026 | M | Lê Thành Minh Trung | The repository is public |
| 20/12/2026 | M | Lê Thành Minh Trung | Tag v3.0.0 set on 20/12/2026 on commit 85c5591 (section 7) |
| 20/12/2026 | M | Lê Thành Minh Trung | Checked against the course guideline, Reports 2–6 and the code: short name of the context diagram; AI service in the scope, work package WP2 and section 9 (model claude-opus-5-5, about 0.02 USD a room, AI-01 met on 19/12/2026); AI use declared in section 2; app build number 1.3.0+5; "Leader decisions" in section 10 |
| 21/12/2026 | M | Lê Thành Minh Trung | Tag v3.0.0 set again on 21/12/2026 on the merge commit of PR #81, after the review of Reports 1–7 and the slides (section 7) |
| 23/12/2026 | M | Lê Thành Minh Trung | Thirteen modules added on the main branch after tag v3.0.0: scope (section 5), external interfaces EI-11 to EI-13, work package WP7, second use of AI (section 9), register items now built (section 10). Tag v3.0.0 stays the defence version |
| 23/12/2026 | M | Lê Thành Minh Trung | The separate accountant role is removed; the dorm manager takes over all its functions (sections 4, 5 and 10, context diagram) |

## 1. Project Information

| Field | Value |
|---|---|
| Project name (English) | CampusStay FPT – Dormitory Registration and Room-Scheduling Management System for FPT University's Tân Uyên Campus, Binh Duong |
| Project name (Vietnamese) | CampusStay FPT – Hệ thống quản lý đăng ký ký túc xá và sắp xếp phòng tại cơ sở Tân Uyên (Bình Dương) của Đại học FPT |
| Project code | FA26SE260 |
| Group name / Class / Semester | FA26SE260 / Software Engineering (SE) / Fall 2026, duration 09/2026 – 03/2027 as registered |
| Software type (web, mobile, desktop, AI-enabled) | Web application for staff and students, AI-enabled (explains room matches to the manager and comments on the forecast of the next term); Android application for students |
| Repository link | https://github.com/tisou47/campusstay-fpt (public since 16/12/2026) |
| Running system link | https://campusstay.bid (demonstration data); Android installer at https://campusstay.bid/app/campusstay.apk |
| Document folder link | https://github.com/tisou47/campusstay-fpt/tree/main/docs/ho-so (sources and generated Word files of the seven reports) |

Table: Project information

## 2. Project Team

The supervisor is Thân Thị Ngọc Vân (lecturer). The members and their roles are those of the approved register. The register does not assign a main area to each member, so the table has no such column; responsibilities for each work item are in Report 2 section 4.

| Full name | Student code | Role |
|---|---|---|
| Lê Thành Minh Trung | SE183752 | Leader |
| Nguyễn Xuân Lộc | SE183782 | Member |
| Trần Võ Quang Duy | SE182146 | Member |
| Võ Minh Luân | SE182794 | Member |

Table: Project team

An AI coding assistant, Claude Code, drafted most of the specifications, code, tests and reports, including this one, under the policy of Report 2 section 8; the Leader reviewed and approved each piece.

## 3. Context & Problem Statement

FPT University is building the FPT Education Complex in Thái Hòa Ward, Tân Uyên City, Bình Dương. According to the approved register, the site covers over 84,000 m² with about 130,000 m² of floor area, including dormitories, and is planned to serve up to 4,000 learners; dormitory operation is expected to begin around Q3 2026 with the first resident students in 2027. As a new campus it has no paper process to migrate from, but it also has no digital system for dormitory registration, room and bed assignment, billing and the stay itself. The dormitory follows the FPT University Dormitory Handbook (Report 3, constraint C-01): students apply each term, pay the term fee, receive a bed, sign an inspection of the room at check-in and check-out, pay for damage and for electricity and water used over the allowance, and can lose the right to stay through violations.

The problems below are the ones the system addresses. The evidence is the register and the dormitory rules; the team did not run a survey, so no survey figures are given.

| ID | Problem | Cause | Impact | Evidence |
|------|----------|------------|------------|------------|
| PB-01 | Registration and room allocation for a new dormitory have no system | The campus is new; the central student system does not handle dormitory places, and international housing platforms are costly to license | When registration opens, many students apply for a limited number of beds at once; without a single queue and quota, beds can be promised twice and allocation by hand takes the staff days | Register 3.2 a): up to 4,000 learners, "does not yet have a dedicated digital system"; the Handbook requires one active application per student and renewal of the same bed (BR-DK-01, BR-DK-03) |
| PB-02 | Term fees and refunds by bank transfer are hard to reconcile | Students transfer money with free-text content; refunds are paid outside any system | Payments cannot be matched to invoices quickly, a late payment may take a bed that was released, and students cannot see whether they will get money back | Register 3.2 c): fees are paid with a VietQR-compatible method; the Handbook's rules on refunds when leaving (BR-HOAN-03) and the no-deposit policy (BR-TT-03) |
| PB-03 | Charges at the end of a stay are disputed | Room condition, damage to shared items and utility usage are recorded on paper and shared among roommates by hand | Students dispute damage and utility shares, and the dormitory cannot show what was recorded at check-in | The Handbook's rules on inspection records, compensation at replacement price and the per-room utility allowance (BR-NP-03, BR-BT-01, BR-DN-02) |
| PB-04 | Dormitory rules depend on dates and are easy to apply late | Holds, check-in windows, no-shows, overstays and debt reminders all depend on the calendar of the term | Staff miss deadlines, beds stay blocked by students who never come, and students who left keep unpaid bills | The Handbook's term calendar and the rules on no-shows and overstay (BR-NP-02, BR-NP-08) |

Table: Problems

The context diagram shows what CampusStay exchanges with the people and systems around it. Each arrow is one row of the external interfaces in Report 3 section 6, named by its identifier. Screen-level data of each role (applications, decisions, settings) is specified by screen in Report 3 section 5.

![Context diagram | CampusStay receives student lists, meter readings, photos and bank transfers, and sends mail, push notices, QR requests, CSV lists, a file of personal data to its student, and anonymous figures to the AI service, which returns explanations and comments; each arrow belongs to one interface EI-01 to EI-13.](../diagrams/r1-context.png)

## 4. Proposed Solution

CampusStay is a dormitory management system with a web application for staff and students and an Android application for students. It keeps one quota per room type and gender, takes payments by VietQR with automatic confirmation from the bank, allocates rooms from a preview the manager confirms, records every check-in and check-out with photos, bills utilities once per term and runs the date rules by itself every minute.

| Problem | Solution | Expected value |
|---------|--------------------------|--------------------|
| PB-01 | Online registration and renewal with a quota per room type and gender and a hold for unpaid applications; automatic allocation by groups and compatibility, previewed before it is committed | A bed is never promised twice; the manager allocates a whole term in one preview and one confirmation |
| PB-02 | One invoice per charge with a VietQR code whose content is the invoice code; SePay reports each transfer and the system matches it; a refund queue that students can follow | Payments confirm themselves as soon as the bank reports them; the manager only handles transfers that match nothing; students see each refund step |
| PB-03 | Inspection records with photos at check-in and check-out, damage split by rule, a checkout statement the student accepts or disputes, utilities billed per room over the allowance and split by nights stayed | Every charge has a record and a rule behind it; disputes are decided once by the manager with a reason |
| PB-04 | Scheduled jobs on a business clock: expire holds, move term status, mark no-shows and overstays, settle unanswered statements, remind debtors | Date rules apply on time without staff action; the demonstration can move the clock forward |

Table: Solution for each problem

## 5. Scope

### 5.1 Functional Scope

All groups below are built. Those marked MVP and the AI explanation are in the defence version, tag `v3.0.0`. Those marked "Extension, after `v3.0.0`" were added to the main branch on 22/12 and 23/12/2026; they are tested automatically but are not deployed on the running system and are not part of the demonstration script. The core workflows WF-01 to WF-04 are the steps of the demonstration; all workflows are defined in Report 3 section 4.1.

| Feature group | Actor | Core workflow | MVP / Extension |
|---|---|---|---|
| Registration, renewal, roommate groups, VietQR payment and payment matching | Student, Dorm manager, SePay | WF-01 Register for a dorm bed and pay the term fee | MVP |
| Room allocation: preview, commit, manual assignment | Dorm manager | WF-02 Allocate rooms for a term | MVP |
| Check-in, room transfer, check-out, damage, disputes, overstay and refunds, in the web and the app | Dorm staff, Dorm manager, Student | WF-03 Check in, change room, check out and settle | MVP |
| Meter readings, term utility billing, debts and write-off | Dorm staff, Dorm manager | WF-04 Bill utilities and track debt | MVP |
| Buildings, rooms, terms and prices; student import; credit score; staff accounts; settings; audit log; dashboard | Dorm manager, System administrator | — | MVP |
| AI explanation of roommate matching | Dorm manager, AI service (Claude API) | WF-02 Allocate rooms for a term | Extension |
| Repair tickets, staff buildings and shifts, automatic assignment of tickets | Student, Dorm staff, Dorm manager | WF-05 Repair | Extension, after `v3.0.0` |
| Asset register of each room, scheduled room checks | Dorm staff, Dorm manager | WF-06 Room check | Extension, after `v3.0.0` |
| Bank transfer reported by the student, reconciliation with a bank statement | Student, Dorm manager | WF-07 Report a transfer and reconcile | Extension, after `v3.0.0` |
| Room change and bed swap requested by students, termination of a stay by the manager | Student, Dorm manager, Dorm staff | WF-08 Change during the term | Extension, after `v3.0.0` |
| Second registration round and late check-in | Student, Dorm manager, Dorm staff | WF-01, WF-03 | Extension, after `v3.0.0` |
| Announcements; privacy notice, own data file and erasure; family day with guest list | Student, Dorm manager, Dorm staff | — | Extension, after `v3.0.0` |
| Forecast of the next term with an AI comment | Dorm manager, AI service (Claude API) | — | Extension, after `v3.0.0` |

Table: Functional scope

### 5.2 Quality Requirements Summary

The thresholds and results are in Report 3 section 7.

- **Correctness under load:** registration opens for a whole cohort at once, so no place may be sold beyond the quota however many students apply together (NFR-02).
- **Performance efficiency:** the registration step must answer quickly during that peak (NFR-01).
- **Security:** student sign-in by one-time code, staff sessions that end when an account is locked, and checks that each role and each student only reach their own data (NFR-03 to NFR-05).
- **Integrity of records:** money and inspection decisions must be traceable, so any change to the audit log or to an inspection photo must be detected (NFR-06).
- **Compatibility:** the Android application cannot be updated remotely, so the server interface it uses may only gain fields (constraint C-04).

### 5.3 Limitations & Exclusions

| Not built | Reason |
|---|---|
| Choosing a specific room or bed, and room photos or floor plans for students | Beds are given by allocation so that groups and compatibility can be respected; students choose the room type |
| Digital housing contract | The dormitory has no contract template; the rules are accepted by registering |
| SMS notices | Email and push notifications cover every notice without a paid SMS gateway |
| Eligibility rules by year, programme or distance; turnover reports | Eligibility follows the Handbook (studying status and credit score); the dashboard shows occupancy, revenue and debts of the current terms |
| Daily visitors, curfew, absence and parking | Outside the scope; guests are handled only on a family day |
| Automatic download of the bank statement | The manager uploads the file, so that the comparison does not depend on SePay |
| Live connection to the university's student information system | No access was available; students are imported from CSV or Excel files (EI-06) |
| Card or cash payment, tuition fees | The dormitory takes bank transfers only (C-05); tuition is outside the dormitory |
| iOS application | Android only (C-03) |
| Use by the real dormitory | The running system holds demonstration data; the dormitory has not yet given real prices and settings |

Table: Limitations and exclusions

## 6. Project Objectives

Each objective is checked again in the Final Report section VIII.1.

| ID | Objective | Linked problem | Metric | Target | How measured |
|---|---|---|---|---|---|
| OBJ-01 | Never sell a place beyond the quota at the registration peak | PB-01 | Places sold beyond the quota; server errors | 0 and 0 with 1,000 students applying together for 500 places | k6 load test on the production server with database checks after each step (`docs/k6/BAO-CAO-DANG-KY.md`) |
| OBJ-02 | Answer the registration step fast enough at the peak | PB-01 | 95th percentile response time of the create-application step | ≤ 1,000 ms at 1,000 virtual students | Same k6 run (NFR-01) |
| OBJ-03 | Confirm payments without staff action | PB-02 | Share of transfers with the right content that settle their invoice automatically; transfers recorded twice | 100% and 0 | Integration tests of the SePay webhook (`WebhookIT`, `PaymentIT`) on every build |
| OBJ-04 | Make every end-of-stay charge traceable and detect tampering | PB-03 | Edits, deletions and changed photos found by the audit check; time to check 50,000 entries | All found; < 5 s | Integration tests `AuditCheckIT`, `AuditCheckPerfIT`; step 12 of the demonstration |
| OBJ-05 | Run the four core workflows end to end on their dates | PB-01, PB-02, PB-03, PB-04 | Steps of the demonstration script that run from fresh demonstration data | All steps, within 20 minutes | `DemoScriptIT` on every build; rehearsal of `docs/demo/kich-ban-demo.md` |

Table: Project objectives

## 7. Deliverables

| Deliverable | Format | Location | Due |
|---|---|---|---|
| Source code of the backend, web application and Android application | Git repository | https://github.com/tisou47/campusstay-fpt | Tag `v3.0.0` (21/12/2026, the merge commit of PR #81, after the review of Reports 1–7 and the slides), the defence version; earlier releases `v1.0.0` (10/12/2026) and `v2.0.0` (13/12/2026) |
| Running system with demonstration data | Web site | https://campusstay.bid | Running since 11/12/2026 |
| Android application for students | APK installer | https://campusstay.bid/app/campusstay.apk | Version 1.3.0 (build 5, `1.3.0+5`), built in slice 30 (14/12/2026) |
| Deployment package | Docker Compose files and scripts | `docker-compose.prod.yml`, `deploy/` in the repository | With the source code |
| Modules added after the defence version | Git repository | `main` branch, pull requests #83 to #95 | Merged on 22/12 and 23/12/2026; not tagged and not deployed |
| Automated tests and load tests | JUnit, Vitest, Flutter tests; k6 scripts | `backend/src/test`, `frontend/src`, `mobile/test`, `loadtest/` | With the source code |
| Reports 1 to 7 | Word (`.docx`) generated from Markdown | `docs/ho-so/xuat/` in the repository | Before the defence |
| Defence slides | PowerPoint (`.pptx`) on the course template | `docs/ho-so/xuat/SEP490_Presentation.pptx` in the repository | Before the defence |

Table: Deliverables

## 8. Work Packages

| Package | Goal | Output | Lead |
|---|---|---|---|
| WP1 Registration and payment | Students register, renew and pay; transfers settle invoices (WF-01) | Registration, quota, holds, invoices, VietQR, SePay webhook, refund queue | Lê Thành Minh Trung |
| WP2 Allocation | The manager allocates a term from a preview (WF-02) | Allocation engine, preview and commit, manual assignment, result emails, AI explanation of each previewed room | Lê Thành Minh Trung |
| WP3 Stay and check-out | Students check in and out with records and settle (WF-03) | Check-in and check-out on web and app, inspections with photos, transfers, damage split, disputes, overstay, refund tracking | Lê Thành Minh Trung |
| WP4 Utilities and debt | Utilities are billed once per term and debts are followed (WF-04) | Meter readings, utility runs, debt list, reminders, write-off, dashboard | Lê Thành Minh Trung |
| WP5 Platform and operation | The system is secure, observable and running | Sign-in, staff accounts, credit score, audit log, scheduled jobs, design system and screens, deployment on the server, backups, Android releases | Lê Thành Minh Trung |
| WP6 Demonstration and reports | The committee can see and verify the work | Demonstration script, load test reports, Reports 1–7 | Lê Thành Minh Trung |
| WP7 Modules after `v3.0.0` | The dormitory is run between check-in and check-out in the same system | Repair, room change, announcements, termination, asset register, room checks, second round and late check-in, transfer reports, privacy, family day, staff shifts, forecast, bank reconciliation | Lê Thành Minh Trung |

Table: Work packages

## 9. Applied Theory & Practice

- Apply Spring Boot 4 with Java 21 and PostgreSQL 16 to the backend REST API, with Flyway migrations for the database schema.
- Apply React with TypeScript and Ant Design to the staff and student web application.
- Apply Flutter to the student Android application.
- Apply a rule-based allocation engine to room assignment: earlier payment first, roommate groups kept together, single students matched by a weighted compatibility score (BR-XP-01, BR-XP-02).
- Apply VietQR codes and the SePay bank webhook to fee collection.
- Apply a large language model, the Claude API with the model `claude-opus-5-5`, to a written explanation of each previewed room match, sending only anonymous survey answers, pair scores and whether a pair shares cohort and major; it costs about 0.02 USD a room and met its quality threshold on 10 of 10 rooms on 19/12/2026 (AI-01, EI-10).
- Apply the same service to a short comment on the forecast of the next term. The figures come from a formula on past terms, not from the AI; only totals are sent, and a comment with a number that is not in the data is dropped (AI-02, EI-11). It has been tested with a stand-in, not yet with the real service.
- Apply SMTP email and Firebase Cloud Messaging to resident communications.
- Apply Docker Compose, nginx and a Cloudflare Tunnel to deployment, with nightly backups.
- Apply Wiegers' requirements practice, ISO/IEC 25010 and UML to Reports 1–4, and ISTQB test levels to Report 5.

## 10. Changes from Approved Register

The register was approved before the requirements were analysed; the scope changed as the dormitory rules were studied. The supervisor's agreement to each change is not recorded in the repository, so no date is given here.

| Register item | Original content | New content | Reason |
|---|---|---|---|
| 3.2 b) System actors | Student, dormitory staff, administrator | Student, dorm staff, dorm manager, system administrator, with a permission per role | Front-desk work, money and allocation decisions, and staff accounts are handled by different people (Report 3 section 2) |
| 3.2 c) Student: browse rooms with photos or floor plans, select a room or bed | Students choose a room or bed | Students choose a room type; beds are given by allocation | Allocation keeps roommate groups together and matches compatibility |
| 3.2 c) Student: request a roommate | Search for and request a roommate | Roommate group with a shared group code | Simpler and enforced in one room |
| 3.2 c) Student: digital housing contract | Contract received with the assignment | Not built | No contract template from the dormitory |
| 3.2 c) Student and staff: maintenance requests | Submit and track maintenance requests; schedule maintenance | Built after `v3.0.0`: students report damage with photos and follow the ticket; staff take or are given it by building and shift; room checks are scheduled. Beds can be locked for maintenance | Left out of the defence version as outside the core workflows, then added (PR #83, #88, #93) |
| 3.2 c) Staff: approve or reject applications | Review each application | No manual approval: eligibility, quota and payment decide | Rules of the Handbook are applied automatically |
| 3.2 c) Staff: communicate by SMS | In-app, email or SMS | In-app list, email and push notifications | No SMS gateway |
| 3.2 c) Administrator: eligibility by year, programme or distance | Configurable eligibility rules | Studying status and a credit score with a minimum to register | Follows the Handbook |
| 3.2 c) Administrator: reports and forecasts | Occupancy, revenue and turnover reports; occupancy forecast | Dashboard with occupancy, revenue of the term and debts; CSV of debts and refunds. After `v3.0.0`, a forecast of occupancy and room revenue of the next term; no turnover report | The new campus has no history, so the manager can enter totals of past terms by hand, with their source (PR #94) |
| 3.2 c), d) Integration with the student information system | Live integration for enrollment | Import of CSV or Excel files behind an interface that a live connection can replace | No access to the central system |
| 3.2 c) Billing | Dormitory fee invoice | Term fee with no deposit; damage, overstay, room price difference and utilities billed once per term | Leader decisions of 13/12/2026 following the Handbook (BR-TT-03, BR-DN-02) |
| Added | — | Inspection records with photos, damage split and disputes, overstay, refund tracking, credit score, tamper-evident audit log, demonstration clock | Needed to apply the Handbook and to make charges traceable |
| Added after `v3.0.0` | — | Room change and swap requests, announcements, termination, asset register, second round, late check-in, transfer reports, bank reconciliation, personal data requests, family day | Compared with the operation of a dormitory, these steps were still done outside the system |

Table: Changes from the approved register
