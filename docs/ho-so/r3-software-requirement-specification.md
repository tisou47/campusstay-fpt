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

## 1. Introduction

### 1.1 Purpose

This document specifies the requirements of CampusStay, the dormitory management system of the FPT University campus at Tân Uyên. It states who uses the system, the business rules it enforces, the workflows and use cases it supports, the functional and quality requirements, and the screens. Every requirement has an identifier so that the design (Report 4) and the tests (Report 5) can trace back to it.

The requirements describe the system as built: they were written from the source code and the business rule catalogue that the team keeps with the code, not from an earlier plan. Where the code and a rule disagree, the difference is recorded in section 3 and in the team's issue list.

### 1.2 Scope

The scope, the core workflows WF-01 to WF-04 and the items left out are defined in Report 1 section 5. In short, CampusStay covers one dormitory term from end to end: students register or renew and pay by bank transfer, the manager allocates rooms, staff check students in and out with an inspection record, utilities are billed once per term, and accountants follow refunds and debts. A web application serves staff and students; an Android application serves students.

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

Table: Business terms

## 2. Actors & User Classes

Actors are roles, not people. The five human roles are the values of the `Role` enum; what each role may call is set in `SecurityConfig` and in the `@PreAuthorize` rules of each controller (permission matrix in section 4.3). The system also has external systems and one time actor.
<!-- src: grep "enum Role" auth/Role.java → STUDENT, DORM_STAFF, DORM_MANAGER, ACCOUNTANT, SUPER_ADMIN (5) -->
<!-- src: grep -rl "implements DailyJob\|implements InstantJob" backend/src/main/java | wc -l → 9 -->

| Actor | Type | Description | Goals | Frequency of use |
|---|---|---|---|---|
| Student (`STUDENT`) | Primary, human | A student of the campus who lives in, or wants a bed in, the dormitory. Signs in with student code and an email OTP on the web or the Android app. | Get a bed, pay, check in and out, see invoices, refunds, door code and credit score. | Several times in each term: registration, payment, check-in, check-out. |
| Dorm staff (`DORM_STAFF`) | Primary, human | Front-desk staff of the dormitory. | Check students in and out, transfer beds, inspect rooms, enter meter readings, finish room tasks. | Daily, most in the check-in and check-out weeks. |
| Dorm manager (`DORM_MANAGER`) | Primary, human | Manages the dormitory: terms, rooms, prices, allocation and decisions. | Set up terms, allocate rooms, decide disputes, record violations, change settings. | Weekly, daily around the start and end of a term. |
| Accountant (`ACCOUNTANT`) | Primary, human | Handles money for the dormitory. | Match bank transfers, pay refunds, issue utility bills, follow and write off debts. | Weekly, daily in payment periods. |
| System administrator (`SUPER_ADMIN`) | Primary, human | Administers staff accounts. | Create staff accounts, assign roles, lock accounts, reset passwords, check the audit log. | When staff join or leave. |
| Email service (SMTP) | Secondary, external system | Delivers OTP codes, temporary passwords, allocation results and debt reminders. The development build uses Mailpit. | Receive mail from CampusStay. | On each OTP request and notice. |
| Firebase Cloud Messaging | Secondary, external system | Delivers push notifications to the Android app (`PushClient`). Without a key push is off and the in-app list still has every notice. | Receive push messages from CampusStay. | On each notice to a student. |
| SePay | Secondary, external system | Watches the dormitory bank account and calls the payment webhook with each incoming transfer, signed with a secret key (`SepayAdapter`). | Report incoming transfers. | On each bank transfer. |
| VietQR image service | Secondary, external system | Draws the QR code for a transfer; the server builds the image address with bank, account, amount and transfer content. | Return a QR image. | Each time an unpaid invoice is shown. |
| AI service (Claude API) | Secondary, external system | Writes a short explanation of why the students of one room match, from anonymous survey answers and scores. Without a key the feature is off. | Return an explanation. | When the manager asks about a room that has no saved explanation. |
| Scheduler (time) | Time actor | `JobScheduler` runs every 60 seconds. It runs the daily jobs once for each business day not yet done and the instant jobs on every run (section 4.5). | Expire holds, move term status, mark no-shows and overstays, send reminders, check the audit log. | Every minute. |

Table: Actors

Student data comes from a CSV or Excel file imported by staff (BR-TK-06). The code reads it through the `AcademicSystemPort` interface, which today is served by the imported data; there is no live connection to the university's academic system, so it is not an actor. Inspection photos are stored on the server's disk, not by an external service.

**Stakeholders who are not actors.** The Dormitory Management Board of the campus owns the dormitory rules; the catalogue follows the FPT University Dormitory Handbook until the board issues rules for Tân Uyên. The project supervisor reviews the work. Neither uses the system.

## 3. Business Rules

The rules below come from the team's business rule catalogue (`docs/nghiep-vu/quy-tac.md`), in the same order and with the same codes. A code never changes; a withdrawn rule keeps its row. Values written as `NAME` are business settings that the manager or accountant can change on the Settings screen within allowed limits (BR-TK-07); the defaults in brackets are placeholders until the dormitory gives real values.
<!-- src: grep -c '^| BR-' docs/nghiep-vu/quy-tac.md → 86 -->

Type follows Wiegers: **Fact** (a true statement about the business), **Constraint** (limits what may happen), **Action enabler** (a condition that triggers an action), **Inference** (new knowledge derived from facts), **Computation** (a formula). Enforcement is **hard** when the system blocks or performs the action, **soft** when it depends on a person following a procedure or only warns.

Source: "FPT: Dormitory Handbook" is the FPT University Dormitory Handbook (Hòa Lạc campus); "FPT: Finance regulation 2022–2023" is the university's finance regulation of that school year; "BA decision" gives the date and the section of the phase 1 design of version 3; "CampusStay: slice N" is an extension made by the project, written in the specification of that slice.

