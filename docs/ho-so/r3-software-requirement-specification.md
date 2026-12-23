---
report: 3
title: Software Requirement Specification
campus: Ho Chi Minh City
date: December 2026
---

<!-- Nguồn viết: code tại nhánh main (v3), docs/nghiep-vu/quy-tac.md, docs/demo/kich-ban-demo.md. Đường dẫn code tính từ backend/src/main/java/vn/edu/fpt/campusstay/. -->
<!-- Cơ sở trên bìa (campus) chờ nhóm xác nhận: dòng T08 trong CAN-NHOM-DIEN.md. -->

## Record of Changes

| Date | A*M, D | In charge | Change Description |
|---|---|---|---|
| 15/12/2026 | A | Lê Thành Minh Trung | First version, written from the code of CampusStay 3.0 and the business rule catalogue |
| 15/12/2026 | M | Lê Thành Minh Trung | Added the AI explanation (AI-01, BR-XP-08, FR-49, EI-10); students may simulate a transfer only for their own invoice (BR-TT-10, FR-47) |
| 15/12/2026 | M | Lê Thành Minh Trung | Thresholds of NFR-07 and NFR-08 committed before the measurement; NFR-08 covers check-in in the app |
| 15/12/2026 | M | Lê Thành Minh Trung | Results of NFR-07 and NFR-08 measured on the production server; the test computer used a mobile phone connection |
| 19/12/2026 | M | Lê Thành Minh Trung | AI-01 measured on the production server: the model `claude-opus-5-5` meets the threshold (10 of 10 rooms, 5.5 to 8.5 s); the survey answers sent to the AI now carry their meaning |
| 20/12/2026 | M | Lê Thành Minh Trung | Booking transitions: the leave reason is needed only when leaving before the term ends; caption of the no-show workflow follows the default no-show refund of 0% |
| 20/12/2026 | M | Lê Thành Minh Trung | External interfaces EI-06 and EI-08 name the staff who exchange the file: dorm manager or super admin import the student list, the accountant exports the refund list |
| 23/12/2026 | A | Lê Thành Minh Trung | This version describes the main branch after v3.0.0: the thirteen modules added after the submission (WF-05 to WF-08, BR-DK-09 to BR-DB-10, UC-32 to UC-59, FR-50 to FR-79, TR-67 to TR-101, NS-13 to NS-20, AI-02, UI-41 to UI-58, EI-11 to EI-13). The submitted v3.0.0 stays unchanged at its tag |

## 1. Introduction

### 1.1 Purpose

This document specifies the requirements of CampusStay, the dormitory management system of the FPT University campus at Tân Uyên. It states who uses the system, the business rules it enforces, the workflows and use cases it supports, the functional and quality requirements, and the screens. Every requirement has an identifier so that the design (Report 4) and the tests (Report 5) can trace back to it.

The requirements describe the system as built: they were written from the source code and the business rule catalogue that the team keeps with the code, not from an earlier plan. Where the code and a rule disagree, the difference is recorded in section 3 and in the team's issue list.

### 1.2 Scope

The scope, the core workflows WF-01 to WF-04 and the items left out are defined in Report 1 section 5. In short, CampusStay covers one dormitory term from end to end: students register or renew and pay by bank transfer, the manager allocates rooms, staff check students in and out with an inspection record, utilities are billed once per term, and accountants follow refunds and debts. A web application serves staff and students; an Android application serves students.

After the v3.0.0 submission thirteen modules were added to the main branch: maintenance requests, room change and bed swap, announcements, leave decisions during the term, the room asset register, scheduled room checks, the second registration round and late check-in, payment reports, privacy, family days, staff buildings and shifts, the next-term forecast with an AI comment, and bank statement reconciliation. They add the workflows WF-05 to WF-08 (section 4.1). This part was done after the v3.0.0 submission and is not among the commitment items of Report 5; its requirements are all of priority Should. Every student function of these modules is in the student web and in the Android app; the staff functions are in the staff web only.

The context diagram is in Report 1 section 3.

### 1.3 Definitions

The table lists business terms only. The third column is the Vietnamese text shown on screen, so that readers can match this document to the application.

| Term | Definition | On-screen term (Vietnamese) |
|---|---|---|
| Term | A dormitory period (Spring, Summer or Fall) with a start date, an end date and a price for each room type. A booking always covers a whole term. | Kỳ học |
| Renewal window | The period, before new registration opens, in which a student who has a bed now can keep the same bed for the next term. | Gia hạn |
| New registration | An application for a bed by a student who is not renewing. | Đăng ký mới |
| Application | A student's request for a bed in one term. It holds a place in the quota until it is paid, expires or is cancelled. | Đơn đăng ký |
| Hold | The time an unpaid application keeps its place, `HOLD_HOURS` hours. | Đang giữ chỗ, chờ thanh toán |
| Quota | Beds still available for one room type and one gender in a term. | Suất |
| Roommate group | Up to one room of students who applied together with a shared group code and are placed in the same room. | Nhóm |
| Allocation run | One run of the room allocation for a room type and a gender: first a preview, then a commit. | Xếp phòng |
| Bed | One place in a room. A student holds a bed through a booking. | Giường |
| Booking | A student's stay on one bed in one term, from assignment to check-out. | Đang ở (and other statuses in section 4.4) |
| Invoice | A bill to one student: term fee, damage, overstay, room price difference or utilities. Its code is the bank transfer content. | Hóa đơn |
| Refund queue | Money the dormitory owes students. Accountants transfer it outside the system and mark each item as refunded. | Cần hoàn |
| Inspection record | The list of room items and their condition (good, damaged, missing) with photos, made at check-in and at check-out. | Biên bản nhận phòng, Biên bản trả phòng |
| Door code | The code of a room's door lock, shown only to the students staying in that room. | Mã cửa |
| Checkout statement | The money a student owes or is owed when leaving, sent for the student to accept or dispute. | Bảng kê trả phòng |
| Damage charge | The amount charged for one damaged or missing item; a shared item is split between the roommates. | Bồi thường |
| Dispute | A student's objection to the checkout statement or to their share of a damage charge, decided by the manager. | Khiếu nại |
| Overstay | A booking still in the room after the term end plus the grace period. | Quá hạn trả phòng |
| No-show | A booking whose student did not check in within `NO_SHOW_DAYS` days of the term start. | Không đến |
| Forced leave | A student who is reserved or dropped and must leave the bed. | Cần check-out bắt buộc |
| Credit score | Points that start at `CREDIT_START` and go down with each violation; a minimum is needed to register. | Điểm uy tín |
| Meter reading | The electricity and water meter values of one room for one month. | Chỉ số điện nước |
| Utility run | The utility billing of one term: open, preview, issue. | Điện nước theo kỳ |
| Debt | An unpaid invoice past its due date. | Công nợ |
| Write-off | Closing a debt that will not be collected, with a reason. | Xóa nợ |
| Audit log | The hash-chained record of sensitive actions. | Nhật ký kiểm toán |
| Business time | The clock the business rules run on. In the demo it can be moved forward; real time is unaffected. | Giờ demo |
| Maintenance ticket | A student's or a room check's report of something broken in a room, with a code `SC-000000`, handled by staff until it is confirmed fixed. | Phiếu sửa chữa |
| Room change request | A student's request to move to another bed, or an invitation to swap beds with another student, decided by the manager. | Đơn đổi phòng, hoán đổi giường |
| Announcement | A message posted by the manager to all students, students staying, or chosen buildings. | Bảng tin |
| Leave decision | The manager's decision that a staying student must leave the dormitory by a given day, for discipline or for a reason on the school's side. | Quyết định chấm dứt giữa kỳ |
| Asset register | The list of items each room and bed holds now, each with a code `TS-000000`, a condition and a history. | Sổ tài sản phòng |
| Room check run | One round of checking a fixed list of rooms against the asset register, opened by a check schedule. | Đợt kiểm tra phòng |
| Second round | A registration round after the term has started, for free beds only, with its own move-in day. | Đợt 2 |
| Late check-in | Permission to check in after the check-in deadline, on a day the manager approves. | Nhận phòng muộn |
| Payment report | A student's statement that an invoice was paid by bank transfer, checked by the accountant. | Báo đã chuyển khoản |
| Bank reconciliation | One comparison of a bank statement file with the transactions recorded for a range of days. | Đối soát |
| Difference | A statement line or a transaction that the reconciliation could not match: missing in the system, not in the bank, or amount differs. | Chỗ lệch |
| Erasure | Anonymising a student who asked for it: personal data are erased while money and stay records are kept. | Xóa dữ liệu (ẩn danh) |
| Family day | A day when students may receive registered relatives in chosen buildings, in time slots with limited places. | Ngày gia đình |
| Shift | A weekly working period of a staff member, used to give waiting maintenance tickets to the person on duty. | Ca trực |
| Forecast | The expected residents and fee income of the next term, computed by a fixed formula from past terms. | Dự báo kỳ tới |
| Past-term figures | Totals of a term that ended before the system was used, entered by hand with a source. | Số liệu kỳ cũ |

Table: Business terms

## 2. Actors & User Classes

Actors are roles, not people. The five human roles are the values of the `Role` enum; what each role may call is set in `SecurityConfig` and in the `@PreAuthorize` rules of each controller (permission matrix in section 4.3). The system also has external systems and one time actor.
<!-- src: grep "enum Role" auth/Role.java → STUDENT, DORM_STAFF, DORM_MANAGER, ACCOUNTANT, SUPER_ADMIN (5) -->
<!-- src: grep -rl "implements DailyJob\|implements InstantJob" backend/src/main/java | wc -l → 17 -->

| Actor | Type | Description | Goals | Frequency of use |
|---|---|---|---|---|
| Student (`STUDENT`) | Primary, human | A student of the campus who lives in, or wants a bed in, the dormitory. Signs in with student code and an email OTP on the web or the Android app. | Get a bed, pay, check in and out, see invoices, refunds, door code and credit score; report problems in the room, ask for a room change, register relatives for family days, manage own personal data. | Several times in each term: registration, payment, check-in, check-out. |
| Dorm staff (`DORM_STAFF`) | Primary, human | Front-desk staff of the dormitory. | Check students in and out, transfer beds, inspect rooms, enter meter readings, finish room tasks, repair reported problems, check rooms on schedule, let family day guests in and out. | Daily, most in the check-in and check-out weeks. |
| Dorm manager (`DORM_MANAGER`) | Primary, human | Manages the dormitory: terms, rooms, prices, allocation and decisions. | Set up terms, allocate rooms, decide disputes, record violations, change settings, decide room changes, late check-ins and erasure requests, post announcements, plan staff shifts, read the next-term forecast. | Weekly, daily around the start and end of a term. |
| Accountant (`ACCOUNTANT`) | Primary, human | Handles money for the dormitory. | Match bank transfers, pay refunds, issue utility bills, follow and write off debts, handle payment reports, reconcile the bank statement. | Weekly, daily in payment periods. |
| System administrator (`SUPER_ADMIN`) | Primary, human | Administers staff accounts. | Create staff accounts, assign roles, lock accounts, reset passwords, check the audit log. | When staff join or leave. |
| Email service (SMTP) | Secondary, external system | Delivers OTP codes, temporary passwords, allocation results and debt reminders. The development build uses Mailpit. | Receive mail from CampusStay. | On each OTP request and notice. |
| Firebase Cloud Messaging | Secondary, external system | Delivers push notifications to the Android app (`PushClient`). Without a key push is off and the in-app list still has every notice. | Receive push messages from CampusStay. | On each notice to a student. |
| SePay | Secondary, external system | Watches the dormitory bank account and calls the payment webhook with each incoming transfer, signed with a secret key (`SepayAdapter`). | Report incoming transfers. | On each bank transfer. |
| VietQR image service | Secondary, external system | Draws the QR code for a transfer; the server builds the image address with bank, account, amount and transfer content. | Return a QR image. | Each time an unpaid invoice is shown. |
| AI service (Claude API) | Secondary, external system | Writes a short explanation of why the students of one room match, from anonymous survey answers and scores (AI-01), and a comment on the next-term forecast from totals only (AI-02). Without a key both features are off. | Return an explanation or a comment. | When the manager asks about a room that has no saved explanation, or the manager or accountant asks for a comment on figures not commented before. |
| Scheduler (time) | Time actor | `JobScheduler` runs every 60 seconds. It runs the daily jobs once for each business day not yet done and the instant jobs on every run (section 4.5). | Expire holds, move term status, mark no-shows and overstays, send reminders, check the audit log. | Every minute. |

Table: Actors

Student data comes from a CSV or Excel file imported by staff (BR-TK-06). The code reads it through the `AcademicSystemPort` interface, which today is served by the imported data; there is no live connection to the university's academic system, so it is not an actor. Inspection photos are stored on the server's disk, not by an external service.

**Stakeholders who are not actors.** The Dormitory Management Board of the campus owns the dormitory rules; the catalogue follows the FPT University Dormitory Handbook until the board issues rules for Tân Uyên. The project supervisor reviews the work. Neither uses the system.

## 3. Business Rules

The rules below come from the team's business rule catalogue, in the same order and with the same codes. A code never changes; a withdrawn rule keeps its row. Values written as `NAME` are business settings that the manager or accountant can change on the Settings screen within allowed limits (BR-TK-07); the defaults in brackets are placeholders until the dormitory gives real values.
<!-- src: grep -c '^| BR-' docs/nghiep-vu/quy-tac.md → 149 -->

Type follows Wiegers: **Fact** (a true statement about the business), **Constraint** (limits what may happen), **Action enabler** (a condition that triggers an action), **Inference** (new knowledge derived from facts), **Computation** (a formula). Enforcement is **hard** when the system blocks or performs the action, **soft** when it depends on a person following a procedure or only warns.

Source: "FPT: Dormitory Handbook" is the FPT University Dormitory Handbook (Hòa Lạc campus); "FPT: Finance regulation 2022–2023" is the university's finance regulation of that school year; "Leader decision" gives the date on which the project Leader decided the rule; "Team-defined" is a rule the project team set itself, beyond what the university documents say.

