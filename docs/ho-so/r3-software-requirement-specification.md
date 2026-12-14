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
| 15/12/2026 | A | [[TEAM: T09 Person in charge of Report 3]] | First version, written from the code of CampusStay 3.0 and the business rule catalogue |

## 1. Introduction

### 1.1 Purpose

This document specifies the requirements of CampusStay, the dormitory management system of the FPT University campus at Tân Uyên. It states who uses the system, the business rules it enforces, the workflows and use cases it supports, the functional and quality requirements, and the screens. Every requirement has an identifier so that the design (Report 4) and the tests (Report 5) can trace back to it.

The requirements describe the system as built: they were written from the source code and the business rule catalogue that the team keeps with the code, not from an earlier plan. Where the code and a rule disagree, the difference is recorded in section 3 and in the team's issue list.

### 1.2 Scope

The scope, the core workflows WF-01 to WF-04 and the items left out are defined in Report 1 section 5 `[[PENDING lát 20b]]`. In short, CampusStay covers one dormitory term from end to end: students register or renew and pay by bank transfer, the manager allocates rooms, staff check students in and out with an inspection record, utilities are billed once per term, and accountants follow refunds and debts. A web application serves staff and students; an Android application serves students.

Figure: Context diagram, see Report 1 section 3 `[[PENDING lát 20d]]`.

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
| AI service (Claude API) | Secondary, external system | Explains why students were matched into a room. `[[PENDING lát 32]]` | Return an explanation. | `[[PENDING lát 32]]` |
| Scheduler (time) | Time actor | `JobScheduler` runs every 60 seconds. It runs the daily jobs once for each business day not yet done and the instant jobs on every run (section 4.5). | Expire holds, move term status, mark no-shows and overstays, send reminders, check the audit log. | Every minute. |

Table: Actors

Student data comes from a CSV or Excel file imported by staff (BR-TK-06). The code reads it through the `AcademicSystemPort` interface, which today is served by the imported data; there is no live connection to the university's academic system, so it is not an actor. Inspection photos are stored on the server's disk, not by an external service.

**Stakeholders who are not actors.** The Dormitory Management Board of the campus owns the dormitory rules; the catalogue follows the FPT University Dormitory Handbook until the board issues rules for Tân Uyên. The project supervisor reviews the work. Neither uses the system.

## 3. Business Rules

The rules below come from the team's business rule catalogue (`docs/nghiep-vu/quy-tac.md`), in the same order and with the same codes. A code never changes; a withdrawn rule keeps its row. Values written as `NAME` are business settings that the manager or accountant can change on the Settings screen within allowed limits (BR-TK-07); the defaults in brackets are placeholders until the dormitory gives real values.
<!-- src: grep -c '^| BR-' docs/nghiep-vu/quy-tac.md → 85 -->

Type follows Wiegers: **Fact** (a true statement about the business), **Constraint** (limits what may happen), **Action enabler** (a condition that triggers an action), **Inference** (new knowledge derived from facts), **Computation** (a formula). Enforcement is **hard** when the system blocks or performs the action, **soft** when it depends on a person following a procedure or only warns.

Source: "FPT: Dormitory Handbook" is the FPT University Dormitory Handbook (Hòa Lạc campus); "FPT: Finance regulation 2022–2023" is the university's finance regulation of that school year; "BA decision" gives the date and the section of the phase 1 design of version 3; "CampusStay: slice N" is an extension made by the project, written in the specification of that slice.

| ID | Rule | Type | Source | Enforcement | Exceptions |
|---|---|---|---|---|---|
| BR-KY-01 | The year has three terms, Spring, Summer and Fall; each term has a start date, an end date and a price for each room type, and a booking covers the whole term. | Fact | FPT: Dormitory Handbook | hard | — |
| BR-KY-02 | A term ends on the 30th of its last month (Spring 30/4, Summer 30/8, Fall 30/12); staff enter the dates when they create the term. | Constraint | FPT: Dormitory Handbook · BA decision 13/12/2026 (§4.4) | soft: the system does not check the dates | — |
| BR-KY-03 | The renewal window and the cancellation deadline for the next term close on the 20th of the last month of the current term; staff enter the dates when they open the term. | Constraint | BA decision 13/12/2026 (§4.4) | soft: entered by staff | Demo data shortens the renewal window to 01/11–05/11 so that the demo fits one session. |
| BR-KY-04 | Each term has four dates, renewal open and close and new registration open and close; renewal comes before new registration, and a term opens for registration only when all four dates are set. | Constraint | CampusStay: slices 1, 3 | hard | — |
| BR-KY-05 | A term only moves forward, DRAFT → OPEN → ACTIVE (from the start date) → CLOSED (after the end date); the manager opens a term and the daily job makes the other two moves. | Constraint | CampusStay: slice 1, slice 5 §5.2 | hard | — |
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
| BR-TT-09 | Invoices raised during a stay (damage, overstay, room price difference) are due in 14 days; utility invoices are due in `UTILITY_DUE_DAYS` days (default 10). | Computation | CampusStay: slices 7, 8, 14 | hard | — |
| BR-TT-10 | The demo build has a button that simulates a bank transfer; the production build does not. | Constraint | CampusStay: slice 4 | hard | — |
| BR-XP-01 | Allocation runs per room type and gender; students who paid earlier are placed first, a roommate group goes into one room, and a group larger than the room is not placed. | Constraint | CampusStay: slice 6 §4 | hard | — |
| BR-XP-02 | Single applicants are matched by a compatibility score of lifestyle, cohort and major, weighted by three settings that add up to 100 (`MATCH_WEIGHT_LIFESTYLE` 60, `MATCH_WEIGHT_COHORT` 25, `MATCH_WEIGHT_MAJOR` 15). | Computation | CampusStay: slice 6 | hard | — |
| BR-XP-03 | Allocation has two steps, preview then commit; if the data changes after the preview, the preview becomes stale and must be run again. | Constraint | CampusStay: slice 6 §5 | hard | — |
| BR-XP-04 | Staff may assign a waiting application by hand to a free bed of the same room type and gender. | Action enabler | CampusStay: slice 6 | hard | — |
| BR-XP-05 | Only staff transfer a student to another bed, with a reason, while the term is open or active; the new bed must be free and of the same gender. | Constraint | CampusStay: slice 7 §8.1 | hard | — |
| BR-XP-06 | A transfer to a room type with a different price charges or refunds the difference for the remaining days when `ROOM_DIFF_MODE` is `PRORATA` (default) and nothing when it is `NONE`; money the dormitory owes the student is first set against the student's unpaid price-difference invoices. | Computation | CampusStay: slice 7 §7.2, slice 11 | hard | — |
| BR-XP-07 | The booking statuses that hold a bed come from one shared list. | Fact | CampusStay: slice 13 | hard | — |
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
| BR-BT-04 | A student may dispute the checkout statement or their share, with a reason of at least 20 characters; the manager decides each charge (keep, reduce or waive) with a reason, and the decision is final. | Constraint | CampusStay: slice 14 §4 | hard | — |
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