| ID | Rule | Type | Source | Enforcement | Exceptions |
|---|---|---|---|---|---|
| BR-KY-01 | The year has three terms, Spring, Summer and Fall; each term has a start date, an end date and a price for each room type, and a booking covers the whole term. | Fact | FPT: Dormitory Handbook | hard | — |
| BR-KY-02 | A term ends on the 30th of its last month (Spring 30/4, Summer 30/8, Fall 30/12); staff enter the dates when they create the term. | Constraint | FPT: Dormitory Handbook · BA decision 13/12/2026 (§4.4) | soft: the system does not check the dates | — |
| BR-KY-03 | The renewal window and the cancellation deadline for the next term close on the 20th of the last month of the current term; staff enter the dates when they open the term. | Constraint | BA decision 13/12/2026 (§4.4) | soft: entered by staff | Demo data shortens the renewal window to 01/11–05/11 so that the demo fits one session. |
| BR-KY-04 | Each term has four dates, renewal open and close and new registration open and close; renewal comes before new registration, and a term opens for registration only when all four dates are set. | Constraint | CampusStay: slices 1, 3 | hard | — |
| BR-KY-05 | A term only moves forward, DRAFT → OPEN → ACTIVE → CLOSED; the manager opens a term, the daily job moves it to ACTIVE from the start date and to CLOSED after the end date, and the manager may make either of these two moves earlier by hand. | Constraint | CampusStay: slice 1, slice 5 §5.2 · BA decision 15/12/2026 | hard | — |
| BR-KY-06 | Business time (the demo clock) is separate from real time; sign-in, OTP and the audit log always use real time. | Fact | CampusStay: slice 5 | hard | — |
| BR-DK-01 | Only students whose academic status is "studying" may register or renew. | Constraint | FPT: Dormitory Handbook | hard | The status comes from the imported student data (BR-TK-06). |
| BR-DK-02 | A student has at most one active application in a term; a late-payment application that has been fully refunded is no longer active. | Constraint | CampusStay: slice 3 · BA decision 13/12/2026 (issue 65) · BA decision 14/12/2026 | hard | How the registration screen shows a refunded late application is a screen requirement, see section 5. |
| BR-DK-03 | Renewal is only for a student who has a bed in the term just before and keeps the same bed; if that bed can no longer be used (maintenance, gender change, room type not offered), the system says why and the student may apply as new for the same room type within the renewal window. | Constraint | FPT: Dormitory Handbook · CampusStay: slice 3 | hard | — |
| BR-DK-04 | The quota of a room type and gender equals beds in use minus occupied beds minus applications on hold minus paid applications waiting for allocation; the system never sells more than the quota. | Computation | CampusStay: slice 3 | hard | — |
| BR-DK-05 | A new application holds its place for `HOLD_HOURS` hours (default 24) waiting for payment; when the hold ends unpaid, the application expires and the place returns to the quota. | Action enabler | CampusStay: slice 3, slice 5 §5.1 | hard | Payment after the hold: BR-TT-07. |
| BR-DK-06 | A student may cancel their own unpaid application; a paid application waiting for allocation can only be cancelled by the manager, with a reason, and the money paid goes to the refund queue. | Constraint | CampusStay: slices 3, 4 | hard | — |
| BR-DK-07 | New applicants may form a roommate group with a 6-character code; members share the term, room type and gender, the group may not be larger than the room, and more than 10 wrong codes in one hour blocks further tries. | Constraint | CampusStay: slice 3 | hard | — |
| BR-DK-08 | Students answer a lifestyle survey that the allocation uses to match roommates. | Fact | CampusStay: slices 2, 6 | soft: registration does not require it | — |
| BR-TT-01 | An application creates one invoice for the whole term fee, at the term price at the time of applying. | Action enabler | FPT: Dormitory Handbook (fee paid per term) | hard | — |
| BR-TT-02 | Withdrawn (slice 23). | — | CampusStay: slices 4, 7 | — | Replaced by BR-TT-03: no deposit. |
| BR-TT-03 | No deposit is charged; the registration invoice has only the term fee, and deposits collected before became refund queue items for the full amount. | Constraint | FPT: Dormitory Handbook (no separate deposit) · BA decision 13/12/2026 (§4.1) | hard | Deposit fields stay in the API for the released app and are always 0 for new settlements. |
| BR-TT-04 | Students pay by VietQR bank transfer to the dormitory account, with the invoice code in the transfer content. | Fact | CampusStay: slice 4 | hard | Bank details are the settings `BANK_BIN`, `BANK_ACCOUNT_NO`, `BANK_ACCOUNT_NAME`. |
| BR-TT-05 | The bank reports transfers through the SePay webhook with a secret key; each transaction is recorded only once, and a transfer that matches no invoice is matched by hand by the accountant. | Constraint | CampusStay: slice 4 | hard | — |
| BR-TT-06 | An underpayment leaves the invoice partially paid until the rest arrives; an overpayment sends the excess to the refund queue; a payment to an invoice that is already paid or cancelled is refunded in full. | Inference | CampusStay: slice 4 §5 | hard | — |
| BR-TT-07 | A full payment after the hold ended restores the application as if paid on time while quota remains (for renewal, while the old bed is still free); otherwise the invoice is cancelled and the payment refunded in full. | Inference | CampusStay: slice 4 §5, slice 11 | hard | — |
| BR-TT-08 | Money owed to students sits in the refund queue; the accountant transfers it outside the system and records it as refunded with the date and a reference; the system never sends money. | Constraint | CampusStay: slice 4, slice 14 §6 | hard | — |
| BR-TT-09 | Damage and overstay invoices are due in 14 days, room price difference invoices in 7 days, and utility invoices in `UTILITY_DUE_DAYS` days (default 10). | Computation | CampusStay: slices 7, 8, 14 · BA decision 15/12/2026 | hard | — |
| BR-TT-10 | The demo build has a button that simulates a bank transfer: staff may use it for any invoice, a student only for their own. The production build does not have it. | Constraint | CampusStay: slice 4 | hard | — |
| BR-XP-01 | Allocation runs per room type and gender; students who paid earlier are placed first, a roommate group goes into one room, and a group larger than the room is not placed. | Constraint | CampusStay: slice 6 §4 · BA decision 15/12/2026 | hard | The manager may choose, for one preview, to split groups larger than the room. |
| BR-XP-02 | Single applicants are matched by a compatibility score of lifestyle, cohort and major, weighted by three settings that add up to 100 (`MATCH_WEIGHT_LIFESTYLE` 60, `MATCH_WEIGHT_COHORT` 25, `MATCH_WEIGHT_MAJOR` 15). | Computation | CampusStay: slice 6 | hard | — |
| BR-XP-03 | Allocation has two steps, preview then commit; if the data changes after the preview, the preview becomes stale and must be run again. | Constraint | CampusStay: slice 6 §5 | hard | — |
| BR-XP-04 | Staff may assign a waiting application by hand to a free bed of the same room type and gender. | Action enabler | CampusStay: slice 6 | hard | — |
| BR-XP-05 | Only staff transfer a student to another bed, with a reason, while the term is open or active; the new bed must be free and of the same gender. | Constraint | CampusStay: slice 7 §8.1 | hard | — |
| BR-XP-06 | A transfer to a room type with a different price charges or refunds the difference for the remaining days when `ROOM_DIFF_MODE` is `PRORATA` (default) and nothing when it is `NONE`; money the dormitory owes the student is first set against the student's unpaid price-difference invoices. | Computation | CampusStay: slice 7 §7.2, slice 11 | hard | — |
| BR-XP-07 | The booking statuses that hold a bed come from one shared list. | Fact | CampusStay: slice 13 | hard | — |
| BR-XP-08 | The explanation of a room match written by AI is for information only and does not decide the allocation; the data sent has nothing that identifies a student. | Constraint | CampusStay: slice 32 | hard | — |
| BR-NP-01 | A student may check in from `CHECKIN_EARLY_DAYS` days (default 3) before the term start, while the term is open or active. | Constraint | FPT: Dormitory Handbook · CampusStay: slice 7 | hard | — |
| BR-NP-02 | A booking not checked in more than `NO_SHOW_DAYS` days (default 14) after the term start is a no-show, and its bed returns to the pool. | Action enabler | CampusStay: slice 7 §6 | hard | — |
| BR-NP-03 | Check-in and check-out each have an inspection record of the room items; a record made by the student needs at least `MIN_OVERVIEW_PHOTOS` overview photos (default 2), taken in the app with a one-time capture token that expires after `CAPTURE_TOKEN_MINUTES` minutes (default 5). | Constraint | FPT: Dormitory Handbook · CampusStay: slices 13, 17 | hard | — |
| BR-NP-04 | A student who checks in by themself has `CHECKIN_REPORT_HOURS` hours (default 24) to send the check-in record; after that the record is closed with every item good. | Action enabler | CampusStay: slice 13 §5.3 | hard | — |
| BR-NP-05 | Each room has a door code stored encrypted; only students staying in the room see it, and the code never goes into the audit log, logs or push messages. | Constraint | CampusStay: slice 13 §3 | hard | — |
| BR-NP-06 | After each check-out, and after a check-in to a room with no code, staff get a task to check the room and change the door code, due in `CHECKOUT_TASK_HOURS` hours (default 24). | Action enabler | CampusStay: slice 13 | hard | — |
| BR-NP-07 | At check-out staff inspect the room and send the checkout statement; the student has `DISPUTE_HOURS` hours (default 72) to accept or dispute it, and without an answer it is settled as sent. | Action enabler | CampusStay: slice 13 §6, slice 14 §4 | hard | — |
| BR-NP-08 | A booking still not checked out `OVERSTAY_GRACE_HOURS` hours (default 24) after the term end, and not renewed on the same bed, becomes overstay and the student is reminded every day. | Action enabler | FPT: Dormitory Handbook · CampusStay: slice 14 §5 | hard | — |
| BR-NP-09 | The overstay fee per day is the term price divided by the days of the term times `OVERSTAY_RATE` (default 1.5), rounded down to the thousand. | Computation | CampusStay: slice 14 §5.3 | hard | — |
| BR-NP-10 | A student renewed on the same bed does not check out: from the new term start the old booking is checked out and the new one checked in automatically, with no record and no settlement. | Inference | CampusStay: slice 7 §5 | hard | — |
| BR-NP-11 | A student who becomes reserved or dropped while holding a bed must leave; staff see them in the forced check-out list. | Constraint | FPT: Dormitory Handbook | hard | — |
| BR-NP-12 | At check-out, what the student owes becomes an invoice and what the dormitory owes goes to the refund queue, without setting one against the other; open utility and price-difference invoices stay open, and utilities are not charged at check-out (BR-DN-06). | Constraint | BA decision 13/12/2026 (§4.1) | hard | — |
| BR-BT-01 | An item that was good at check-in and is damaged or missing at check-out is charged at the replacement price in the inventory item catalogue. | Computation | FPT: Dormitory Handbook | hard | — |
| BR-BT-02 | When staff change a damage amount from the one the system calculated, they must give a reason, and the student sees the reason on the checkout statement. | Constraint | CampusStay: slice 7 §8.2 · version 2 handover, issue 59 | hard | — |
| BR-BT-03 | Damage to a shared item of the room is split among the students staying there by the largest remainder method to the thousand dong; each roommate is told their share and the dispute deadline. | Computation | CampusStay: slice 14 §3 | hard | — |
| BR-BT-04 | A student may dispute the checkout statement or their share, with a reason of at least 20 characters; the manager decides each charge (keep, reduce or waive) with a reason of any length, and the decision is final. | Constraint | CampusStay: slice 14 §4 · BA decision 15/12/2026 | hard | — |
| BR-BT-05 | A dispute shows the check-in and check-out photos side by side, with the hash and the time of each photo. | Fact | CampusStay: slice 14 §4.2 | hard | — |
| BR-BT-06 | A student who has left (holds no bed) and has an overdue invoice gets one push and one email, then one every 30 days, until the debt is paid or the accountant writes it off with a reason of at least 20 characters; a write-off cancels an unpaid invoice and lowers a partly paid one to the amount paid, without refund. | Action enabler | BA decision 13/12/2026 (§4.1) | hard | Registration invoices are not debts: their application expires instead. |
| BR-HOAN-01 | The term fee refunded when leaving early is price × remaining days ÷ term days × refund percent, rounded down to the thousand. | Computation | CampusStay: slice 7 §7 | hard | — |
| BR-HOAN-02 | Withdrawn (slice 23). | — | CampusStay: slice 7 §7 | — | Replaced by BR-HOAN-03 to BR-HOAN-05: one percent per leave reason. |
| BR-HOAN-03 | A student who asks to leave, including when reserved or dropped, gets `REFUND_PERCENT_VOLUNTARY` (default 0%) of the term fee; the automatic forced leave uses this percent. | Computation | FPT: Dormitory Handbook (no refund when cancelling mid-term) · BA decision 13/12/2026 (§4.3) | hard | — |
| BR-HOAN-04 | A student removed for discipline gets `REFUND_PERCENT_DISCIPLINE` (default 0%). | Computation | FPT: Dormitory Handbook · BA decision 13/12/2026 (§4.3) | hard | — |
| BR-HOAN-05 | A student who leaves for a reason on the university's side (room closed, repairs) gets `REFUND_PERCENT_SCHOOL` (default 100%) of the unused days. | Computation | FPT: Finance regulation 2022–2023 · BA decision 13/12/2026 (§4.3) | hard | — |
| BR-HOAN-06 | A no-show gets `REFUND_PERCENT_NO_SHOW` (default 0%) of the term fee. | Computation | BA decision 13/12/2026 (§4.3) · CampusStay: slice 7 §6 | hard | — |
| BR-HOAN-07 | Staff must choose the leave reason (BR-HOAN-03 to BR-HOAN-05) when a student leaves; the reason is written on the statement, the settlement and the audit log. | Constraint | BA decision 13/12/2026 (§4.3) | hard | — |
| BR-HOAN-08 | Withdrawn (slice 23). | — | CampusStay: slice 7, slice 9 §6, slice 14 | — | Deposits no longer exist (BR-TT-03). |
| BR-HOAN-09 | Students enter their own refund bank account and the audit log keeps only the masked number; the account is locked while an item is in an exported transfer file and not yet marked refunded, and an item marked as bounced by the bank returns to the queue and unlocks the account. | Constraint | CampusStay: slice 14 §6.1 · version 2 handover, issues 60, 73, 82 | hard | When the refund progress screen asks for the account is a screen requirement, see section 5. |
| BR-HOAN-10 | Students can follow each refund item: when it was created, when it was paid and its reference. | Fact | CampusStay: slice 14 §6.2 | hard | — |
| BR-HOAN-11 | A refund records a transfer made outside the system; each item is marked refunded only once, with the date and a reference. | Constraint | CampusStay: slices 4, 7 | hard | — |
| BR-HOAN-12 | The refund date may not be after today. | Constraint | CampusStay: version 2 handover, issue 25 | hard | — |
| BR-DN-01 | Staff enter each room's meter readings every month, on screen or by CSV; a file with one bad row writes nothing, the previous reading fills in from the last entry, and an old month can be corrected until the term is issued, which also moves the next month's starting reading. | Constraint | CampusStay: slice 8 §3 · BA decision 14/12/2026 (slice 24) | hard | — |
| BR-DN-02 | The free allowance is per room per term, 200 kWh of electricity and 12 m³ of water by default, set per room type, whatever the number of occupants. | Fact | FPT: Dormitory Handbook · BA decision 13/12/2026 (§4.2) | hard | — |
| BR-DN-03 | Electricity and water are counted separately; unused electricity allowance does not cover water and the other way round. | Constraint | FPT: Dormitory Handbook · BA decision 13/12/2026 (§4.2) | hard | — |
| BR-DN-04 | Usage over the allowance costs `ELEC_PRICE_PER_KWH` (default 2,500 ₫ per kWh) and `WATER_PRICE_PER_M3` (default 10,000 ₫ per m³); an issued run keeps the prices it was issued with. | Computation | FPT: Dormitory Handbook · BA decision 13/12/2026 (§4.2) | hard | — |
| BR-DN-05 | The over-allowance cost is split by the nights each student actually stayed in the term; the setting `UTILITY_SPLIT_MODE` can switch to an equal split as FPT does. | Computation | BA decision 13/12/2026 (§4.2) | hard | — |
| BR-DN-06 | Utilities are billed once after the term ends: open the run, preview, issue; students who left during the term are billed at that time for the nights they stayed, and the checkout statement says utilities are billed after the term ends. | Constraint | BA decision 13/12/2026 (§4.2) · BA decision 14/12/2026 (slice 24) | hard | Applies from Fall 2026. |
| BR-DN-07 | A room taken out of use during the term but with nights stayed still accepts meter readings. | Constraint | BA decision 13/12/2026 (§4.2) | hard | — |
| BR-DN-08 | A new reading lower than the previous one is rejected; usage more than 5 times the average of the three previous months gives a warning. | Constraint | CampusStay: slice 8 §3.2 | hard (lower reading) · soft (warning) | — |
| BR-UT-01 | Each student has a credit score equal to `CREDIT_START` (default 100) minus the points of violations not cancelled; the score is calculated when needed, not stored, and may be negative. | Computation | FPT: Dormitory Handbook · BA decisions 13/12/2026 (§4.5), 14/12/2026 (slice 25) | hard | — |
| BR-UT-02 | Only the dorm manager records a violation, with a date not after today, a description of 10 to 500 characters and 1 to 100 points; staff and accountants only view, and the student is notified in the app. | Constraint | FPT: Dormitory Handbook · BA decisions 13/12/2026 (§4.5), 14/12/2026 (slice 25) | hard | — |
| BR-UT-03 | Cancelling a violation needs a reason; a cancelled violation stays visible and cannot be edited, and every record and cancel goes into the audit log. | Constraint | BA decision 13/12/2026 (§4.5) | hard | — |
| BR-UT-04 | Moved to UI: see section 5. | — | BA decision 13/12/2026 (§4.5) | — | A screen requirement (where students see their score), not a business rule. |
| BR-UT-05 | A renewal or new application from a student whose score is below `CREDIT_MIN_TO_REGISTER` (default 50) is refused with the reason shown on the registration screen; a score equal to the minimum is accepted, and applications made earlier are not cancelled. | Constraint | FPT: Dormitory Handbook (credit is a criterion for the next term) · BA decision 13/12/2026 (§4.5) | hard | — |
| BR-TK-01 | There are five roles, student, dorm staff, dorm manager, accountant and administrator, and each function is open only to the roles that need it. | Constraint | CampusStay: design 1.0 | hard | — |
| BR-TK-02 | Students sign in with their student code and a 6-digit OTP sent to their university email; the code lives 5 minutes and dies after 5 wrong tries, a new code needs 60 seconds since the last and at most 5 codes per hour, and the answer never reveals whether a student code exists. | Constraint | CampusStay: slice 2 | hard | — |
| BR-TK-03 | Staff sign in with email and password; a web session lasts 8 hours and a student app session 30 days, and locking, unlocking, changing role, changing password or signing out everywhere ends every older session at once. | Constraint | CampusStay: design 1.0, slices 16, 22 | hard | — |
| BR-TK-04 | Each staff member has their own account; the administrator creates accounts, assigns roles, locks and resets passwords, a temporary password is emailed, lasts 72 hours and must be changed at first sign-in, accounts are never deleted, and at least one administrator always stays unlocked. | Constraint | BA decision 13/12/2026 (§2, goal 4) · CampusStay: slice 22 | hard | — |
| BR-TK-05 | A student code must match `STUDENT_CODE_PATTERN`; when it has the form of 2 letters and 2 digits, the major and cohort are derived from it. | Inference | FPT: student code format · CampusStay: slice 2 | hard | — |
| BR-TK-06 | Students are imported from a CSV or Excel file of at most 5,000 rows at a time. | Constraint | CampusStay: slice 2 | hard | — |
| BR-TK-07 | Each business parameter is one setting, and the Settings screen only accepts values within the allowed range. | Constraint | CampusStay: design 1.0 | hard | — |
| BR-NK-01 | Each sensitive action writes one audit log entry, with who, when (real time), before and after, in the same transaction as the action. | Constraint | CampusStay: slice 13 §3.4, slice 15 §3 | hard | — |
| BR-NK-02 | Audit entries form a hash chain, and nobody can add or delete an entry by hand. | Constraint | CampusStay: slice 15 §3 | hard | — |
| BR-NK-03 | Integrity is checked daily and on demand, finding edited entries, a broken chain, and inspection photos that were changed or lost. | Action enabler | CampusStay: slice 15 §5 | hard | — |
| BR-NK-04 | Door codes and full bank account numbers never go into the audit log. | Constraint | CampusStay: slices 13, 14 | hard | — |