| ID | Rule | Type | Source | Enforcement | Exceptions |
|---|---|---|---|---|---|
| BR-KY-01 | The year has three terms, Spring, Summer and Fall; each term has a start date, an end date and a price for each room type, and a booking covers the whole term. | Fact | FPT: Dormitory Handbook | hard | — |
| BR-KY-02 | A term ends on the 30th of its last month (Spring 30/4, Summer 30/8, Fall 30/12); staff enter the dates when they create the term. | Constraint | FPT: Dormitory Handbook · Leader decision 13/12/2026 | soft: the system does not check the dates | — |
| BR-KY-03 | The renewal window and the cancellation deadline for the next term close on the 20th of the last month of the current term; staff enter the dates when they open the term. | Constraint | Leader decision 13/12/2026 | soft: entered by staff | Demo data shortens the renewal window to 01/11–05/11 so that the demo fits one session. |
| BR-KY-04 | Each term has four dates, renewal open and close and new registration open and close; renewal comes before new registration, and a term opens for registration only when all four dates are set. | Constraint | Team-defined | hard | — |
| BR-KY-05 | A term only moves forward, DRAFT → OPEN → ACTIVE → CLOSED; the manager opens a term, the daily job moves it to ACTIVE from the start date and to CLOSED after the end date, and the manager may make either of these two moves earlier by hand. | Constraint | Leader decision 15/12/2026 · Team-defined | hard | — |
| BR-KY-06 | Business time (the demo clock) is separate from real time; sign-in, OTP and the audit log always use real time. | Fact | Team-defined | hard | — |
| BR-DK-01 | Only students whose academic status is "studying" may register or renew. | Constraint | FPT: Dormitory Handbook | hard | The status comes from the imported student data (BR-TK-06). |
| BR-DK-02 | A student has at most one active application in a term; a late-payment application that has been fully refunded is no longer active. | Constraint | Leader decisions 13/12/2026, 14/12/2026 · Team-defined | hard | How the registration screen shows a refunded late application is a screen requirement, see section 5. |
| BR-DK-03 | Renewal is only for a student who has a bed in the term just before and keeps the same bed; if that bed can no longer be used (maintenance, gender change, room type not offered), the system says why and the student may apply as new for the same room type within the renewal window. | Constraint | FPT: Dormitory Handbook · Team-defined | hard | — |
| BR-DK-04 | The quota of a room type and gender equals beds in use minus occupied beds minus applications on hold minus paid applications waiting for allocation; the system never sells more than the quota. | Computation | Team-defined | hard | — |
| BR-DK-05 | A new application holds its place for `HOLD_HOURS` hours (default 24) waiting for payment; when the hold ends unpaid, the application expires and the place returns to the quota. | Action enabler | Team-defined | hard | Payment after the hold: BR-TT-07. |
| BR-DK-06 | A student may cancel their own unpaid application; a paid application waiting for allocation can only be cancelled by the manager, with a reason, and the money paid goes to the refund queue. | Constraint | Team-defined | hard | — |
| BR-DK-07 | New applicants may form a roommate group with a 6-character code; members share the term, room type and gender, the group may not be larger than the room, and more than 10 wrong codes in one hour blocks further tries. | Constraint | Team-defined | hard | — |
| BR-DK-08 | Students answer a lifestyle survey that the allocation uses to match roommates. | Fact | Team-defined | soft: registration does not require it | — |
| BR-DK-09 | Each term has at most one second registration round, set by the manager with an opening time, a closing time and a move-in day. Round 2 takes only new applications, for beds still free. Round 1 closes no later than round 2 opens, round 2 opens before it closes, it closes no later than 00:00 of the move-in day, and the move-in day falls inside the term. Once round 2 has an application, only its closing time can change. | Constraint | Team-defined | hard | — |
| BR-DK-10 | A student who no longer holds a bed in the term (no-show, cancelled, checked out) may apply again in round 2; the old application becomes cancelled and its money stays as already settled. A student who still holds a bed may not. | Constraint | Team-defined | hard | — |
| BR-TT-01 | An application creates one invoice for the whole term fee, at the term price at the time of applying. | Action enabler | FPT: Dormitory Handbook (fee paid per term) | hard | — |
| BR-TT-02 | Withdrawn. | — | Team-defined | — | Replaced by BR-TT-03: no deposit. |
| BR-TT-03 | No deposit is charged; the registration invoice has only the term fee, and deposits collected before became refund queue items for the full amount. | Constraint | FPT: Dormitory Handbook (no separate deposit) · Leader decision 13/12/2026 | hard | Deposit fields stay in the API for the released app and are always 0 for new settlements. |
| BR-TT-04 | Students pay by VietQR bank transfer to the dormitory account, with the invoice code in the transfer content. | Fact | Team-defined | hard | Bank details are the settings `BANK_BIN`, `BANK_ACCOUNT_NO`, `BANK_ACCOUNT_NAME`. |
| BR-TT-05 | The bank reports transfers through the SePay webhook with a secret key; each transaction is recorded only once, and a transfer that matches no invoice is matched by hand by the accountant. | Constraint | Team-defined | hard | — |
| BR-TT-06 | An underpayment leaves the invoice partially paid until the rest arrives; an overpayment sends the excess to the refund queue; a payment to an invoice that is already paid or cancelled is refunded in full. | Inference | Team-defined | hard | — |
| BR-TT-07 | A full payment after the hold ended restores the application as if paid on time while quota remains (for renewal, while the old bed is still free); otherwise the invoice is cancelled and the payment refunded in full. | Inference | Team-defined | hard | — |
| BR-TT-08 | Money owed to students sits in the refund queue; the accountant transfers it outside the system and records it as refunded with the date and a reference; the system never sends money. | Constraint | Team-defined | hard | — |
| BR-TT-09 | Damage and overstay invoices are due in 14 days, room price difference invoices in 7 days, and utility invoices in `UTILITY_DUE_DAYS` days (default 10). | Computation | Leader decision 15/12/2026 · Team-defined | hard | — |
| BR-TT-10 | The demo build has a button that simulates a bank transfer: staff may use it for any invoice, a student only for their own. The production build does not have it. | Constraint | Team-defined | hard | — |
| BR-TT-11 | A student may report a transfer for their own invoice that still has money owed, or for a registration invoice cancelled because its hold expired in the last 7 days. A report does not mark the invoice paid. One report per invoice may be waiting at a time; after 3 refused reports the student must go to the dormitory office. | Constraint | Leader decision 23/12/2026 | hard | — |
| BR-TT-12 | The first report made while the hold is still running keeps the place for at least `PAYMENT_REPORT_HOLD_HOURS` hours (default 24) from the report, once per invoice. If that report is refused, the hold goes back to its old end, but no less than 2 hours from the refusal; later reports do not change the hold. | Action enabler | Leader decision 23/12/2026 | hard | — |
| BR-TT-13 | A report closes when a transaction is applied to its invoice: a late SePay report, a manual match, or a transfer the accountant records by hand from the bank statement. Only the accountant records by hand; the accountant and the manager may refuse a report, with a reason. | Constraint | Leader decision 23/12/2026 | hard | — |
| BR-TT-14 | A bank reference is recorded only once. When SePay reports a transfer already recorded by hand with the same reference and amount, nothing is added; when the amount differs, or the content names another invoice, the transfer stays unmatched with a note for the accountant. | Constraint | Leader decision 23/12/2026 | hard | — |
| BR-TT-15 | The accountant or the manager uploads a bank statement file for a range of days to compare the money in with the recorded transactions. A line with money that cannot be read refuses the whole file. The file is not kept; only the lines that differ are stored. | Constraint | Leader decision 23/12/2026 | hard | — |
| BR-TT-16 | A statement line matches a transaction with the same bank reference and amount. With different references, it matches one with the same amount and the same invoice code no more than 1 day apart when each side has exactly one such candidate; several alike are left to a person. Everything else falls in one of three differences: missing in the system, not in the bank, amount differs. | Inference | Leader decision 23/12/2026 | hard | — |
| BR-TT-17 | Only the accountant records a missing transfer on an invoice, under the usual rules for underpayment, overpayment and late payment. The accountant and the manager close a difference with a note, but nobody closes the difference of a transaction they recorded by hand. The system never corrects or deletes money. A late SePay transfer with another reference but the same invoice and amount, no more than 1 day from a transfer recorded by hand, waits for a person instead of being applied; when SePay reports such a transfer after a reconciliation, the statement must be compared again before recording. | Constraint | Leader decision 23/12/2026 | hard | — |
| BR-TT-18 | Comparing a range again replaces the open differences of earlier comparisons in that range with the new result; a difference already closed keeps its note. | Action enabler | Leader decision 23/12/2026 | hard | — |
| BR-TT-19 | When the person who uploads a statement recorded by hand any of the transactions that the comparison matched, the run shows a warning with their number to everyone who opens it; nothing is blocked. | Action enabler | Leader decision 23/12/2026 | soft: a warning only | — |
| BR-XP-01 | Allocation runs per room type and gender; students who paid earlier are placed first, a roommate group goes into one room, and a group larger than the room is not placed. | Constraint | Leader decision 15/12/2026 · Team-defined | hard | The manager may choose, for one preview, to split groups larger than the room. |
| BR-XP-02 | Single applicants are matched by a compatibility score of lifestyle, cohort and major, weighted by three settings that add up to 100 (`MATCH_WEIGHT_LIFESTYLE` 60, `MATCH_WEIGHT_COHORT` 25, `MATCH_WEIGHT_MAJOR` 15). | Computation | Team-defined | hard | — |
| BR-XP-03 | Allocation has two steps, preview then commit; if the data changes after the preview, the preview becomes stale and must be run again. | Constraint | Team-defined | hard | — |
| BR-XP-04 | Staff may assign a waiting application by hand to a free bed of the same room type and gender. | Action enabler | Team-defined | hard | — |
| BR-XP-05 | Only staff transfer a student to another bed, with a reason, while the term is open or active; the new bed must be free and of the same gender. | Constraint | Team-defined | hard | — |
| BR-XP-06 | A transfer to a room type with a different price charges or refunds the difference for the remaining days when `ROOM_DIFF_MODE` is `PRORATA` (default) and nothing when it is `NONE`; money the dormitory owes the student is first set against the student's unpaid price-difference invoices. | Computation | Team-defined | hard | — |
| BR-XP-07 | The booking statuses that hold a bed come from one shared list. | Fact | Team-defined | hard | — |
| BR-XP-08 | The explanation of a room match written by AI is for information only and does not decide the allocation; the data sent has nothing that identifies a student. | Constraint | Team-defined | hard | — |
| BR-XP-09 | A student staying in a room may ask to move, with a reason and optionally the room type wanted. The request is refused while the student has an overdue invoice, another unfinished request, or a renewal for the next term. The manager may only choose a bed no dearer than the room type asked for (no dearer than the current room when no type was given). The student records the check-in inspection of the new bed when the manager did not. | Constraint | Team-defined | hard | — |
| BR-XP-10 | Two students may swap beds when the two rooms differ and have the same gender and the same price in the term; the invited student must accept within `ROOM_SWAP_INVITE_DAYS` days (default 3), then the manager approves. Each student sends at most 5 invitations in 24 hours. Both stays change at the same time and no money is charged. | Constraint | Team-defined | hard | — |
| BR-NP-01 | A student may check in from `CHECKIN_EARLY_DAYS` days (default 3) before the term start, while the term is open or active. | Constraint | FPT: Dormitory Handbook · Team-defined | hard | — |
| BR-NP-02 | A booking not checked in more than `NO_SHOW_DAYS` days (default 14) after the term start is a no-show, and its bed returns to the pool. | Action enabler | Team-defined | hard | — |
| BR-NP-03 | Check-in and check-out each have an inspection record of the room items; a record made by the student needs at least `MIN_OVERVIEW_PHOTOS` overview photos (default 2), taken in the app with a one-time capture token that expires after `CAPTURE_TOKEN_MINUTES` minutes (default 5). | Constraint | FPT: Dormitory Handbook · Team-defined | hard | — |
| BR-NP-04 | A student who checks in by themself has `CHECKIN_REPORT_HOURS` hours (default 24) to send the check-in record; after that the record is closed with every item good. | Action enabler | Team-defined | hard | — |
| BR-NP-05 | Each room has a door code stored encrypted; only students staying in the room see it, and the code never goes into the audit log, logs or push messages. | Constraint | Team-defined | hard | — |
| BR-NP-06 | After each check-out, and after a check-in to a room with no code, staff get a task to check the room and change the door code, due in `CHECKOUT_TASK_HOURS` hours (default 24). | Action enabler | Team-defined | hard | — |
| BR-NP-07 | At check-out staff inspect the room and send the checkout statement; the student has `DISPUTE_HOURS` hours (default 72) to accept or dispute it, and without an answer it is settled as sent. | Action enabler | Team-defined | hard | — |
| BR-NP-08 | A booking still not checked out `OVERSTAY_GRACE_HOURS` hours (default 24) after the term end, and not renewed on the same bed, becomes overstay and the student is reminded every day. | Action enabler | FPT: Dormitory Handbook · Team-defined | hard | — |
| BR-NP-09 | The overstay fee per day is the term price divided by the days of the term times `OVERSTAY_RATE` (default 1.5), rounded down to the thousand. | Computation | Team-defined | hard | — |
| BR-NP-10 | A student renewed on the same bed does not check out: from the new term start the old booking is checked out and the new one checked in automatically, with no record and no settlement. | Inference | Team-defined | hard | — |
| BR-NP-11 | A student who becomes reserved or dropped while holding a bed must leave; staff see them in the forced check-out list. | Constraint | FPT: Dormitory Handbook | hard | — |
| BR-NP-12 | At check-out, what the student owes becomes an invoice and what the dormitory owes goes to the refund queue, without setting one against the other; open utility and price-difference invoices stay open, and utilities are not charged at check-out (BR-DN-06). | Constraint | Leader decision 13/12/2026 | hard | — |
| BR-NP-13 | A student with a bed not yet checked in, still within the check-in period, may ask for a late check-in once per term; staff may record the request for the student. The day of arrival is no more than `LATE_CHECKIN_MAX_DAYS` days (default 14) after the deadline and before the term ends. Only the manager approves or refuses, with a reason when refusing, and the decision is final. While the request waits, the bed is kept until the end of the day asked for. The fee is not reduced. | Constraint | Team-defined | hard | — |
| BR-BT-01 | An item that was good at check-in and is damaged or missing at check-out is charged at the replacement price in the inventory item catalogue. | Computation | FPT: Dormitory Handbook | hard | — |
| BR-BT-02 | When staff change a damage amount from the one the system calculated, they must give a reason, and the student sees the reason on the checkout statement. | Constraint | Team-defined | hard | — |
| BR-BT-03 | Damage to a shared item of the room is split among the students staying there by the largest remainder method to the thousand dong; each roommate is told their share and the dispute deadline. | Computation | Team-defined | hard | — |
| BR-BT-04 | A student may dispute the checkout statement or their share, with a reason of at least 20 characters; the manager decides each charge (keep, reduce or waive) with a reason of any length, and the decision is final. | Constraint | Leader decision 15/12/2026 · Team-defined | hard | — |
| BR-BT-05 | A dispute shows the check-in and check-out photos side by side, with the hash and the time of each photo. | Fact | Team-defined | hard | — |
| BR-BT-06 | A student who has left (holds no bed) and has an overdue invoice gets one push and one email, then one every 30 days, until the debt is paid or the accountant writes it off with a reason of at least 20 characters; a write-off cancels an unpaid invoice and lowers a partly paid one to the amount paid, without refund. | Action enabler | Leader decision 13/12/2026 | hard | Registration invoices are not debts: their application expires instead. |
| BR-HOAN-01 | The term fee refunded when leaving early is price × remaining days ÷ term days × refund percent, rounded down to the thousand. | Computation | Team-defined | hard | — |
| BR-HOAN-02 | Withdrawn. | — | Team-defined | — | Replaced by BR-HOAN-03 to BR-HOAN-05: one percent per leave reason. |
| BR-HOAN-03 | A student who asks to leave, including when reserved or dropped, gets `REFUND_PERCENT_VOLUNTARY` (default 0%) of the term fee; the automatic forced leave uses this percent. | Computation | FPT: Dormitory Handbook (no refund when cancelling mid-term) · Leader decision 13/12/2026 | hard | — |
| BR-HOAN-04 | A student removed for discipline gets `REFUND_PERCENT_DISCIPLINE` (default 0%). | Computation | FPT: Dormitory Handbook · Leader decision 13/12/2026 | hard | — |
| BR-HOAN-05 | A student who leaves for a reason on the university's side (room closed, repairs) gets `REFUND_PERCENT_SCHOOL` (default 100%) of the unused days. | Computation | FPT: Finance regulation 2022–2023 · Leader decision 13/12/2026 | hard | — |
| BR-HOAN-06 | A no-show gets `REFUND_PERCENT_NO_SHOW` (default 0%) of the term fee. | Computation | Leader decision 13/12/2026 · Team-defined | hard | — |
| BR-HOAN-07 | Staff must choose the leave reason (BR-HOAN-03 to BR-HOAN-05) when a student leaves; the reason is written on the statement, the settlement and the audit log. | Constraint | Leader decision 13/12/2026 | hard | — |
| BR-HOAN-08 | Withdrawn. | — | Team-defined | — | Deposits no longer exist (BR-TT-03). |
| BR-HOAN-09 | Students enter their own refund bank account and the audit log keeps only the masked number; the account is locked while an item is in an exported transfer file and not yet marked refunded, and an item marked as bounced by the bank returns to the queue and unlocks the account. | Constraint | Team-defined | hard | When the refund progress screen asks for the account is a screen requirement, see section 5. |
| BR-HOAN-10 | Students can follow each refund item: when it was created, when it was paid and its reference. | Fact | Team-defined | hard | — |
| BR-HOAN-11 | A refund records a transfer made outside the system; each item is marked refunded only once, with the date and a reference. | Constraint | Team-defined | hard | — |
| BR-HOAN-12 | The refund date may not be after today. | Constraint | Team-defined | hard | — |
| BR-DN-01 | Staff enter each room's meter readings every month, on screen or by CSV; a file with one bad row writes nothing, the previous reading fills in from the last entry, and an old month can be corrected until the term is issued, which also moves the next month's starting reading. | Constraint | Leader decision 14/12/2026 · Team-defined | hard | — |
| BR-DN-02 | The free allowance is per room per term, 200 kWh of electricity and 12 m³ of water by default, set per room type, whatever the number of occupants. | Fact | FPT: Dormitory Handbook · Leader decision 13/12/2026 | hard | — |
| BR-DN-03 | Electricity and water are counted separately; unused electricity allowance does not cover water and the other way round. | Constraint | FPT: Dormitory Handbook · Leader decision 13/12/2026 | hard | — |
| BR-DN-04 | Usage over the allowance costs `ELEC_PRICE_PER_KWH` (default 2,500 ₫ per kWh) and `WATER_PRICE_PER_M3` (default 10,000 ₫ per m³); an issued run keeps the prices it was issued with. | Computation | FPT: Dormitory Handbook · Leader decision 13/12/2026 | hard | — |
| BR-DN-05 | The over-allowance cost is split by the nights each student actually stayed in the term; the setting `UTILITY_SPLIT_MODE` can switch to an equal split as FPT does. | Computation | Leader decision 13/12/2026 | hard | — |
| BR-DN-06 | Utilities are billed once after the term ends: open the run, preview, issue; students who left during the term are billed at that time for the nights they stayed, and the checkout statement says utilities are billed after the term ends. | Constraint | Leader decisions 13/12/2026, 14/12/2026 | hard | Applies from Fall 2026. |
| BR-DN-07 | A room taken out of use during the term but with nights stayed still accepts meter readings. | Constraint | Leader decision 13/12/2026 | hard | — |
| BR-DN-08 | A new reading lower than the previous one is rejected; usage more than 5 times the average of the three previous months gives a warning. | Constraint | Team-defined | hard (lower reading) · soft (warning) | — |
| BR-UT-01 | Each student has a credit score equal to `CREDIT_START` (default 100) minus the points of violations not cancelled; the score is calculated when needed, not stored, and may be negative. | Computation | FPT: Dormitory Handbook · Leader decisions 13/12/2026, 14/12/2026 | hard | — |
| BR-UT-02 | Only the dorm manager records a violation, with a date not after today, a description of 10 to 500 characters and 1 to 100 points; staff and accountants only view, and the student is notified in the app. | Constraint | FPT: Dormitory Handbook · Leader decisions 13/12/2026, 14/12/2026 | hard | — |
| BR-UT-03 | Cancelling a violation needs a reason; a cancelled violation stays visible and cannot be edited, and every record and cancel goes into the audit log. | Constraint | Leader decision 13/12/2026 | hard | — |
| BR-UT-04 | Moved to UI: see section 5. | — | Leader decision 13/12/2026 | — | A screen requirement (where students see their score), not a business rule. |
| BR-UT-05 | A renewal or new application from a student whose score is below `CREDIT_MIN_TO_REGISTER` (default 50) is refused with the reason shown on the registration screen; a score equal to the minimum is accepted, and applications made earlier are not cancelled. | Constraint | FPT: Dormitory Handbook (credit is a criterion for the next term) · Leader decision 13/12/2026 | hard | — |
| BR-TK-01 | There are five roles, student, dorm staff, dorm manager, accountant and administrator, and each function is open only to the roles that need it. | Constraint | Team-defined | hard | — |
| BR-TK-02 | Students sign in with their student code and a 6-digit OTP sent to their university email; the code lives 5 minutes and dies after 5 wrong tries, a new code needs 60 seconds since the last and at most 5 codes per hour, and the answer never reveals whether a student code exists. | Constraint | Team-defined | hard | — |
| BR-TK-03 | Staff sign in with email and password; a web session lasts 8 hours and a student app session 30 days, and locking, unlocking, changing role, changing password or signing out everywhere ends every older session at once. | Constraint | Team-defined | hard | — |
| BR-TK-04 | Each staff member has their own account; the administrator creates accounts, assigns roles, locks and resets passwords, a temporary password is emailed, lasts 72 hours and must be changed at first sign-in, accounts are never deleted, and at least one administrator always stays unlocked. | Constraint | Leader decision 13/12/2026 · Team-defined | hard | — |
| BR-TK-05 | A student code must match `STUDENT_CODE_PATTERN`; when it has the form of 2 letters and 2 digits, the major and cohort are derived from it. | Inference | FPT: student code format · Team-defined | hard | — |
| BR-TK-06 | Students are imported from a CSV or Excel file of at most 5,000 rows at a time. | Constraint | Team-defined | hard | — |
| BR-TK-07 | Each business parameter is one setting, and the Settings screen only accepts values within the allowed range. | Constraint | Team-defined | hard | — |
| BR-RT-01 | A student sees the notice on personal data in the profile and presses "Tôi đã đọc"; the system remembers the version and the time. A new version of the notice asks again. Not reading it blocks nothing. | Fact | Leader decision 23/12/2026 | hard | — |
| BR-RT-02 | A student may download their own data as one file. The file has no staff names and no data of other students; photos are listed by code and date only. Each download is written to the audit log. | Constraint | Leader decision 23/12/2026 | hard | — |
| BR-RT-03 | A student may ask for their data to be erased, one request at a time. Only the dorm manager approves or refuses (a refusal needs a reason), and a decision cannot be changed. | Constraint | Leader decision 23/12/2026 | hard | — |
| BR-RT-04 | A request cannot be sent or approved while the student still has a stay, an application in progress, an unpaid invoice, money the dormitory has not refunded, a waiting payment report, an unfinished dispute or damage charge, or a term stayed whose utilities are not yet billed. | Constraint | Leader decision 23/12/2026 | hard | — |
| BR-RT-05 | Approval anonymises the student and cannot be undone: name, email, survey answers, bank account, notifications, devices and the names of relatives registered are erased, and the account is locked. Student code, gender, cohort, major, money records, stays, applications, photos and the audit log are kept. | Constraint | Leader decision 23/12/2026 | hard | — |
| BR-RT-06 | An anonymised profile cannot be edited, and the student import skips the row of that student. | Constraint | Leader decision 23/12/2026 | hard | — |
| BR-RT-07 | The refund bank account is erased `REFUND_ACCOUNT_KEEP_DAYS` days (default 90) after the last refund or the last change, when the student no longer stays and has no refund waiting. | Action enabler | Leader decision 23/12/2026 | hard | — |
| BR-TB-01 | The dorm manager posts an announcement to all students, to students staying, or to students staying in chosen buildings; it may be pinned and given an expiry day. A posted announcement cannot be edited: to change it, remove it and post a new one. | Constraint | Leader decision 22/12/2026 | hard | — |
| BR-TB-02 | Which announcements a student sees is decided when the student looks, from the current stay (checked in or overstay). An announcement shows until the end of its expiry day, Vietnam time; a removed one disappears at once. | Inference | Leader decision 22/12/2026 | hard | — |
| BR-TB-03 | On posting, the announcement is pushed to the phones of the students in the audience whose account is not locked. Pinning and removing push nothing, and removing cannot recall a push already sent. Opening an announcement counts as read; the manager sees only how many have read it. | Action enabler | Leader decision 22/12/2026 | hard | — |
| BR-CD-01 | The dorm manager issues a decision that a staying student must leave, with the reason discipline or school side, a note of 10 to 500 characters and a leave-by day from today to the term end. A stay has at most one decision in force. The student is notified at once. The decision does not lower the credit score by itself. | Constraint | Leader decision 22/12/2026 | hard | — |
| BR-CD-02 | Issuing the decision cancels every next-term application of the student: the bed is released, the invoice cancelled and money paid goes to the refund queue. Cancelling the decision does not restore them. A late payment for a next-term application is refunded and does not hold a place again. | Action enabler | Leader decision 22/12/2026 | hard | — |
| BR-CD-03 | While a decision is in force, the student cannot register, renew, ask to move or swap a bed, and staff cannot transfer the student. | Constraint | Leader decision 22/12/2026 | hard | — |
| BR-CD-04 | A check-out under a decision takes the leave reason from the decision, and no other reason can be chosen. The refund follows BR-HOAN-03 to BR-HOAN-05. | Constraint | Leader decision 22/12/2026 | hard | — |
| BR-CD-05 | After the leave-by day, a student not yet checked out is reminded once a day and appears in the forced check-out list of the front desk; the system does not check the student out. The manager may cancel the decision, with a reason, until the student checks out. | Action enabler | Leader decision 22/12/2026 | hard | — |
| BR-TS-01 | Each room type has a list of standard items that the dorm manager picks from the inventory item catalogue; new rooms and beds get these items. Changing the list does not change existing rooms; applying it adds only the missing items and removes nothing. | Constraint | Leader decision 22/12/2026 | hard | — |
| BR-TS-02 | Each item in a room is one row with a code `TS-000000`: personal items belong to a bed, shared items to the room. The dorm manager adds and removes items; staff change the condition with a reason. A removed item keeps its history. | Fact | Leader decision 22/12/2026 | hard | — |
| BR-TS-03 | The check-in and check-out records ask about the items the bed and the room have now, not the whole catalogue. | Constraint | Leader decision 22/12/2026 | hard | — |
| BR-TS-04 | A record made or confirmed by staff updates the condition of the items in the register. A check-in record sent by the student only adds damage and never sets a damaged item back to good; an item already recorded as damaged at check-in is not charged. A check-out record sent by the student changes nothing until staff confirm it. | Action enabler | Leader decision 22/12/2026 | hard | — |
| BR-TS-05 | A student reporting a maintenance problem may choose the damaged item of their bed or room, without being required to. Marking the ticket fixed sets the item to good; the student saying it is not fixed sets it to damaged. Cancelling or closing a ticket without an answer does not change the register. | Action enabler | Leader decision 22/12/2026 | hard | — |
| BR-KT-01 | The dorm manager schedules room checks by building and room group (all, occupied, empty), once or repeated every week, month or term. On the day a check run opens by itself and fixes its list of rooms. If the previous run of the schedule has not been submitted, that turn is skipped; a one-time schedule waits until the previous run is submitted. | Action enabler | Leader decision 23/12/2026 | hard | — |
| BR-KT-02 | Students in the rooms to be checked are told 1 day before. A schedule created, changed or restarted to begin tomorrow notifies at once when saved. Changing the room group, the number of days, or a run opening later than the day announced notifies again. | Action enabler | Leader decision 23/12/2026 | hard | — |
| BR-KT-03 | Staff check each room against the asset register and change only the items that differ. A newly damaged or missing item needs a note. If the register changed, or someone else has just saved the room, the save is refused and the room must be read again. | Constraint | Leader decision 23/12/2026 | hard | — |
| BR-KT-04 | Saving a room writes the item conditions to the register at once, and the system opens a maintenance ticket without a reporter for a damaged or missing item that has no open ticket. A ticket waiting for the student's confirmation whose item is still damaged goes back to in progress. Such a ticket closes as soon as it is marked fixed, without waiting for a student. | Action enabler | Leader decision 23/12/2026 | hard | — |
| BR-KT-05 | Submitting with rooms not checked or not reachable needs a confirmation, and those rooms go to a 3-day make-up run; a make-up run makes no further make-up run. A submitted run cannot be edited. A check run charges nobody; damage is still charged from the check-out record. | Constraint | Leader decision 23/12/2026 | hard | — |
| BR-GD-01 | Only the dorm manager announces a family day, for one or more buildings, divided into time slots with a maximum number of guests. Creating it announces it and it cannot be edited; cancelling needs a reason, and is refused once a guest has come in or the last slot has passed. | Constraint | Leader decision 23/12/2026 | hard | — |
| BR-GD-02 | Students staying in those buildings register relatives for one slot, before the deadline and within the places left, and are accepted at once. At least one guest must be 18 or older, by year of birth. The student may cancel before the slot starts and while nobody has come in. | Constraint | Leader decision 23/12/2026 | hard | — |
| BR-GD-03 | The front desk checks identity papers before letting a guest in, from 15 minutes before the slot until it ends. Each guest comes in once; a mistaken entry can be undone. A guest can be let out at any time. A student who has left the dormitory receives no guests. | Constraint | Leader decision 23/12/2026 | hard (time and once) · soft (identity papers) | — |
| BR-GD-04 | When a guest is still inside 15 minutes after the slot ends, the student is reminded once. No credit points are taken. | Action enabler | Leader decision 23/12/2026 | hard | — |
| BR-GD-05 | Only the name, relation and year of birth of a guest are kept; they are erased `GUEST_KEEP_DAYS` days (default 90) after the family day, and at once when the student is anonymised. Guest names never go into the audit log or notifications. Entry and exit times are kept for counting. | Constraint | Leader decision 23/12/2026 | hard | — |
| BR-NV-01 | The dorm manager assigns buildings to dorm staff and managers; one person may have several buildings and one building several people. A building is not a permission: anyone may take, assign and resolve tickets of every building as before. A building no longer in use cannot be assigned, but people who have it keep it. | Fact | Leader decision 23/12/2026 | hard | — |
| BR-NV-02 | Each person has a weekly template of shifts (weekday, start, end; an end earlier than the start is an overnight shift). A saved template applies from Monday of the current week; past weeks stay as they were. The manager may change one week not yet past on its own, an empty week meaning a week off, and may return it to the template. | Constraint | Leader decision 23/12/2026 | hard | — |
| BR-NV-03 | A person's shifts never overlap, including Sunday night with Monday morning and a changed week with the weeks before and after. A shift that starts when it ends is refused; a week has at most 21 shifts. | Constraint | Leader decision 23/12/2026 | hard | — |
| BR-NV-04 | On duty means that the server time (Vietnam time) is inside a shift, from the exact start to before the end; an overnight shift of the week before still counts on Monday. | Inference | Leader decision 23/12/2026 | hard | — |
| BR-NV-05 | Every minute, a waiting ticket that nobody holds is given to the person of that building on duty who holds the fewest unfinished tickets (on a tie, the lower account id); urgent tickets first, older first. The ticket stays waiting, and the student is not told and does not see the holder until someone presses take. With nobody on duty the ticket waits for the next shift. A given ticket does not move between shifts by itself. | Action enabler | Leader decision 23/12/2026 | hard | — |
| BR-NV-06 | When the holder's account is locked, loses both dormitory roles, or is removed from the building, their unfinished tickets (of that building) go back to waiting without a holder, and the student is not told. Locking an account does not remove its buildings and shifts. | Action enabler | Leader decision 23/12/2026 | hard | — |
| BR-NV-07 | The manager moves in one step every unfinished ticket of a person to another active person, keeping their status, or returns them all to the queue; all or nothing. This works even when the person is locked. | Constraint | Leader decision 23/12/2026 | hard | — |
| BR-NV-08 | When a student or a room check says "not fixed" and the holder can no longer work (locked, or no longer dorm staff, dorm manager or administrator), the ticket goes back to the queue. A holder who left the building but still works keeps it. | Inference | Leader decision 23/12/2026 | hard | — |
| BR-NV-09 | Assigning buildings, changing shifts, returning a week to the template, giving tickets automatically, returning tickets and handing them over are written to the audit log; an automatic assignment names the system as the actor. | Constraint | Leader decision 23/12/2026 | hard | — |
| BR-DB-01 | The history of a term is the beds, the residents and the renewals by room type and gender. A resident is a student with a check-in day in the term, counted once in their last room, whatever the booking status. A term with no application has renewals "unknown", not 0. | Computation | Leader decision 23/12/2026 | hard | — |
| BR-DB-02 | The beds of a term are captured when the term becomes CLOSED. A term closed before the capture uses the current beds, and the screen says so. | Action enabler | Leader decision 23/12/2026 | hard | — |
| BR-DB-03 | The dorm manager enters by hand the totals of an ended term not in the system, with a required source. Renewals are no more than residents, and residents no more than twice the beds. Adding, changing and deleting are written to the audit log. When the term later exists in the system, the system's figures are used. | Constraint | Leader decision 23/12/2026 | hard | — |
| BR-DB-04 | The term forecast is the nearest DRAFT or OPEN term starting after today. The forecast is computed each time it is viewed and is not stored. | Fact | Leader decision 23/12/2026 | hard | — |
| BR-DB-05 | A rate is taken from the term of the same season last year when at least 3 terms have figures and that term is one of them; otherwise it is the average of at most the 3 latest terms. No growth factor is applied. | Computation | Leader decision 23/12/2026 | hard | — |
| BR-DB-06 | Residents = residents of the term just before × renewal rate + new students. Before registration ends, each room type takes the larger of the forecast and the paid applications; after it ends, exactly the paid applications. The result never exceeds the beds; the excess is shown as "Thiếu N chỗ" (N places short). | Computation | Leader decision 23/12/2026 | hard | — |
| BR-DB-07 | Confidence is "Trung bình" (medium) when both renewals and new students come from the same season, otherwise "Thấp" (low); there is no "high". The formula checks itself on each past term using only the figures before that term. A forecast range is shown only when at least 3 terms could be checked. | Inference | Leader decision 23/12/2026 | hard | — |
| BR-DB-08 | Expected fee income = forecast residents × the room price of that term. A room type without a price is not counted and is named. | Computation | Leader decision 23/12/2026 | hard | — |
| BR-DB-09 | The AI only writes a comment from the totals and computes no number. No name, student code, email, id, room number or source note is sent. A comment with a number that is not in the data sent is dropped whole. The same figures reuse the saved comment. | Constraint | Leader decision 23/12/2026 | hard | — |
| BR-DB-10 | The dorm manager and the accountant may view the forecast; only the dorm manager changes past-term figures. | Constraint | Leader decision 23/12/2026 | hard | — |
| BR-NK-01 | Each sensitive action writes one audit log entry, with who, when (real time), before and after, in the same transaction as the action. | Constraint | Team-defined | hard | — |
| BR-NK-02 | Audit entries form a hash chain, and nobody can add or delete an entry by hand. | Constraint | Team-defined | hard | — |
| BR-NK-03 | Integrity is checked daily and on demand, finding edited entries, a broken chain, and inspection photos that were changed or lost. | Action enabler | Team-defined | hard | — |
| BR-NK-04 | Door codes and full bank account numbers never go into the audit log. | Constraint | Team-defined | hard | — |

Table: Business rules
<!-- src: node đếm dòng '| BR-' trong mục 3 của file này → 149; Withdrawn 3 (BR-TT-02, BR-HOAN-02, BR-HOAN-08); Moved to UI 1 (BR-UT-04) -->

## 4. Functional Requirements

### 4.1 Business Flows

A term runs through four core workflows. Before the term, students register or renew and pay the term fee (WF-01). When registration closes, the manager allocates rooms to paid applications (WF-02). During the term, staff check students in, move them between beds when needed, and check them out at the end with a statement the student can dispute (WF-03). After the term ends, the accountant bills electricity and water over the allowance and follows unpaid invoices until they are paid or written off (WF-04). The scheduler moves the flows on when nobody acts: it expires unpaid holds, marks no-shows and overstays, settles unanswered statements and sends debt reminders.

Each diagram has one lane per actor and one for CampusStay; every decision names the business rule that decides it. To stay readable on an A4 page, each workflow is drawn in parts, numbered in the title (for example 2/4). A lettered circle at the bottom of one part continues at the circle with the same letter at the top of the next part.

**Overview of one term.** The four workflows run one after another for every term: the student registers and pays, the manager allocates rooms, staff check students in and out, and the accountant bills utilities and follows debts. The figure shows the whole path and where it ends early.