Table: Business rules
<!-- src: node đếm dòng '| BR-' trong mục 3 của file này → 85; Withdrawn 3 (BR-TT-02, BR-HOAN-02, BR-HOAN-08); Moved to UI 1 (BR-UT-04) -->

## 4. Functional Requirements

### 4.1 Business Flows

A term runs through four core workflows. Before the term, students register or renew and pay the term fee (WF-01). When registration closes, the manager allocates rooms to paid applications (WF-02). During the term, staff check students in, move them between beds when needed, and check them out at the end with a statement the student can dispute (WF-03). After the term ends, the accountant bills electricity and water over the allowance and follows unpaid invoices until they are paid or written off (WF-04). The scheduler moves the flows on when nobody acts: it expires unpaid holds, marks no-shows and overstays, settles unanswered statements and sends debt reminders.

Each diagram has one lane per actor and one for CampusStay; every decision names the business rule that decides it. To stay readable on an A4 page, each workflow is drawn in parts, numbered in the title (for example 2/4). A lettered circle at the bottom of one part continues at the circle with the same letter at the top of the next part.

**WF-01 Register for a dorm bed and pay the term fee.** Trigger: the renewal window or new registration of the next term opens. A student who is studying, has enough credit and has no active application either renews the current bed or applies for a room type, alone or in a roommate group. The application holds a place for `HOLD_HOURS` and creates the term fee invoice; the student pays by VietQR and SePay reports the transfer. Result: a renewal is allocated the old bed at once; a new application waits for allocation. Main exceptions: no quota (BR-DK-04), the hold ends unpaid (BR-DK-05), a payment after the hold (BR-TT-07), a transfer the system cannot match (BR-TT-05).

The design of slice 20 named this workflow "Register and pay the deposit". The dormitory no longer charges a deposit (BR-TT-03), so the workflow ends with the term fee.

![WF-01 part 1: only a studying student with enough credit and no active application can choose a bed or renew one.](../diagrams/r3-wf-01a-check.png)

![WF-01 part 2: a place is held only while quota remains, and an unpaid hold expires.](../diagrams/r3-wf-01b-hold.png)

![WF-01 part 3: every bank transfer is recorded once, and a partial payment only marks the invoice partly paid.](../diagrams/r3-wf-01c-receive.png)

![WF-01 part 4: payment, not registration, decides whether a student keeps a place; a late payment keeps it only while quota remains.](../diagrams/r3-wf-01d-place.png)

**WF-02 Allocate rooms for a term.** Trigger: new registration has closed and paid applications are waiting. The manager previews the allocation of one room type and gender, checks the rooms, scores and exceptions, and commits it or discards it. Result: bookings on beds, applications allocated, and an email to each student. Main exceptions: a roommate group larger than any room (BR-XP-01), data changed since the preview (BR-XP-03); exceptions left over are assigned by hand (BR-XP-04).

![WF-02 part 1: the manager always sees a preview before any student gets a bed.](../diagrams/r3-wf-02a-preview.png)

![WF-02 part 2: a preview made stale by newer data cannot be committed, and exceptions are placed by hand.](../diagrams/r3-wf-02b-commit.png)

**WF-03 Check in, change room, check out and settle.** Trigger: the check-in window of the term opens. Staff, or the student in the app, check in with an inspection record of the room; during the term the manager may move a student to another bed, charging or refunding a price difference. At the end of the term staff inspect the room and send the checkout statement, which the student accepts or disputes. Result: the booking is checked out, damage and overstay become invoices and money owed to the student goes to the refund queue. Main exceptions: no-show (BR-NP-02), overstay (BR-NP-08), dispute decided by the manager (BR-BT-04), no answer by the deadline (BR-NP-07).

![WF-03 part 1: a student can only check in inside the window, and check-in is recorded with an inspection of the room.](../diagrams/r3-wf-03a-checkin.png)

![WF-03 part 2: a student who never comes is marked no-show and partly refunded; a room change settles the price difference.](../diagrams/r3-wf-03b-stay.png)

![WF-03 part 3: every check-out starts with an inspection and a statement, and a student who stays too long is flagged OVERSTAY.](../diagrams/r3-wf-03c-statement.png)

![WF-03 part 4: the student can dispute the statement, and the scheduler settles it if the student does not answer.](../diagrams/r3-wf-03d-settle.png)

**WF-04 Bill utilities and track debt.** Trigger: the month ends (readings) and later the term ends (billing). Staff enter meter readings each month; after the term the accountant opens the utility run, previews the split and issues one invoice per student. Invoices not paid by the due date appear as debts; students who have left get reminders and the accountant may write a debt off. Result: every room's usage over the allowance is billed once. Main exceptions: a lower reading (BR-DN-08), missing readings, a debt that will not be collected (BR-BT-06).

![WF-04 part 1: a meter reading lower than the last one is rejected, and an unusually high one is only warned about.](../diagrams/r3-wf-04a-readings.png)

![WF-04 part 2: utilities are billed once per term, and only when the readings of every month are complete.](../diagrams/r3-wf-04b-bill.png)

![WF-04 part 3: unpaid utility bills of students who have left are chased until paid or written off.](../diagrams/r3-wf-04c-debt.png)

### 4.2 Use Cases