![Overview of one term | One term runs from registration to the last invoice; a late or unpaid application and a no-show end the path early.](../diagrams/r3-wf-00-overview.png)

**WF-01 Register for a dorm bed and pay the term fee.** Trigger: the renewal window or new registration of the next term opens. A student who is studying, has enough credit and has no active application either renews the current bed or applies for a room type, alone or in a roommate group. The application holds a place for `HOLD_HOURS` and creates the term fee invoice; the student pays by VietQR and SePay reports the transfer. Result: a renewal is allocated the old bed at once; a new application waits for allocation. Main exceptions: no quota (BR-DK-04), the hold ends unpaid (BR-DK-05), a payment after the hold (BR-TT-07), a transfer the system cannot match (BR-TT-05).

The first outline of this document named this workflow "Register and pay the deposit". The dormitory no longer charges a deposit (BR-TT-03), so the workflow ends with the term fee.

![WF-01 part 1: Eligibility check | Only a studying student with enough credit and no active application can choose a bed or renew one.](../diagrams/r3-wf-01a-check.png)

![WF-01 part 2: Place holding | A place is held only while quota remains, and an unpaid hold expires.](../diagrams/r3-wf-01b-hold.png)

![WF-01 part 3: Receiving payment | Every bank transfer is recorded once, and a partial payment only marks the invoice partly paid.](../diagrams/r3-wf-01c-receive.png)

![WF-01 part 4: Keeping the place | Payment, not registration, decides whether a student keeps a place; a late payment keeps it only while quota remains.](../diagrams/r3-wf-01d-place.png)

**WF-02 Allocate rooms for a term.** Trigger: new registration has closed and paid applications are waiting. The manager previews the allocation of one room type and gender, checks the rooms, scores and exceptions, and commits it or discards it. Result: bookings on beds, applications allocated, and an email to each student. Main exceptions: a roommate group larger than any room (BR-XP-01), data changed since the preview (BR-XP-03); exceptions left over are assigned by hand (BR-XP-04).

![WF-02 part 1: Allocation preview | The manager always sees a preview before any student gets a bed.](../diagrams/r3-wf-02a-preview.png)

![WF-02 part 2: Commit and exceptions | A preview made stale by newer data cannot be committed, and exceptions are placed by hand.](../diagrams/r3-wf-02b-commit.png)

**WF-03 Check in, change room, check out and settle.** Trigger: the check-in window of the term opens. Staff, or the student in the app, check in with an inspection record of the room; during the term the manager may move a student to another bed, charging or refunding a price difference. At the end of the term staff inspect the room and send the checkout statement, which the student accepts or disputes. Result: the booking is checked out, damage and overstay become invoices and money owed to the student goes to the refund queue. Main exceptions: no-show (BR-NP-02), overstay (BR-NP-08), dispute decided by the manager (BR-BT-04), no answer by the deadline (BR-NP-07).

![WF-03 part 1: Check-in | A student can only check in inside the window, and check-in is recorded with an inspection of the room.](../diagrams/r3-wf-03a-checkin.png)

![WF-03 part 2: No-show and room change | A student who never comes is marked no-show and refunded at the no-show percent (default 0%); a room change settles the price difference.](../diagrams/r3-wf-03b-stay.png)

![WF-03 part 3: Check-out statement | Every check-out starts with an inspection and a statement, and a student who stays too long is flagged OVERSTAY.](../diagrams/r3-wf-03c-statement.png)

![WF-03 part 4: Dispute and settlement | The student can dispute the statement, and the scheduler settles it if the student does not answer.](../diagrams/r3-wf-03d-settle.png)

**WF-04 Bill utilities and track debt.** Trigger: the month ends (readings) and later the term ends (billing). Staff enter meter readings each month; after the term the accountant opens the utility run, previews the split and issues one invoice per student. Invoices not paid by the due date appear as debts; students who have left get reminders and the accountant may write a debt off. Result: every room's usage over the allowance is billed once. Main exceptions: a lower reading (BR-DN-08), missing readings, a debt that will not be collected (BR-BT-06).

![WF-04 part 1: Meter readings | A meter reading lower than the last one is rejected, and an unusually high one is only warned about.](../diagrams/r3-wf-04a-readings.png)

![WF-04 part 2: Utility billing | Utilities are billed once per term, and only when the readings of every month are complete.](../diagrams/r3-wf-04b-bill.png)

![WF-04 part 3: Debt follow-up | Unpaid utility bills of students who have left are chased until paid or written off.](../diagrams/r3-wf-04c-debt.png)

**Workflows added after v3.0.0.** The four workflows below belong to the thirteen modules added to the main branch after the v3.0.0 submission: maintenance, room change and bed swap, announcements, leave decisions during the term, the room asset register, scheduled room checks, the second registration round and late check-in, payment reports, privacy, family days, staff buildings and shifts, the next-term forecast and bank statement reconciliation. They run during the term, beside WF-03, and do not change WF-01 to WF-04.

**WF-05 Repair a problem in a room.** Trigger: a student staying in a room reports a problem, or a room check finds an item damaged. The scheduler gives the waiting ticket to the person of the building on duty; staff take it, repair and mark it fixed; the student confirms. Result: the ticket is closed and the item is good again in the register. Main exceptions: nobody on duty (the ticket waits, BR-NV-05), the holder can no longer work (back to the queue, BR-NV-06), the student says it is not fixed (BR-TS-05), no answer within `MAINTENANCE_CONFIRM_DAYS` (closed by itself).