The system has 31 use cases at user-goal level. Use cases of the core workflows have a full specification below the table.
<!-- src: grep -c '^| UC-' (bảng UC dưới) → 31 -->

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
| UC-24 | Match a bank transfer manually | Accountant | Attach a transfer the system could not match to an invoice, or refund it. | WF-01 |
| UC-25 | Record a refund as paid or bounced | Accountant | Mark a refund item as transferred, or as returned by the bank. | WF-03 |
| UC-26 | Follow and write off debts | Accountant | See overdue invoices, export them, and write off a debt with a reason. | WF-04 |
| UC-27 | Manage staff accounts | System administrator | Create accounts, assign roles, lock, unlock and reset passwords. | — |
| UC-28 | Change business settings | Dorm manager, Accountant | Change a business parameter within its allowed range. | — |
| UC-29 | Verify audit log integrity | Dorm manager, System administrator | Browse the audit log and check that it was not altered. | — |
| UC-30 | Complete a room check and door-code task | Dorm staff | Check the room after a check-out and set a new door code. | WF-03 |
| UC-31 | Run scheduled jobs | Scheduler | Move terms, holds, bookings and reminders on with time (section 4.5). | WF-01, WF-03, WF-04 |

Table: Use cases

The dorm manager can also do every use case of the dorm staff (the generalization in the staff diagram). The permission matrix in section 4.3 gives the exact roles of each function.

![A student reaches every goal of the stay from registration to refunds without visiting the front desk.](../diagrams/r3-usecase-student.png)

![Staff use cases split by role: the front desk handles stays, the manager decides, the accountant handles money and the scheduler moves time-based steps.](../diagrams/r3-usecase-staff.png)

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

Table: UC-01 specification

| Field | UC-03 Renew the current bed |
|---|---|
| Actor | Student |
| Trigger | The renewal window of the next term is open. |
| Preconditions | The student is signed in, holds a bed in the term just before, is studying and has no active application in the next term. |
| Main flow | 1. The student opens registration and sees the current bed and the next term's price. 2. The student renews. 3. The system creates a renewal application on hold and the term fee invoice (UC-06 follows). 4. After payment the system allocates the same bed. |
| Alternative flows | 1a. The old bed can no longer be used: the system says why and offers a new registration of the same room type within the renewal window (BR-DK-03). |
| Exceptions | Credit below `CREDIT_MIN_TO_REGISTER`: refused with the reason (BR-UT-05). Not studying: refused (BR-DK-01). Hold ends unpaid: the application expires (BR-DK-05). |
| Postconditions | Application ALLOCATED with a booking on the old bed; at the new term start the stay rolls over without check-out (BR-NP-10). |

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

Table: UC-09 specification

| Field | UC-14 Run room allocation |
|---|---|
| Actor | Dorm manager; Email service; AI service |
| Trigger | New registration closed and paid applications wait. |
| Preconditions | The term is OPEN or ACTIVE and has paid applications waiting. |
| Main flow | 1. The manager chooses room type and gender (or all) and whether to split oversized groups. 2. The system discards older previews of the term and places applicants: groups first, in paid order, then singles by compatibility score. 3. The manager reviews rooms, scores and exceptions. 4. The manager commits. 5. The system creates bookings, marks applications ALLOCATED and emails each student. |
| Alternative flows | 3a. The manager discards the preview and runs it again with other options. 3b. The manager opens a room and asks for an AI explanation; the system shows a saved one or asks the AI service (BR-XP-08). If no explanation comes, the screen says so and the preview stays usable. |
| Exceptions | Data changed since the preview: the preview is STALE and cannot be committed (BR-XP-03). A group larger than any free room is listed as an exception unless splitting is allowed (BR-XP-01). |
| Postconditions | Students hold ASSIGNED bookings; exceptions wait for UC-15. |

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

Table: UC-23 specification

| Field | UC-26 Follow and write off debts |
|---|---|
| Actor | Accountant |
| Trigger | Invoices are past their due date. |
| Preconditions | — |
| Main flow | 1. The accountant opens the debt list, filtered by overdue and by students still living in the dormitory. 2. The accountant exports it as CSV. 3. For a debt that will not be collected, the accountant writes it off with a reason. |
| Alternative flows | — |
| Exceptions | Reason shorter than 20 characters: refused (BR-BT-06). |
| Postconditions | An unpaid invoice is cancelled; a partly paid one is lowered to the amount paid, without refund (BR-BT-06). |

Table: UC-26 specification

### 4.3 Functional Requirements

Priority follows MoSCoW: **Must** is needed by a core workflow or by law and security; **Should** is expected by users but a workaround exists; **Could** helps the demo or reporting. Every Must requirement has acceptance criteria in Given/When/Then form, which Report 5 turns into test cases.
<!-- src: grep -c '^| FR-' (bảng FR dưới) → 49; Must: grep '^| FR-' | grep -c '| Must |' → 28 -->

| ID | Requirement | Actor | UC | BR | Priority | Acceptance criteria |
|---|---|---|---|---|---|---|
| FR-01 | The system shall sign a student in with the student code and a 6-digit email OTP. | Student | UC-01 | BR-TK-02 | Must | Given a student code that exists, when a code is requested, then a 6-digit code is emailed and accepted for 5 minutes. Given a code that does not exist, when a code is requested, then the answer is the same and no email is sent. Given 5 wrong tries, when the right code is entered, then it is refused. |
| FR-02 | The system shall sign staff in with email and password and force a change of a temporary password at first sign-in. | All staff roles | UC-27 | BR-TK-03, BR-TK-04 | Must | Given a temporary password, when the staff member signs in, then every function except changing the password is refused until it is changed. Given a locked account, when any request is made with an old session, then it is refused. |
| FR-03 | The system shall restrict each function to the roles in the permission matrix below. | All | UC-01, UC-27 | BR-TK-01 | Must | Given a student session, when an admin function is called, then it is refused with 403. Given no session, when any admin function is called, then it is refused with 401. |
| FR-04 | The system shall store each student's answers to the lifestyle survey. | Student | UC-02 | BR-DK-08 | Should | Answers can be changed until allocation. |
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
| FR-30 | The system shall let the accountant match an unmatched transfer to an invoice or refund it. | Accountant | UC-24 | BR-TT-05 | Should | — |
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

![A term only moves forward; the scheduler does it by date, and the manager can also do it by hand.](../diagrams/r3-state-term.png)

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

![Only payment within the hold, or a late payment while quota remains, takes an application to a bed.](../diagrams/r3-state-application.png)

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
| CHECKED_IN, OVERSTAY | Staff check out | Leave reason (BR-HOAN-07); for OVERSTAY a photo and a reason | CHECKOUT_REVIEW | Dorm staff |
| CHECKOUT_PENDING | Staff review | Items worse than the student's record have a photo (BR-NP-07) | CHECKOUT_REVIEW | Dorm staff |
| CHECKOUT_REVIEW | Accept, deadline, or dispute decided | (BR-NP-07, BR-BT-04) | CHECKED_OUT | Student, Scheduler, Dorm manager |

Table: Booking transitions

Forbidden: checking in a NO_SHOW booking or outside the window (BR-NP-01, BR-NP-02); transferring an OVERSTAY or checked-out booking (BR-XP-05); showing the door code in any state but CHECKED_IN (BR-NP-05); settling a CHECKOUT_REVIEW booking with an open dispute before the manager decides (BR-BT-04).

![A booking can only end through settlement, transfer, no-show or forced leave, and every check-out passes through a statement.](../diagrams/r3-state-booking.png)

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
| UNPAID, PARTIALLY_PAID | Application expired or cancelled | Registration invoice (BR-DK-05, BR-DK-06) | CANCELLED | Scheduler, Student, Dorm manager |
| UNPAID | Write-off | Nothing paid, reason ≥ 20 characters (BR-BT-06) | CANCELLED | Accountant |
| PARTIALLY_PAID | Write-off | Reason ≥ 20 characters; amount lowered to paid (BR-BT-06) | PAID | Accountant |
| UNPAID, PARTIALLY_PAID | Money owed back offsets it | Price-difference invoice (BR-XP-06) | PAID or CANCELLED | Dorm manager |

Table: Invoice transitions

Forbidden: paying a PAID or CANCELLED invoice (the payment is refunded, BR-TT-06); writing off a registration invoice; reopening a CANCELLED invoice.

![An invoice ends either paid or cancelled; money paid against a closed invoice always goes back to the student.](../diagrams/r3-state-invoice.png)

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
| — | Preview | Paid applications waiting (BR-XP-01, BR-XP-02) | PREVIEW | Dorm manager |
| PREVIEW | Commit | Data unchanged (BR-XP-03) | COMMITTED | Dorm manager |
| PREVIEW | Commit with changed data, or a manual assignment in the term | (BR-XP-03) | STALE | Dorm manager |
| PREVIEW | Discard, or a new preview of the term | — | DISCARDED | Dorm manager |

Table: Allocation run transitions

Forbidden: committing a STALE or DISCARDED run; committing twice.

![A preview becomes real only once, and only if nothing changed since it was made.](../diagrams/r3-state-allocation-run.png)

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

![A disputed charge is settled only after the manager decides it.](../diagrams/r3-state-damage-charge.png)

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

![Utility invoices are created only from a current preview of an ended term.](../diagrams/r3-state-utility-run.png)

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

Table: Statuses without a diagram

### 4.5 Non-Screen Functions

`JobScheduler` runs every 60 seconds. Daily jobs run once for each business day not yet done, inside that day's transaction, and change only rows still in their source state, so a day can run again without effect. Instant jobs run on every tick against the current business time.
<!-- src: grep -rl "implements DailyJob\|implements InstantJob" backend/src/main/java | wc -l → 9; JobScheduler @Scheduled(fixedDelay = 60_000) -->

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

Table: Non-screen functions

### 4.6 AI Feature Requirements

The product has one AI feature. It helps the manager read an allocation preview; the allocation itself is the fixed algorithm of BR-XP-01 and BR-XP-02.

| Field | AI-01 Explain a room match |
|---|---|
| Purpose | Tell the dorm manager in plain Vietnamese why the students of one previewed room match, and what to watch, so that the manager does not have to read the pair scores. |
| Input | The active survey questions with their labels and weights; the answers of each student in the room, or "survey not done"; the pair scores, and whether each pair shares cohort and major. Students are "Bạn 1", "Bạn 2"…; no name, student code, email, cohort, major, room or id is sent (BR-XP-08). At least two students must have done the survey. |
| Output | A summary of 1 or 2 sentences, at most 3 points that match and at most 3 points to watch. The web shows which student "Bạn 1", "Bạn 2"… is, the label "AI viết" (written by AI), and a line saying that it is for information only. |
| Quality threshold | On 10 rooms of the demonstration data: 10 of 10 explanations say nothing that contradicts the survey answers, and at least 9 of 10 arrive within 20 seconds. **Not measured yet**: it needs the real service. |
| When the AI is wrong or does not answer | An answer that is cut off, refused, empty, too long or names a student not in the room is not shown or saved. The screen says "Chưa có giải thích của AI" with a button to try again; preview, commit and manual assignment do not depend on it. A wrong but well-formed answer cannot be detected by the system, so the pair scores stay on the same screen above the explanation. |
| Related | UC-14, BR-XP-02, BR-XP-08, FR-49, EI-10 |

Table: AI-01 specification

## 5. User Interface Requirements