![WF-05: Repair a problem in a room | A ticket goes to the person on duty, and only the student's confirmation or the end of the confirmation period closes it.](../diagrams/r3-wf-05-maintenance.png)

**WF-06 Check rooms on a schedule.** Trigger: the day of a check schedule. The scheduler tells the students one day before and opens the run with a fixed list of rooms; staff check each room against the asset register and submit the run. Result: the register shows the conditions found and each new damage has a ticket; nobody is charged. Main exceptions: the previous run is still open (BR-KT-01), the register changed while a room was open (BR-KT-03), rooms left at submission (BR-KT-05).

![WF-06: Check rooms on a schedule | A run checks a fixed list of rooms against the register, and rooms left get one make-up run.](../diagrams/r3-wf-06-room-check.png)

**WF-07 Check money the system did not see.** Trigger: a student reports a transfer, or the accountant has the bank statement. The report keeps the place for a while; the accountant compares the statement with the recorded transactions and settles each difference. Result: a missing transfer is recorded on its invoice, or a difference is closed with a note. Main exceptions: a file that cannot be read (BR-TT-15), a bank reference already recorded (BR-TT-14), the person who recorded a transaction by hand closing its difference (BR-TT-17).

![WF-07: Check money the system did not see | Money missing in the system is recorded only from a statement line with a bank reference, under the normal payment rules.](../diagrams/r3-wf-07-money-check.png)

**WF-08 Change a stay during the term.** Trigger: a student asks to move or to swap, or the manager decides that a student must leave. A move or a swap waits for the manager; a leave decision blocks further changes and ends in a check-out with the reason of the decision. Result: the stay is moved, swapped or settled. Main exceptions: an overdue invoice or an open request (BR-XP-09), the invited student does not answer (BR-XP-10), the student is still in the room after the leave-by day (BR-CD-05).

![WF-08 part 1: Move or swap a bed | A move never goes to a dearer bed than asked, and a swap needs both students before the manager decides.](../diagrams/r3-wf-08a-move.png)

![WF-08 part 2: Leave during the term | A leave decision cancels the next term at once, and the check-out refunds by the reason of the decision.](../diagrams/r3-wf-08b-leave.png)

### 4.2 Use Cases

The system has 59 use cases at user-goal level; UC-32 to UC-59 belong to the modules added after v3.0.0. Use cases of the core workflows have a full specification below the table.
<!-- src: grep -c '^| UC-' (bảng UC dưới) → 59 -->

| ID | Use case | Actor | Description | Core workflow |
|---|---|---|---|---|
| UC-01 | Sign in with OTP | Student | Sign in with the student code and a one-time code sent to the university email. | WF-01 |
| UC-02 | Complete lifestyle survey | Student | Answer the lifestyle questions used for roommate matching. | WF-02 |
| UC-03 | Renew the current bed | Student | Keep the same bed for the next term during the renewal window. | WF-01 |
| UC-04 | Register for a new bed | Student | Apply for a room type in the next term and hold a place. | WF-01 |
| UC-05 | Form a roommate group | Student | Create or join a group with a code so that friends share a room. | WF-01 |
| UC-06 | Pay an invoice by VietQR | Student, SePay | Transfer the amount with the invoice code; the bank report settles the invoice. | WF-01, WF-04 |
| UC-07 | Cancel an unpaid application | Student | Give up an application before paying. | — |
| UC-08 | Check in and out with own inspection record | Student | Check in or out in the app with photos of the room and the condition of each item. | WF-03 |
| UC-09 | Review the checkout statement and dispute | Student | Accept the statement or dispute a charge before the deadline. | WF-03 |
| UC-10 | Provide a refund account and track refunds | Student | Enter the bank account for refunds and follow each refund item. | WF-03 |
| UC-11 | View credit score and violations | Student | See the current score, the minimum to register and each violation. | — |
| UC-12 | Set up a term with dates and prices | Dorm manager | Create a term with its dates and room type prices and open it. | WF-01 |
| UC-13 | Import students | Dorm manager, System administrator | Load or update students from a CSV or Excel file. | — |
| UC-14 | Run room allocation | Dorm manager | Preview and commit the allocation of a room type and gender. | WF-02 |
| UC-15 | Assign a bed manually | Dorm manager | Place one waiting application on a chosen free bed. | WF-02 |
| UC-16 | Check a student in | Dorm staff | Check a student in at the front desk with an inspection record. | WF-03 |
| UC-17 | Transfer a student to another bed | Dorm manager | Move a student to another free bed during the term. | WF-03 |
| UC-18 | Check a student out and settle | Dorm staff | Inspect the room, send the checkout statement and settle. | WF-03 |
| UC-19 | Handle a forced leave | Dorm staff | Check out a student who is reserved or dropped. | — |
| UC-20 | Decide a damage dispute | Dorm manager | Keep, reduce or waive each disputed charge. | WF-03 |
| UC-21 | Record and cancel a violation | Dorm manager | Record a violation with points, or cancel one with a reason. | — |
| UC-22 | Enter utility meter readings | Dorm staff | Enter each room's monthly readings on screen or by CSV. | WF-04 |
| UC-23 | Issue the term utility bill | Accountant | Open, preview and issue the utility run of an ended term. | WF-04 |
| UC-24 | Match a bank transfer manually | Accountant | Attach a transfer the system could not match to an invoice. | WF-01 |
| UC-25 | Record a refund as paid or bounced | Accountant | Mark a refund item as transferred, or as returned by the bank. | WF-03 |
| UC-26 | Follow and write off debts | Accountant | See overdue invoices, export them, and write off a debt with a reason. | WF-04 |
| UC-27 | Manage staff accounts | System administrator | Create accounts, assign roles, lock, unlock and reset passwords. | — |
| UC-28 | Change business settings | Dorm manager, Accountant | Change a business parameter within its allowed range. | — |
| UC-29 | Verify audit log integrity | Dorm manager, System administrator | Browse the audit log and check that it was not altered. | — |
| UC-30 | Complete a room check and door-code task | Dorm staff | Check the room after a check-out and set a new door code. | WF-03 |
| UC-31 | Run scheduled jobs | Scheduler | Move terms, holds, bookings and reminders on with time (section 4.5). | WF-01, WF-03, WF-04 |
| UC-32 | Report a maintenance problem | Student | Report a problem in the room being stayed in, with category, urgency, photos and optionally the damaged item, then confirm the repair or say it is not fixed. | WF-05 |
| UC-33 | Handle a maintenance ticket | Dorm staff | Take or be given a ticket, add notes and mark it fixed; the manager assigns, hands over or cancels tickets. | WF-05 |
| UC-34 | Request a room change or a bed swap | Student | Ask to move with a reason and a wanted room type, or invite another student to swap beds and answer an invitation. | WF-08 |
| UC-35 | Decide a room change request | Dorm manager | Approve a move on a chosen bed, approve a swap, or refuse a request with a reason. | WF-08 |
| UC-36 | Publish an announcement | Dorm manager | Post an announcement to all students, students staying or chosen buildings; pin, unpin or remove it. | — |
| UC-37 | Read announcements | Student | See the announcements meant for the current stay and open them. | — |
| UC-38 | Issue and cancel a termination decision | Dorm manager | Decide that a staying student must leave by a day, with a reason, or cancel that decision. | WF-08 |
| UC-39 | Manage the room asset register | Dorm manager, Dorm staff | Set the standard items of each room type, add and remove items of a room; staff change an item's condition. | WF-06 |
| UC-40 | Schedule room checks | Dorm manager | Create, change, pause and resume a schedule of room checks by building and room group. | WF-06 |
| UC-41 | Carry out a room check run | Dorm staff | Check each room of an open run against the register, mark rooms not reachable and submit the run. | WF-06 |
| UC-42 | Set up the second registration round | Dorm manager | Set or remove the opening time, closing time and move-in day of round 2 of a term. | — |
| UC-43 | Register in the second round | Student | Apply for a free bed during round 2, at the price counted from the move-in day. | — |
| UC-44 | Request a late check-in | Student, Dorm staff | Ask, once per term, to check in after the deadline on a chosen day; staff may record the request for the student. | — |
| UC-45 | Decide a late check-in request | Dorm manager | Approve a late check-in up to a day, or refuse it with a reason. | — |
| UC-46 | Report a bank transfer | Student | Tell the dormitory that an invoice was paid by transfer, with the amount, the day and the bank reference. | WF-07 |
| UC-47 | Handle a payment report | Accountant, Dorm manager | Record the transfer by hand from the bank statement (accountant), or refuse the report with a reason. | WF-07 |
| UC-48 | Read the privacy notice and download own data | Student | Read the notice on personal data, mark it read and download one's own data as a file. | — |
| UC-49 | Request erasure of personal data | Student | Ask for one's personal data to be erased once nothing is left open. | — |
| UC-50 | Decide an erasure request | Dorm manager | Approve a request, which anonymises the student, or refuse it with a reason. | — |
| UC-51 | Publish a family day | Dorm manager | Announce a family day for chosen buildings with time slots and places, or cancel it with a reason. | — |
| UC-52 | Register relatives for a family day | Student | Register the relatives who will visit in one slot, or cancel the registration. | — |
| UC-53 | Check family day guests in and out | Dorm staff | At the front desk, check identity papers and record each guest coming in and going out. | — |
| UC-54 | Assign buildings and shifts | Dorm manager | Give staff their buildings and weekly shifts, and change one week on its own. | WF-05 |
| UC-55 | Hand over a staff member's tickets | Dorm manager | Move all unfinished tickets of one person to another person, or return them to the queue. | WF-05 |
| UC-56 | View the next-term forecast | Dorm manager, Accountant | See the expected residents and fee income of the next term by room type and gender, with an AI comment. | — |
| UC-57 | Enter past-term figures | Dorm manager | Add, change or delete the totals of an ended term that is not in the system. | — |
| UC-58 | Reconcile a bank statement | Accountant, Dorm manager | Upload the bank statement of a range of days and see what matches and what differs. | WF-07 |
| UC-59 | Settle a reconciliation difference | Accountant, Dorm manager | Record a missing transfer on an invoice (accountant), or close a difference with a note. | WF-07 |

Table: Use cases

The dorm manager can also do every use case of the dorm staff, so the front desk diagram links the manager to the same use cases as the dorm staff. The permission matrix in section 4.3 gives the exact roles of each function.

![Use cases overview | The 31 use cases of v3.0.0 with their actors; the dorm staff and the dorm manager share the front desk use cases.](../diagrams/r3-usecase-overview.png)

![Use cases of the student | A student reaches every goal of the stay from registration to refunds without visiting the front desk.](../diagrams/r3-usecase-student.png)

![Use cases of the front desk | The dorm staff run the stay at the front desk, and the dorm manager can do every one of these tasks too.](../diagrams/r3-usecase-staff.png)

![Use cases of the dorm manager | The manager alone sets up terms, runs allocation, decides disputes and changes the settings.](../diagrams/r3-usecase-manager.png)

![Use cases of the accountant, administrator and scheduler | The accountant handles money, the administrator handles accounts, and the scheduler moves the time-based steps.](../diagrams/r3-usecase-finance.png)

![Use cases added after v3.0.0: the student | Every student use case of the added modules is open in the web and the app, and staff may file a late check-in for a student.](../diagrams/r3-usecase-added-student.png)

![Use cases added after v3.0.0: staff | The manager decides and plans, the dorm staff carry out repairs, checks and family day visits, and the accountant handles the money checks.](../diagrams/r3-usecase-added-staff.png)

#### Use case specifications

| Field | UC-01 Sign in with OTP |
|---|---|
| Actor | Student; Email service |
| Trigger | The student opens the web or the app and is not signed in. |
| Preconditions | The student exists in the imported student list. |
| Main flow | 1. The student enters the student code and asks for a code. 2. The system sends a 6-digit code to the student's university email. 3. The student enters the code. 4. The system signs the student in (web session 8 hours, app session 30 days). |
| Alternative flows | 2a. The student code does not exist: the system answers exactly as in step 2 and sends nothing (BR-TK-02). |
| Exceptions | A new code within 60 seconds of the last, or more than 5 codes in an hour, is refused; a code older than 5 minutes or after 5 wrong tries is refused (BR-TK-02). |
| Postconditions | The student holds a session that only reaches student functions (BR-TK-01). |
| Business rules | BR-TK-01, BR-TK-02 |

Table: UC-01 specification

| Field | UC-02 Complete the lifestyle survey |
|---|---|
| Actor | Student |
| Trigger | The student is applying for a bed, or the manager has added a question since the student last answered. |
| Preconditions | The student is signed in. |
| Main flow | 1. The student opens the survey and sees the active questions in order. 2. The student answers each question with a number from 1 to 5; the two ends of the scale carry the labels of the question. 3. The system checks the answers and saves them with the time of the update. |
| Alternative flows | 1a. The student answered before and a new question was added: the screen marks the new questions as unanswered and keeps the old answers. 3a. The student submits again later: the new answers replace the old ones for the same questions, and answers kept for inactive questions stay stored (FR-04). |
| Exceptions | An answer that is missing, not a whole number from 1 to 5, or for a question that does not exist or is inactive: the whole submission is refused and nothing is saved. Registration does not require the survey (BR-DK-08). |
| Postconditions | The answers are stored on the student profile and are used by the compatibility score (BR-XP-02) and sent, with their meaning, to the AI explanation (BR-XP-08). |
| Business rules | BR-DK-08, BR-XP-02, BR-XP-08 |

Table: UC-02 specification

| Field | UC-03 Renew the current bed |
|---|---|
| Actor | Student |
| Trigger | The renewal window of the next term is open. |
| Preconditions | The student is signed in, holds a bed in the term just before, is studying and has no active application in the next term. |
| Main flow | 1. The student opens registration and sees the current bed and the next term's price. 2. The student renews. 3. The system creates a renewal application on hold and the term fee invoice (UC-06 follows). 4. After payment the system allocates the same bed. |
| Alternative flows | 1a. The old bed can no longer be used: the system says why and offers a new registration of the same room type within the renewal window (BR-DK-03). |
| Exceptions | Credit below `CREDIT_MIN_TO_REGISTER`: refused with the reason (BR-UT-05). Not studying: refused (BR-DK-01). Hold ends unpaid: the application expires (BR-DK-05). |
| Postconditions | Application ALLOCATED with a booking on the old bed; at the new term start the stay rolls over without check-out (BR-NP-10). |
| Business rules | BR-DK-01, BR-DK-02, BR-DK-03, BR-DK-05, BR-KY-04, BR-NP-10, BR-UT-05 |

Table: UC-03 specification

| Field | UC-04 Register for a new bed |
|---|---|
| Actor | Student |
| Trigger | New registration of the next term is open (or the renewal window, for a student whose old bed is unusable). |
| Preconditions | The student is signed in, studying, has credit at least `CREDIT_MIN_TO_REGISTER` and no active application in the term. |
| Main flow | 1. The student sees the room types with price and quota for their gender. 2. The student chooses a room type and holds a place, alone or in a group (UC-05). 3. The system reserves one unit of quota, creates the application PENDING_PAYMENT and the term fee invoice, and shows the hold deadline. 4. The student pays (UC-06). |
| Alternative flows | 2a. The student cancels before paying (UC-07). |
| Exceptions | No quota left: refused and nothing created (BR-DK-04). Already has an active application: refused (BR-DK-02). Hold ends unpaid: the application expires and the quota returns (BR-DK-05). |
| Postconditions | After payment the application is PAID_WAITING_ALLOCATION and waits for WF-02. |
| Business rules | BR-DK-01, BR-DK-02, BR-DK-04, BR-DK-05, BR-KY-04, BR-TT-01, BR-TT-03, BR-UT-05, BR-XP-07 |

Table: UC-04 specification

| Field | UC-05 Form a roommate group |
|---|---|
| Actor | Student |
| Trigger | A student who is applying wants to share a room with friends. |
| Preconditions | The student's application is on hold or paid and waiting for allocation. |
| Main flow | 1. The first student creates a group and gets a 6-character code. 2. Friends enter the code on their own applications. 3. The system checks term, room type, gender and room size and adds them. |
| Alternative flows | 3a. A member leaves the group; the group stays for the others. |
| Exceptions | Different term, room type or gender, or the group would exceed the room: refused (BR-DK-07). More than 10 wrong codes in an hour: further tries blocked (BR-DK-07). |
| Postconditions | The allocation places the group in one room (BR-XP-01). |
| Business rules | BR-DK-07, BR-XP-01 |

Table: UC-05 specification

| Field | UC-06 Pay an invoice by VietQR |
|---|---|
| Actor | Student; SePay; Accountant (manual match) |
| Trigger | The student has an unpaid or partly paid invoice. |
| Preconditions | Dormitory bank details are set (`BANK_BIN`, `BANK_ACCOUNT_NO`, `BANK_ACCOUNT_NAME`). |
| Main flow | 1. The student opens the invoice and sees the QR code, the amount still owed and the transfer content (the invoice code). 2. The student transfers from a banking app. 3. SePay calls the webhook with the transfer. 4. The system records the transaction once and applies it to the invoice. 5. The invoice becomes PAID and the application moves on. |
| Alternative flows | 4a. Underpayment: the invoice becomes PARTIALLY_PAID and the QR asks for the rest; overpayment: the excess goes to the refund queue (BR-TT-06). 4b. The content matches no invoice: the accountant matches it by hand (UC-24). |
| Exceptions | A webhook without the right key is refused; the same transaction twice is recorded once (BR-TT-05). Payment after the hold: restored if quota remains, otherwise refunded in full (BR-TT-07). Payment to a paid or cancelled invoice: refunded in full (BR-TT-06). |
| Postconditions | The invoice and the application show the payment; money not owed is in the refund queue. |
| Business rules | BR-TT-04, BR-TT-05, BR-TT-06, BR-TT-07 |

Table: UC-06 specification

| Field | UC-08 Check in and out with own inspection record |
|---|---|
| Actor | Student (Android app) |
| Trigger | The student arrives in the check-in window, or wants to leave. |
| Preconditions | Booking ASSIGNED and check-in allowed (BR-NP-01), or booking CHECKED_IN or OVERSTAY for check-out. |
| Main flow | 1. The student checks in in the app. 2. Within `CHECKIN_REPORT_HOURS` the student photographs the room and marks each item good, damaged or missing. 3. The system stores the record and shows the door code. 4. At the end the student checks out with a check-out record; the booking waits for the staff review (UC-18). |
| Alternative flows | 2a. The record is not sent in time: it is closed with every item good (BR-NP-04). |
| Exceptions | Fewer than `MIN_OVERVIEW_PHOTOS` overview photos, or a photo with an expired or reused capture token: refused (BR-NP-03). Another student still holds the bed: check-in refused. |
| Postconditions | Booking CHECKED_IN (check-in) or CHECKOUT_PENDING (check-out); the door code is hidden after check-out (BR-NP-05). |
| Business rules | BR-NK-04, BR-NP-01, BR-NP-03, BR-NP-04, BR-NP-05 |

Table: UC-08 specification

| Field | UC-09 Review the checkout statement and dispute |
|---|---|
| Actor | Student |
| Trigger | Staff sent the checkout statement (UC-18). |
| Preconditions | Booking CHECKOUT_REVIEW, deadline not passed. |
| Main flow | 1. The student opens the statement: damage, overstay, refund and the leave reason. 2. The student accepts it. 3. The system settles at once. |
| Alternative flows | 2a. The student disputes with a reason; the manager decides (UC-20). 2b. A roommate disputes their share of a shared item (BR-BT-03). |
| Exceptions | A reason shorter than 20 characters is refused (BR-BT-04). No answer within `DISPUTE_HOURS`: settled as sent (BR-NP-07). Accepting an older version of a statement that staff changed is refused. |
| Postconditions | Booking CHECKED_OUT; invoices and refunds created (BR-NP-12). |
| Business rules | BR-BT-03, BR-BT-04, BR-BT-06, BR-NP-07, BR-NP-12, BR-UT-02 |

Table: UC-09 specification

| Field | UC-10 Provide a refund account and track refunds |
|---|---|
| Actor | Student |
| Trigger | The student is owed money (a refund item exists) or wants to prepare an account before check-out. |
| Preconditions | The student is signed in. |
| Main flow | 1. The student opens the refund screen and enters the bank, the account number and the holder name. 2. The system saves the account and writes the audit log with the number masked. 3. The student follows each refund item of a cancellation or check-out in the refund list: creation date, payment date and reference. |
| Alternative flows | 1a. The student corrects the account after the bank returned a transfer: the item goes back into the next bank file (BR-HOAN-09). 3a. The item is not yet paid: the screen shows it as waiting. 3b. An excess from a bank transfer: the student follows it on the invoice's transaction list (column "Cần hoàn", marked "(đã hoàn)" once refunded) and receives a notification when the accountant marks it refunded. |
| Exceptions | The bank code is not 6 digits, the account number is not 6 to 20 digits or the holder name is empty: refused. A refund item (cancellation or check-out) is in an exported transfer file and not yet marked refunded: changing the account is refused (BR-HOAN-09). An item of a student with no account stays in the queue marked "no account". |
| Postconditions | The accountant sees the full account number; every other role sees it masked (FR-27). The student sees the date and reference once an item of a cancellation or check-out is paid (BR-HOAN-10), and sees an excess from a transfer, and when it is refunded, on the invoice's transaction list. |
| Business rules | BR-HOAN-09, BR-HOAN-10, BR-NK-04 |

Table: UC-10 specification

| Field | UC-12 Set up a term with dates and prices |
|---|---|
| Actor | Dorm manager |
| Trigger | A new term has to be prepared before its renewal and registration windows. |
| Preconditions | The room types exist; no other term has the same season and year. |
| Main flow | 1. The manager creates the term with its season, year, start and end date and the four dates: renewal open and close, new registration open and close. 2. The manager enters the price of each room type for the term. 3. The manager opens the term. 4. The system checks the dates and the prices and moves the term from DRAFT to OPEN. |
| Alternative flows | 1a. The manager saves the term as DRAFT with some dates left blank and completes it later. 4a. The manager later moves the term to ACTIVE or CLOSED by hand before the scheduler does (UC-31, BR-KY-05). |
| Exceptions | Start date not before the end date, or the dates out of order (renewal open < renewal close ≤ registration open < registration close ≤ start): refused (BR-KY-04). A date left blank when opening, or a room type without a price: refused and the missing room types are named. Dates overlapping another term, or a second term of the same season and year: refused. A move other than the next status (for example ACTIVE back to OPEN): refused (BR-KY-05). An ACTIVE or CLOSED term cannot be edited; only a DRAFT term without applications can be deleted. |
| Postconditions | The term is OPEN and students can renew and register in their windows; the term is then moved by UC-31. |
| Business rules | BR-KY-01, BR-KY-02, BR-KY-03, BR-KY-04, BR-KY-05 |

Table: UC-12 specification

| Field | UC-14 Run room allocation |
|---|---|
| Actor | Dorm manager; Email service; AI service |
| Trigger | New registration closed and paid applications wait. |
| Preconditions | The term is OPEN or ACTIVE and has paid applications waiting. |
| Main flow | 1. The manager chooses room type and gender (or all) and whether to split oversized groups. 2. The system discards older previews of the term and places applicants: groups first, in paid order, then singles by compatibility score. 3. The manager reviews rooms, scores and exceptions. 4. The manager commits. 5. The system creates bookings, marks applications ALLOCATED and emails each student. |
| Alternative flows | 3a. The manager discards the preview and runs it again with other options. 3b. The manager opens a room and asks for an AI explanation; the system shows a saved one or asks the AI service (BR-XP-08). If no explanation comes, the screen says so and the preview stays usable. |
| Exceptions | Data changed since the preview: the preview is STALE and cannot be committed (BR-XP-03). A group larger than any free room is listed as an exception unless splitting is allowed (BR-XP-01). |
| Postconditions | Students hold ASSIGNED bookings; exceptions wait for UC-15. |
| Business rules | BR-XP-01, BR-XP-02, BR-XP-03, BR-XP-08 |

Table: UC-14 specification

| Field | UC-15 Assign a bed manually |
|---|---|
| Actor | Dorm manager |
| Trigger | A paid application is left without a bed after allocation. |
| Preconditions | Application PAID_WAITING_ALLOCATION. |
| Main flow | 1. The manager opens the application and sees free beds of the same room type and gender. 2. The manager picks a bed. 3. The system creates the booking and marks the application ALLOCATED. |
| Alternative flows | — |
| Exceptions | The bed is no longer free or not of the same room type and gender: refused (BR-XP-04). Open previews of the term become STALE (BR-XP-03). |
| Postconditions | The student holds an ASSIGNED booking. |
| Business rules | BR-XP-03, BR-XP-04 |

Table: UC-15 specification

| Field | UC-16 Check a student in |
|---|---|
| Actor | Dorm staff |
| Trigger | A student with an ASSIGNED booking comes to the front desk. |
| Preconditions | Term OPEN or ACTIVE, today within `CHECKIN_EARLY_DAYS` before the start (BR-NP-01). |
| Main flow | 1. Staff find the student. 2. Staff record the condition of each item. 3. The system marks the booking CHECKED_IN. |
| Alternative flows | 3a. The room has no door code: the system opens a door-code task (BR-NP-06). |
| Exceptions | The booking is NO_SHOW or outside the window: refused (BR-NP-01, BR-NP-02). |
| Postconditions | Booking CHECKED_IN with a check-in record. |
| Business rules | BR-NP-01, BR-NP-02, BR-NP-03, BR-NP-06 |

Table: UC-16 specification

| Field | UC-17 Transfer a student to another bed |
|---|---|
| Actor | Dorm manager |
| Trigger | A student has to change bed during the term. |
| Preconditions | Booking ASSIGNED or CHECKED_IN; term OPEN or ACTIVE. |
| Main flow | 1. The manager chooses a free bed of the same gender; the system shows the price difference. 2. The manager enters a reason, optionally with a check-in record for the new room, and confirms. 3. The system closes the old booking as TRANSFERRED and opens the new one. 4. The system charges the difference with a 7-day invoice or puts the refund in the queue. |
| Alternative flows | 4a. `ROOM_DIFF_MODE` is `NONE`: no money moves (BR-XP-06). 4b. The student has an unpaid price-difference invoice: a refund reduces it first (BR-XP-06). |
| Exceptions | Bed taken, under maintenance or of the other gender, no reason, term not open or active: refused (BR-XP-05). |
| Postconditions | The student stays on the new bed; the old room gets a door-code task (BR-NP-06). |
| Business rules | BR-NP-06, BR-TT-09, BR-XP-05, BR-XP-06 |

Table: UC-17 specification

| Field | UC-18 Check a student out and settle |
|---|---|
| Actor | Dorm staff |
| Trigger | The student leaves (end of term, own request, or overstay). |
| Preconditions | Booking CHECKED_IN, OVERSTAY or CHECKOUT_PENDING. |
| Main flow | 1. Staff inspect the room item by item against the check-in record. 2. Staff choose the leave reason. 3. The system shows the statement: damage at catalogue prices, overstay days, the term fee refund for unused days. 4. Staff send it. 5. The booking waits for the student (UC-09). |
| Alternative flows | 3a. Staff change the damage amount and give a reason (BR-BT-02). 3b. A shared item is split among roommates (BR-BT-03). |
| Exceptions | An OVERSTAY booking needs at least one photo and a reason of at least 20 characters. An item staff mark worse than the student's record needs its own photo. No leave reason when leaving early: refused (BR-HOAN-07). |
| Postconditions | Booking CHECKOUT_REVIEW, door-code task opened (BR-NP-06); after settlement CHECKED_OUT with invoices and refunds (BR-NP-12). |
| Business rules | BR-BT-01, BR-BT-02, BR-BT-03, BR-HOAN-01, BR-HOAN-03, BR-HOAN-04, BR-HOAN-05, BR-HOAN-07, BR-NP-06, BR-NP-09, BR-NP-12 |

Table: UC-18 specification

| Field | UC-20 Decide a damage dispute |
|---|---|
| Actor | Dorm manager |
| Trigger | A student disputed a statement or a share. |
| Preconditions | Booking CHECKOUT_REVIEW with an open dispute. |
| Main flow | 1. The manager opens the dispute and compares the check-in and check-out photos with their hash and capture time. 2. For each charge, and the overstay fee, the manager keeps, reduces or waives it with a reason. 3. The system settles the booking and tells the student and the roommates concerned. |
| Alternative flows | 2a. The manager changes how a shared charge is split. |
| Exceptions | A reduced amount not lower than the current amount is refused. |
| Postconditions | Booking CHECKED_OUT; the decision is final (BR-BT-04) and written to the audit log. |
| Business rules | BR-BT-04, BR-BT-05 |

Table: UC-20 specification

| Field | UC-22 Enter utility meter readings |
|---|---|
| Actor | Dorm staff |
| Trigger | A month has ended. |
| Preconditions | The month has been opened for readings. |
| Main flow | 1. Staff enter each room's electricity and water readings, or upload a CSV file. 2. The system fills the previous reading from the last entry and checks each row. 3. The system saves the readings. |
| Alternative flows | 1a. Staff correct an older month before the term is billed; the next month's starting reading follows (BR-DN-01). |
| Exceptions | Any bad row in a file: nothing is written (BR-DN-01). A reading lower than the previous one: refused; usage over 5 times the average of the three previous months: warning (BR-DN-08). |
| Postconditions | Readings stored for the month. |
| Business rules | BR-DN-01, BR-DN-07, BR-DN-08 |

Table: UC-22 specification

| Field | UC-23 Issue the term utility bill |
|---|---|
| Actor | Accountant; Email service |
| Trigger | The term has ended. |
| Preconditions | Readings exist for every month of the term. |
| Main flow | 1. The accountant (or manager) opens the utility run of the term. 2. The accountant previews it: usage over the allowance per room, price, and each student's share by nights. 3. The accountant issues it. 4. The system creates one invoice per student, due in `UTILITY_DUE_DAYS`, and emails it. |
| Alternative flows | 2a. The split mode is `EQUAL`: shares are equal (BR-DN-05). |
| Exceptions | Missing readings: no preview, the system lists the rooms. Data changed after the preview: issue refused until a new preview. |
| Postconditions | Run ISSUED with the prices of that day (BR-DN-04). |
| Business rules | BR-DN-02, BR-DN-03, BR-DN-04, BR-DN-05, BR-DN-06, BR-TT-09 |

Table: UC-23 specification

| Field | UC-24 Match a bank transfer manually |
|---|---|
| Actor | Accountant |
| Trigger | A bank transfer arrived through the webhook and is marked UNMATCHED. |
| Preconditions | The transaction result is UNMATCHED: its content had no invoice code, several different codes, or a code of no invoice. |
| Main flow | 1. The accountant opens the transfers list, filters the unmatched ones and reads the content and the note that says why it did not match. 2. The accountant chooses the transfer and the invoice it pays. 3. The system applies the amount to the invoice with the same rules as for a webhook (UC-06) and records who matched it and when. 4. The audit log keeps the match. |
| Alternative flows | 3a. The amount is short: the invoice becomes PARTIALLY_PAID. 3b. The amount is more than owed, or the invoice is already paid or cancelled: the excess goes to the refund queue (UC-25, BR-TT-06). 3c. The payment is after the hold: restored if quota remains, otherwise refunded in full (BR-TT-07). |
| Exceptions | A transaction that is not UNMATCHED cannot be matched again; an invoice that does not exist is refused. The system does not refund a transfer that matches no invoice; the accountant must match it first. |
| Postconditions | The transaction shows the invoice and its result; the invoice and the application show the payment. |
| Business rules | BR-TT-05, BR-TT-06, BR-TT-07 |

Table: UC-24 specification

| Field | UC-25 Record a refund as paid or bounced |
|---|---|
| Actor | Accountant |
| Trigger | The refund queue holds items: money to give back after a cancellation, an overpayment, a check-out settlement or a late payment. |
| Preconditions | The item is in the refund queue and not yet marked refunded. |
| Main flow | 1. The accountant exports the queue as the bank transfer file; the system marks the refund items of cancellations and check-outs that have an account as exported, which locks the student account (transfer excesses are listed but not locked). 2. The accountant transfers the money in the bank, outside the system. 3. The accountant marks each item refunded with the date and a reference. 4. The system saves it, writes the audit log and notifies the student. |
| Alternative flows | 3a. The bank sent the transfer back: the accountant marks the item bounced with a reason of at least 10 characters; the item leaves the exported state, the student account unlocks, and the item stays out of the next file until the student saves the account again (BR-HOAN-09). 3b. For an excess or a late transfer, marking it refunded covers the whole amount owed on that transfer at that moment; an amount that falls due later on the same transfer is added to its note with its date and reference. |
| Exceptions | An item already refunded: refused (BR-HOAN-11). A refund date after today in business time: refused (BR-HOAN-12). Marking bounced an item that is not exported or already refunded, and any transfer excess: refused. The system never sends money (BR-TT-08). |
| Postconditions | The item shows its date and reference to the student (BR-HOAN-10); the queue no longer lists it. |
| Business rules | BR-HOAN-09, BR-HOAN-10, BR-HOAN-11, BR-HOAN-12, BR-TT-08 |

Table: UC-25 specification

| Field | UC-26 Follow and write off debts |
|---|---|
| Actor | Accountant |
| Trigger | Invoices are past their due date. |
| Preconditions | — |
| Main flow | 1. The accountant opens the debt list, filtered by overdue and by students still living in the dormitory. 2. The accountant exports it as CSV. 3. For a debt that will not be collected, the accountant writes it off with a reason. |
| Alternative flows | — |
| Exceptions | Reason shorter than 20 characters: refused (BR-BT-06). |
| Postconditions | An unpaid invoice is cancelled; a partly paid one is lowered to the amount paid, without refund (BR-BT-06). |
| Business rules | BR-BT-06, BR-TK-01 |

Table: UC-26 specification

| Field | UC-30 Complete a room check and door-code task |
|---|---|
| Actor | Dorm staff |
| Trigger | A task is open: after a student check-out (room check), after an overstay check-out, a transfer of a checked-in student or a check-in to a room with no code (door code). |
| Preconditions | The task is OPEN. A room has at most one open DOOR_CODE task. |
| Main flow | 1. Staff open the task list, filter by building, type, status or overdue, and choose a task. 2. For a room check, staff confirm the room was inspected (this is done when the check-out is reviewed, UC-18). 3. Staff enter the new door code of the room. 4. The system stores the code, and closes the task as DONE once the room is inspected and the code is changed, in either order. |
| Alternative flows | 3a. The code is changed first: a ROOM_CHECK stays open until the inspection is confirmed. 4a. A DOOR_CODE task closes as soon as the code is changed. 4b. Changing the code of a room also closes its other open door-code tasks. |
| Exceptions | A task past its due time is shown as overdue and counted for the manager. The code is never written to logs, the audit log or push messages (BR-NP-05). |
| Postconditions | The task is DONE with the staff and time; the door code is shown only to students currently checked in to the room (BR-NP-05). |
| Business rules | BR-NK-04, BR-NP-05, BR-NP-06 |

Table: UC-30 specification

| Field | UC-31 Run scheduled jobs |
|---|---|
| Actor | Scheduler |
| Trigger | The scheduler starts a tick 60 seconds after the previous one ends (the demo build can also advance business time by hand). |
| Preconditions | No other tick is running (one tick at a time, enforced by a database lock). |
| Main flow | 1. The tick runs the instant jobs against the current business time. 2. For each daily job, the tick runs every business day from the day after its last run up to today, each day in its own transaction. 3. The tick records the last run and a summary per job. 4. The report lists what each job changed (section 4.5). |
| Alternative flows | 2a. A job with no earlier run starts today and does not backfill. 2b. Business time moved forward several days: each missed day is processed once, in order (FR-44). 1a. Another tick is already running: this tick is skipped; the demo "advance" waits for it instead. |
| Exceptions | A daily job fails on a day: that day is rolled back with its progress, the job stops for this tick and runs the same day again at the next tick; the other jobs are not blocked. An instant job fails: the error is reported and the other jobs go on. |
| Postconditions | Each business day has been processed once per job; running the scheduler again changes nothing (FR-44). |
| Business rules | BR-BT-06, BR-DK-05, BR-HOAN-06, BR-KY-05, BR-KY-06, BR-NK-03, BR-NP-02, BR-NP-04, BR-NP-07, BR-NP-08, BR-NP-10, BR-TT-10 |

Table: UC-31 specification

| Field | UC-32 Report a maintenance problem |
|---|---|
| Actor | Student |
| Trigger | Something in the room the student stays in is broken. |
| Preconditions | The student's booking is CHECKED_IN or OVERSTAY. |
| Main flow | 1. The student opens Sửa chữa from the room screen and sees the tickets of the room not yet closed. 2. The student chooses a category, an urgency, writes a description, may allow staff in while away, may choose the damaged item of the bed or room, and in the app takes up to 5 photos. 3. The system creates the ticket `SC-000000` as OPEN and marks the chosen item damaged. 4. When staff mark it fixed, the student is notified with the confirmation deadline. 5. The student confirms; the ticket is CLOSED. |
| Alternative flows | 5a. The student says it is not fixed, with a reason: the ticket is IN_PROGRESS again and the item damaged (BR-TS-05). 5b. No answer within `MAINTENANCE_CONFIRM_DAYS` days: the ticket closes by itself. 3a. While the ticket is OPEN the reporting student may cancel it. |
| Exceptions | A student not in the room, or a photo taken for another purpose or already used, is refused. The student web sends tickets without photos. |
| Postconditions | The ticket is in the staff list with the room, the urgency and the photos; roommates see it too. |
| Business rules | BR-TS-05, BR-NV-05 |

Table: UC-32 specification

| Field | UC-33 Handle a maintenance ticket |
|---|---|
| Actor | Dorm staff; Dorm manager; Scheduler |
| Trigger | A ticket is OPEN. |
| Preconditions | The staff member is dorm staff, dorm manager or administrator and the account is active. |
| Main flow | 1. The scheduler gives the ticket to the person of the building on duty with the fewest unfinished tickets (BR-NV-05). 2. Staff open Sửa chữa, filtered on their tickets, and take the ticket: it becomes IN_PROGRESS and the student is told. 3. Staff add notes while repairing. 4. Staff mark it fixed with a note: RESOLVED, and the item is good again. |
| Alternative flows | 2a. The manager assigns or reassigns the ticket to an active staff member or manager. 4a. A ticket opened by a room check closes at once (BR-KT-04). 4b. The manager cancels the ticket with a reason. |
| Exceptions | A second person taking the same ticket at the same moment is refused. Only the holder or the manager marks a ticket fixed. When the holder is locked, loses both dormitory roles or leaves the building, the ticket goes back to the queue (BR-NV-06). |
| Postconditions | Every change is in the ticket's history and the audit log. |
| Business rules | BR-NV-05, BR-NV-06, BR-NV-08, BR-KT-04, BR-TS-05 |

Table: UC-33 specification

| Field | UC-34 Request a room change or a bed swap |
|---|---|
| Actor | Student |
| Trigger | The student wants another bed during the term. |
| Preconditions | The student's booking is CHECKED_IN in an OPEN or ACTIVE term, with no overdue invoice, no open request, no renewal for the next term and no leave decision. |
| Main flow | 1. The student opens Đổi phòng and sees the estimated price difference of each room type. 2. The student asks to move with a reason and optionally a room type. 3. The system creates the request as PENDING. 4. The manager approves it on a bed no dearer than asked; the student is notified of the new room, the difference and the check-in record to make. |
| Alternative flows | 2a. The student invites another student by student code, with a reason: the request is INVITED; the invited student accepts within `ROOM_SWAP_INVITE_DAYS` days and it becomes PENDING; the manager approves and both stays swap with no money (BR-XP-10). 2b. The invited student declines, or the invitation expires. |
| Exceptions | An invitation to a student who does not qualify gets the same sentence as an unknown student code; a sixth invitation in 24 hours is refused. A stay that changes closes the request (NS-16). |
| Postconditions | The approved move or swap is in both stays' history, with door-code tasks for the rooms. |
| Business rules | BR-XP-09, BR-XP-10, BR-XP-06, BR-CD-03 |

Table: UC-34 specification

| Field | UC-41 Carry out a room check run |
|---|---|
| Actor | Dorm staff |
| Trigger | A check run opened on its day (NS-13). |
| Preconditions | The run is OPEN; its list of rooms was fixed when it opened. |
| Main flow | 1. Staff open the run and choose a room. 2. The form shows the items of the room from the asset register. 3. Staff change only the items that differ, with a note for new damage, and may add photos. 4. The system writes the conditions to the register and opens a ticket for each damaged or missing item without an open ticket. 5. When every room is done, staff submit the run. |
| Alternative flows | 1a. A room cannot be entered: staff mark it not reachable. 5a. Rooms are left: staff confirm, and those rooms go to a 3-day make-up run (BR-KT-05). |
| Exceptions | If the register changed or another person saved the room after it was opened, the save is refused and the room must be read again (BR-KT-03). A submitted run cannot be edited. |
| Postconditions | The register shows the conditions found; nobody is charged. |
| Business rules | BR-KT-03, BR-KT-04, BR-KT-05 |

Table: UC-41 specification

| Field | UC-46 Report a bank transfer |
|---|---|
| Actor | Student |
| Trigger | The student paid by transfer but the invoice still shows money owed. |
| Preconditions | The invoice belongs to the student and has money owed, or is a registration invoice cancelled by an expired hold in the last 7 days. |
| Main flow | 1. The student opens the invoice and chooses to report a transfer. 2. The student enters the amount, the day of the transfer and, if known, the bank reference. 3. The system stores the report as WAITING; on the first report while the hold runs, the place is kept for at least `PAYMENT_REPORT_HOLD_HOURS`. 4. The report closes when a transaction is applied to the invoice. |
| Alternative flows | 4a. The accountant or the manager refuses it with a reason; the student may report again. |
| Exceptions | A second waiting report for the same invoice is refused; after 3 refused reports the student is told to go to the office (BR-TT-11). |
| Postconditions | The invoice is unchanged until a transaction is applied. |
| Business rules | BR-TT-11, BR-TT-12, BR-TT-13 |

Table: UC-46 specification

| Field | UC-58 Reconcile a bank statement |
|---|---|
| Actor | Accountant; Dorm manager |
| Trigger | The accountant has downloaded the statement of the dormitory account from the bank. |
| Preconditions | The range of days is not after today and at most 366 days long. |
| Main flow | 1. The user opens Thanh toán, tab Đối soát, chooses the range and the file (.xlsx, .xls or .csv) and starts the comparison. 2. The system reads the money in, skipping money out and days outside the range. 3. It matches each line to a transaction by bank reference and amount, then by invoice code and amount within 1 day when each side has one candidate (BR-TT-16). 4. It stores the run with the counts and the differences only, replacing the open differences of earlier runs in the same days (BR-TT-18). 5. The screen shows the matches, the three kinds of difference and the lines skipped. |
| Alternative flows | 1a. The user downloads the template and copies the statement into it. 5a. The file covers fewer days than the range: the screen warns that "not in the bank" may be wrong. |
| Exceptions | A missing column, or a line with money whose day or amount cannot be read, refuses the whole file with the line number (BR-TT-15). |
| Postconditions | The run and its differences are kept; the file is not. Open differences are counted on the dashboard. |
| Business rules | BR-TT-15, BR-TT-16, BR-TT-18 |

Table: UC-58 specification

| Field | UC-59 Settle a reconciliation difference |
|---|---|
| Actor | Accountant; Dorm manager |
| Trigger | A run has an OPEN difference. |
| Preconditions | The difference is OPEN in the latest run of its days. |
| Main flow | 1. The accountant chooses a difference missing in the system that has a bank reference. 2. The system suggests the invoice named in the content. 3. The accountant confirms the invoice. 4. The system records the transfer as a transaction of that day and applies it under the payment rules; the difference is RECORDED. |
| Alternative flows | 1a. Any difference: the accountant or the manager closes it with a note of 10 to 500 characters; it is CLOSED. |
| Exceptions | The person who recorded a transaction by hand cannot close its difference (BR-TT-17). A reference already recorded, or a difference already decided, is refused. A late SePay transfer that may be the same money waits for a person. |
| Postconditions | Money changes only through the recorded transaction; nothing is deleted. |
| Business rules | BR-TT-17, BR-TT-14 |

Table: UC-59 specification

### 4.3 Functional Requirements

Priority follows MoSCoW: **Must** is needed by a core workflow or by law and security; **Should** is expected by users but a workaround exists; **Could** helps the demo or reporting. Every Must requirement has acceptance criteria in Given/When/Then form, which Report 5 turns into test cases.
<!-- src: grep -c '^| FR-' (bảng FR dưới) → 79; Must: grep '^| FR-' | grep -c '| Must |' → 28 -->

| ID | Requirement | Actor | UC | BR | Priority | Acceptance criteria |
|---|---|---|---|---|---|---|
| FR-01 | The system shall sign a student in with the student code and a 6-digit email OTP. | Student | UC-01 | BR-TK-02 | Must | Given a student code that exists, when a code is requested, then a 6-digit code is emailed and accepted for 5 minutes. Given a code that does not exist, when a code is requested, then the answer is the same and no email is sent. Given 5 wrong tries, when the right code is entered, then it is refused. |
| FR-02 | The system shall sign staff in with email and password and force a change of a temporary password at first sign-in. | All staff roles | UC-27 | BR-TK-03, BR-TK-04 | Must | Given a temporary password, when the staff member signs in, then every function except changing the password is refused until it is changed. Given a locked account, when any request is made with an old session, then it is refused. |
| FR-03 | The system shall restrict each function to the roles in the permission matrix below. | All | UC-01, UC-27 | BR-TK-01 | Must | Given a student session, when an admin function is called, then it is refused with 403. Given no session, when any admin function is called, then it is refused with 401. |
| FR-04 | The system shall store each student's answers to the lifestyle survey. | Student | UC-02 | BR-DK-08 | Should | Answers can be changed at any time; allocation uses the answers it finds when it runs. |
| FR-05 | The system shall show the registration phase of the next term and, when the student cannot apply, the reason. | Student | UC-03, UC-04 | BR-KY-04, BR-DK-01, BR-DK-02, BR-UT-05 | Must | Given a student with credit 45 and minimum 50, when registration is opened, then applying is refused with the score and the minimum shown. Given credit equal to the minimum, when the student applies, then it is accepted. |
| FR-06 | The system shall let a student renew the current bed during the renewal window, and say why when the bed cannot be renewed. | Student | UC-03 | BR-DK-03 | Must | Given a bed under maintenance, when the student opens renewal, then renewal is refused with the reason and a new registration of the same room type is offered. Given a usable bed, when the renewal is paid, then the application is ALLOCATED on the same bed. |
| FR-07 | The system shall create a new application only while quota remains for the room type and gender, never selling more than the quota. | Student | UC-04 | BR-DK-04, BR-XP-07 | Must | Given 5 places and 20 students applying at the same time, when they all apply, then exactly 5 applications are created. |
| FR-08 | The system shall let applicants form a roommate group with a 6-character code within the same term, room type and gender. | Student | UC-05 | BR-DK-07 | Should | A group never grows beyond the room's beds; 10 wrong codes in an hour block further tries. |
| FR-09 | The system shall create the term fee invoice with each application and hold the place for `HOLD_HOURS`. | Student | UC-04 | BR-TT-01, BR-TT-03, BR-DK-05 | Must | Given a new application, when it is created, then one invoice for the term price exists with no deposit line, and the hold ends `HOLD_HOURS` later. |
| FR-10 | The system shall show a VietQR code, the amount still owed and the transfer content for each unpaid invoice. | Student | UC-06 | BR-TT-04 | Must | Given a partly paid invoice, when it is opened, then the QR asks for the remaining amount and the content holds the invoice code. |
| FR-11 | The system shall record each bank transfer reported by SePay once and apply it to the matching invoice. | SePay | UC-06 | BR-TT-05, BR-TT-06 | Must | Given a webhook without the key, when it arrives, then it is refused. Given the same transaction twice, when both arrive, then it is recorded once. Given an overpayment, when it is applied, then the invoice is PAID and the excess is in the refund queue. |
| FR-12 | The system shall settle a full payment that arrives after the hold by restoring the application when quota remains and refunding it otherwise. | SePay | UC-06 | BR-TT-07 | Must | Given an expired application and no quota left, when its full payment arrives, then it becomes LATE_PAYMENT_HOLD and the amount is in the refund queue. |
| FR-13 | The system shall let a student cancel an unpaid application and the manager cancel a paid one with a reason. | Student, Dorm manager | UC-07 | BR-DK-06 | Should | Cancelling a paid application puts the amount in the refund queue. |
| FR-14 | The system shall preview an allocation per room type and gender, placing groups together in paid order and singles by compatibility score. | Dorm manager | UC-14 | BR-XP-01, BR-XP-02 | Must | Given a group of 7 and no room of 7, when the preview runs without splitting, then the group is listed as an exception. Given splitting allowed, when the preview runs, then the group is placed in more than one room. |
| FR-15 | The system shall commit a preview only if the data has not changed since it was made. | Dorm manager | UC-14 | BR-XP-03 | Must | Given a preview and then a manual assignment in the same term, when the preview is committed, then it is refused as STALE. |
| FR-16 | The system shall email each student the allocated room when an allocation is committed. | Dorm manager | UC-14 | BR-XP-03 | Should | One email per allocated student. |
| FR-17 | The system shall let the manager assign a waiting application to a free bed of the same room type and gender. | Dorm manager | UC-15 | BR-XP-04 | Should | A bed of another gender is refused. |
| FR-18 | The system shall check a student in with an inspection record only within the check-in window. | Dorm staff | UC-16 | BR-NP-01, BR-NP-03 | Must | Given a term starting on 01/01 and `CHECKIN_EARLY_DAYS` 3, when check-in is tried on 28/12, then it is refused; on 29/12 it is accepted and the booking is CHECKED_IN. |
| FR-19 | The system shall let a student check in and out in the app with their own inspection record and photos taken with a one-time capture token. | Student | UC-08 | BR-NP-03, BR-NP-04 | Should | A record with fewer than `MIN_OVERVIEW_PHOTOS` overview photos is refused; a record not sent within `CHECKIN_REPORT_HOURS` is closed as all good. |
| FR-20 | The system shall show the door code only to students currently checked in to the room and never write it to logs, the audit log or push messages. | Student | UC-08, UC-30 | BR-NP-05, BR-NK-04 | Must | Given a booking OVERSTAY or CHECKOUT_PENDING, when the door code is requested, then it is refused. Given any audit entry, when it is read, then no door code appears. |
| FR-21 | The system shall transfer a student to a free bed of the same gender with a reason and charge or refund the price difference. | Dorm manager | UC-17 | BR-XP-05, BR-XP-06, BR-TT-09 | Must | Given a move to a room type 500,000 ₫ dearer for the remaining term, when the transfer is made with `ROOM_DIFF_MODE` `PRORATA`, then a price-difference invoice due in 7 days is created and the old booking is TRANSFERRED. |
| FR-22 | The system shall build the checkout statement from the check-in and check-out records, the replacement prices, the overstay days and the leave reason. | Dorm staff | UC-18 | BR-BT-01, BR-BT-02, BR-BT-03, BR-NP-09, BR-HOAN-07 | Must | Given a shared item worth 300,000 ₫ missing in a room of 4, when the statement is sent, then each roommate is charged 75,000 ₫. Given a damage amount changed by staff without a reason, when it is sent, then it is refused. |
| FR-23 | The system shall let the student accept or dispute the statement within `DISPUTE_HOURS` and settle it as sent when there is no answer. | Student | UC-09 | BR-NP-07, BR-BT-04 | Must | Given a dispute reason of 19 characters, when it is sent, then it is refused. Given no answer when `DISPUTE_HOURS` pass, when the scheduler runs, then the booking is CHECKED_OUT as in the statement. |
| FR-24 | The system shall settle a check-out by creating damage and overstay invoices and putting money owed to the student in the refund queue, without setting one against the other. | Dorm staff | UC-18 | BR-NP-12, BR-HOAN-01, BR-HOAN-03, BR-HOAN-04, BR-HOAN-05 | Must | Given a damage charge and a term fee refund, when the booking is settled, then one invoice and one refund item exist with their full amounts. |
| FR-25 | The system shall let the manager keep, reduce or waive each disputed charge with a reason, showing both records' photos with hash and capture time. | Dorm manager | UC-20 | BR-BT-04, BR-BT-05 | Must | Given a disputed charge of 75,000 ₫, when the manager reduces it to 75,000 ₫, then it is refused; when to 50,000 ₫ with a reason, then the booking is settled and the student is notified. |
| FR-26 | The system shall list students who are reserved or dropped and still hold a bed, and check them out with the voluntary refund percent. | Dorm staff | UC-19 | BR-NP-11, BR-HOAN-03 | Should | A reserved student with an ASSIGNED booking leaves at once as CANCELLED. |
| FR-27 | The system shall let a student enter a refund bank account, keep only the masked number in the audit log, and lock it while a refund is being transferred. | Student | UC-10 | BR-HOAN-09, BR-NK-04 | Should | Changing the account is refused while an exported item is not yet marked refunded. |
| FR-28 | The system shall show each refund item to the student with its creation date, payment date and reference. | Student | UC-10 | BR-HOAN-10 | Should | — |
| FR-29 | The system shall keep a refund queue that the accountant exports and marks as refunded once, with a date not after today, or as bounced. | Accountant | UC-25 | BR-TT-08, BR-HOAN-11, BR-HOAN-12, BR-HOAN-09 | Must | Given a refunded item, when it is marked again, then it is refused. Given a date tomorrow, when an item is marked, then it is refused. Given a bounced item, when it is marked, then it returns to the queue and the student's account unlocks. |
| FR-30 | The system shall let the accountant match an unmatched transfer to an invoice. | Accountant | UC-24 | BR-TT-05 | Should | — |
| FR-31 | The system shall accept monthly meter readings on screen or by CSV, all rows or none, refusing lower readings and warning on unusual usage. | Dorm staff | UC-22 | BR-DN-01, BR-DN-07, BR-DN-08 | Must | Given a file whose third row is lower than the previous reading, when it is uploaded, then no row is written and the row is named. Given usage 6 times the three-month average, when it is saved, then it is kept with a warning. |
| FR-32 | The system shall bill utilities once per ended term: usage over the room allowance, priced per kWh and m³ and split by nights stayed. | Accountant | UC-23 | BR-DN-02, BR-DN-03, BR-DN-04, BR-DN-05, BR-DN-06, BR-TT-09 | Must | Given a room that used 260 kWh against an allowance of 200 kWh, water within its allowance, split mode `NIGHTS` and two students staying 60 and 30 nights, when the run is issued at 2,500 ₫ per kWh, then they are charged 100,000 ₫ and 50,000 ₫, due in `UTILITY_DUE_DAYS`. |
| FR-33 | The system shall list overdue invoices with filters and export them as CSV. | Accountant | UC-26 | BR-BT-06 | Should | — |
| FR-34 | The system shall let the accountant write off a debt with a reason of at least 20 characters. | Accountant | UC-26 | BR-BT-06 | Should | A partly paid invoice is lowered to the amount paid. |
| FR-35 | The system shall let the manager record a violation and cancel one with a reason, and notify the student. | Dorm manager | UC-21 | BR-UT-02, BR-UT-03 | Should | A violation dated tomorrow or with 0 points is refused; a cancelled one stays visible. |
| FR-36 | The system shall compute each student's credit score when needed and show it with the violations. | Student | UC-11 | BR-UT-01, BR-UT-04 | Should | Score = `CREDIT_START` minus the points of violations not cancelled. |
| FR-37 | The system shall let the manager create a term with its dates and prices and open it only when all four registration dates are set. | Dorm manager | UC-12 | BR-KY-01, BR-KY-02, BR-KY-03, BR-KY-04 | Must | Given a term without the new registration close date, when it is opened, then it is refused. |
| FR-38 | The system shall move a term only forward: the manager opens it, the scheduler makes it ACTIVE from the start date and CLOSED after the end date, and the manager may make either move earlier by hand. | Dorm manager, Scheduler | UC-12, UC-31 | BR-KY-05 | Must | Given an ACTIVE term, when it is set back to OPEN, then it is refused. |
| FR-39 | The system shall import students from a CSV or Excel file of at most 5,000 rows, checking the student code format. | Dorm manager | UC-13 | BR-TK-05, BR-TK-06 | Must | Given a file of 5,001 rows, when it is imported, then it is refused. Given code SE200035, when it is imported, then major and cohort are derived. |
| FR-40 | The system shall let the administrator create staff accounts, assign roles, lock, unlock and reset passwords, never deleting an account or locking the last administrator. | System administrator | UC-27 | BR-TK-03, BR-TK-04 | Must | Given one unlocked administrator, when it is locked, then it is refused. Given a locked account, when it was signed in, then its sessions end at once. |
| FR-41 | The system shall let the manager and the accountant change business settings only within each setting's range. | Dorm manager, Accountant | UC-28 | BR-TK-07 | Should | A value outside the range is refused with the range. |
| FR-42 | The system shall write a hash-chained audit entry for each sensitive action in the same transaction and check the chain and the photos daily and on demand. | Dorm manager, System administrator | UC-29 | BR-NK-01, BR-NK-02, BR-NK-03 | Must | Given an entry changed directly in the database, when the check runs, then it reports the changed entry. Given a deleted photo, when the check runs, then it reports the missing photo. |
| FR-43 | The system shall open a room-check and door-code task after each check-out and close it when staff set a new code. | Dorm staff | UC-30 | BR-NP-06 | Should | The task is due `CHECKOUT_TASK_HOURS` after it opens. |
| FR-44 | The system shall run the scheduled jobs of section 4.5 every minute on business time, each business day once. | Scheduler | UC-31 | BR-DK-05, BR-NP-02, BR-HOAN-06, BR-NP-04, BR-NP-07, BR-NP-08, BR-NP-10, BR-BT-06, BR-NK-03 | Must | Given business time moved forward 10 days, when the scheduler runs, then each of the 10 business days is processed once, and running the scheduler again changes nothing. |
| FR-45 | The system shall notify students in the app (and by push when enabled) of allocation, violations, statements, dispute decisions and reminders. | Student | UC-09, UC-11 | BR-UT-02, BR-BT-06 | Should | Without a push key every notice is still in the in-app list. |
| FR-46 | The system shall show staff a dashboard of occupancy, applications, revenue, debts and today's tasks for a chosen term. | Dorm staff, Dorm manager, Accountant | UC-26 | BR-TK-01 | Could | Revenue and debts are shown to the manager and the accountant only. |
| FR-47 | The demo build shall let the manager move business time forward and simulate a bank transfer, and let a student simulate a transfer for their own invoice; the production build shall not have these functions. | Dorm manager, Student | UC-31 | BR-KY-06, BR-TT-10 | Could | Without the demo profile the demo endpoints do not exist. A student who simulates a transfer for another student's invoice gets "not found". |
| FR-48 | The system shall let the manager maintain buildings, room types, rooms, beds, the inventory item catalogue and the survey questions, and let other staff roles view them. | Dorm manager | — | BR-DK-04, BR-BT-01 | Should | — |
| FR-49 | The system shall explain to the manager, in Vietnamese, why the students of one room in an allocation preview match and what to watch, without sending anything that identifies them; when the AI gives no answer it shall say so and everything else shall keep working. | Dorm manager | UC-14 | BR-XP-08 | Should | Given a room with at least two students who did the survey, when the manager asks, then a summary and at most 3 points of each kind are shown and saved for reuse. Given the AI service fails, when the manager asks, then "Chưa có giải thích của AI" is shown and the preview can still be committed. |
| FR-50 | The system shall let a student staying in a room (checked in or overstay) report a maintenance problem of that room with a category, an urgency, a description, up to 5 photos taken in the app and optionally the damaged item of the bed or room, and show every ticket of the room to its current occupants. | Student | UC-32 | BR-TS-05 | Should | Given a student with an ASSIGNED booking, when a ticket is sent, then it is refused. Given a student checked in to room A, when the tickets of room B are requested, then none is shown. Given a ticket naming an item of the room, when it is created, then the ticket shows that item. |
| FR-51 | The system shall let dorm staff take a waiting ticket, add notes and mark it fixed with a note, let the manager assign, hand over and cancel tickets with a reason, let the reporting student confirm the repair or say it is not fixed, and close a fixed ticket after `MAINTENANCE_CONFIRM_DAYS` days without an answer. | Dorm staff, Dorm manager, Student | UC-32, UC-33 | BR-TS-05, BR-NV-08, BR-KT-04 | Should | Given a ticket marked fixed, when the student says it is not fixed with a reason, then it is IN_PROGRESS again with the same holder and its item is damaged. Given a fixed ticket with no answer for `MAINTENANCE_CONFIRM_DAYS` days, when the scheduler runs, then it is CLOSED. Given a ticket opened by a room check, when it is marked fixed, then it is CLOSED at once. |
| FR-52 | The system shall let a student staying in a room ask to move with a reason and an optional wanted room type, showing the estimated price difference, and let the manager approve it only on a bed no dearer than asked, charging or refunding the difference as in a transfer. | Student, Dorm manager | UC-34, UC-35 | BR-XP-09, BR-XP-06, BR-CD-03 | Should | A request is refused while the student has an overdue invoice, another open request or a renewal for the next term; a bed dearer than asked is refused with "BED_TOO_EXPENSIVE". |
| FR-53 | The system shall let a student invite another student to swap beds, let the invited student accept or decline before `ROOM_SWAP_INVITE_DAYS` days, let the manager approve the swap, and close invitations that expire or whose stays changed. | Student, Dorm manager | UC-34, UC-35, UC-31 | BR-XP-10, BR-CD-03 | Should | An invitation to a student in a room of another price is refused with the same sentence as for a student code that does not exist; a sixth invitation within 24 hours is refused. An approved swap creates no invoice. |
| FR-54 | The system shall let the manager post an announcement with a category, a title, a text, an audience (all students, students staying, chosen buildings), an optional pin and expiry day, push it to the audience on posting, and pin, unpin or remove it without editing it. | Dorm manager | UC-36 | BR-TB-01, BR-TB-03 | Should | A removed announcement disappears from the students' list at once; pinning and removing push nothing. |
| FR-55 | The system shall show each student the announcements of the current audience, pinned first, until the end of the expiry day in Vietnam time, mark an announcement read when it is opened, and show the manager only the number of readers. | Student | UC-37 | BR-TB-02, BR-TB-03 | Should | A student who checks in after an announcement to "students staying" was posted still sees it while it has not expired. |
| FR-56 | The system shall let the manager issue a leave decision for a checked-in student, with the reason, a note of 10 to 500 characters and a leave-by day from today to the term end, cancelling every next-term application of the student and blocking registration, renewal, room change, swap and transfer while it is in force. | Dorm manager | UC-38 | BR-CD-01, BR-CD-02, BR-CD-03 | Should | Given a student with a paid next-term application, when a decision is issued, then that application is cancelled and its payment is in the refund queue. Given a decision in force, when the student applies for the next term, then it is refused. Given a leave-by day after the term end, when the decision is sent, then it is refused. |
| FR-57 | The system shall check a student under a decision out with the leave reason of the decision, remind the student every day after the leave-by day, list the student in the forced check-outs of the front desk, and let the manager cancel the decision with a reason until the check-out. | Dorm staff, Dorm manager, Scheduler | UC-38, UC-18, UC-31 | BR-CD-04, BR-CD-05 | Should | Given a decision with the reason discipline, when the student is checked out, then the leave reason is discipline and cannot be changed. Given a leave-by day passed, when the scheduler runs, then the student is reminded once that day and is in the forced check-out list, and the booking stays CHECKED_IN. |
| FR-58 | The system shall let the manager keep the standard items of each room type, fill new rooms and beds with them, apply the list to existing rooms adding only missing items, add and remove items of a room with a reason, and let staff change an item's condition with a reason, keeping each item's history. | Dorm manager, Dorm staff | UC-39 | BR-TS-01, BR-TS-02 | Should | Applying a list that no longer has an item does not remove that item from existing rooms. |
| FR-59 | The system shall build each check-in and check-out record from the items the bed and the room have now, and update the register from records made or confirmed by staff. | Dorm staff, Student | UC-16, UC-18, UC-08 | BR-TS-03, BR-TS-04 | Should | Given a room whose register lacks a desk, when the check-in record is opened, then no desk is asked about. Given an item damaged in the register, when a student's own check-in record says it is good, then it stays damaged and is not charged at check-out. Given a check-out record sent by the student, when it is saved, then the register is unchanged until staff confirm the record. |
| FR-60 | The system shall let the manager schedule room checks by building, room group and repeat, open each run on its day with a fixed list of rooms, skip a turn while the previous run is not submitted, and notify the students of the rooms 1 day before or at once when the run starts tomorrow. | Dorm manager, Scheduler | UC-40, UC-31 | BR-KT-01, BR-KT-02 | Should | A weekly schedule whose previous run is still open makes no new run that week. |
| FR-61 | The system shall let staff check each room of an open run against the register, write the conditions to the register, open a ticket without a reporter for each newly damaged or missing item without an open ticket, and submit the run, moving rooms not checked or not reachable to a 3-day make-up run. | Dorm staff | UC-41 | BR-KT-03, BR-KT-04, BR-KT-05 | Should | Given an item newly marked missing without a note, when the room is saved, then it is refused. Given another person saved the room after it was opened, when it is saved, then it is refused and must be read again. Given two rooms not checked, when the run is submitted with confirmation, then a make-up run of 3 days holds those two rooms, and submitting the make-up run makes no further run. |
| FR-62 | The system shall let the manager set, change and remove the second registration round of an OPEN or ACTIVE term, and let a student without a bed in the term apply in round 2 for a free bed at the term price counted from the move-in day, rounded down to the thousand. | Dorm manager, Student | UC-42, UC-43 | BR-DK-09, BR-DK-10 | Should | A round 2 whose closing time is after 00:00 of the move-in day is refused; once round 2 has an application, only the closing time can change. |
| FR-63 | The system shall let a student, or staff for the student, ask once per term for a late check-in with a reason and a day no later than `LATE_CHECKIN_MAX_DAYS` days after the deadline, keep the bed while the request waits, and let the manager approve it up to a day or refuse it with a reason. | Student, Dorm staff, Dorm manager | UC-44, UC-45 | BR-NP-13 | Should | A second request in the same term is refused whatever happened to the first. |
| FR-64 | The system shall let a student report a transfer for an own invoice that still has money owed, or for a registration invoice cancelled by an expired hold in the last 7 days, with the amount, the day and the bank reference, keeping the place for `PAYMENT_REPORT_HOLD_HOURS` on the first report. | Student | UC-46 | BR-TT-11, BR-TT-12 | Should | Given an application whose hold ends in 3 hours, when the student reports a transfer, then the hold ends `PAYMENT_REPORT_HOLD_HOURS` after the report and the invoice stays unpaid. Given a waiting report, when a second report is sent for the same invoice, then it is refused. Given 3 refused reports, when a fourth is sent, then it is refused with a request to visit the office. |
| FR-65 | The system shall let the accountant record by hand the transfer of a report, with the bank reference, applying it under the payment rules, let the accountant or the manager refuse a report with a reason of 10 to 500 characters, close the report when any transaction is applied to its invoice, and record each bank reference once. | Accountant, Dorm manager | UC-47 | BR-TT-13, BR-TT-14 | Should | Given a transfer recorded by hand with reference FT1 and amount 2,500,000 ₫, when SePay reports FT1 with 2,500,000 ₫, then nothing is added to the invoice. Given the same reference with 2,400,000 ₫, when SePay reports it, then it stays unmatched with a note. Given a dorm manager, when a report is recorded by hand, then it is refused with 403. |
| FR-66 | The system shall show the student the notice on personal data with its version, record when it was read, ask again when the version changes, and let the student download their own data as a JSON file without staff names or other students' data, writing each download to the audit log. | Student | UC-48 | BR-RT-01, BR-RT-02 | Should | The file lists photos by code and date only. |
| FR-67 | The system shall let a student ask for erasure when nothing is left open, let only the manager approve or refuse it with a reason, and on approval anonymise the student, lock the account and keep the records the law and the money require. | Student, Dorm manager | UC-49, UC-50 | BR-RT-03, BR-RT-04, BR-RT-05, BR-RT-06 | Should | Given a student with an unpaid invoice, when erasure is asked, then it is refused with the reason. Given an approved request, when the student profile is read, then name and email are erased, the student code is kept, the account is locked, and an import row for that student code is skipped. Given a decided request, when it is approved again, then it is refused. |
| FR-68 | The system shall erase a refund bank account `REFUND_ACCOUNT_KEEP_DAYS` days after the last refund or change, when the student no longer stays and has no refund waiting. | Scheduler | UC-31 | BR-RT-07 | Should | An account with a refund still waiting is kept. |
| FR-69 | The system shall let the manager announce a family day for chosen buildings with time slots and a maximum of guests in each, and cancel it with a reason unless a guest has come in or the last slot has passed. | Dorm manager | UC-51 | BR-GD-01 | Should | A family day cannot be edited after it is created. |
| FR-70 | The system shall let a student staying in a chosen building register relatives for one slot before the deadline within the places left, with at least one guest aged 18 or more by year of birth, and cancel before the slot starts while nobody has come in. | Student | UC-52 | BR-GD-02 | Should | A registration whose guests are all born less than 18 years before is refused. |
| FR-71 | The system shall let the front desk record a guest in only after the identity papers are checked and from 15 minutes before the slot until it ends, once per guest with an undo, record a guest out at any time, remind the student once when a guest is still in 15 minutes after the slot, and erase guest names `GUEST_KEEP_DAYS` days after the family day. | Dorm staff, Scheduler | UC-53, UC-31 | BR-GD-03, BR-GD-04, BR-GD-05 | Should | A check-in without the identity confirmation is refused; guest names never appear in the audit log. |
| FR-72 | The system shall let the manager assign buildings to dorm staff and managers, keep a weekly shift template from the Monday of the current week, change one future week on its own or return it to the template, and refuse overlapping shifts. | Dorm manager | UC-54 | BR-NV-01, BR-NV-02, BR-NV-03, BR-NV-04, BR-NV-09 | Should | A Sunday 22:00–06:00 shift and a Monday 05:00 shift of the same person are refused as overlapping. |
| FR-73 | The system shall give each minute every waiting ticket nobody holds to the person of its building on duty with the fewest unfinished tickets, urgent and older first, without telling the student. | Scheduler | UC-31, UC-33 | BR-NV-05, BR-NV-09 | Should | With nobody on duty the ticket stays waiting without a holder. |
| FR-74 | The system shall return a person's unfinished tickets to the queue when the account is locked, loses both dormitory roles or leaves the building, and let the manager move all of a person's unfinished tickets to another active person or back to the queue in one step. | Dorm manager, System administrator | UC-55, UC-27 | BR-NV-06, BR-NV-07, BR-NV-08, BR-NV-09 | Should | A hand-over to a locked person is refused and moves no ticket. |
| FR-75 | The system shall forecast the residents and the fee income of the next DRAFT or OPEN term by room type and gender, from the history of past terms, showing the confidence, the rule used, the range when it can be checked and the places short. | Dorm manager, Accountant | UC-56 | BR-DB-01, BR-DB-02, BR-DB-04, BR-DB-05, BR-DB-06, BR-DB-07, BR-DB-08, BR-DB-10 | Should | The forecast never exceeds the beds of a room type and gender; the excess is shown as places short. |
| FR-76 | The system shall let the manager add, change and delete the totals of an ended term that is not in the system, with a required source, and let the accountant view them. | Dorm manager | UC-57 | BR-DB-03, BR-DB-10 | Should | Renewals greater than residents, or residents more than twice the beds, are refused. |
| FR-77 | The system shall add to the forecast a comment in Vietnamese written by AI from the totals only, drop a comment that holds a number not in the data sent, and reuse the saved comment for the same figures. | Dorm manager, Accountant | UC-56 | BR-DB-09 | Could | Without an AI key or answer the forecast is shown without a comment. |
| FR-78 | The system shall read a bank statement file (.xlsx, .xls or .csv, at most 5 MB and 5,000 rows) for a range of at most 366 days not after today, compare its money in with the recorded transactions, store the result with the differences only, and show the matches, the three kinds of difference, the lines skipped and a warning when the uploader recorded any matched transaction by hand. | Accountant, Dorm manager | UC-58 | BR-TT-15, BR-TT-16, BR-TT-18, BR-TT-19 | Should | Given a line whose amount cannot be read, when the file is uploaded, then the whole file is refused with the line number. Given a line with the reference and amount of a recorded transfer, when the file is compared, then it is counted as a match. Given an open difference of an earlier comparison, when the same days are compared again, then it is replaced, and a closed one keeps its note. Given a matched transaction recorded by hand by the uploader, when the run is shown to anyone, then it carries a warning with the number of such transactions. |
| FR-79 | The system shall let the accountant record a missing transfer that has a bank reference on an invoice, suggesting the invoice named in the content, and let the accountant or the manager close a difference with a note of 10 to 500 characters, except a difference of a transaction they recorded by hand. | Accountant, Dorm manager | UC-59 | BR-TT-17 | Should | Given two accountants recording the same difference at once, when both press record, then one transaction is created and the second is refused. Given a transfer the accountant recorded by hand and not found in the bank, when that accountant closes the difference, then it is refused and another person must close it. Given a dorm manager, when a missing transfer is recorded, then it is refused with 403. |

Table: Functional requirements

**Permission matrix.** Rows group the API functions; a tick means the role may call it. Sources: the path rules of `SecurityConfig` (`/api/v1/me/**` for students only, `/api/v1/admin/**` for the four staff roles) and the `@PreAuthorize` rule of each controller method.
<!-- src: grep -rn "@PreAuthorize" backend/src/main/java --include=*Controller.java; grep -n "requestMatchers" auth/SecurityConfig.java -->

| Function | STUDENT | DORM_STAFF | DORM_MANAGER | ACCOUNTANT | SUPER_ADMIN |
|---|---|---|---|---|---|
| Sign in, change own password, sign out everywhere | ✓ | ✓ | ✓ | ✓ | ✓ |
| Own registration, survey, invoices, stay, records, refunds, credit, notifications | ✓ | | | | |
| View buildings, rooms, room types, terms, prices, students, applications, bookings, tasks | | ✓ | ✓ | ✓ | ✓ |
| Manage buildings, room types, rooms, beds, terms, prices, survey questions, item catalogue | | | ✓ | | |
| Create, edit, delete and import students | | | ✓ | | ✓ |
| Run allocation, ask for an AI explanation, assign a bed, cancel a paid application | | | ✓ | | |
| Check in, check out, review check-out, upload photos, set door code | | ✓ | ✓ | | |
| Transfer a student | | | ✓ | | |
| Decide a dispute, change a damage split | | | ✓ | | |
| View credit score | | ✓ | ✓ | ✓ | |
| Record and cancel a violation | | | ✓ | | |
| Enter meter readings | | ✓ | ✓ | | |
| Open a reading month, open a utility run | | | ✓ | ✓ | |
| Preview and issue a utility run | | | | ✓ | |
| Match a transfer, refund a transaction, mark a refund paid or bounced | | | ✓ | ✓ | |
| Export the refund queue | | | | ✓ | |
| Write off a debt | | | | ✓ | ✓ |
| Dashboard: occupancy, applications, today's tasks | | ✓ | ✓ | ✓ | |
| Dashboard: revenue, debts, debt CSV | | | ✓ | ✓ | |
| Change business settings | | | ✓ | ✓ | |
| View and check the audit log | | | ✓ | | ✓ |
| Manage staff accounts | | | | | ✓ |
| Demo: move business time, run jobs (demo build only) | | | ✓ | | ✓ |
| Demo: simulate a bank transfer (demo build only; students for their own invoices) | ✓ | ✓ | ✓ | ✓ | ✓ |
| Own maintenance tickets, room change requests, announcements, late check-in request, payment reports, privacy and erasure request, family day registration | ✓ | | | | |
| Maintenance tickets: view, take, add notes, mark fixed | | ✓ | ✓ | | ✓ |
| Maintenance tickets: assign, cancel; hand over a person's tickets; assign buildings and shifts | | | ✓ | | ✓ |
| View the staffing board | | ✓ | ✓ | | ✓ |
| Decide room change requests, post announcements, issue and cancel leave decisions | | | ✓ | | |
| View leave decisions, check schedules and check runs; carry out check runs | | ✓ | ✓ | | |
| Schedule room checks, manage the standard items of room types and the items of rooms | | | ✓ | | |
| View the asset register, change an item's condition | | ✓ | ✓ | | |
| Set the second registration round, decide late check-ins | | | ✓ | | |
| Record a late check-in request for a student, check family day guests in and out | | ✓ | ✓ | | |
| Announce and cancel a family day; decide erasure requests | | | ✓ | | |
| Record a payment report by hand; record a missing transfer from the statement | | | | ✓ | |
| Refuse a payment report; reconcile a bank statement and close differences | | | ✓ | ✓ | |
| View the forecast and past-term figures, ask for the AI comment | | | ✓ | ✓ | |
| Change past-term figures | | | ✓ | | |

Table: Permission matrix

### 4.4 Entity Lifecycle

Seven entities have a lifecycle with business meaning and get a state machine diagram. State names are the values the code stores (the enum or the `CHECK` constraint of the column). Transitions were read from the services that change each status. A transition with "no BR" has no rule in the catalogue and is listed in the team's issue list.
<!-- src: grep -rn "CHECK (status" backend/src/main/resources/db/migration/*.sql; enum TermStatus, ApplicationStatus, InvoiceStatus -->

#### Term

| State | Meaning |
|---|---|
| DRAFT | Being prepared; dates and prices can change; can be deleted. |
| OPEN | Registration dates apply; students can renew and register. |
| ACTIVE | The term has started. |
| CLOSED | The term has ended. |

Table: Term states

| From | Event | Guard (BR) | To | Actor |
|---|---|---|---|---|
| DRAFT | Open the term | Four registration dates and every room type price set (BR-KY-04) | OPEN | Dorm manager |
| OPEN | Start date reached | Day ≥ start date (BR-KY-05) | ACTIVE | Scheduler |
| ACTIVE | End date passed | Day > end date (BR-KY-05) | CLOSED | Scheduler |
| OPEN, ACTIVE | Move to the next status early, by hand | Next step only, no date check (BR-KY-05) | ACTIVE, CLOSED | Dorm manager |
| DRAFT | Delete | No application in the term | (deleted) | Dorm manager |

Table: Term transitions

Forbidden: any move backwards (for example ACTIVE → OPEN) or skipping a step (DRAFT → ACTIVE); opening a term without all dates and prices; deleting a term that is not DRAFT or has applications.

![State machine of a term | A term only moves forward; the scheduler does it by date, and the manager can also do it by hand.](../diagrams/r3-state-term.png)

#### Application

| State | Meaning |
|---|---|
| PENDING_PAYMENT | Holding a place, waiting for payment. |
| PAID_WAITING_ALLOCATION | Paid, waiting for a bed. |
| ALLOCATED | Has a bed (a booking exists). |
| LATE_PAYMENT_HOLD | Paid after the hold with no place left; the money is in the refund queue. |
| EXPIRED | The hold ended unpaid; the place went back to the quota. |
| CANCELLED | Cancelled by the student or the manager. |

Table: Application states

| From | Event | Guard (BR) | To | Actor |
|---|---|---|---|---|
| — | Apply | Studying, credit, no active application, quota left (BR-DK-01, BR-UT-05, BR-DK-02, BR-DK-04) | PENDING_PAYMENT | Student |
| PENDING_PAYMENT | Full payment | Within the hold; new application or renewal bed unusable (BR-DK-05, BR-DK-03) | PAID_WAITING_ALLOCATION | SePay |
| PENDING_PAYMENT | Full payment | Within the hold; renewal with usable bed (BR-DK-03) | ALLOCATED | SePay |
| PENDING_PAYMENT | Hold ends | Unpaid (BR-DK-05) | EXPIRED | Scheduler |
| PENDING_PAYMENT | Cancel | Before the hold ends (BR-DK-06) | CANCELLED | Student, Dorm manager |
| EXPIRED | Late full payment | Quota left, no other active application (BR-TT-07, BR-DK-02) | PAID_WAITING_ALLOCATION or ALLOCATED | SePay |
| EXPIRED | Late full payment | No quota left (BR-TT-07) | LATE_PAYMENT_HOLD | SePay |
| PAID_WAITING_ALLOCATION | Allocation committed or bed assigned | Preview not stale (BR-XP-03, BR-XP-04) | ALLOCATED | Dorm manager |
| PAID_WAITING_ALLOCATION | Cancel with reason | Money to the refund queue (BR-DK-06) | CANCELLED | Dorm manager |

Table: Application transitions

Forbidden: the student cancelling a paid application (BR-DK-06); cancelling an ALLOCATED application; allocating an unpaid application; a second active application in the same term (BR-DK-02).

![State machine of an application | Only payment within the hold, or a late payment while quota remains, takes an application to a bed.](../diagrams/r3-state-application.png)

#### Booking

| State | Meaning |
|---|---|
| ASSIGNED | Has a bed, not checked in yet. |
| CHECKED_IN | Living in the room. |
| OVERSTAY | Still in the room after the term end and the grace period. |
| CHECKOUT_PENDING | The student checked out in the app; waiting for the staff review. |
| CHECKOUT_REVIEW | Statement sent; waiting for the student's answer or the manager's decision. |
| CHECKED_OUT | Left and settled. |
| TRANSFERRED | Replaced by a booking on another bed. |
| CANCELLED | Left before checking in (forced leave). |
| NO_SHOW | Never checked in. |

Table: Booking states

| From | Event | Guard (BR) | To | Actor |
|---|---|---|---|---|
| — | Allocation committed, bed assigned, renewal paid | (BR-XP-03, BR-XP-04, BR-DK-03) | ASSIGNED | Dorm manager, SePay |
| ASSIGNED | Check in | Term open or active, within `CHECKIN_EARLY_DAYS` (BR-NP-01) | CHECKED_IN | Dorm staff, Student |
| ASSIGNED | New term starts | Renewed on the same bed (BR-NP-10) | CHECKED_IN | Scheduler |
| ASSIGNED | Days pass | More than `NO_SHOW_DAYS` after start (BR-NP-02) | NO_SHOW | Scheduler |
| ASSIGNED | Forced leave | Student reserved or dropped (BR-NP-11) | CANCELLED | Dorm staff |
| ASSIGNED, CHECKED_IN | Transfer | Free bed, same gender, reason, term open or active (BR-XP-05) | TRANSFERRED | Dorm manager |
| CHECKED_IN | Grace passes | `OVERSTAY_GRACE_HOURS` after term end, not renewed on same bed (BR-NP-08) | OVERSTAY | Scheduler |
| CHECKED_IN | New term starts | Renewed on the same bed (BR-NP-10) | CHECKED_OUT | Scheduler |
| CHECKED_IN, OVERSTAY | Student checks out in app | Check-out record (BR-NP-03) | CHECKOUT_PENDING | Student |
| CHECKED_IN, OVERSTAY | Staff check out | Leave reason when leaving before the term ends (BR-HOAN-07); for OVERSTAY a photo and a reason | CHECKOUT_REVIEW | Dorm staff |
| CHECKOUT_PENDING | Staff review | Items worse than the student's record have a photo (BR-NP-07); leave reason when leaving before the term ends (BR-HOAN-07) | CHECKOUT_REVIEW | Dorm staff |
| CHECKOUT_REVIEW | Accept, deadline, or dispute decided | (BR-NP-07, BR-BT-04) | CHECKED_OUT | Student, Scheduler, Dorm manager |

Table: Booking transitions

Forbidden: checking in a NO_SHOW booking or outside the window (BR-NP-01, BR-NP-02); transferring an OVERSTAY or checked-out booking (BR-XP-05); showing the door code in any state but CHECKED_IN (BR-NP-05); settling a CHECKOUT_REVIEW booking with an open dispute before the manager decides (BR-BT-04).

![State machine of a booking | A booking can only end through settlement, transfer, no-show or forced leave, and every check-out passes through a statement.](../diagrams/r3-state-booking.png)

#### Invoice

| State | Meaning |
|---|---|
| UNPAID | Nothing paid. |
| PARTIALLY_PAID | Part of the amount paid. |
| PAID | Fully paid (or lowered to the amount paid). |
| CANCELLED | No longer owed; any amount paid goes to the refund queue. |

Table: Invoice states

| From | Event | Guard (BR) | To | Actor |
|---|---|---|---|---|
| — | Application, check-out, transfer, utility run | (BR-TT-01, BR-NP-12, BR-XP-06, BR-DN-06) | UNPAID | System |
| UNPAID | Payment | Less than the amount (BR-TT-06) | PARTIALLY_PAID | SePay, Accountant |
| UNPAID, PARTIALLY_PAID | Payment | Amount reached (BR-TT-06) | PAID | SePay, Accountant |
| UNPAID, PARTIALLY_PAID, PAID | Application expired or cancelled | Registration invoice; a PAID one only while its application waits for allocation (BR-DK-05, BR-DK-06) | CANCELLED | Scheduler, Student, Dorm manager |
| CANCELLED | Late full payment | Application expired with nothing paid, quota left (BR-TT-07) | PAID | SePay |
| UNPAID, PARTIALLY_PAID | Late payment | No quota left, or the student has another application (BR-TT-07) | CANCELLED | SePay |
| UNPAID | Write-off | Nothing paid, reason ≥ 20 characters (BR-BT-06) | CANCELLED | Accountant |
| PARTIALLY_PAID | Write-off | Reason ≥ 20 characters; amount lowered to paid (BR-BT-06) | PAID | Accountant |
| UNPAID, PARTIALLY_PAID | Money owed back offsets it | Price-difference invoice; PAID if the new amount is not above the paid amount, CANCELLED if nothing is left (BR-XP-06) | PAID or CANCELLED | Dorm manager |

Table: Invoice transitions

Forbidden: paying a PAID or CANCELLED invoice (the payment is refunded, BR-TT-06); writing off a registration invoice; reopening a CANCELLED invoice in any way other than the late full payment above.

![State machine of an invoice | An invoice ends either paid or cancelled; money paid against a closed invoice always goes back to the student.](../diagrams/r3-state-invoice.png)

#### Allocation run

| State | Meaning |
|---|---|
| PREVIEW | Calculated, not applied. |
| COMMITTED | Applied: bookings created. |
| DISCARDED | Thrown away by the manager or replaced by a newer preview. |
| STALE | No longer valid because the data changed. |

Table: Allocation run states

| From | Event | Guard (BR) | To | Actor |
|---|---|---|---|---|
| — | Preview | Term open or active, renewal window closed (BR-XP-01, BR-XP-02) | PREVIEW | Dorm manager |
| PREVIEW | Commit | Data unchanged (BR-XP-03) | COMMITTED | Dorm manager |
| PREVIEW | Commit with changed data, or a manual assignment in the term | (BR-XP-03) | STALE | Dorm manager |
| PREVIEW | Discard, or a new preview of the term | — | DISCARDED | Dorm manager |

Table: Allocation run transitions

Forbidden: committing a STALE or DISCARDED run; committing twice.

![State machine of an allocation run | A preview becomes real only once, and only if nothing changed since it was made.](../diagrams/r3-state-allocation-run.png)

#### Damage charge

| State | Meaning |
|---|---|
| PENDING | On a sent statement, not yet settled. |
| DISPUTED | A student disputed it. |
| DECIDED | The manager kept or reduced it. |
| WAIVED | The manager waived it. |
| ISSUED | Turned into invoices at settlement. |

Table: Damage charge states

| From | Event | Guard (BR) | To | Actor |
|---|---|---|---|---|
| — | Statement sent | Item good at check-in, damaged or missing at check-out (BR-BT-01, BR-BT-03) | PENDING | Dorm staff |
| PENDING | Dispute | Reason ≥ 20 characters, before the deadline (BR-BT-04) | DISPUTED | Student |
| DISPUTED | Decision keep or reduce | Reason given (BR-BT-04) | DECIDED | Dorm manager |
| DISPUTED | Decision waive | Reason given (BR-BT-04) | WAIVED | Dorm manager |
| PENDING, DECIDED | Settlement | (BR-NP-12) | ISSUED | System |

Table: Damage charge transitions

Forbidden: changing a decision (it is final, BR-BT-04); issuing a WAIVED charge.

![State machine of a damage charge | A disputed charge is settled only after the manager decides it.](../diagrams/r3-state-damage-charge.png)

#### Utility run

| State | Meaning |
|---|---|
| OPEN | Created for an ended term. |
| PREVIEWED | Shares calculated and shown. |
| ISSUED | Invoices created; prices fixed. |

Table: Utility run states

| From | Event | Guard (BR) | To | Actor |
|---|---|---|---|---|
| — | Open | Term ended, no run yet for the term (BR-DN-06) | OPEN | Accountant, Dorm manager |
| OPEN, PREVIEWED | Preview | All readings present (BR-DN-02 to BR-DN-05) | PREVIEWED | Accountant |
| PREVIEWED | Issue | Data unchanged since the preview (BR-TT-09) | ISSUED | Accountant |

Table: Utility run transitions

Forbidden: opening a run before the term ends or twice for a term; issuing without a current preview; changing an ISSUED run.

![State machine of a utility run | Utility invoices are created only from a current preview of an ended term.](../diagrams/r3-state-utility-run.png)

#### Maintenance request

The four lifecycles from here to "Reconciliation difference" were added after the v3.0.0 submission and are not part of the commitment items of Report 5 (Test Documentation). Their transitions carry identifiers TR-67 onwards, after the 66 transitions of that report.

| State | Meaning |
|---|---|
| OPEN | Waiting. It may already be given to a person on duty, but nobody has taken it, and the student does not see a holder. |
| IN_PROGRESS | Taken by staff or assigned by the manager; one person holds it. |
| RESOLVED | Marked fixed; waiting for the reporting student to confirm. |
| CLOSED | Confirmed, closed after `MAINTENANCE_CONFIRM_DAYS` days without an answer, or a room check ticket marked fixed. |
| CANCELLED | Cancelled by the reporter while waiting, or by the manager with a reason. |

Table: Maintenance request states

| ID | From | Event | Guard (BR) | To | Actor |
|---|---|---|---|---|---|
| TR-67 | — | Report a problem | Student checked in or overstaying in the room; photos taken for this stay (BR-TS-05) | OPEN | Student |
| TR-68 | — | Room check finds an item damaged or missing | No open ticket for that item (BR-KT-04) | OPEN (no reporter) | Dorm staff |
| TR-69 | OPEN | Automatic assignment | Nobody holds it; a person of the building on duty (BR-NV-05) | OPEN (with a holder) | Scheduler |
| TR-70 | OPEN | Take | The taker is dorm staff or manager and still works | IN_PROGRESS | Dorm staff |
| TR-71 | OPEN, IN_PROGRESS | Assign or reassign | The new holder is active dorm staff or manager | IN_PROGRESS | Dorm manager |
| TR-72 | IN_PROGRESS | Mark fixed with a note | Holder or manager; ticket with a reporter (BR-TS-05) | RESOLVED | Dorm staff, Dorm manager |
| TR-73 | IN_PROGRESS | Mark fixed with a note | Ticket opened by a room check (BR-KT-04) | CLOSED | Dorm staff, Dorm manager |
| TR-74 | RESOLVED | Confirm the repair | The reporting student | CLOSED | Student |
| TR-75 | RESOLVED | Confirmation period ends | `MAINTENANCE_CONFIRM_DAYS` days without an answer | CLOSED | Scheduler |
| TR-76 | RESOLVED | Say it is not fixed, with a reason | The reporting student, still in the room; the holder still works (BR-TS-05, BR-NV-08) | IN_PROGRESS (back to the queue if the holder can no longer work) | Student |
| TR-77 | RESOLVED | Room check finds the item still damaged | (BR-KT-04, BR-NV-08) | IN_PROGRESS | Dorm staff |
| TR-78 | OPEN, IN_PROGRESS | Holder locked, loses both dormitory roles, or leaves the building | (BR-NV-06) | OPEN (no holder) | System administrator, Dorm manager |
| TR-79 | OPEN | Cancel | The reporting student, still in the room | CANCELLED | Student |
| TR-80 | OPEN, IN_PROGRESS, RESOLVED | Cancel with a reason | — | CANCELLED | Dorm manager |

Table: Maintenance request transitions

Forbidden: a student who has left the room cancelling, confirming or reopening; a roommate confirming a ticket they did not report; staff who do not hold a ticket marking it fixed (the manager may); any change of a CLOSED or CANCELLED ticket. Handing all of a person's tickets to someone else keeps each ticket's status (BR-NV-07).

![State machine of a maintenance request | A repair is closed by the student's confirmation or after the confirmation period, and a ticket goes back to the queue when its holder can no longer work.](../diagrams/r3-state-maintenance.png)

#### Room change request

| State | Meaning |
|---|---|
| INVITED | A swap invitation waiting for the invited student. |
| PENDING | Waiting for the manager: a move request, or a swap the invited student accepted. |
| APPROVED | The move or the swap was made. |
| REJECTED | Refused by the manager with a note. |
| DECLINED | The invited student declined the swap. |
| EXPIRED | The invitation was not answered within `ROOM_SWAP_INVITE_DAYS` days. |
| CANCELLED | Cancelled by a party, or closed because a stay changed. |

Table: Room change request states

| ID | From | Event | Guard (BR) | To | Actor |
|---|---|---|---|---|---|
| TR-81 | — | Ask to move | Checked in, term open or active, no overdue invoice, no open request, no renewal, no leave decision (BR-XP-09, BR-CD-03) | PENDING | Student |
| TR-82 | — | Invite to swap | Same conditions; the other student checked in, another room, same price; at most 5 in 24 hours (BR-XP-10) | INVITED | Student |
| TR-83 | INVITED | Accept | The invited student, before the deadline; every condition checked again for both | PENDING | Student |
| TR-84 | INVITED | Decline | The invited student | DECLINED | Student |
| TR-85 | INVITED, PENDING | Cancel | The sender; the invited student only while PENDING | CANCELLED | Student |
| TR-86 | INVITED | Deadline passes | `ROOM_SWAP_INVITE_DAYS` days (BR-XP-10) | EXPIRED | Scheduler |
| TR-87 | INVITED, PENDING | A stay of either side is no longer checked in | — | CANCELLED | Scheduler |
| TR-88 | PENDING | Approve a move on a chosen bed | Bed no dearer than asked, student not renewed (BR-XP-09, BR-XP-06) | APPROVED | Dorm manager |
| TR-89 | PENDING | Approve a swap | Both stays still checked in on the same beds at the same price (BR-XP-10) | APPROVED | Dorm manager |
| TR-90 | PENDING | Refuse with a note | — | REJECTED | Dorm manager |

Table: Room change request transitions

Forbidden: approving an INVITED swap; approving a move on a dearer bed; a second open request of the same student; any change of a closed request. A failed transfer leaves the request PENDING.

![State machine of a room change request | A swap needs the invited student's consent before the manager decides, and a request closes by itself when a stay changes.](../diagrams/r3-state-room-change.png)

#### Check run

| State | Meaning |
|---|---|
| OPEN | Opened on its day with a fixed list of rooms; each room is PENDING, DONE or UNREACHABLE. |
| SUBMITTED | Results sent; cannot be edited. |

Table: Check run states

| ID | From | Event | Guard (BR) | To | Actor |
|---|---|---|---|---|---|
| TR-91 | — | The day of the schedule comes | Schedule active, the previous run submitted, at least one room in the group (BR-KT-01) | OPEN | Scheduler |
| TR-92 | Room PENDING | Save the room | Register and room unchanged since opened; note for new damage (BR-KT-03, BR-KT-04) | Room DONE | Dorm staff |
| TR-93 | Room PENDING | Mark not reachable, then save later | — | Room UNREACHABLE, then DONE | Dorm staff |
| TR-94 | OPEN | Submit | Every room DONE | SUBMITTED, no make-up run | Dorm staff |
| TR-95 | OPEN | Submit with confirmation | Some rooms PENDING or UNREACHABLE (BR-KT-05) | SUBMITTED, a 3-day make-up run OPEN with those rooms | Dorm staff |
| TR-96 | OPEN (make-up run) | Submit with confirmation | Rooms left (BR-KT-05) | SUBMITTED, no further run | Dorm staff |

Table: Check run transitions

Forbidden: editing a SUBMITTED run; submitting with rooms left without confirming; saving over a newer save of another person.

![State machine of a check run | A run fixes its rooms when it opens, and rooms left at submission get one make-up run only.](../diagrams/r3-state-check-run.png)

#### Reconciliation difference

| State | Meaning |
|---|---|
| OPEN | Waiting for a person. |
| RECORDED | A missing transfer recorded on an invoice. |
| CLOSED | Closed with a note. |
| REPLACED | A later comparison of the same days took its place. |

Table: Reconciliation difference states

| ID | From | Event | Guard (BR) | To | Actor |
|---|---|---|---|---|---|
| TR-97 | — | Compare a statement | A line or a transaction does not match (BR-TT-16) | OPEN | Accountant, Dorm manager |
| TR-98 | — | Compare again | The same difference was closed before and is the only one alike (BR-TT-18) | CLOSED (note kept) | Accountant, Dorm manager |
| TR-99 | OPEN | Record on an invoice | Missing in the system, with a bank reference; reference not yet recorded (BR-TT-17, BR-TT-14) | RECORDED | Accountant |
| TR-100 | OPEN | Close with a note of 10 to 500 characters | The person did not record the transaction by hand (BR-TT-17) | CLOSED | Accountant, Dorm manager |
| TR-101 | OPEN | Compare the same days again | (BR-TT-18) | REPLACED | Accountant, Dorm manager |

Table: Reconciliation difference transitions

Forbidden: recording a difference that is not missing in the system or has no bank reference; deciding a difference twice; closing the difference of one's own hand-recorded transaction.

![State machine of a reconciliation difference | A difference waits for a person, and a later comparison replaces it unless someone already explained it.](../diagrams/r3-state-reconciliation-item.png)

#### Other statuses

These statuses have no meaningful sequence, so they are listed without a diagram.

| Entity | Statuses | Changed by | Rule |
|---|---|---|---|
| Room | ACTIVE, INACTIVE | Dorm manager | An inactive room with nights stayed still takes readings (BR-DN-07). |
| Bed | ACTIVE, MAINTENANCE, STAFF_ONLY | Dorm manager | Only ACTIVE beds count in the quota (BR-DK-04) and can be renewed (BR-DK-03). |
| Student academic status | ACTIVE, RESERVED, DROPPED | Import, Dorm manager | RESERVED or DROPPED leads to forced leave (BR-NP-11). |
| Staff task | OPEN, DONE | System opens; staff or system close | Door-code task after check-out (BR-NP-06). |
| Utility reading month | OPEN, ISSUED | Dorm manager, Accountant | Readings can be corrected until the term is billed (BR-DN-01). |
| Deposit (legacy) | HELD, SETTLED | Migration only | All deposits were settled into refunds; no new deposit is created (BR-TT-03). |
| Staff account | unlocked, locked | System administrator | Locking ends every session at once; the last administrator cannot be locked (BR-TK-03, BR-TK-04). |
| Payment report | WAITING, RECEIVED, REJECTED | Student sends; transaction applied, accountant or manager refuses | One waiting report per invoice; RECEIVED when any transaction is applied to the invoice (BR-TT-11 to BR-TT-13). |
| Late check-in request | PENDING, APPROVED, REJECTED | Student or staff send; manager decides | Once per term; the decision is final (BR-NP-13). |
| Erasure request | PENDING, REJECTED, COMPLETED | Student sends; manager decides | COMPLETED anonymises the student and cannot be undone (BR-RT-03 to BR-RT-05). |
| Leave decision | in force, overdue, cancelled (computed from the stay, not stored) | Dorm manager | Overdue after the leave-by day while the student is still in the room (BR-CD-01, BR-CD-05). |
| Room asset condition | OK, DAMAGED, MISSING | Staff, records, tickets, room checks | Each change is kept in the item's history (BR-TS-02, BR-TS-04, BR-TS-05, BR-KT-04). |
| Check schedule | ACTIVE, PAUSED, DONE | Dorm manager; a one-time schedule is DONE after its run | A paused schedule opens no run (BR-KT-01). |
| Announcement | shown, expired, removed (from the expiry day and the removal, not stored as a status) | Dorm manager | A removed announcement disappears at once (BR-TB-02). |
| Family day | announced, cancelled | Dorm manager | Cancelled only with a reason, before any guest came in and before the last slot ended (BR-GD-01). |

Table: Statuses without a diagram

### 4.5 Non-Screen Functions

`JobScheduler` runs every 60 seconds. Daily jobs run once for each business day not yet done, inside that day's transaction, and change only rows still in their source state, so a day can run again without effect. Instant jobs run on every tick against the current business time.
<!-- src: grep -rl "implements DailyJob\|implements InstantJob" backend/src/main/java | wc -l → 17; JobScheduler @Scheduled(fixedDelay = 60_000) -->

| ID | Function | Trigger | Input | Output | BR |
|---|---|---|---|---|---|
| NS-01 | Expire unpaid holds (`ExpireHoldsJob`) | Every tick | Applications PENDING_PAYMENT past the hold | Applications EXPIRED, invoices cancelled, places returned | BR-DK-05 |
| NS-02 | Move term status (`TermStatusJob`) | Each business day | Terms OPEN or ACTIVE | Terms ACTIVE or CLOSED; report of paid applications still without a bed | BR-KY-05 |
| NS-03 | Mark no-shows (`NoShowJob`) | Each business day | ASSIGNED bookings of started terms | NO_SHOW, bed returned, refund at `REFUND_PERCENT_NO_SHOW`; reminder email 3 days before | BR-NP-02, BR-HOAN-06 |
| NS-04 | Roll renewed stays over (`RolloverJob`) | Each business day | Old and new bookings on the same bed | Old CHECKED_OUT on the old end date, new CHECKED_IN on the new start date | BR-NP-10 |
| NS-05 | Close late check-in records (`CheckInReportJob`) | Every tick | Check-in records not sent within `CHECKIN_REPORT_HOURS` | Record closed with every item good | BR-NP-04 |
| NS-06 | Mark overstays (`OverstayJob`) | Every tick | CHECKED_IN bookings past term end plus grace | OVERSTAY, daily reminder, one open staff contact task | BR-NP-08 |
| NS-07 | Settle unanswered statements (`SettlementDueJob`) | Every tick | CHECKOUT_REVIEW past the deadline without a dispute | Booking settled as sent | BR-NP-07 |
| NS-08 | Remind debtors (`DebtReminderJob`) | Each business day | Students holding no bed with an overdue invoice | Push and email, again every 30 days | BR-BT-06 |
| NS-09 | Check audit log integrity (`AuditCheckJob`) | Each business day (once when catching up several days) | Audit chain and inspection photos | Check result; dashboard warning when broken | BR-NK-03 |
| NS-10 | Receive bank transfers (`WebhookController`) | Call from SePay | Transfer with key | Transaction recorded once and applied | BR-TT-05, BR-TT-06 |
| NS-11 | Send email (OTP, temporary password, allocation, invoices, reminders) | The action that needs it | Recipient and content | Email through SMTP | BR-TK-02, BR-TK-04, BR-BT-06 |
| NS-12 | Send push notifications (`PushClient`) | A new in-app notice | Device token, title, text | Push through Firebase Cloud Messaging; never the door code | BR-NP-05 |
| NS-13 | Open room check runs and announce them (`RoomCheckJob`) | Each business day | Active check schedules | Runs opened with their rooms; students told 1 day before | BR-KT-01, BR-KT-02 |
| NS-14 | Give waiting tickets to staff on duty (`MaintenanceAssignJob`) | Every tick | OPEN tickets nobody holds; shifts and buildings | Holder set, ticket still OPEN, audit entry by the system | BR-NV-05, BR-NV-09 |
| NS-15 | Close fixed tickets without an answer (`MaintenanceAutoCloseJob`) | Every tick | RESOLVED tickets past `MAINTENANCE_CONFIRM_DAYS` | Tickets CLOSED, reporter notified | — |
| NS-16 | Close room change requests (`RoomChangeExpireJob`) | Every tick | INVITED requests past the deadline; open requests whose stay changed | EXPIRED or CANCELLED, parties notified | BR-XP-10 |
| NS-17 | Remind students past their leave-by day (`TerminationReminderJob`) | Each business day | Leave decisions in force past the leave-by day | One reminder a day; nothing is checked out | BR-CD-05 |
| NS-18 | Remind students of guests still inside (`GuestOverdueJob`) | Every tick | Guests in 15 minutes after their slot | One reminder per guest | BR-GD-04 |
| NS-19 | Erase guest names (`GuestPurgeJob`) | Each business day | Family days older than `GUEST_KEEP_DAYS` | Name, relation and year of birth erased; times kept | BR-GD-05 |
| NS-20 | Erase old refund accounts (`RefundAccountPurgeJob`) | Each business day | Students no longer staying, no refund waiting, account unchanged for `REFUND_ACCOUNT_KEEP_DAYS` | Refund account erased | BR-RT-07 |

Table: Non-screen functions

### 4.6 AI Feature Requirements

The product has two AI features. AI-01 helps the manager read an allocation preview; the allocation itself is the fixed algorithm of BR-XP-01 and BR-XP-02. AI-02, added after v3.0.0, comments on the next-term forecast; the figures themselves come from the formula of BR-DB-05 to BR-DB-08.

| Field | AI-01 Explain a room match |
|---|---|
| Purpose | Tell the dorm manager in plain Vietnamese why the students of one previewed room match, and what to watch, so that the manager does not have to read the pair scores. |
| Input | The active survey questions with their labels and weights; the answers of each student in the room, each as the number 1–5 followed in brackets by its meaning (the label of that end of the scale for 1 or 5, "near" that label for 2 or 4, "in the middle" for 3), or "survey not done"; the pair scores, and whether each pair shares cohort and major. Students are "Bạn 1", "Bạn 2"…; no name, student code, email, cohort, major, room or id is sent (BR-XP-08). At least two students must have done the survey. |
| Output | A summary of 1 or 2 sentences, at most 3 points that match and at most 3 points to watch. The web shows which student "Bạn 1", "Bạn 2"… is, the label "AI viết" (written by AI), and a line saying that it is for information only. |
| Quality threshold | On 10 rooms of the demonstration data: 10 of 10 explanations say nothing that contradicts the survey answers, and at least 9 of 10 arrive within 20 seconds. |
| Result | **Met with `claude-opus-5-5`**, the official model of the product, set through `AI_MODEL`. Measured on 19/12/2026 on the production server (campusstay.bid) with the same 10 rooms (DOM_A 101, 102, 105, 106, 303 and DOM_B 101, 102, 103, 105, 303); each explanation was read by hand against the survey answers. `claude-opus-5-5`: 10 of 10 consistent, 5.5 to 8.5 s per room, about 0.02 USD per room. Models not chosen because they did not meet the threshold: `claude-sonnet-5-5` 8 of 10 consistent, slowest 5.4 s; `claude-haiku-5-5` 8 of 10 before the change that sends the meaning of each answer next to its number and 4 of 10 after it, slowest 10.8 s before and 9.7 s after. |
| When the AI is wrong or does not answer | An answer that is cut off, refused, empty, too long or names a student not in the room is not shown or saved. The screen says "Chưa có giải thích của AI" with a button to try again; preview, commit and manual assignment do not depend on it. A wrong but well-formed answer cannot be detected by the system, so the pair scores stay on the same screen above the explanation. |
| Human role | The dorm manager reads the explanation and decides alone. The allocation is made by the fixed algorithm (BR-XP-01, BR-XP-02); the manager commits or discards the preview, and the explanation never changes a placement (BR-XP-08). |
| Data sent outside | To the Claude API (EI-10): the survey questions, the answers 1–5 with their meaning, the pair scores, and whether each pair shares cohort and major, as yes or no, for "Bạn 1", "Bạn 2"…. Nothing that identifies a student is sent. Nothing is sent when `ANTHROPIC_API_KEY` is empty. |
| Related | UC-14, BR-XP-02, BR-XP-08, FR-49, EI-10 |

Table: AI-01 specification

| Field | AI-02 Comment on the next-term forecast |
|---|---|
| Purpose | Tell the dorm manager or the accountant in plain Vietnamese what stands out in the next-term forecast and what to prepare, so that they do not have to read every table. |
| Input | The totals of the forecast and of the past terms only: the term name, terms used, confidence, residents, beds, occupancy rate and its range, renewal rate, renewals, new students, the rules used, the registration phases, the share of late utility payments, the expected fee income, room types without a price, the figures of each room type and gender (beds, forecast, free, short, paid, price) and of each past term. No student is named; no student code, email, id, room number or source note is sent (BR-DB-09). |
| Output | One summary sentence, at most 3 points that stand out and at most 3 things to prepare. The web shows it below the figures with the label "AI viết" (written by AI). |
| Quality rule | Every number in the comment must be one of the numbers sent, written the same way; otherwise the whole comment is dropped. A summary longer than 400 characters, more than 3 points, or a point longer than 200 characters is dropped too. |
| Result | Not measured on the production server; the checks above are covered by automated tests (`ForecastCommentTest`, `ForecastCommentIT`). |
| When the AI is wrong or does not answer | Without a key, on an error or a timeout, or when the comment is dropped, the screen says "Chưa có nhận xét của AI"; the forecast figures do not depend on it. |
| Human role | The manager or the accountant reads the comment; every figure comes from the formula of BR-DB-05 to BR-DB-08 and is shown above it. |
| Data sent outside | To the Claude API (EI-11), only the totals above. The answer is saved with the data sent, so the same figures do not call the AI again. |
| Related | UC-56, BR-DB-09, FR-77, EI-11 |

Table: AI-02 specification

## 5. User Interface Requirements

CampusStay has three user interfaces: the staff web, the student web and the Android app for students. The screen names below are the Vietnamese titles shown on screen; the screen flow diagrams use the English name in brackets. Staff web screens are the routes of `frontend/src/App.tsx`; the student web screens are the routes under `/student`; app screens are the files of `mobile/lib/screens`, with the camera counted as part of the inspection record screen.
<!-- src: grep -c "<Route" frontend/src/App.tsx → 31 route, gộp thành 26 màn web (40 dòng UI trừ 14 màn app); ls mobile/lib/screens/*.dart | wc -l → 14 (camera gộp vào UI-34). Sau v3.0.0: thêm 12 route web (11 màn nhân viên UI-41..51, 1 màn sinh viên UI-58) và 6 màn app UI-52..57 -->

Prototype: the team did not keep a separate prototype file. The design direction was chosen on an HTML sample and written down as the design base described in Report 4 (Software Design Document), section 3.5; the screens were then built directly, so the running system at https://campusstay.bid (demonstration data) is the prototype of every screen below.

| UI ID | Screen (on-screen name) | Application | Actor | Linked FR |
|---|---|---|---|---|
| UI-01 | Đăng nhập (sign-in, staff and student tabs) | Web | All | FR-01, FR-02 |
| UI-02 | Đổi mật khẩu (change password) | Staff web | All staff roles | FR-02 |
| UI-03 | Tổng quan (dashboard) | Staff web | All staff roles | FR-46, FR-47 |
| UI-04 | Quầy KTX (front desk: search, forced check-outs, upcoming no-shows, late check-in, family day guests) | Staff web | Dorm staff, Dorm manager | FR-18, FR-22, FR-25, FR-26, FR-63, FR-71 |
| UI-05 | Việc cần làm (tasks) | Staff web | Dorm staff, Dorm manager | FR-43, FR-25 |
| UI-06 | Sinh viên (students, import) | Staff web | All staff roles | FR-39 |
| UI-07 | Hồ sơ sinh viên (student detail, credit score) | Staff web | All staff roles (credit score: not Super admin) | FR-35, FR-36 |
| UI-08 | Tòa nhà (buildings) | Staff web | Dorm manager (others view) | FR-48 |
| UI-09 | Loại phòng (room types, utility allowance) | Staff web | Dorm manager (others view) | FR-32, FR-48 |
| UI-10 | Phòng (rooms, beds, floor plan) | Staff web | Dorm manager (others view) | FR-48 |
| UI-11 | Kỳ học (terms) | Staff web | Dorm manager (others view) | FR-37, FR-38 |
| UI-12 | Chi tiết kỳ (term detail: Thông tin, Giá, Đơn đăng ký, Suất, Xếp phòng, Đang ở) | Staff web | Dorm manager (others view) | FR-13, FR-14, FR-15, FR-17, FR-21, FR-37, FR-38, FR-49, FR-62 |
| UI-13 | Thanh toán (payments: Giao dịch, Sinh viên báo đã chuyển, Cần hoàn, Hóa đơn, Đối soát) | Staff web | Accountant, Dorm manager | FR-29, FR-30, FR-47, FR-65, FR-78, FR-79 |
| UI-14 | Công nợ (debts) | Staff web | Accountant, Dorm manager | FR-33, FR-34 |
| UI-15 | Chỉ số điện nước (meter readings) | Staff web | Dorm staff, Dorm manager | FR-31 |
| UI-16 | Chốt điện nước (reading months and utility runs) | Staff web | Accountant, Dorm manager | FR-32 |
| UI-17 | Câu hỏi khảo sát (survey questions) | Staff web | Dorm manager | FR-48 |
| UI-18 | Danh mục tài sản (inventory item catalogue) | Staff web | Dorm manager | FR-48, FR-22 |
| UI-19 | Cấu hình (settings) | Staff web | Dorm manager, Accountant | FR-41 |
| UI-20 | Nhật ký kiểm toán (audit log) | Staff web | Dorm manager, System administrator | FR-42 |
| UI-21 | Tài khoản (staff accounts) | Staff web | System administrator | FR-40 |
| UI-22 | Trang chủ (student home, credit score) | Student web | Student | FR-36, FR-05 |
| UI-23 | Đăng ký phòng (registration, renewal, group, hold) | Student web | Student | FR-05, FR-06, FR-07, FR-08, FR-09, FR-13, FR-47, FR-62 |
| UI-24 | Phòng của tôi (my room, roommates, door code, late check-in, room change, maintenance, family day) | Student web | Student | FR-20, FR-50, FR-51, FR-52, FR-53, FR-57, FR-63, FR-70 |
| UI-25 | Hóa đơn (invoices with VietQR) | Student web | Student | FR-10, FR-47, FR-64 |
| UI-26 | Hồ sơ (profile, refund account, privacy) | Student web | Student | FR-27, FR-66, FR-67 |
| UI-27 | Khảo sát (lifestyle survey) | Student web | Student | FR-04 |
| UI-28 | Đăng nhập (sign-in) | App | Student | FR-01 |
| UI-29 | Trang chủ (home: next step, credit score) | App | Student | FR-05, FR-36, FR-45 |
| UI-30 | Đăng ký (registration, hold) | App | Student | FR-05, FR-06, FR-07, FR-08, FR-09, FR-62 |
| UI-31 | Phòng (my room, door code) | App | Student | FR-19, FR-20, FR-57 |
| UI-32 | Hóa đơn (invoice list) | App | Student | FR-10 |
| UI-33 | Hóa đơn chi tiết (invoice with VietQR) | App | Student | FR-10 |
| UI-34 | Biên bản (inspection record with camera) | App | Student | FR-19 |
| UI-35 | Trả phòng (check out) | App | Student | FR-19 |
| UI-36 | Bảng kê trả phòng (checkout statement, dispute, refund progress) | App | Student | FR-23, FR-28 |
| UI-37 | Số tài khoản nhận hoàn (refund account) | App | Student | FR-27 |
| UI-38 | Hồ sơ của tôi (profile) | App | Student | FR-27 |
| UI-39 | Khảo sát (lifestyle survey) | App | Student | FR-04 |
| UI-40 | Thông báo (notifications) | App | Student | FR-45, FR-55 |
| UI-41 | Sửa chữa (maintenance tickets: list, detail, take, assign, notes, fixed, cancel) | Staff web | Dorm staff, Dorm manager, System administrator | FR-51, FR-73, FR-74 |
| UI-42 | Đổi phòng (room change requests: approve, refuse) | Staff web | Dorm manager | FR-52, FR-53 |
| UI-43 | Bảng tin (announcements: post, pin, remove, readers) | Staff web | Dorm manager | FR-54, FR-55 |
| UI-44 | Buộc rời (leave decisions: issue, cancel, overdue) | Staff web | Dorm manager (dorm staff view) | FR-56, FR-57 |
| UI-45 | Tài sản phòng (asset register, standard items of room types) | Staff web | Dorm manager (dorm staff view and change condition) | FR-58, FR-59 |
| UI-46 | Kiểm tra phòng (check schedules and runs) | Staff web | Dorm manager (dorm staff view) | FR-60 |
| UI-47 | Đợt kiểm tra (one check run: check each room, submit) | Staff web | Dorm staff, Dorm manager | FR-61 |
| UI-48 | Nhân viên và lịch trực (buildings, weekly shifts, hand-over) | Staff web | Dorm manager, System administrator (dorm staff view) | FR-72, FR-74 |
| UI-49 | Ngày gia đình (announce and cancel family days, slots, guests) | Staff web | Dorm manager | FR-69 |
| UI-50 | Dự báo kỳ tới (forecast, past-term figures, AI comment) | Staff web | Dorm manager, Accountant | FR-75, FR-76, FR-77 |
| UI-51 | Yêu cầu xóa dữ liệu (erasure requests: approve, refuse) | Staff web | Dorm manager | FR-67 |
| UI-52 | Sửa chữa (report, follow, confirm or reopen a ticket) | App | Student | FR-50, FR-51 |
| UI-53 | Đổi phòng (move request, swap invitation and answer) | App | Student | FR-52, FR-53 |
| UI-54 | Nhận phòng muộn (late check-in request) | App | Student | FR-63 |
| UI-55 | Báo đã chuyển khoản (payment report) | App | Student | FR-64 |
| UI-56 | Quyền riêng tư (notice, erasure request; the data file is downloaded on the web) | App | Student | FR-66, FR-67 |
| UI-57 | Ngày gia đình (register relatives) | App | Student | FR-70 |
| UI-58 | Thông báo (notifications and announcements) | Student web | Student | FR-45, FR-55 |

Table: Screens

![Screen flow of the staff web, front desk and students | Staff reach the front desk, tasks and students from the dashboard, and only the roles of the permission matrix see each menu entry.](../diagrams/r3-screenflow-staff-a.png)

![Screen flow of the staff web, dormitory set-up | The manager reaches buildings, rooms, terms, survey questions and settings from the dashboard, and other staff only view buildings to terms.](../diagrams/r3-screenflow-staff-b.png)

![Screen flow of the staff web, money and administration | Payments, debts and utility runs are open to the manager and accountant, and the audit log and staff accounts to the administrator.](../diagrams/r3-screenflow-staff-c.png)

![Screen flow of the student web | A student reaches every screen of the web in one step from the home page.](../diagrams/r3-screenflow-student-web.png)

![Screen flow of the Android app | In the app a student moves from registration to payment, and from the room to check-out and the statement, without going back to the home page.](../diagrams/r3-screenflow-app.png)

![Screen flow of the staff web, screens added after v3.0.0 | Each added staff screen is one choice in the menu, open only to the roles that use it.](../diagrams/r3-screenflow-added.png)

**Screens of the core workflows.** Screenshots were taken on a development machine with demo data, not on the production server. Other screens are shown in Report 6 (Software User Guides), section 3.

![UI-01: Sign-in page | One sign-in page serves staff (email and password) and students (student code and OTP).](../thiet-ke/chup/lat-28/dang-nhap-1366.png){width=15cm}

![UI-23: Registration page | The registration page shows the room types the student may hold, with price and places left.](../thiet-ke/chup/lat-29/dang-ky-1366.png){width=15cm}

![UI-25: Invoice with VietQR | An unpaid invoice shows the amount left and the deadline; its details hold the VietQR code.](../thiet-ke/chup/lat-29/hoa-don-cho-tra-1366.png){width=15cm}

![UI-30: Holding a place in the app | In the app, holding a place shows the hold deadline and leads straight to payment.](../thiet-ke/chup/lat-30/dang-ky-giu-cho.png){height=16cm}

![UI-12: Term detail | The term detail page gathers prices, applications, quota, allocation and occupancy of one term.](../thiet-ke/chup/lat-28/chi-tiet-ky-1366.png){width=15cm}

![UI-04: Front desk lookup | The front desk finds a student by code or name and shows the booking status before check-in or check-out.](../thiet-ke/chup/lat-28/quay-ktx-tra-cuu-1366.png){width=15cm}

![UI-34: Inspection record | The student records each room item and its photos in the app.](../thiet-ke/chup/lat-30/bien-ban.png){height=14cm}

![UI-36: Checkout statement | The checkout statement shows the amounts, the answer deadline and the refund progress.](../thiet-ke/chup/lat-30/bang-ke.png){height=16cm}

![UI-13: Refund queue | The refund queue lists the amount still owed back, the receiving account and the reason, and exports CSV (empty at this point of the demo).](../thiet-ke/chup/lat-28/thanh-toan-can-hoan-1366.png){width=15cm}

![UI-15: Meter readings | Meter readings are entered per room, with the previous reading filled in.](../thiet-ke/chup/lat-28/chi-so-dien-nuoc-1366.png){width=15cm}

![UI-16: Utility run | Reading months are opened per term; the second tab opens, previews and issues the utility run of a term.](../thiet-ke/chup/lat-28/chot-dien-nuoc-1366.png){width=15cm}

![UI-14: Debt list | The debt list filters by term, invoice type, due status and whether the student still stays, and exports CSV.](../thiet-ke/chup/lat-28/cong-no-1366.png){width=15cm}

**General interface requirements.**

| ID | Requirement | Source |
|---|---|---|
| UIR-01 | All text on screen is in Vietnamese; every status code the backend sends has a Vietnamese label, and the app shows "Trạng thái khác, hãy cập nhật ứng dụng" for a status it does not know. | `mobile/lib/labels.dart`, `frontend/src/api/types.ts` |
| UIR-02 | The staff menu shows only the screens the user's roles may open (permission matrix, section 4.3). | `StaffLayout` (`visibleGroups`) |
| UIR-03 | Every staff screen works at 1366 px and at 375 px wide without the page scrolling sideways. | Report 5 (Test Documentation) and Report 6 (Software User Guides), screenshots at both widths |
| UIR-04 | Students see their credit score and violations on the web home page and in the app home screen (moved from BR-UT-04). | BR-UT-04 |
| UIR-05 | The registration page does not show a late-payment application that was fully refunded; the student sees the registration form again and the refund on the invoice (moved from BR-DK-02). | BR-DK-02 |
| UIR-06 | The refund progress screen asks for a bank account only while an item still has to be transferred (moved from BR-HOAN-09). | BR-HOAN-09 |
| UIR-07 | The demo build shows a demo clock bar; only the manager and the administrator can move it (BR-KY-06, BR-TT-10). | `DemoClockBar` |

Table: General interface requirements

## 6. External Interfaces

Each row is one data flow between CampusStay and something outside it; they are the arrows of the context diagram in Report 1.
<!-- src: backend/src/main/resources/application.yml (spring.mail, app.firebase.key, app.payment.sepay.webhook-key, app.upload-dir); WebhookController; SepayAdapter.verify; InvoiceService (VietQR URL); StudentImportService; RefundService.queueCsv; grep -rh "subject" backend/src/main/java -->

| ID | System / device | Interface type | Data exchanged | Direction | Notes |
|---|---|---|---|---|---|
| EI-01 | Email service (SMTP; Mailpit on development machines) | SMTP email | OTP code, temporary staff password, allocation result, check-in reminder, utility invoice, debt reminder; plain text in Vietnamese | Out | Sender from `MAIL_FROM`. A mail failure is logged and does not undo the action; OTP and passwords use real time (BR-TK-02, BR-TK-04, BR-KY-06). |
| EI-02 | Firebase Cloud Messaging | HTTP v1 API | Push title and text for a new in-app notice, to the device tokens of the student | Out | Off when `FIREBASE_KEY` is empty; the in-app list still works. Never carries the door code (BR-NP-05). |
| EI-03 | SePay (bank transfer reports) | Webhook, HTTP POST | JSON of one transfer: transaction id, amount, content, time; header `Authorization: Apikey <key>` | In | Wrong or missing key → 401. Each transaction is recorded once; the content `SEVQR <invoice code>` finds the invoice (BR-TT-05, BR-TT-06). |
| EI-04 | VietQR image service | Image link, HTTPS | The server builds `https://img.vietqr.io/image/<bank>-<account>-compact2.png?amount=…&addInfo=…`; web and app load the image | Out (image link) | Amount is the amount still owed; the content is the one the webhook matches (BR-TT-05). |
| EI-05 | Web and Android app (camera of the user) | File upload | JPEG or PNG from web or app, at most 5 MB a file, stored on the server disk (`UPLOAD_DIR`) under a random name | In | Photo hashes are part of the audit check (BR-NK-03). |
| EI-06 | Dorm manager or super admin (student list of the academic office) | File import, CSV or Excel | CSV or Excel file made from the list of the academic office and uploaded by a dorm manager or super admin, at most 5,000 rows, columns `MSSV, Họ tên, Email, Giới tính, Khóa, Ngành, Trạng thái` | In | Each row is checked (student code format, email, duplicates); valid rows are saved and rows with errors are listed with the reason; a dry run saves nothing (BR-TK-05, BR-TK-06). |
| EI-07 | Dorm staff (meter readings) | File import, CSV | CSV per month: `building_code, room_number, elec_curr, water_curr`, optional previous readings, meter-replaced flag, note | In | All rows or none; a lower reading needs the meter-replaced flag (BR-DN-01). |
| EI-08 | Accountant (refund list for the bank transfer) | File export, CSV | CSV (UTF-8 with BOM): name, student code, amount, bank, account number, account holder, transfer content | Out | Exported by the accountant, who makes the transfers in the bank outside the system; each item is marked refunded once and the student sees its progress (BR-HOAN-09, BR-HOAN-10). |
| EI-09 | Accountant and manager (debt list) | File export, CSV | CSV of overdue invoices with the filters on screen | Out | Manager and accountant only (BR-BT-06). |
| EI-10 | AI service (Claude API) | HTTPS, JSON | Out: survey questions, answers 1–5 with their meaning, pair scores, same cohort and same major as yes or no, for "Bạn 1", "Bạn 2"… In: a summary and at most 3 matching points and 3 points to watch, in Vietnamese | Out and in | Off when `ANTHROPIC_API_KEY` is empty. No name, student code, email, cohort, major, room or id is sent; no answer within 20 seconds means no explanation, and allocation goes on (BR-XP-08). |
| EI-11 | AI service (Claude API) | HTTPS, JSON | Out: the totals of the forecast and past terms listed in AI-02. In: a summary, at most 3 points that stand out and 3 things to prepare, in Vietnamese | Out and in | Off when `ANTHROPIC_API_KEY` is empty. No student, id, room number or source note is sent; a comment with a number not sent is dropped (BR-DB-09). |
| EI-12 | Accountant or manager (bank statement of the dormitory account) | File import, Excel or CSV; template export | In: an .xlsx, .xls or .csv statement, at most 5 MB and 5,000 rows, whose columns are found by name: transaction day, bank reference, credit amount, content. Out: the template `mau-sao-ke.xlsx` with those four columns | In and out | A line with money that cannot be read refuses the file; the file is not kept, only the differences (BR-TT-15). |
| EI-13 | Student (own personal data) | File export, JSON | `du-lieu-cua-toi.json`: every section of the student's own records (profile, refund account, applications, stays, inspection records, invoices, transfers, payment reports, refunds, settlements, damage, disputes, utilities, violations, leave decisions, maintenance tickets, room change and late check-in requests, family day registrations, notifications, erasure request); photos by code and date only | Out | No staff names and no data of other students; each download is in the audit log (BR-RT-02). |

Table: External interfaces

The academic system is not connected directly: its data arrives through EI-06 (`AcademicSystemPort` is served by `ImportedStudentAdapter`).

## 7. Quality Requirements

Only qualities that were measured, or whose threshold was committed before measuring, are listed. Characteristics follow ISO/IEC 25010.
<!-- src: docs/k6/BAO-CAO-DANG-KY.md mục 1, 2, 4 (bảng kết quả, số đo phía k6); docs/bao-mat/KET-QUA-KIEM-THU.md dòng tổng; backend/src/test/java/vn/edu/fpt/campusstay/audit/AuditCheckPerfIT.java; auth/OtpIT.java, OtpTimingIT.java, TokenVersionIT.java; application.yml app.otp, app.jwt; ngưỡng NFR-07, NFR-08: Leader duyệt 15/12/2026, docs/superpowers/specs/2026-12-15-lat-33-do-tai.md mục 7 (K1 A, K2 A) -->

| ID | Characteristic | Metric | Threshold | Condition | Method | Result | Source |
|---|---|---|---|---|---|---|---|
| NFR-01 | Performance efficiency: time behaviour | Response time of the create-application step, p95 and p99 | p95 ≤ 1,000 ms and p99 ≤ 2,000 ms at 1,000 virtual students (threshold set after a 100-user trial, before the real run) | 1,000 students open registration together and apply within 10 seconds for 500 places; production server (2 vCPU, 4 GB RAM) | k6 from a home connection through Cloudflare | Not met: p95 1,658 ms, p99 2,163 ms. At 600 students p95 is 329 ms and p99 394 ms (11/12/2026). Four new runs on 15/12/2026 stopped before 1,000 students because of connection errors, so this result stands | Report 5 (Test Documentation), section 5 |
| NFR-02 | Functional suitability: correctness under load | Places sold beyond the quota; HTTP 5xx errors | 0 places over the quota; 0 server errors | Same run as NFR-01 | Database checks after each step | Met at every step up to 1,000: 500 places sold (250 male, 250 female), 0 oversold, 0 HTTP 5xx (11/12/2026) | Report 5 (Test Documentation), section 5 |
| NFR-03 | Security: confidentiality and authenticity | Cases of the security test script that return the expected answer: sign-in (forged or expired token, `alg: none`, OTP guessing), role checks, access to other students' data, input checks, webhook key, server setup, audit log, accounts and sessions | Every case returns the expected answer | Development backend and production server; cases that need secrets or Mailpit are skipped with a reason | Security test script | Development: 34 passed, 0 failed, 7 skipped. Production: 16 passed, 1 failed because of the script's expectation, 15 skipped | Report 5 (Test Documentation), section 5 |
| NFR-04 | Security: authenticity of student sign-in | Life of an OTP, wrong tries, gap between codes, codes an hour, answer for an unknown student code | 5 minutes; at most 5 wrong tries; 60 seconds between codes; at most 5 codes an hour; the answer for an unknown student code looks the same as for a known one | Student sign-in with OTP | Automated integration tests | Passing in the build | BR-TK-02; `OtpIT`, `OtpTimingIT` |
| NFR-05 | Security: accountability of sessions | Life of a session; time for a lock or role change to end sessions | Staff web 8 hours, student app 30 days; locking an account or changing roles ends its sessions at once | Staff web and student app sessions | Automated integration tests | Passing in the build | BR-TK-03; `TokenVersionIT` |
| NFR-06 | Security: integrity of the audit log | Edits, deletions, broken links and changed or missing inspection photos found; time to check the chain | Every one found; 50,000 entries checked in less than 5 seconds | Generated chain of 50,000 rows | Automated integration test | Passing in the build | BR-NK-02, BR-NK-03; `AuditCheckIT`, `AuditCheckPerfIT` |
| NFR-07 | Performance efficiency: capacity of student import | Time of one dry run or real import of a student file | ≤ 30 seconds for 5,000 students (threshold committed before measuring) | Production server (2 vCPU, 4 GB RAM); five uploads, .xlsx and .csv | `loadtest/run-import.sh`; time of the backend read from the nginx log | Met: the slowest upload, the real import of the .xlsx file, took 5.24 s; the other four took 0.19 to 3.39 s (15/12/2026) | BR-TK-06; Report 5 (Test Documentation), section 5 |
| NFR-08 | Performance efficiency: check-in day load | p95 of check-in, door code and inspection record; server errors; students who finish | p95 ≤ 1,000 ms each; no server error; all 300 finish (threshold committed before measuring) | 300 students in 3 minutes on the production server (2 vCPU, 4 GB RAM); each checks in, reads the door code, uploads two 500 KB photos and submits the record | `loadtest/run-checkin.sh`: k6 from one computer on a mobile phone connection; time of the backend read from the nginx log | Met: at 300 students the p95 was 28 ms for check-in, 23 ms for the door code and 37 ms for the record; 300 of 300 finished, 0 HTTP 5xx (15/12/2026) | Report 5 (Test Documentation), section 5 |

Table: Non-functional requirements

## 8. Constraints

| ID | Constraint | Source |
|---|---|---|
| C-01 | Business rules follow the FPT dormitory rules (Student Handbook) and the FPT tuition and fee decision 2022–2023; where they are silent, the rule was approved by the project Leader. | Source column of section 3 |
| C-02 | The system is built for the dormitory of FPT University, Tan Uyen campus. | Report 1 (Project Introduction) |
| C-03 | The student mobile app is built for Android only. | Report 6 (Software User Guides), section 1 |
| C-04 | The API used by the released app may only gain fields; existing fields are not renamed or removed, because installed apps do not update themselves. | Report 6 (Software User Guides), section 4 |
| C-05 | Students pay only by bank transfer with VietQR to the dormitory account, confirmed through SePay; there is no card or cash payment in the system. | BR-TT-04, BR-TT-05 |
| C-06 | Business time can be moved for demonstration, but sign-in, OTP and the audit log always use real time; the demo controls do not exist in the production build. | BR-KY-06, BR-TT-10 |
| C-07 | Production runs on one server with 2 vCPU and 4 GB RAM behind Cloudflare, with nightly backups. | Report 4 (Software Design Document), section 1; Report 5, section 1 |
| C-08 | The academic system is not connected; student data enters by file import of at most 5,000 rows. | BR-TK-06; section 6 (EI-06) |

Table: Constraints

## 9. Requirements Traceability

Each business rule is traced to the use cases, functional requirements and screens that carry it. The table is built from the BR column of the functional requirements (section 4.3) and the linked FR column of the screens (section 5); the build checks that every rule of section 3 appears here.
<!-- src: bảng sinh từ cột BR của bảng FR và cột Linked FR của bảng UI; lint `lib/lint.mjs` kiểm đủ 149 BR -->

| BR | UC | FR | UI |
|---|---|---|---|
| BR-KY-01 | UC-12 | FR-37 | UI-11, UI-12 |
| BR-KY-02 | UC-12 | FR-37 | UI-11, UI-12 |
| BR-KY-03 | UC-12 | FR-37 | UI-11, UI-12 |
| BR-KY-04 | UC-03, UC-04, UC-12 | FR-05, FR-37 | UI-11, UI-12, UI-22, UI-23, UI-29, UI-30 |
| BR-KY-05 | UC-12, UC-31 | FR-38 | UI-11, UI-12 |
| BR-KY-06 | UC-31 | FR-47 | UI-03 |
| BR-DK-01 | UC-03, UC-04 | FR-05 | UI-22, UI-23, UI-29, UI-30 |
| BR-DK-02 | UC-03, UC-04 | FR-05 | UI-22, UI-23, UI-29, UI-30 |
| BR-DK-03 | UC-03 | FR-06 | UI-23, UI-30 |
| BR-DK-04 | UC-04 | FR-07, FR-48 | UI-08, UI-09, UI-10, UI-17, UI-18, UI-23, UI-30 |
| BR-DK-05 | UC-04, UC-31 | FR-09, FR-44 | UI-23, UI-30 |
| BR-DK-06 | UC-07 | FR-13 | UI-12, UI-23 |
| BR-DK-07 | UC-05 | FR-08 | UI-23, UI-30 |
| BR-DK-08 | UC-02 | FR-04 | UI-27, UI-39 |
| BR-DK-09 | UC-42, UC-43 | FR-62 | UI-12, UI-23, UI-30 |
| BR-DK-10 | UC-42, UC-43 | FR-62 | UI-12, UI-23, UI-30 |
| BR-TT-01 | UC-04 | FR-09 | UI-23, UI-30 |
| BR-TT-02 | —, withdrawn | —, withdrawn | —, withdrawn |
| BR-TT-03 | UC-04 | FR-09 | UI-23, UI-30 |
| BR-TT-04 | UC-06 | FR-10 | UI-25, UI-32, UI-33 |
| BR-TT-05 | UC-06, UC-24 | FR-11, FR-30 | UI-13 |
| BR-TT-06 | UC-06 | FR-11 | — (no screen: NS-10, section 4.5) |
| BR-TT-07 | UC-06 | FR-12 | — (no screen: done by the server) |
| BR-TT-08 | UC-25 | FR-29 | UI-13 |
| BR-TT-09 | UC-17, UC-23 | FR-21, FR-32 | UI-09, UI-12, UI-16 |
| BR-TT-10 | UC-31 | FR-47 | UI-13, UI-23, UI-25 |
| BR-TT-11 | UC-46 | FR-64 | UI-25, UI-55 |
| BR-TT-12 | UC-46 | FR-64 | UI-25, UI-55 |
| BR-TT-13 | UC-47 | FR-65 | UI-13 |
| BR-TT-14 | UC-47 | FR-65 | UI-13 |
| BR-TT-15 | UC-58 | FR-78 | UI-13 |
| BR-TT-16 | UC-58 | FR-78 | UI-13 |
| BR-TT-17 | UC-59 | FR-79 | UI-13 |
| BR-TT-18 | UC-58 | FR-78 | UI-13 |
| BR-TT-19 | UC-58 | FR-78 | UI-13 |
| BR-XP-01 | UC-14 | FR-14 | UI-12 |
| BR-XP-02 | UC-14 | FR-14 | UI-12 |
| BR-XP-03 | UC-14 | FR-15, FR-16 | UI-12 |
| BR-XP-04 | UC-15 | FR-17 | UI-12 |
| BR-XP-05 | UC-17 | FR-21 | UI-12 |
| BR-XP-06 | UC-17, UC-34, UC-35 | FR-21, FR-52 | UI-12, UI-24, UI-42, UI-53 |
| BR-XP-07 | UC-04 | FR-07 | UI-23, UI-30 |
| BR-XP-08 | UC-14 | FR-49 | UI-12 |
| BR-XP-09 | UC-34, UC-35 | FR-52 | UI-24, UI-42, UI-53 |
| BR-XP-10 | UC-34, UC-35, UC-31 | FR-53 | UI-24, UI-42, UI-53 |
| BR-NP-01 | UC-16 | FR-18 | UI-04 |
| BR-NP-02 | UC-31 | FR-44 | — (no screen: NS-03, section 4.5) |
| BR-NP-03 | UC-16, UC-08 | FR-18, FR-19 | UI-04, UI-31, UI-34, UI-35 |
| BR-NP-04 | UC-08, UC-31 | FR-19, FR-44 | UI-31, UI-34, UI-35 |
| BR-NP-05 | UC-08, UC-30 | FR-20 | UI-24, UI-31 |
| BR-NP-06 | UC-30 | FR-43 | UI-05 |
| BR-NP-07 | UC-09, UC-31 | FR-23, FR-44 | UI-36 |
| BR-NP-08 | UC-31 | FR-44 | — (no screen: NS-06, section 4.5) |
| BR-NP-09 | UC-18 | FR-22 | UI-04, UI-18 |
| BR-NP-10 | UC-31 | FR-44 | — (no screen: NS-04, section 4.5) |
| BR-NP-11 | UC-19 | FR-26 | UI-04 |
| BR-NP-12 | UC-18 | FR-24 | — (no screen: done by the server) |
| BR-NP-13 | UC-44, UC-45 | FR-63 | UI-04, UI-24, UI-54 |
| BR-BT-01 | UC-18 | FR-22, FR-48 | UI-04, UI-08, UI-09, UI-10, UI-17, UI-18 |
| BR-BT-02 | UC-18 | FR-22 | UI-04, UI-18 |
| BR-BT-03 | UC-18 | FR-22 | UI-04, UI-18 |
| BR-BT-04 | UC-09, UC-20 | FR-23, FR-25 | UI-04, UI-05, UI-36 |
| BR-BT-05 | UC-20 | FR-25 | UI-04, UI-05 |
| BR-BT-06 | UC-26, UC-31, UC-09, UC-11 | FR-33, FR-34, FR-44, FR-45 | UI-14, UI-29, UI-40, UI-58 |
| BR-HOAN-01 | UC-18 | FR-24 | — (no screen: done by the server) |
| BR-HOAN-02 | —, withdrawn | —, withdrawn | —, withdrawn |
| BR-HOAN-03 | UC-18, UC-19 | FR-24, FR-26 | UI-04 |
| BR-HOAN-04 | UC-18 | FR-24 | — (no screen: done by the server) |
| BR-HOAN-05 | UC-18 | FR-24 | — (no screen: done by the server) |
| BR-HOAN-06 | UC-31 | FR-44 | — (no screen: NS-03, section 4.5) |
| BR-HOAN-07 | UC-18 | FR-22 | UI-04, UI-18 |
| BR-HOAN-08 | —, withdrawn | —, withdrawn | —, withdrawn |
| BR-HOAN-09 | UC-10, UC-25 | FR-27, FR-29 | UI-13, UI-26, UI-37, UI-38 |
| BR-HOAN-10 | UC-10 | FR-28 | UI-36 |
| BR-HOAN-11 | UC-25 | FR-29 | UI-13 |
| BR-HOAN-12 | UC-25 | FR-29 | UI-13 |
| BR-DN-01 | UC-22 | FR-31 | UI-15 |
| BR-DN-02 | UC-23 | FR-32 | UI-09, UI-16 |
| BR-DN-03 | UC-23 | FR-32 | UI-09, UI-16 |
| BR-DN-04 | UC-23 | FR-32 | UI-09, UI-16 |
| BR-DN-05 | UC-23 | FR-32 | UI-09, UI-16 |
| BR-DN-06 | UC-23 | FR-32 | UI-09, UI-16 |
| BR-DN-07 | UC-22 | FR-31 | UI-15 |
| BR-DN-08 | UC-22 | FR-31 | UI-15 |
| BR-UT-01 | UC-11 | FR-36 | UI-07, UI-22, UI-29 |
| BR-UT-02 | UC-21, UC-09, UC-11 | FR-35, FR-45 | UI-07, UI-29, UI-40, UI-58 |
| BR-UT-03 | UC-21 | FR-35 | UI-07 |
| BR-UT-04 | UC-11 | FR-36 | UI-07, UI-22, UI-29 |
| BR-UT-05 | UC-03, UC-04 | FR-05 | UI-22, UI-23, UI-29, UI-30 |
| BR-TK-01 | UC-01, UC-27, UC-26 | FR-03, FR-46 | UI-03 |
| BR-TK-02 | UC-01 | FR-01 | UI-01, UI-28 |
| BR-TK-03 | UC-27 | FR-02, FR-40 | UI-01, UI-02, UI-21 |
| BR-TK-04 | UC-27 | FR-02, FR-40 | UI-01, UI-02, UI-21 |
| BR-TK-05 | UC-13 | FR-39 | UI-06 |
| BR-TK-06 | UC-13 | FR-39 | UI-06 |
| BR-TK-07 | UC-28 | FR-41 | UI-19 |
| BR-RT-01 | UC-48 | FR-66 | UI-26, UI-56 |
| BR-RT-02 | UC-48 | FR-66 | UI-26, UI-56 |
| BR-RT-03 | UC-49, UC-50 | FR-67 | UI-26, UI-51, UI-56 |
| BR-RT-04 | UC-49, UC-50 | FR-67 | UI-26, UI-51, UI-56 |
| BR-RT-05 | UC-49, UC-50 | FR-67 | UI-26, UI-51, UI-56 |
| BR-RT-06 | UC-49, UC-50 | FR-67 | UI-26, UI-51, UI-56 |
| BR-RT-07 | UC-31 | FR-68 | — |
| BR-TB-01 | UC-36 | FR-54 | UI-43 |
| BR-TB-02 | UC-37 | FR-55 | UI-40, UI-43, UI-58 |
| BR-TB-03 | UC-36, UC-37 | FR-54, FR-55 | UI-40, UI-43, UI-58 |
| BR-CD-01 | UC-38 | FR-56 | UI-44 |
| BR-CD-02 | UC-38 | FR-56 | UI-44 |
| BR-CD-03 | UC-34, UC-35, UC-31, UC-38 | FR-52, FR-53, FR-56 | UI-24, UI-42, UI-44, UI-53 |
| BR-CD-04 | UC-38, UC-18, UC-31 | FR-57 | UI-24, UI-31, UI-44 |
| BR-CD-05 | UC-38, UC-18, UC-31 | FR-57 | UI-24, UI-31, UI-44 |
| BR-TS-01 | UC-39 | FR-58 | UI-45 |
| BR-TS-02 | UC-39 | FR-58 | UI-45 |
| BR-TS-03 | UC-16, UC-18, UC-08 | FR-59 | UI-45 |
| BR-TS-04 | UC-16, UC-18, UC-08 | FR-59 | UI-45 |
| BR-TS-05 | UC-32, UC-33 | FR-50, FR-51 | UI-24, UI-41, UI-52 |
| BR-KT-01 | UC-40, UC-31 | FR-60 | UI-46 |
| BR-KT-02 | UC-40, UC-31 | FR-60 | UI-46 |
| BR-KT-03 | UC-41 | FR-61 | UI-47 |
| BR-KT-04 | UC-32, UC-33, UC-41 | FR-51, FR-61 | UI-24, UI-41, UI-47, UI-52 |
| BR-KT-05 | UC-41 | FR-61 | UI-47 |
| BR-GD-01 | UC-51 | FR-69 | UI-49 |
| BR-GD-02 | UC-52 | FR-70 | UI-24, UI-57 |
| BR-GD-03 | UC-53, UC-31 | FR-71 | UI-04 |
| BR-GD-04 | UC-53, UC-31 | FR-71 | UI-04 |
| BR-GD-05 | UC-53, UC-31 | FR-71 | UI-04 |
| BR-NV-01 | UC-54 | FR-72 | UI-48 |
| BR-NV-02 | UC-54 | FR-72 | UI-48 |
| BR-NV-03 | UC-54 | FR-72 | UI-48 |
| BR-NV-04 | UC-54 | FR-72 | UI-48 |
| BR-NV-05 | UC-31, UC-33 | FR-73 | UI-41 |
| BR-NV-06 | UC-55, UC-27 | FR-74 | UI-41, UI-48 |
| BR-NV-07 | UC-55, UC-27 | FR-74 | UI-41, UI-48 |
| BR-NV-08 | UC-32, UC-33, UC-55, UC-27 | FR-51, FR-74 | UI-24, UI-41, UI-48, UI-52 |
| BR-NV-09 | UC-54, UC-31, UC-33, UC-55, UC-27 | FR-72, FR-73, FR-74 | UI-41, UI-48 |
| BR-DB-01 | UC-56 | FR-75 | UI-50 |
| BR-DB-02 | UC-56 | FR-75 | UI-50 |
| BR-DB-03 | UC-57 | FR-76 | UI-50 |
| BR-DB-04 | UC-56 | FR-75 | UI-50 |
| BR-DB-05 | UC-56 | FR-75 | UI-50 |
| BR-DB-06 | UC-56 | FR-75 | UI-50 |
| BR-DB-07 | UC-56 | FR-75 | UI-50 |
| BR-DB-08 | UC-56 | FR-75 | UI-50 |
| BR-DB-09 | UC-56 | FR-77 | UI-50 |
| BR-DB-10 | UC-56, UC-57 | FR-75, FR-76 | UI-50 |
| BR-NK-01 | UC-29 | FR-42 | UI-20 |
| BR-NK-02 | UC-29 | FR-42 | UI-20 |
| BR-NK-03 | UC-29, UC-31 | FR-42, FR-44 | UI-20 |
| BR-NK-04 | UC-08, UC-30, UC-10 | FR-20, FR-27 | UI-24, UI-26, UI-31, UI-37, UI-38 |

Table: Traceability of business rules