CampusStay has three user interfaces: the staff web, the student web and the Android app for students. The screen names below are the Vietnamese titles shown on screen. Staff web screens are the routes of `frontend/src/App.tsx`; the student web screens are the routes under `/student`; app screens are the files of `mobile/lib/screens`, with the camera counted as part of the inspection record screen.
<!-- src: grep -c "<Route" frontend/src/App.tsx → 31 route, gộp thành 26 màn web (40 dòng UI trừ 14 màn app); ls mobile/lib/screens/*.dart | wc -l → 14 (camera gộp vào UI-34) -->

| UI ID | Screen (on-screen name) | Application | Actor | Linked FR |
|---|---|---|---|---|
| UI-01 | Đăng nhập (sign-in, staff and student tabs) | Web | All | FR-01, FR-02 |
| UI-02 | Đổi mật khẩu (change password) | Staff web | All staff roles | FR-02 |
| UI-03 | Tổng quan (dashboard) | Staff web | All staff roles | FR-46, FR-47 |
| UI-04 | Quầy KTX (front desk: search, forced check-outs, upcoming no-shows) | Staff web | Dorm staff, Dorm manager | FR-18, FR-22, FR-25, FR-26 |
| UI-05 | Việc cần làm (tasks) | Staff web | Dorm staff, Dorm manager | FR-43, FR-25 |
| UI-06 | Sinh viên (students, import) | Staff web | All staff roles | FR-39 |
| UI-07 | Hồ sơ sinh viên (student detail, credit score) | Staff web | All staff roles (credit score: not Super admin) | FR-35, FR-36 |
| UI-08 | Tòa nhà (buildings) | Staff web | Dorm manager (others view) | FR-48 |
| UI-09 | Loại phòng (room types, utility allowance) | Staff web | Dorm manager (others view) | FR-32, FR-48 |
| UI-10 | Phòng (rooms, beds, floor plan) | Staff web | Dorm manager (others view) | FR-48 |
| UI-11 | Kỳ học (terms) | Staff web | Dorm manager (others view) | FR-37, FR-38 |
| UI-12 | Chi tiết kỳ (term detail: Thông tin, Giá, Đơn đăng ký, Suất, Xếp phòng, Đang ở) | Staff web | Dorm manager (others view) | FR-13, FR-14, FR-15, FR-17, FR-21, FR-37, FR-38, FR-49 |
| UI-13 | Thanh toán (payments: Giao dịch, Cần hoàn, Hóa đơn) | Staff web | Accountant, Dorm manager | FR-29, FR-30, FR-47 |
| UI-14 | Công nợ (debts) | Staff web | Accountant, Dorm manager | FR-33, FR-34 |
| UI-15 | Chỉ số điện nước (meter readings) | Staff web | Dorm staff, Dorm manager | FR-31 |
| UI-16 | Chốt điện nước (reading months and utility runs) | Staff web | Accountant, Dorm manager | FR-32 |
| UI-17 | Câu hỏi khảo sát (survey questions) | Staff web | Dorm manager | FR-48 |
| UI-18 | Danh mục tài sản (inventory item catalogue) | Staff web | Dorm manager | FR-48, FR-22 |
| UI-19 | Cấu hình (settings) | Staff web | Dorm manager, Accountant | FR-41 |
| UI-20 | Nhật ký kiểm toán (audit log) | Staff web | Dorm manager, System administrator | FR-42 |
| UI-21 | Tài khoản (staff accounts) | Staff web | System administrator | FR-40 |
| UI-22 | Trang chủ (student home, credit score) | Student web | Student | FR-36, FR-05 |
| UI-23 | Đăng ký phòng (registration, renewal, group, hold) | Student web | Student | FR-05, FR-06, FR-07, FR-08, FR-09, FR-13, FR-47 |
| UI-24 | Phòng của tôi (my room, roommates, door code) | Student web | Student | FR-20 |
| UI-25 | Hóa đơn (invoices with VietQR) | Student web | Student | FR-10, FR-47 |
| UI-26 | Hồ sơ (profile, refund account) | Student web | Student | FR-27 |
| UI-27 | Khảo sát (lifestyle survey) | Student web | Student | FR-04 |
| UI-28 | Đăng nhập (sign-in) | App | Student | FR-01 |
| UI-29 | Trang chủ (home: next step, credit score) | App | Student | FR-05, FR-36, FR-45 |
| UI-30 | Đăng ký (registration, hold) | App | Student | FR-05, FR-06, FR-07, FR-08, FR-09 |
| UI-31 | Phòng (my room, door code) | App | Student | FR-19, FR-20 |
| UI-32 | Hóa đơn (invoice list) | App | Student | FR-10 |
| UI-33 | Hóa đơn chi tiết (invoice with VietQR) | App | Student | FR-10 |
| UI-34 | Biên bản (inspection record with camera) | App | Student | FR-19 |
| UI-35 | Trả phòng (check out) | App | Student | FR-19 |
| UI-36 | Bảng kê trả phòng (checkout statement, dispute, refund progress) | App | Student | FR-23, FR-28 |
| UI-37 | Số tài khoản nhận hoàn (refund account) | App | Student | FR-27 |
| UI-38 | Hồ sơ của tôi (profile) | App | Student | FR-27 |
| UI-39 | Khảo sát (lifestyle survey) | App | Student | FR-04 |
| UI-40 | Thông báo (notifications) | App | Student | FR-45 |

Table: Screens

![Staff reach every screen from the dashboard; the menu shows a screen only to the roles allowed by the permission matrix.](../diagrams/r3-screenflow-staff.png)

![A student reaches every screen of the web in one step from the home page.](../diagrams/r3-screenflow-student-web.png)

![In the app a student moves from registration to payment, and from the room to check-out and the statement, without going back to the home page.](../diagrams/r3-screenflow-app.png)

**Screens of the core workflows.** Screenshots were taken on a development machine with demo data, not on the production server. Other screens are in `docs/thiet-ke/chup/lat-28` (staff web), `lat-29` (student web) and `lat-30` (app).

![UI-01: one sign-in page serves staff (email and password) and students (student code and OTP).](../thiet-ke/chup/lat-28/dang-nhap-1366.png){width=15cm}

![UI-23: the registration page shows the room types the student may hold, with price and places left.](../thiet-ke/chup/lat-29/dang-ky-1366.png){width=15cm}

![UI-25: an unpaid invoice shows the amount left and the deadline; its details hold the VietQR code.](../thiet-ke/chup/lat-29/hoa-don-cho-tra-1366.png){width=15cm}

![UI-30: in the app, holding a place shows the hold deadline and leads straight to payment.](../thiet-ke/chup/lat-30/dang-ky-giu-cho.png){height=16cm}

![UI-12: the term detail page gathers prices, applications, quota, allocation and occupancy of one term.](../thiet-ke/chup/lat-28/chi-tiet-ky-1366.png){width=15cm}

![UI-04: the front desk finds a student by code or name and shows the booking status before check-in or check-out.](../thiet-ke/chup/lat-28/quay-ktx-tra-cuu-1366.png){width=15cm}

![UI-34: the student records each room item and its photos in the app.](../thiet-ke/chup/lat-30/bien-ban.png){height=14cm}

![UI-36: the checkout statement shows the amounts, the answer deadline and the refund progress.](../thiet-ke/chup/lat-30/bang-ke.png){height=16cm}

![UI-13: the refund queue lists the amount still owed back, the receiving account and the reason, and exports CSV (empty at this point of the demo).](../thiet-ke/chup/lat-28/thanh-toan-can-hoan-1366.png){width=15cm}

![UI-15: meter readings are entered per room, with the previous reading filled in.](../thiet-ke/chup/lat-28/chi-so-dien-nuoc-1366.png){width=15cm}

![UI-16: reading months are opened per term; the second tab opens, previews and issues the utility run of a term.](../thiet-ke/chup/lat-28/chot-dien-nuoc-1366.png){width=15cm}

![UI-14: the debt list filters by term, invoice type, due status and whether the student still stays, and exports CSV.](../thiet-ke/chup/lat-28/cong-no-1366.png){width=15cm}

**General interface requirements.**

| ID | Requirement | Source |
|---|---|---|
| UIR-01 | All text on screen is in Vietnamese; every status code the backend sends has a Vietnamese label, and the app shows "Trạng thái khác, hãy cập nhật ứng dụng" for a status it does not know. | `mobile/lib/labels.dart`, `frontend/src/api/types.ts` |
| UIR-02 | The staff menu shows only the screens the user's roles may open (permission matrix, section 4.3). | `StaffLayout` (`visibleGroups`) |
| UIR-03 | Every staff screen works at 1366 px and at 375 px wide without the page scrolling sideways. | `docs/thiet-ke/chup/lat-28/README.md` |
| UIR-04 | Students see their credit score and violations on the web home page and in the app home screen (moved from BR-UT-04). | BR-UT-04 |
| UIR-05 | The registration page does not show a late-payment application that was fully refunded; the student sees the registration form again and the refund on the invoice (moved from BR-DK-02). | BR-DK-02 |
| UIR-06 | The refund progress screen asks for a bank account only while an item still has to be transferred (moved from BR-HOAN-09). | BR-HOAN-09 |
| UIR-07 | The demo build shows a demo clock bar; only the manager and the administrator can move it (BR-KY-06, BR-TT-10). | `DemoClockBar` |

Table: General interface requirements

## 6. External Interface Requirements

Each row is one data flow between CampusStay and something outside it; they are the arrows of the context diagram in Report 1.
<!-- src: backend/src/main/resources/application.yml (spring.mail, app.firebase.key, app.payment.sepay.webhook-key, app.upload-dir); WebhookController; SepayAdapter.verify; InvoiceService (VietQR URL); StudentImportService; RefundService.queueCsv; grep -rh "subject" backend/src/main/java -->

| ID | Interface | Direction | Data and format | Rules |
|---|---|---|---|---|
| EI-01 | Email (SMTP; Mailpit on development machines) | Out | OTP code, temporary staff password, allocation result, check-in reminder, utility invoice, debt reminder; plain text in Vietnamese | Sender from `MAIL_FROM`. A mail failure is logged and does not undo the action; OTP and passwords use real time (BR-TK-02, BR-TK-04, BR-KY-06). |
| EI-02 | Firebase Cloud Messaging (HTTP v1) | Out | Push title and text for a new in-app notice, to the device tokens of the student | Off when `FIREBASE_KEY` is empty; the in-app list still works. Never carries the door code (BR-NP-05). |
| EI-03 | SePay bank transfer webhook | In | JSON of one transfer: transaction id, amount, content, time; header `Authorization: Apikey <key>` | Wrong or missing key → 401. Each transaction is recorded once; the content `SEVQR <invoice code>` finds the invoice (BR-TT-05, BR-TT-06). |
| EI-04 | VietQR image service | Out (image link) | The server builds `https://img.vietqr.io/image/<bank>-<account>-compact2.png?amount=…&addInfo=…`; web and app load the image | Amount is the amount still owed; the content is the one the webhook matches (BR-TT-05). |
| EI-05 | Inspection photos | In | JPEG or PNG from web or app, at most 5 MB a file, stored on the server disk (`UPLOAD_DIR`) under a random name | Photo hashes are part of the audit check (BR-NK-03). |
| EI-06 | Student import | In | CSV or Excel file from the academic office, at most 5,000 rows, columns `MSSV, Họ tên, Email, Giới tính, Khóa, Ngành, Trạng thái` | Each row is checked (student code format, email, duplicates); valid rows are saved and rows with errors are listed with the reason; a dry run saves nothing (BR-TK-05, BR-TK-06). |
| EI-07 | Meter readings | In | CSV per month: `building_code, room_number, elec_curr, water_curr`, optional previous readings, meter-replaced flag, note | All rows or none; a lower reading needs the meter-replaced flag (BR-DN-01). |
| EI-08 | Refund list for the bank | Out | CSV (UTF-8 with BOM): name, student code, amount, bank, account number, account holder, transfer content | Exported by the accountant; each item is marked refunded once and the student sees its progress (BR-HOAN-09, BR-HOAN-10). |
| EI-09 | Debt list | Out | CSV of overdue invoices with the filters on screen | Manager and accountant only (BR-BT-06). |
| EI-10 | AI explanation (Claude API, HTTPS JSON) | Out and in | Out: survey questions, answers 1–5, pair scores, same cohort and same major as yes or no, for "Bạn 1", "Bạn 2"… In: a summary and at most 3 matching points and 3 points to watch, in Vietnamese | Off when `ANTHROPIC_API_KEY` is empty. No name, student code, email, cohort, major, room or id is sent; no answer within 20 seconds means no explanation, and allocation goes on (BR-XP-08). |

Table: External interfaces

The academic system is not connected directly: its data arrives through EI-06 (`AcademicSystemPort` is served by `ImportedStudentAdapter`).

## 7. Non-Functional Requirements

Only qualities that were measured, or whose threshold was committed before measuring, are listed. Characteristics follow ISO/IEC 25010.
<!-- src: docs/k6/BAO-CAO-DANG-KY.md mục 1, 2, 4 (bảng kết quả, số đo phía k6); docs/bao-mat/KET-QUA-KIEM-THU.md dòng tổng; backend/src/test/java/vn/edu/fpt/campusstay/audit/AuditCheckPerfIT.java; auth/OtpIT.java, OtpTimingIT.java, TokenVersionIT.java; application.yml app.otp, app.jwt; ngưỡng NFR-07, NFR-08: BA duyệt 15/12/2026, docs/superpowers/specs/2026-12-15-lat-33-do-tai.md mục 7 (K1 A, K2 A) -->

| ID | Characteristic | Metric and threshold | Condition and method | Result | Source |
|---|---|---|---|---|---|
| NFR-01 | Performance efficiency: time behaviour | Create-application step: p95 ≤ 1,000 ms and p99 ≤ 2,000 ms at 1,000 virtual students (threshold set after a 100-user trial, before the real run) | k6 from a home connection through Cloudflare to the production server (2 vCPU, 4 GB RAM); 1,000 students open registration together and apply within 10 seconds for 500 places | Not met: p95 1,658 ms, p99 2,163 ms. At 600 students p95 is 329 ms and p99 394 ms (11/12/2026). Four new runs on 15/12/2026 stopped before 1,000 students because of connection errors, so this result stands | `docs/k6/BAO-CAO-DANG-KY.md` |
| NFR-02 | Functional suitability: correctness under load | No place sold beyond the quota; no server error | Same run as NFR-01, with database checks after each step | Met at every step up to 1,000: 500 places sold (250 male, 250 female), 0 oversold, 0 HTTP 5xx (11/12/2026) | `docs/k6/BAO-CAO-DANG-KY.md` |
| NFR-03 | Security: confidentiality and authenticity | Every case of the security test script returns the expected answer: sign-in (forged or expired token, `alg: none`, OTP guessing), role checks, access to other students' data, input checks, webhook key, server setup, audit log, accounts and sessions | Script run against a development backend and against the production server; cases that need secrets or Mailpit are skipped with a reason | Development: 34 passed, 0 failed, 7 skipped. Production: 16 passed, 1 failed because of the script's expectation, 15 skipped | `docs/bao-mat/KET-QUA-KIEM-THU.md` |
| NFR-04 | Security: authenticity of student sign-in | OTP lives 5 minutes, at most 5 wrong tries, 60 seconds between codes, at most 5 codes an hour; the answer for an unknown student code looks the same as for a known one | Automated integration tests | Passing in the build | BR-TK-02; `OtpIT`, `OtpTimingIT` |
| NFR-05 | Security: accountability of sessions | Staff web session 8 hours, student app session 30 days; locking an account or changing roles ends its sessions at once | Automated integration tests | Passing in the build | BR-TK-03; `TokenVersionIT` |
| NFR-06 | Security: integrity of the audit log | Every edit, deletion or broken link in the hash chain and every changed or missing inspection photo is found; checking 50,000 entries takes less than 5 seconds | Automated integration test on a generated chain of 50,000 rows | Passing in the build | BR-NK-02, BR-NK-03; `AuditCheckIT`, `AuditCheckPerfIT` |
| NFR-07 | Performance efficiency: capacity of student import | Each dry run or real import of a file of 5,000 students takes ≤ 30 seconds on the server (threshold committed before measuring) | `loadtest/run-import.sh`: five uploads, .xlsx and .csv, to the production server (2 vCPU, 4 GB RAM); time of the backend read from the nginx log | Met: the slowest upload, the real import of the .xlsx file, took 5.24 s; the other four took 0.19 to 3.39 s (15/12/2026) | BR-TK-06; `docs/k6/BAO-CAO-NHAP-SINH-VIEN.md` |
| NFR-08 | Performance efficiency: check-in day load | Check-in day load in the app: check-in, door code and inspection record each have p95 ≤ 1,000 ms on the server with 300 students in 3 minutes; no server error; all 300 finish (threshold committed before measuring) | `loadtest/run-checkin.sh`: k6 from one computer on a mobile phone connection to the production server (2 vCPU, 4 GB RAM); each student checks in, reads the door code, uploads two 500 KB photos and submits the record; time of the backend read from the nginx log | Met: at 300 students the p95 was 28 ms for check-in, 23 ms for the door code and 37 ms for the record; 300 of 300 finished, 0 HTTP 5xx (15/12/2026) | `docs/k6/BAO-CAO-NHAN-PHONG.md` |

Table: Non-functional requirements

## 8. Constraints

| ID | Constraint | Source |
|---|---|---|
| C-01 | Business rules follow the FPT dormitory rules (Student Handbook) and the FPT tuition and fee decision 2022–2023; where they are silent, the rule was approved by the business analyst. | Source column of section 3; `docs/nghiep-vu/quy-tac.md` |
| C-02 | The system is built for the dormitory of FPT University, Tan Uyen campus. | `docs/superpowers/specs/2026-12-09-campusstay-fpt-design.md`, section 1 |
| C-03 | The student mobile app is built for Android only. | `docs/BAN-GIAO-V2.md` (release 2.0.0 with Android app 1.2.1) |
| C-04 | The API used by the released app may only gain fields; existing fields are not renamed or removed, because installed apps do not update themselves. | `docs/BAN-GIAO-V2.md`, notes for the next developer |
| C-05 | Students pay only by bank transfer with VietQR to the dormitory account, confirmed through SePay; there is no card or cash payment in the system. | BR-TT-04, BR-TT-05 |
| C-06 | Business time can be moved for demonstration, but sign-in, OTP and the audit log always use real time; the demo controls do not exist in the production build. | BR-KY-06, BR-TT-10 |
| C-07 | Production runs on one server with 2 vCPU and 4 GB RAM behind Cloudflare, with nightly backups. | `docs/k6/BAO-CAO-DANG-KY.md` (test machine); `docs/BAN-GIAO-V2.md` |
| C-08 | The academic system is not connected; student data enters by file import of at most 5,000 rows. | BR-TK-06; section 6 (EI-06) |

Table: Constraints

## 9. Requirement Traceability

Each business rule is traced to the use cases, functional requirements and screens that carry it. The table is built from the BR column of the functional requirements (section 4.3) and the linked FR column of the screens (section 5); the build checks that every rule of section 3 appears here.
<!-- src: bảng sinh từ cột BR của bảng FR và cột Linked FR của bảng UI; lint `lib/lint.mjs` kiểm đủ 86 BR -->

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
| BR-XP-01 | UC-14 | FR-14 | UI-12 |
| BR-XP-02 | UC-14 | FR-14 | UI-12 |
| BR-XP-03 | UC-14 | FR-15, FR-16 | UI-12 |
| BR-XP-04 | UC-15 | FR-17 | UI-12 |
| BR-XP-05 | UC-17 | FR-21 | UI-12 |
| BR-XP-06 | UC-17 | FR-21 | UI-12 |
| BR-XP-07 | UC-04 | FR-07 | UI-23, UI-30 |
| BR-XP-08 | UC-14 | FR-49 | UI-12 |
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
| BR-BT-01 | UC-18 | FR-22, FR-48 | UI-04, UI-08, UI-09, UI-10, UI-17, UI-18 |
| BR-BT-02 | UC-18 | FR-22 | UI-04, UI-18 |
| BR-BT-03 | UC-18 | FR-22 | UI-04, UI-18 |
| BR-BT-04 | UC-09, UC-20 | FR-23, FR-25 | UI-04, UI-05, UI-36 |
| BR-BT-05 | UC-20 | FR-25 | UI-04, UI-05 |
| BR-BT-06 | UC-26, UC-31, UC-09, UC-11 | FR-33, FR-34, FR-44, FR-45 | UI-14, UI-29, UI-40 |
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
| BR-UT-02 | UC-21, UC-09, UC-11 | FR-35, FR-45 | UI-07, UI-29, UI-40 |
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
| BR-NK-01 | UC-29 | FR-42 | UI-20 |
| BR-NK-02 | UC-29 | FR-42 | UI-20 |
| BR-NK-03 | UC-29, UC-31 | FR-42, FR-44 | UI-20 |
| BR-NK-04 | UC-08, UC-30, UC-10 | FR-20, FR-27 | UI-24, UI-26, UI-31, UI-37, UI-38 |

Table: Traceability of business rules
