---
report: 4
title: Software Design Document
campus: Ho Chi Minh City
date: December 2026
---

<!-- Cập nhật 19/12/2026: mục 3.6 theo PR #62, #63 và số đo AI-01 ở Report 3 mục 4.6. Nguồn viết: code tại nhánh main (v3, sau PR #55) và lát 32, 27 migration Flyway, OpenAPI sinh từ backend, docker-compose.prod.yml, deploy/, DESIGN.md, Report 3. Đường dẫn class tính từ backend/src/main/java/vn/edu/fpt/campusstay/. -->
<!-- Cập nhật 23/12/2026: 13 module ghép sau v3.0.0 (PR 83–95), migration tới V41. Schema và OpenAPI sinh lại ngày 23/12/2026 trên một Postgres 16 docker riêng (cổng 5440, database r4gen, đã xóa sau khi sinh); bản 15/12/2026 dùng database r4schema -->
<!-- Schema và OpenAPI sinh ngày 15/12/2026 trên một Postgres 16 docker riêng (cổng 5440, database r4schema), không phải database campusstay_fpt; kết quả ở docs/ho-so/r4-sinh/. -->

## Record of Changes

| Date | A*M, D | In charge | Change Description |
|---|---|---|---|
| 15/12/2026 | A | Lê Thành Minh Trung | First version, written from the code of CampusStay 3.0, its 26 database migrations and the generated API description |
| 15/12/2026 | M | Lê Thành Minh Trung | Added the AI explanation (section 3.6, table ai_explanations); schema and API description generated again; the simulated transfer now checks the owner of the invoice |
| 16/12/2026 | M | Lê Thành Minh Trung | Context of ADR-01 reworded |
| 19/12/2026 | M | Lê Thành Minh Trung | Section 3.6 follows the AI-01 measurement of 19/12/2026: model claude-opus-5-5, survey answers sent with their meaning, measured cost; figure captions given a short name; the class diagram of allocation redrawn narrower so its text stays legible on A4; paths of generated files removed from the text; added four representative screens and the design process (3.5), sequence 5 for the AI call with its timeout (3.2), tables and multiplicities in the class diagrams (3.1), the folder tree (1.5) and notes on copies and code generation (2.2), a column linking each conceptual entity to its tables (2.1), and input and output boxes on the allocation flowcharts (3.3), after comparing the report with the guideline page of the course; after the second review: pseudocode and folder tree set in a code font aligned left, conceptual model 2/2, the component diagram and logical model 7/8 redrawn without overlapping lines; sequence 5 shows the 404 and 422 answers and the second read after saving, and a few sentences were made more exact |
| 23/12/2026 | A | Lê Thành Minh Trung | This version describes the main branch after v3.0.0: the thirteen modules added after the submission (11 new packages, migrations V28 to V41, 32 new tables, logical model parts 9 to 12, conceptual model part 3, sequences 6 and 7, the algorithms of the forecast, the statement matching and the ticket assignment, the new endpoints, the AI comment on the forecast and the traceability of FR-50 to FR-79); schema and API description generated again. The submitted v3.0.0 stays unchanged at its tag |
| 23/12/2026 | M | Lê Thành Minh Trung | The separate accountant role is removed; the dorm manager takes over all its functions (section 3.4 and 3.6, sequence 6); migration V42 turns existing accountant accounts into manager accounts |
| 24/12/2026 | M | Lê Thành Minh Trung | Section 1.1 opens with the architecture overview shown in the defence slides; the component view counts three staff roles |

## 1. Architecture Design

This report describes the design of CampusStay as built. It is organised by the views of ISO/IEC/IEEE 42010: the architecture and deployment views for whoever runs the system (section 1), the data view for whoever changes the database (section 2), and the design of the code for developers (section 3). Section 4 links the design back to the requirements of Report 3. Identifiers FR-xx, BR-xx, UI-xx and EI-xx are those of Report 3.

### 1.1 System Architecture

CampusStay is a modular monolith: one Spring Boot application holds all business logic and talks to one PostgreSQL database. Two clients call its REST API, the web application for staff and students and the Android application for students. In production every request reaches the backend through a Cloudflare tunnel and an nginx proxy; nothing on the server is open to the Internet except SSH. Outside systems are the ones of the context diagram in Report 1 section 3 and of the external interfaces EI-01 to EI-13 in Report 3 section 6. Student files from the academic office arrive as an upload through the staff web (EI-06), so the academic system has no box of its own.

The overview below shows where each part runs and how a request travels: each arrow runs from its dot to its arrowhead, and steps 1 to 6 follow one request from the client to the database. The component view after it names the protocol of every link. To keep the overview readable it draws the VietQR image only from the web, although the Android application loads it too.

![Architecture overview | Every client request passes Cloudflare and nginx before it reaches the business modules; email, push and backup run in the background.](../diagrams/r4-architecture-overview.png)

![Component view | Each box runs on its own; every arrow names its protocol and whether the caller waits for the answer.](../diagrams/r4-component.png)

| Component | Responsibility | Technology | Communicates with |
|---|---|---|---|
| Web application | Staff screens (UI-01 to UI-21, UI-41 to UI-51) and student screens (UI-22 to UI-27, UI-58); shows data, never decides a business rule | React 19, Ant Design 6, TanStack Query; static files served by nginx | Backend API over HTTPS REST/JSON, synchronous |
| Android application | Student screens UI-28 to UI-40 and UI-52 to UI-57, camera for inspection photos, push notices | Flutter (app 1.3.0) | Backend API over HTTPS REST/JSON, synchronous; Firebase Cloud Messaging, asynchronous (receives) |
| Edge proxy | Ends HTTPS at Cloudflare and carries it through an outbound tunnel; serves the web files, limits the sign-in and OTP rate, hides the API description in production | cloudflared, nginx (two containers) | Cloudflare edge (HTTP/2 tunnel); Backend API over HTTP inside the Docker network, synchronous |
| Backend API | All business rules: registration, payment, allocation, stay, check-out, utilities, credit, audit log; runs the scheduled jobs every 60 s on business time | Spring Boot 4.2, Java 21 | PostgreSQL over JDBC, synchronous; SMTP and FCM, asynchronous (after the transaction); Claude API, synchronous; receives SePay webhooks, synchronous |
| PostgreSQL | Stores all data; locks that stop overselling; append-only hash-chained audit log | PostgreSQL 16 | Backend API (JDBC) |
| Backup job | Nightly dump of the database and archive of the photo folder, 7 of each kept on the server, copies sent to Cloudflare R2 | `deploy/backup.sh`, cron 02:00, rclone | PostgreSQL (pg_dump), backend container (tar of `/data/uploads`), Cloudflare R2 (S3 API), asynchronous |
| SePay (external) | Reports each bank transfer to the dormitory account (EI-03) | Webhook with `Authorization: Apikey` | Backend API, HTTPS POST, synchronous |
| VietQR (external) | Draws the payment QR image from a URL the backend builds (EI-04) | Image service | Loaded by the web and app, HTTPS GET |
| Email server (external) | Sends OTP, temporary passwords, allocation results and reminders (EI-01) | SMTP (Gmail in production, Mailpit on development machines) | Backend API, asynchronous on a background thread |
| Firebase Cloud Messaging (external) | Push notices to the app (EI-02) | FCM HTTP v1 | Backend API, asynchronous after commit |
| Claude API (external) | Writes the explanation of a room match from anonymous data (EI-10) and the comment on the next-term forecast from totals (EI-11) | Anthropic Messages API | Backend API, HTTPS, synchronous, at most 20 s, outside any transaction |
| Cloudflare R2 (external) | Off-site copy of the nightly backup | S3-compatible storage | Backup job |

Table: Components of CampusStay

<!-- src: docker-compose.prod.yml (services nginx, backend, postgres, cloudflared); deploy/nginx/default.conf; deploy/backup.sh; common/BackgroundMail.java; common/PushClient.java; jobs/JobScheduler.java (@Scheduled fixedDelay = 60_000) -->

Two choices shape the communication. Email and push never run inside the business transaction: mail goes on a background thread (`BackgroundMail`) and push is sent after commit (`NotificationService`), so a slow mail server cannot block or roll back a payment. The only call from the outside that changes money, the SePay webhook, is synchronous and idempotent (section 3.2, sequence 2). The AI explanation (EI-10) is the one slow call a user waits for; it runs without a transaction and holds no database connection, so a slow answer delays only the manager who asked (section 3.6).

### 1.2 Deployment View

![Production deployment | Production runs four containers on one server; users reach nginx only through the Cloudflare tunnel.](../diagrams/r4-deployment.png)

| Node | What runs there | Ports and limits |
|---|---|---|
| Cloudflare edge | DNS of `campusstay.bid`, HTTPS certificate, tunnel end | 443 public |
| VPS (Ubuntu 24.04, 2 vCPU, 4 GB RAM, 2 GB swap) | Docker Compose project of `docker-compose.prod.yml`; cron job for the backup | Firewall opens only 22 (SSH); no container publishes a port |
| Container `cloudflared` | Tunnel to the edge with `--protocol http2` (QUIC is blocked by the provider) | outbound only; 128 MB |
| Container `nginx` | Web files, reverse proxy of `/api/` to the backend, rate limits | 80 inside the network; 128 MB; upload body up to 6 MB |
| Container `backend` | Spring Boot application, photo files on the volume `uploads` (`/data/uploads`) | 8080 inside the network; 1536 MB |
| Container `postgres` | PostgreSQL 16 with the volume `pgdata` | 5432 inside the network; 768 MB |

Table: Production deployment

<!-- src: docker-compose.prod.yml (mem_limit, volumes, network 172.30.0.0/24, không có khóa ports); deploy/nginx/default.conf (limit_req_zone otp_request, otp_verify 5r/m, login 10r/m; client_max_body_size 6m; location /swagger-ui, /v3/api-docs → 404); docs/TRIEN-KHAI.md mục 1; deploy/backup.sh -->

Other environments differ as follows. On a development machine the backend runs from Maven (`mvnw`) on port 8080, the web from Vite on port 5173 with `/api` proxied to the backend, and `docker-compose.yml` starts PostgreSQL on 5432 and Mailpit on 1025 (SMTP) and 8025 (web). The local trial of Report 6 section 2.2 runs the production containers on one computer with `deploy/docker-compose.local.yml`, which publishes nginx on port 8088 and leaves out the tunnel. The demo build adds the Spring profile `demo`, which turns on the demo clock and the simulated bank transfer; the production build does not have them (FR-47).

### 1.3 Architecture Decisions

The five decisions below were taken in the design notes kept with the code in the project repository; the project Leader approved each one.

| ADR ID and title | Context | Decision | Rejected alternatives | Consequences / trade-offs | Status |
|---|---|---|---|---|---|
| ADR-01 Modular monolith built in vertical slices | Limited effort, a fixed semester, and the need for a demonstrable system after every slice | One Spring Boot application split into packages by business area, one React application; each slice goes from database to screen | Microservices with a gateway: effort goes into infrastructure, and the lock against overselling is hard across separate databases. A layered monolith built layer by layer: the flows run only at the end, so wrong business rules are found late | Simple to run on one small server and always demonstrable; module borders are kept by packages, not by the network, so they rely on discipline | Accepted 09/12/2026 |
| ADR-02 PostgreSQL advisory lock per quota bucket | Many students apply at the same second for the last places of a room type (BR-DK-04) | Before creating an application, take `pg_advisory_xact_lock(term, room type × 2 + gender)`, count the places again inside the lock, then insert | Optimistic retry: wastes requests under load. A lock on the whole term: needlessly serialises other room types. A counter column: can drift from the real data | Exactly the quota is sold: in the k6 test 1,000 students competed for 500 places within 10 seconds and none was oversold. Only requests for the same bucket wait for each other; the lock ends with the transaction | Accepted 09/12/2026 |
| ADR-03 Business clock separate from real time | Deadlines (hold, dispute, overstay) must be shown in a demo without waiting days (BR-KY-06) | The Spring `Clock` bean is a `BusinessClock` with an offset; every business time reads it; sign-in, OTP and the audit log use real time; jobs catch up each missed business day | A real system clock change: affects the whole server and the tokens. A fake clock in tests only: no demo | Earlier code needed no change because it already used `Clock`; every new query must take time from `Clock`, not `now()` | Accepted 09/12/2026 (slice 5) |
| ADR-04 JdbcClient and Flyway for business data, JPA only for master data | Business operations are multi-table updates with locks and set-based SQL | Business services write SQL through Spring `JdbcClient`; schema changes only through numbered Flyway migrations; JPA entities are kept for master data: buildings, rooms, beds, room types, terms, students, survey questions and staff accounts | JPA everywhere: hides the locking and produces many queries for set operations. A query builder: one more dependency for little gain | The SQL that protects a rule is visible in the service; 57 files use `JdbcClient` and 8 classes are JPA entities; the database is the single source of the schema | Accepted 10/12/2026 |
| ADR-05 The API used by the released app may only gain fields | Installed Android apps do not update themselves (C-04) | Existing response fields are never renamed or removed; new needs get new fields or new endpoints; the app shows a fallback label for an unknown status | Versioned API paths: double maintenance for a small team. Forcing an update: students could not pay or check out in between | Old apps keep working through releases 2.0 and 3.0; some fields stay that are no longer used, such as the deposit fields of BR-TT-03 | Accepted 13/12/2026 |

Table: Architecture decision records

<!-- src: ADR-01 docs/superpowers/specs/2026-12-09-campusstay-fpt-design.md mục 4 ("[BA chốt] Cách 1"); ADR-02 cùng file mục 6.3 và docs/k6/BAO-CAO-DANG-KY.md; ADR-03 docs/superpowers/specs/2026-12-09-lat-5-demo-clock-tac-vu.md; ADR-04 docs/superpowers/specs/2026-12-10-campusstay-v2-design.md dòng 57, grep -rl "JdbcClient" backend/src/main/java | wc -l → 57, grep -rl "^@Entity" backend/src/main/java | wc -l → 8; ADR-05 docs/BAN-GIAO-V2.md dòng 279, docs/superpowers/specs/2026-12-13-phien-ban-3-giai-doan-1-design.md dòng 164. Số ADR: 5. -->

### 1.4 Technology Stack

| Group | Technology and version | Purpose | Reason |
|---|---|---|---|
| Backend | Java 21, Spring Boot 4.2.0 (Spring Framework 7.1, embedded Tomcat 11) | REST API, security, scheduled jobs | Long-term support Java; the team's main stack |
| Backend | Spring Security with OAuth2 resource server (Nimbus JOSE JWT 10.9) | Signed JWT for staff and students, role checks | Standard, no session store needed |
| Backend | Spring `JdbcClient`, Hibernate 7.4 (JPA for master data) | Data access | See ADR-04 |
| Database | PostgreSQL 16, Flyway 12.11, PostgreSQL JDBC 42.7 | Storage, schema migrations | Advisory locks, partial unique indexes, JSONB; migrations versioned with the code |
| Backend | springdoc-openapi 3.2.1 | Generated API description (section 3.4) | Always matches the code |
| Backend | Apache POI 5.4, Google Auth Library 1.60 | Excel student import and bank statement; FCM sign-in | EI-06, EI-12, EI-02 |
| Backend | Anthropic Java SDK 3.22 | Calls the Claude API (section 3.6) | Official client with typed structured output; EI-10, EI-11 |
| Web | React 19.3, Ant Design 6.7, React Router 7.18, TanStack Query 5.108, Be Vietnam Pro font | Staff and student web | Component library with Vietnamese-friendly tables and forms; server-state caching |
| Web | TypeScript 7.0, Vite 8.4, Vitest 5.1, oxlint 1.97 | Build, tests, lint | Fast builds and tests |
| Mobile | Flutter (SDK ≥ 3.47, Dart ^3.14), http 1.7, flutter_secure_storage 11.2, camera 0.12, firebase_messaging 17.1 | Android app for students | One code base, Android only (C-03) |
| Tests | JUnit 5 with Testcontainers (real PostgreSQL), Vitest, Flutter test, k6 | Unit, integration and load tests | Tests run on the real database engine |
| Deployment | Docker Compose; images eclipse-temurin 21, node 22-alpine (build), nginx stable-alpine, postgres 16-alpine, cloudflare/cloudflared 2026.12.0; rclone | Production and local trial | One command to start; no open port on the server |

Table: Technology stack

<!-- src: backend/pom.xml và mvnw dependency:list (spring-boot 4.2.0, spring-core 7.1.0, tomcat 11.0.27, hibernate 7.4.15.Final, flyway 12.11.0, postgresql 42.7.14, springdoc 3.2.1, poi 5.4.1, google-auth-library 1.60.0, anthropic-java 3.22.0, nimbus-jose-jwt 10.9.1); frontend/package-lock.json; mobile/pubspec.yaml (version 1.3.0+5); backend/Dockerfile, frontend/Dockerfile, docker-compose.prod.yml -->

### 1.5 Package / Module Structure

The backend is one Maven module whose packages follow the business areas of ADR-01. A package calls another only through its public services; controllers stay thin and hold no business rule. The tree and the table were produced from the source code with `ls` and `wc -l` for each package (249 Java files in all); the counts were taken on 15/12/2026, checked again on 19/12/2026 and taken again on 23/12/2026 for the modules added after v3.0.0. The packages are the Backend API of section 1.1; `frontend/src` is the web application and `mobile/lib` the Android application; the backup job of section 1.1 is the script `deploy/backup.sh`, outside these trees.

```text
backend/src/main/java/vn/edu/fpt/campusstay/   249 Java files
  ai  allocation  announcement  asset  audit  auth  common  credit  dashboard
  familyday  forecast  inventory  jobs  maintenance  operations  payment  privacy
  refund  registration  roomchange  roomcheck  selfservice  settings  staffing
  student  termination  utility
backend/src/main/resources/db/migration/       42 Flyway migrations
frontend/src/    pages (77)  components  layouts  api  auth  lib  theme.ts
mobile/lib/      screens (20)  widgets.dart  theme.dart  api_client.dart  push.dart ...
```

| Package/module | Responsibility |
|---|---|
| `allocation` (10 files) | Allocation preview and commit, the allocation algorithm (`Allocator`, `Compatibility`), manual assignment, AI explanation of a room, "my room" view |
| `audit` (6) | Hash-chained audit log, integrity check and its daily job |
| `auth` (14) | Staff and student sign-in, OTP, JWT, staff accounts, `SecurityConfig` |
| `common` (17) | Business clock, error format, background mail, push client, shared helpers |
| `credit` (2) | Violations and the credit score |
| `dashboard` (2) | Dashboard figures and debt list |
| `inventory` (26) | Buildings, room types, rooms, beds, terms and term prices (JPA entities) |
| `jobs` (9) | Job runner, scheduler, demo clock and demo controller, hold expiry and term status jobs |
| `operations` (17) | Check-in, check-out, transfer, inspections, refunds, files, no-show and rollover jobs, late check-in requests |
| `payment` (18) | Invoices, bank transfers, SePay adapter and webhook, demo payment, payment reports, bank statement reconciliation |
| `refund` (3) | Students' refund bank accounts |
| `registration` (9) | Applications, quota, roommate groups |
| `selfservice` (24) | Student self check-in and check-out, checkout review, damage charges, disputes, door codes, notifications, staff tasks, overstay and settlement jobs |
| `settings` (5) | Business settings with allowed ranges |
| `student` (18) | Students, import from CSV or Excel, survey questions and answers |
| `utility` (10) | Meter readings, utility runs and shares |
| `ai` (2) | Shared Claude client and the saved answers found by the content sent, used by both AI features |
| `announcement` (3) | Announcements and who read them |
| `asset` (3) | Asset register of rooms and beds, standard items of room types |
| `familyday` (7) | Family days, slots, registrations, the guest desk, overdue reminders and the job that erases guest names |
| `forecast` (10) | Next-term forecast (`Forecaster`, pure), past-term figures and the AI comment |
| `maintenance` (8) | Maintenance tickets, the ticket queue, automatic assignment and closing jobs |
| `privacy` (5) | Privacy notice, personal data export, erasure requests and the refund account purge job |
| `roomchange` (6) | Move and swap requests and the job that closes unanswered or stale ones |
| `roomcheck` (7) | Check schedules, check runs and the job that opens them |
| `staffing` (4) | Staff buildings, weekly shifts and who is on duty |
| `termination` (3) | Leave decisions during the term and their reminder job |
| `frontend/src` | `pages` (77 files, one per screen or tab), `components` and `components/ui` (shared parts of DESIGN.md), `layouts` (staff and student menus), `api`, `auth`, `lib` |
| `mobile/lib` | `screens` (20 screens), `widgets.dart` (shared states), `theme.dart`, `api_client.dart`, `student_store.dart`, `push.dart` |
| `.../db/migration` | 42 Flyway migrations, `V1__init.sql` to `V42__money_role_to_manager.sql` |

Table: Packages and modules

<!-- src: for d in backend/src/main/java/vn/edu/fpt/campusstay/*/; do echo "$(basename $d) $(ls $d | wc -l)"; done; find backend/src/main/java -name "*.java" | wc -l → 183; ls frontend/src/pages | wc -l → 48; ls mobile/lib/screens | wc -l → 14; ls backend/src/main/resources/db/migration | wc -l → 27. Sinh ngày 15/12/2026. Ngày 23/12/2026: 249 file Java, 77 file trang, 20 màn app, 41 migration; operations 17, payment 18 -->

## 2. Data Design

### 2.1 Conceptual Data Model

The conceptual model names what the dormitory manages, in business words. It is drawn in three parts that share the entities Student, Term, Room, Booking and Invoice; the third part holds the entities added after v3.0.0.

![Conceptual model: registration and payment | A student applies for a room type in a term, pays the invoice, and through allocation gets a booking on one bed.](../diagrams/r4-erd-concept-a.png)

![Conceptual model: stay, utilities, discipline, audit | A booking is inspected, may cause damage shared by roommates, and is closed by a settlement that issues invoices and refund items; meter readings, violations and audit entries stand beside the stay.](../diagrams/r4-erd-concept-b.png)

![Conceptual model: entities added after v3.0.0 | Repairs, checks and assets hang on the room, requests and reports on the student, and reconciliations compare bank transfers.](../diagrams/r4-erd-concept-c.png)

| Entity | Definition | Key business attributes | Stored in (section 2.2) |
|---|---|---|---|
| Building, Room, Bed | Physical places; a room has a room type and a gender, a bed belongs to one room | Building code, room number, floor, bed label, status (active, maintenance, staff only) | buildings, rooms, bed_spaces |
| Room type | Kind of room offered for registration | Capacity, air conditioning, utility allowance per room and term | room_types |
| Term | Spring, Summer or Fall of a year, with its dates and prices | Start and end, renewal and registration windows, status, price per room type | academic_terms, term_room_prices |
| Student | A person who may stay; imported from the academic office | Student code, gender, cohort, major, academic status, lifestyle answers | students, survey_questions (answers in students) |
| Staff member | A user account with one or more roles | Email, roles, locked or not | users |
| Application | A student's request for a place in a term | New or renewal, room type, status, hold deadline, paid time | room_applications |
| Roommate group | Applicants who want to share a room | 6-character code, leader | roommate_groups, group_code_failures |
| Allocation run | One preview or commit of the allocation for a room type and gender | Status, snapshot of the data, result | allocation_batches, ai_explanations |
| Booking | A student's stay on one bed in one term | Status, check-in and check-out times | bookings |
| Invoice | Money a student owes | Code `CSxxxxxxxx`, kind, amount, amount paid, due date, status | invoices, invoice_lines |
| Bank transfer | A transfer reported by the bank | Gateway transaction id, amount, content, result | payment_transactions |
| Refund item | Money the dormitory owes a student | Kind, amount, reason, refunded date and reference | refunds, refund_accounts |
| Inspection record | The state of the room items at check-in or check-out | Items, photos with hash and capture time | inspection_records, inspection_items, capture_tokens, uploaded_files |
| Damage charge, Dispute | A charge for a damaged or missing item and a student's objection to it | Amount, split among roommates, decision | damage_charges, damage_charge_shares, settlement_disputes |
| Checkout settlement | The final account of a booking | Room fee refund, damage and overstay amounts | checkout_settlements, checkout_reviews |
| Meter reading, Utility run | Monthly readings of a room and the billing of a term's utilities | Electricity and water readings; usage over allowance and shares | utility_periods, meter_readings, utility_runs, utility_room_results, utility_shares |
| Violation | A breach of the dormitory rules | Date, points, cancelled or not | credit_violations |
| Staff task, Audit entry | Work for staff after an event; a record of a sensitive action | Kind, room; actor, time, before and after, hash | staff_tasks, audit_log, audit_checks |
| Maintenance ticket | A problem in a room reported by a student or found by a room check | Code `SC-000000`, category, urgency, status, holder, confirmation deadline | maintenance_requests, maintenance_request_events, maintenance_request_photos |
| Room asset | An item a room or a bed holds now | Code `TS-000000`, item, condition, history | room_assets, room_asset_events, room_type_items |
| Check run | One round of checking a fixed list of rooms | Schedule, start and due day, status, rooms and their findings | check_schedules, check_runs, check_run_rooms, check_run_photos |
| Room change request | A move or a swap asked by a student | Kind, status, reason, wanted room type, answer deadline | room_change_requests |
| Leave decision | The manager's decision that a student leaves during the term | Reason, note, leave-by day, cancelled or not | terminations |
| Late check-in request | Permission to check in after the deadline | Asked day, approved day, status | late_checkin_requests |
| Announcement | A message to students | Category, audience, pinned, expiry, readers | announcements, announcement_buildings, announcement_reads |
| Payment report | A student's statement that an invoice was paid by transfer | Amount, day, bank reference, status | payment_reports |
| Reconciliation | One comparison of a bank statement with the recorded transfers | Range of days, counts, differences and their decisions | bank_reconciliations, bank_reconciliation_items |
| Erasure request, notice read | A student's privacy requests | Status, reason, notice version read | erasure_requests, privacy_notice_reads |
| Family day | A day for relatives to visit | Buildings, slots and places, registrations, guests in and out | family_days, family_day_slots, family_day_buildings, family_day_registrations, family_day_guests |
| Shift | When and where a staff member works | Buildings, weekly template, single weeks | staff_buildings, staff_schedules, staff_shifts |
| Past-term figures | Totals of a term, typed in or kept when a term closes | Residents, renewals and beds per room type and gender, late utility payments | past_terms, past_term_rooms, term_beds |

Table: Conceptual entities

### 2.2 Logical Data Model

The logical model is the schema built by the 42 Flyway migrations (V42 only changes data): 77 business tables, 32 of them added after v3.0.0 by migrations V28 to V41. It is drawn in twelve parts, parts 9 to 12 for the added tables; a foreign key to a table drawn in another part is written as «FK» with that table's name. To fit the page, the columns `created_at`, `updated_at` and `updated_by`, which most tables have, are left out.

<!-- src: ls backend/src/main/resources/db/migration | wc -l → 41; grep -c "^CREATE TABLE" docs/ho-so/r4-sinh/schema.sql → 78 (77 bảng nghiệp vụ + flyway_schema_history); phần 9–12 sinh ngày 23/12/2026 bằng script đọc pg_attribute và pg_constraint của database r4gen; trước đó: 27 migration, 46 bảng. Sơ đồ sinh bằng script đọc information_schema.columns, pg_constraint và pg_indexes của database dựng từ 26 migration; bảng ai_explanations (V27) thêm tay theo schema.sql. -->

![Logical model 1: buildings, rooms, terms | Buildings hold rooms of one room type and gender, rooms hold beds, and each term sets a price per room type.](../diagrams/r4-erd-logical-a.png)

![Logical model 2: accounts and students | A student has at most one user account; OTP codes belong to the account, violations and notices to the student.](../diagrams/r4-erd-logical-b.png)

![Logical model 3: applications and bookings | An application belongs to one student and term, may join a roommate group, and leads to at most one booking.](../diagrams/r4-erd-logical-c.png)

![Logical model 4: invoices and refunds | An invoice is paid by bank transfers; refund items and refund accounts belong to the student.](../diagrams/r4-erd-logical-d.png)

![Logical model 5: inspection records and room tasks | Each booking has at most one check-in and one check-out record; photos come through one-time capture tokens; staff tasks point to a room or a booking.](../diagrams/r4-erd-logical-e.png)

![Logical model 6: check-out settlement | A check-out review leads to damage charges shared among bookings, disputes, and one settlement per booking.](../diagrams/r4-erd-logical-f.png)

![Logical model 7: utilities | A utility run bills one term: results per room, shares per booking, readings per room and month.](../diagrams/r4-erd-logical-g.png)

![Logical model 8: allocation, audit, settings | Allocation runs, AI explanations, the audit log and its checks, job progress and settings stand apart from the business tables.](../diagrams/r4-erd-logical-h.png)

![Logical model 9: maintenance, room assets, room checks | A ticket belongs to a room and may name an item of the register or a check run; a run checks a fixed list of rooms.](../diagrams/r4-erd-logical-i.png)

![Logical model 10: stay changes, announcements, privacy | Room changes, leave decisions and late check-ins hang on the booking or the student; announcements and privacy records stand beside them.](../diagrams/r4-erd-logical-j.png)

![Logical model 11: payment reports, reconciliation, forecast | A reconciliation keeps only its differences, each linked to a transfer when one exists; past-term figures are kept per room type and gender.](../diagrams/r4-erd-logical-k.png)

![Logical model 12: family days and staff shifts | A family day has slots and buildings, registrations hold the guests, and a staff member has buildings and weekly schedules of shifts.](../diagrams/r4-erd-logical-l.png)

Status columns hold exactly the states of the state machines in Report 3 section 4.4; a CHECK constraint lists them. The design is normalised with a few deliberate copies: `damage_charges` keeps the item code and name of the catalogue (`inspection_items`) so a later change of the catalogue does not change a charge already issued, and `invoices.paid_amount` keeps the sum of the transfers matched to the invoice, including any part that must be refunded, so that debt lists need no join. No code is generated from the schema: the tables are written by hand in the Flyway migrations, the JPA entities of master data are written by hand, and Hibernate only validates them against the schema (`ddl-auto: validate`). The table gives the keys and the constraints that protect business rules.

| Table | Description | Primary key | Foreign keys | Constraints / indexes |
|---|---|---|---|---|
| academic_terms | Terms and their windows | id | — | UNIQUE (code); UNIQUE (season, year); CHECK on season, status DRAFT/OPEN/ACTIVE/CLOSED (BR-KY-05), year |
| term_room_prices | Price of a room type in a term | term_id, room_type_id | term_id → academic_terms; room_type_id → room_types | CHECK price ≥ 0 |
| buildings | Buildings | id | — | UNIQUE (code) |
| room_types | Kinds of room | id | — | UNIQUE (code); CHECK capacity 1–20 and allowances ≥ 0 |
| rooms | Rooms, with the encrypted door code | id | building_id → buildings; room_type_id → room_types | UNIQUE (building_id, room_number); `ux_rooms_building_number_ci` on lower(room_number); 3 CHECK |
| bed_spaces | Beds | id | room_id → rooms | UNIQUE (room_id, label); CHECK status |
| students | Students | id | — | UNIQUE (student_code); CHECK gender, academic status |
| users | Staff and student accounts | id | student_id → students | UNIQUE (student_id); `uq_users_email` on lower(email) |
| otp_codes | Hashed OTP codes (BR-TK-02) | id | user_id → users | — |
| survey_questions | Lifestyle questions and weights | id | — | UNIQUE (code); CHECK weight |
| credit_violations | Violations (BR-UT-02, BR-UT-03) | id | student_id → students; recorded_by, cancelled_by → users | 3 CHECK (points, content length, cancel reason) |
| notifications | In-app notices | id | student_id → students | — |
| device_tokens | FCM tokens of the app | token | student_id → students | — |
| room_applications | Applications | id | student_id → students; term_id → academic_terms; room_type_id → room_types; group_id → roommate_groups; renewal_bed_space_id → bed_spaces; renewal_from_booking_id → bookings | `ux_applications_student_term`: one active application per student and term (BR-DK-02); `ux_applications_renewal_bed`; CHECK status of the application state machine |
| roommate_groups | Roommate groups (BR-DK-07) | id | term_id → academic_terms; room_type_id → room_types; leader_student_id → students | UNIQUE (code); CHECK gender |
| group_code_failures | Wrong group codes, for the 10-per-hour limit | id | — | — |
| bookings | Stays on a bed | id | application_id → room_applications; student_id → students; bed_space_id → bed_spaces; term_id → academic_terms; previous_booking_id → bookings | `ux_bookings_bed_term`: one bed-holding booking per bed and term (BR-XP-07); CHECK status of the booking state machine |
| invoices | Invoices | id | student_id → students; term_id → academic_terms; application_id → room_applications; booking_id → bookings; utility_run_id → utility_runs; utility_period_id → utility_periods | UNIQUE (code); `ux_invoices_application`, `ux_invoices_utility_run`, `ux_invoices_utility`: one invoice per application and per student and run; CHECK kind, status, amounts |
| invoice_lines | Lines of an invoice | id | invoice_id → invoices | 2 CHECK |
| payment_transactions | Bank transfers | id | invoice_id → invoices | UNIQUE (gateway, gateway_tx_id): each transfer once (BR-TT-05); CHECK result, amounts |
| deposits | Deposits collected before BR-TT-03; no new rows | id | student_id → students; invoice_id → invoices | `ux_deposits_held`; CHECK status |
| refunds | Refund queue items (BR-TT-08) | id | student_id → students; booking_id → bookings | CHECK kind, amount |
| refund_accounts | Students' refund bank accounts (BR-HOAN-09) | student_id | student_id → students | — |
| inspection_records | Check-in and check-out records | id | booking_id → bookings | UNIQUE (booking_id, kind); 2 CHECK |
| inspection_items | Item catalogue with replacement prices | id | — | UNIQUE (code); 2 CHECK |
| capture_tokens | One-time tokens for photos | id | booking_id → bookings; student_id → students | UNIQUE (token); CHECK kind |
| uploaded_files | Photo files and their hash | id | capture_token_id → capture_tokens | — |
| staff_tasks | Room-check, door-code, dispute and overstay tasks | id | room_id → rooms; booking_id → bookings | `ux_staff_tasks_door_code_open`, `ux_staff_tasks_dispute_open`, `ux_staff_tasks_overstay_open`: one open task of each kind; 2 CHECK |
| checkout_reviews | Statement sent to the student, deadline, answer | booking_id | booking_id → bookings | CHECK overstay override ≥ 0 |
| checkout_settlements | Final account of a booking | id | booking_id → bookings; damage_invoice_id → invoices; deposit_id → deposits | UNIQUE (booking_id) |
| damage_charges | Charges per room item | id | booking_id → bookings; room_id → rooms | CHECK status of the damage charge state machine, amount |
| damage_charge_shares | Share of a charge per booking (BR-BT-03) | id | charge_id → damage_charges; booking_id → bookings; student_id → students; invoice_id → invoices | UNIQUE (charge_id, booking_id); CHECK amount |
| settlement_disputes | Disputes (BR-BT-04) | id | booking_id, review_booking_id → bookings; student_id → students | UNIQUE (review_booking_id, booking_id) |
| utility_periods | Reading months | id | — | UNIQUE (month); 2 CHECK |
| meter_readings | Readings per room and month (BR-DN-01) | id | period_id → utility_periods; room_id → rooms | UNIQUE (period_id, room_id); 3 CHECK |
| utility_runs | Billing of a term's utilities (BR-DN-06) | id | term_id → academic_terms | UNIQUE (term_id); CHECK status of the utility run state machine |
| utility_room_results | Usage and cost per room | id | run_id → utility_runs; room_id → rooms; period_id → utility_periods | `ux_utility_room_results_run`, `ux_utility_room_results_period`; CHECK amounts |
| utility_shares | Share per booking by nights stayed (BR-DN-05) | id | run_id → utility_runs; room_id → rooms; booking_id → bookings; student_id → students; invoice_id → invoices; period_id → utility_periods | 2 CHECK |
| allocation_batches | Allocation previews and commits (BR-XP-03) | id | term_id → academic_terms; room_type_id → room_types; created_by, committed_by → users | CHECK status of the allocation run state machine, gender |
| ai_explanations | Saved AI explanations, found by the content sent (BR-XP-08); no student id | hash | — | — |
| audit_log | Audit entries (BR-NK-01, BR-NK-02) | id | — | UNIQUE (hash); triggers refuse UPDATE, DELETE and TRUNCATE |
| audit_checks | Results of integrity checks (BR-NK-03) | id | — | CHECK error kind (CONTENT, LINK, TAIL, PHOTO) |
| job_runs | Last business day each daily job finished | job_name | — | — |
| demo_clock | Offset of the business clock (one row) | id | — | CHECK id = 1 |
| system_settings | Business settings (BR-TK-07) | key | — | — |
| maintenance_requests | Maintenance tickets (BR-TS-05, BR-NV-05) | id | asset_id → room_assets; assignee_id → users; booking_id → bookings; check_run_id → check_runs; reporter_student_id → students; room_id → rooms | CHECK status of the maintenance request state machine (Report 3 section 4.4); 4 CHECK in all |
| maintenance_request_events | History of a ticket | id | actor_id → users; request_id → maintenance_requests | 1 CHECK |
| maintenance_request_photos | Photos of a ticket | request_id, file_id | file_id → uploaded_files; request_id → maintenance_requests | UNIQUE (file_id); a photo serves one ticket only |
| room_assets | Asset register: items of each room and bed (BR-TS-02) | id | bed_space_id → bed_spaces; item_id → inspection_items; room_id → rooms | `ux_room_assets_room`; `ux_room_assets_bed`; 1 CHECK |
| room_asset_events | History of an item's condition (BR-TS-04) | id | actor_id → users; asset_id → room_assets | 2 CHECK |
| room_type_items | Standard items of a room type (BR-TS-01) | room_type_id, item_id | item_id → inspection_items; room_type_id → room_types | — |
| check_schedules | Room check schedules (BR-KT-01) | id | building_id → buildings; created_by → users | 4 CHECK |
| check_runs | Room check runs (BR-KT-01, BR-KT-05) | id | follow_up_of → check_runs; schedule_id → check_schedules; submitted_by → users | UNIQUE (follow_up_of): one make-up run per run; `ux_check_runs_open`: one open run per schedule; CHECK status of the check run state machine |
| check_run_rooms | Rooms of a run and what was found (BR-KT-03) | id | checked_by → users; room_id → rooms; run_id → check_runs | UNIQUE (run_id, room_id); 1 CHECK |
| check_run_photos | Photos of a checked room | run_room_id, file_id | file_id → uploaded_files; run_room_id → check_run_rooms | UNIQUE (file_id) |
| room_change_requests | Move and swap requests (BR-XP-09, BR-XP-10) | id | bed_space_id, partner_bed_space_id → bed_spaces; booking_id, new_booking_id, partner_booking_id, partner_new_booking_id → bookings; decided_by → users; partner_student_id, student_id → students; term_id → academic_terms; wanted_room_type_id → room_types | `ux_room_change_open`; CHECK status of the room change state machine; 4 CHECK in all |
| terminations | Leave decisions during the term (BR-CD-01) | id | booking_id → bookings; cancelled_by, created_by → users | `ux_terminations_booking`; status not stored, computed from the booking; 1 CHECK |
| late_checkin_requests | Late check-in requests (BR-NP-13) | id | created_by, decided_by → users; student_id → students; term_id → academic_terms | UNIQUE (student_id, term_id); one request per student and term; 2 CHECK |
| announcements | Announcements (BR-TB-01) | id | created_by, removed_by → users | 2 CHECK |
| announcement_buildings | Buildings an announcement is shown in | announcement_id, building_id | announcement_id → announcements; building_id → buildings | — |
| announcement_reads | Who read an announcement | announcement_id, student_id | announcement_id → announcements; student_id → students | — |
| erasure_requests | Erasure requests (BR-RT-03 to BR-RT-05) | id | decided_by → users; student_id → students | `ux_erasure_requests_pending`; 3 CHECK |
| privacy_notice_reads | Versions of the privacy notice each student read (BR-RT-01) | student_id, version | student_id → students | — |
| payment_reports | Students' payment reports (BR-TT-11 to BR-TT-13) | id | decided_by → users; invoice_id → invoices; student_id → students | `ux_payment_reports_waiting`; 3 CHECK |
| bank_reconciliations | Comparisons of a bank statement (BR-TT-15, BR-TT-19); the file is not kept | id | created_by → users | 1 CHECK |
| bank_reconciliation_items | Differences found by a comparison (BR-TT-16 to BR-TT-18) | id | decided_by → users; reconciliation_id → bank_reconciliations; transaction_id → payment_transactions | CHECK status of the reconciliation difference state machine; 6 CHECK in all |
| past_terms | Totals of a term before the system, entered by hand (BR-DB-03) | id | — | UNIQUE (season, year); 3 CHECK |
| past_term_rooms | Totals of a past term per room type and gender | past_term_id, room_type_id, gender | past_term_id → past_terms; room_type_id → room_types | 4 CHECK |
| term_beds | Beds of a term per room type and gender, kept when the term closes (BR-DB-02) | term_id, room_type_id, gender | room_type_id → room_types; term_id → academic_terms | 2 CHECK |
| family_days | Family days (BR-GD-01) | id | cancelled_by, created_by → users | 2 CHECK |
| family_day_slots | Time slots of a family day | id | family_day_id → family_days | 2 CHECK |
| family_day_buildings | Buildings of a family day | family_day_id, building_id | building_id → buildings; family_day_id → family_days | — |
| family_day_registrations | Students' registrations (BR-GD-02) | id | family_day_id → family_days; slot_id → family_day_slots; student_id → students | `ux_family_day_registration_live` |
| family_day_guests | Registered relatives and their times in and out (BR-GD-03, BR-GD-05) | id | checked_in_by, checked_out_by → users; registration_id → family_day_registrations | 1 CHECK |
| staff_buildings | Buildings each staff member looks after (BR-NV-01) | user_id, building_id | building_id → buildings; user_id → users | — |
| staff_schedules | Weekly shift templates and single weeks (BR-NV-02, BR-NV-03) | id | user_id → users | UNIQUE (user_id, week_start, is_template); 1 CHECK |
| staff_shifts | Shifts of a schedule | id | schedule_id → staff_schedules | 2 CHECK |

Table: Logical data model

Migrations V28 to V41 also added columns to four tables drawn in parts 1 to 3: the second round of a term (`academic_terms.round2_open_at`, `round2_close_at`, `round2_move_in_on`, all set or none), the move-in day of an application of the second round (`room_applications.move_in_on`), the end of a late check-in permission (`bookings.hold_until`) and the time a student was anonymised (`students.erased_at`). `maintenance_requests` may have no reporter when a room check opened it, and `ai_explanations` also keeps the AI comments on the forecast.

<!-- src: 32 dòng thêm ngày 23/12/2026 sinh từ pg_constraint (contype p, f, u, c) và pg_indexes của database r4gen dựng từ 41 migration: 374 ràng buộc trên 77 bảng. Bản cũ: bảng sinh từ pg_constraint (contype p, f, u, c) và pg_indexes (tên ux_*, uq_*) của database dựng từ 26 migration: 201 ràng buộc, thêm khóa chính của ai_explanations (V27): 202; trạng thái so với R3 mục 4.4 bằng grep "CHECK (((status)" docs/ho-so/r4-sinh/schema.sql -->

### 2.3 Physical Schema

The physical schema was generated on 15/12/2026 and again on 23/12/2026: the backend was started on an empty PostgreSQL 16 database, Flyway applied the 41 migrations, and `pg_dump --schema-only --no-owner --no-privileges` wrote a schema file kept with the sources of this report. It matches the logical model table for table and column for column, because the ERD of section 2.2 was produced from the same schema; the table of migration 27 was added to the diagram from this file, and parts 9 to 12 were generated from the database of 23/12/2026. The differences are what a diagram does not show:

- `flyway_schema_history` is Flyway's own table, not part of the design.
- Sequences and defaults: every `id` is a `bigint` filled by a sequence; most `created_at` columns default to `now()`.
- 22 unique indexes are partial or on an expression, so the ERD can only mark their columns. Partial ones apply to some rows only, for example `ux_bookings_bed_term` counts only bookings in a bed-holding status and `ux_applications_student_term` only active applications; expression ones ignore letter case (`uq_users_email` on `lower(email)`, `ux_rooms_building_number_ci` on `lower(room_number)`).
- 55 plain indexes support searches and are not drawn.
- Two functions and two triggers protect the audit log: `audit_log_hash` computes an entry's hash from the previous one, and the triggers `audit_log_no_change` and `audit_log_no_truncate` call `audit_log_append_only`, which refuses any change.
- Some columns are kept from earlier releases and are no longer written, because the released app may still read them (ADR-05): the table `deposits` (V20 retired deposits), the monthly per-bed allowances of `room_types` and `invoices.utility_period_id` (V21 moved utility billing to the term).
- JSONB columns hold documents that are read whole: the lifestyle answers, the checkout statement, the allocation result, the AI explanation and the audit before and after values.

<!-- src: grep -c "CREATE UNIQUE INDEX ux_\|CREATE UNIQUE INDEX uq_" docs/ho-so/r4-sinh/schema.sql → 22; grep -c "^CREATE INDEX" → 55 (ngày 23/12/2026; bản 15/12/2026: 14 và 32); grep -n "CREATE TRIGGER\|CREATE FUNCTION" → 2 hàm, 2 trigger; migration V20__retire_deposits.sql, V21__utility_by_term.sql -->

## 3. Detailed Design

### 3.1 Core Class Design

The class diagrams show the classes that carry the core business rules, in five parts that follow the workflows of Report 3. Each class lists the business rules it implements under "BR". Controllers only check the input and the role, then call one service. Data records (Java records such as `BatchView`) and repositories are left out. The classes of the modules added after v3.0.0 are listed in the table below the diagrams, without a diagram of their own. Business data is read and written with SQL, not through entity classes (ADR-04), so the data a service owns is drawn as a table with its main columns, marked «table», and the relations between tables use the multiplicities of the database. The business rules of a class are listed in its own box under "BR" rather than in separate notes, because notes made the figures too wide to read on A4. The core has five workflows with different classes, so there are five small diagrams, none repeating another, instead of one that could not be read.

![Classes 1: registration | Registration: the service checks the student and takes the quota lock before inserting an application and its invoice.](../diagrams/r4-class-1-registration.png)

![Classes 2: payment | Payment: the webhook controller verifies the gateway, and the payment service applies each transfer to an invoice.](../diagrams/r4-class-2-payment.png)

![Classes 3: allocation | Allocation: the service loads a snapshot, the pure Allocator places applicants, and commit checks the snapshot again.](../diagrams/r4-class-3-allocation.png)

![Classes 4: check-out | Check-out: the review service builds and settles the statement; stay rules and money rules live in StayService and MoneyPolicy.](../diagrams/r4-class-4-checkout.png)

![Classes 5: audit log and jobs | Jobs run on business time through one runner; the audit service writes every sensitive action and the check service verifies the chain.](../diagrams/r4-class-5-audit-jobs.png)

| Class | Type | Responsibility | BR implemented |
|---|---|---|---|
| `RegistrationService` | Service | Create, renew and cancel applications; lock and settle an application for a payment | BR-DK-01, BR-DK-02, BR-DK-03, BR-DK-05, BR-DK-06, BR-TT-07 |
| `QuotaService` | Service | Count places per term, room type and gender; take the advisory lock | BR-DK-04, BR-XP-07 |
| `GroupService` | Service | Create and join roommate groups, limit wrong codes | BR-DK-07 |
| `CreditService` | Service | Credit score and violations | BR-UT-01, BR-UT-02, BR-UT-03, BR-UT-05 |
| `InvoiceService` | Service | Create, cancel and write off invoices | BR-TT-01, BR-TT-03, BR-BT-06 |
| `PaymentService` | Service | Record each transfer once and apply it to an invoice | BR-TT-05, BR-TT-06, BR-TT-07 |
| `SepayAdapter` | Component (`PaymentGatewayAdapter`) | Verify the SePay key, parse its JSON | BR-TT-05 |
| `AllocationService` | Service | Preview, commit, discard, manual assignment | BR-XP-03, BR-XP-04 |
| `Allocator` | Utility (pure function) | The allocation algorithm of section 3.3 | BR-XP-01 |
| `Compatibility` | Utility | Compatibility score of two students | BR-XP-02 |
| `ExplanationService`, `ExplanationPrompt`, `ExplanationClient` | Service, utility, component | Explain one previewed room: build the anonymous text, reuse a saved answer or ask Claude, check the answer | BR-XP-08 |
| `StayService` | Service | Check-in, check-out, transfer, settlement plan and apply | BR-NP-01, BR-NP-11, BR-NP-12, BR-XP-05, BR-XP-06, BR-HOAN-07 |
| `MoneyPolicy` | Utility | Prorated refund, room price difference, overstay fee | BR-HOAN-01, BR-NP-09, BR-XP-06 |
| `CheckoutReviewService` | Service | Send the statement, settle it on accept, decision or timeout | BR-NP-07 |
| `DamageChargeService`, `DamageSplit` | Service, utility | Draft, split and invoice damage charges | BR-BT-01, BR-BT-02, BR-BT-03 |
| `DisputeService` | Service | Disputes and the manager's decision | BR-BT-04, BR-BT-05 |
| `RefundService` | Service | Refund queue, mark refunded or bounced | BR-TT-08, BR-HOAN-10, BR-HOAN-11, BR-HOAN-12 |
| `DoorCodeService`, `DoorCodeCipher` | Service, component | Encrypted door code, shown only to current occupants | BR-NP-05, BR-NK-04 |
| `UtilityRunService`, `ReadingService` | Service | Meter readings, utility billing per term | BR-DN-01 to BR-DN-08 |
| `AuditService` | Service | Hash-chained audit entry in the caller's transaction | BR-NK-01, BR-NK-02, BR-NK-04 |
| `AuditCheckService` | Service | Integrity check of the chain and the photos | BR-NK-03 |
| `JobRunner`, `BusinessClock` | Service, clock | Run due jobs once per business day; business time | BR-KY-05, BR-KY-06 |
| `MaintenanceService`, `TicketQueue`, `MaintenanceAssignJob` | Service, service, job | Tickets of students and staff; automatic assignment, release and hand-over of tickets (section 3.3) | BR-TS-05, BR-NV-05 to BR-NV-09, BR-KT-04 |
| `RoomChangeService`, `RoomChangeExpireJob` | Service, job | Move and swap requests; approval through `StayService` | BR-XP-09, BR-XP-10, BR-CD-03 |
| `AnnouncementService` | Service | Announcements, audiences and readers | BR-TB-01 to BR-TB-03 |
| `TerminationService`, `TerminationReminderJob` | Service, job | Leave decisions and their daily reminder | BR-CD-01 to BR-CD-05 |
| `RoomAssetService` | Service | Asset register and standard items | BR-TS-01 to BR-TS-04 |
| `CheckScheduleService`, `CheckRunService`, `RoomCheckJob` | Service, service, job | Check schedules, runs, findings and make-up runs | BR-KT-01 to BR-KT-05 |
| `LateCheckInService`, `TermService` | Service | Late check-in requests; the second round of a term | BR-NP-13, BR-DK-09, BR-DK-10 |
| `PaymentReportService` | Service | Payment reports, the extra hold and recording by hand | BR-TT-11 to BR-TT-14 |
| `ReconciliationService`, `BankStatement`, `StatementMatcher` | Service, utility, utility | Read the statement, compare it with the transfers, record or close a difference (section 3.3) | BR-TT-15 to BR-TT-19 |
| `PrivacyService`, `PersonalDataExport`, `RefundAccountPurgeJob` | Service, component, job | Privacy notice, export of own data, erasure, refund account purge | BR-RT-01 to BR-RT-07 |
| `FamilyDayService`, `StudentFamilyDayService`, `GuestDeskService` | Service | Family days, registrations, the guest desk; jobs `GuestOverdueJob` and `GuestPurgeJob` | BR-GD-01 to BR-GD-05 |
| `StaffingService`, `StaffRoster`, `Shifts` | Service, component, utility | Buildings and shifts of staff; who is on duty | BR-NV-01 to BR-NV-04 |
| `ForecastService`, `Forecaster`, `PastTermService` | Service, utility (pure function), service | The forecast of section 3.3 and the past-term figures | BR-DB-01 to BR-DB-08, BR-DB-10 |
| `ForecastComment`, `ClaudeClient`, `SavedAnswers` | Component | The AI comment on a forecast (section 3.6) | BR-DB-09 |

Table: Core classes

<!-- src: grep -rlE "implements (DailyJob|InstantJob)" backend/src/main/java | wc -l → 17 job (9 DailyJob, 8 InstantJob) ngày 23/12/2026, trước đó 9; tên hàm trong sơ đồ lấy từ khai báo trong các file .java tương ứng -->

### 3.2 Key Interactions

The five interactions below are where an error costs money or a bed, or where a slow outside service must not hurt the user: two requests racing for the last place, a bank transfer arriving twice or late, an allocation committed after the data changed, a check-out settled while the student disputes it, and the one outside call a user waits for, the AI explanation. Each diagram shows the error branches with `alt`.

![Sequence 1: applying for the last place | Sequence 1: a second request for the last place waits on the advisory lock, recounts and gets QUOTA_EXHAUSTED.](../diagrams/r4-seq-1-apply.png)

Applying is the busiest moment of the term: hundreds of students try the same room types within minutes. The lock is held only for the bucket of one term, room type and gender and only until the transaction ends, so it serialises exactly the requests that compete for the same places (ADR-02).

![Sequence 2: bank transfer webhook | Sequence 2: a transfer is recorded once; the invoice and the application decide whether it is applied or refunded.](../diagrams/r4-seq-2-webhook.png)

The bank may report a transfer twice, with no invoice code, after the hold, or for an invoice already paid. The unique key on (gateway, gateway transaction id) makes the webhook idempotent, and every branch ends in a known result that the manager sees in the transaction list.

![Sequence 3: allocation commit | Sequence 3: commit recomputes the snapshot under the locks; any change since the preview makes the run STALE.](../diagrams/r4-seq-3-allocation.png)

A preview can be hours old when the manager commits it. Instead of trusting it, commit takes the batch and quota locks, recomputes the snapshot hash and writes nothing if it differs; the unique index on bookings is the last guard if a bed is taken in between.

![Sequence 4: check-out settlement | Sequence 4: settlement refuses a changed statement or an open dispute, then writes refunds, invoices and the audit entry together.](../diagrams/r4-seq-4-checkout.png)

Settlement is reached three ways, by the student's accept, the manager's dispute decision and the timeout job, and must happen once with the numbers the student saw. The statement version and the dispute check are verified under the booking lock before any money is written.

![Sequence 5: AI explanation | Every failure of the AI, from a missing key to a late or unusable answer, ends in the same empty result, and nothing is saved.](../diagrams/r4-seq-5-ai.png)

In v3.0.0 this was the only call to an outside service that a person waits for, so it is where timeout and failure matter most; the AI comment on the forecast, added later, goes through the same client with the same limit and fallback (section 3.6). The service reads the data and writes the answer in separate statements and holds no transaction during the call, and a saved answer found by hash ends the call before the outside service is asked. A timeout, a refusal or an answer that breaks a limit gives the same empty result, which the screen shows as "Chưa có giải thích của AI" (section 3.6).

**Interactions added after v3.0.0.** Two more interactions belong to the modules added after the v3.0.0 submission: money recorded from a bank statement, where a transfer must never be counted twice, and the queue of maintenance tickets, where a ticket must never stay with someone who can no longer work it.

![Sequence 6: reconciliation | Sequence 6: a comparison replaces the open differences of its days, and a missing transfer is recorded only once, under the normal payment rules.](../diagrams/r4-seq-6-reconciliation.png)

The comparison and the recording take the same locks as the webhook: one advisory lock for all comparisons, and a lock on the bank reference and the invoice code before a transfer is written. A SePay transfer that arrives after the comparison under another reference can be the same money, so recording stops with `COMPARE_AGAIN` instead of guessing.

![Sequence 7: ticket queue | Sequence 7: the scheduler gives each waiting ticket to the person on duty with the fewest tickets, and a person who can no longer work gives the tickets back.](../diagrams/r4-seq-7-ticket-queue.png)

The `users` row is always locked before a ticket, by the job and by the account and staffing changes alike, so the two never deadlock and a ticket never stays with a locked account. Rows locked by someone else are skipped, and the job looks again the next minute.

### 3.3 Algorithm Design

**Problem.** For one term, room type and gender, place the paid applications on free beds so that roommate groups stay together, earlier payers are served first, and single applicants share rooms with the people they are most compatible with (BR-XP-01, BR-XP-02). Input: the applicants with their paid time, group and lifestyle answers; the rooms with free beds and current occupants; the weights. Output: a bed for each placed applicant, an exception code for each one not placed, a result per room and one report.

**Compatibility score.** For students u and v with answer vectors on a 1–5 scale and question weights w, the lifestyle similarity is 100 × (1 − √(Σ w(u − v)²) / √(Σ 16w)), or 50 when they have no answered question in common. The total score is S = (W_l / 100) × lifestyle + (W_c if same cohort) + (W_m if same major), with the weights `MATCH_WEIGHT_LIFESTYLE` 60, `MATCH_WEIGHT_COHORT` 25 and `MATCH_WEIGHT_MAJOR` 15 that add up to 100 (`Compatibility.total`).

**Pseudocode** of `Allocator.allocate` and `Allocator.fill`:

```text
 1  sort applicants by paid time, then student id
 2  sort rooms by building, floor, room number, id
 3  gather roommate groups; a group of one is a single
 4  sort groups by size (largest first), then earliest payer;
    sort singles by paid time
 5  for each group g:
 6      r := bestFit(rooms, |g|)   -- fewest free beds left, an empty room first
 7      if r found: seat all of g in r
 8      else if splitting is not allowed: mark g GROUP_TOO_LARGE
 9      else: seat g part by part in the best fit for the largest free room;
            NO_BED when no bed is left
10  for each room with occupants and a free bed:
11      fill(room)
12  for each empty room with a free bed, while a single is waiting:
13      seat the earliest-paid waiting single as the seed
14      fill(room)
15  mark every single still waiting NO_BED
16  return placements, exceptions, rooms and report

fill(room):
17  for each waiting single i: sum[i] := Σ S(i, m) over the room's members m
18  while the room has a free bed and a single is waiting:
19      seat the waiting single with the highest sum
20      for each single still waiting: sum[i] := sum[i] + S(i, chosen)
```

The flowchart below numbers each box with the line it implements.

![Allocation flow, lines 1 to 9 | Lines 1 to 9: applicants and rooms are ordered, then each group is placed whole, split or listed as an exception.](../diagrams/r4-flow-allocation-a.png)

![Allocation flow, lines 10 to 16 | Lines 10 to 16: rooms with occupants are filled first, then each empty room gets a seed and is filled.](../diagrams/r4-flow-allocation-b.png)

![Allocation flow, lines 17 to 20 | Lines 17 to 20: fill keeps a running total of scores, so each free bed takes the best remaining single.](../diagrams/r4-flow-allocation-c.png)

**Complexity.** With n applicants, m rooms, b free beds and q survey questions: sorting costs O(n log n + m log m); placing groups costs O(g × m) for g groups; `fill` computes each score once per seated person and waiting single, so all the fills together cost O(b × n × q).

**Bad input and failure.**

- No paid applicant or no free bed: the result is empty or every applicant gets `NO_BED`; nothing is written until commit.
- A student without survey answers gets lifestyle 50 with everybody, so they are placed by cohort and major only.
- A group larger than any free room: `GROUP_TOO_LARGE`, unless the manager allows splitting for this preview.
- A room type that is no longer active: all its applicants get `ROOM_TYPE_INACTIVE` (`AllocationService`).
- Data changed after the preview (payment, cancellation, manual assignment): commit refuses with `STALE_PREVIEW` and the manager runs a new preview (sequence 3).
- The algorithm is deterministic: the same input gives the same placements, because every sort ends on an id.

**Algorithms added after v3.0.0.** The three algorithms below belong to the modules added after the v3.0.0 submission.

**Next-term forecast (`Forecaster`, BR-DB-04 to BR-DB-08).** *Problem:* estimate the residents of the next DRAFT or OPEN term for each room type and gender, without a learning model. *Input:* every earlier term, oldest first (from the system or typed in, BR-DB-01 to BR-DB-03), the beds of the term, and the applications already paid with the phase of each round. *Output:* residents per cell, how many do not fit, the occupancy rate, renewals and new students, and the rule used.

```text
 1  rule Q(series): if at least 3 known values and one of the same season a year before -> that value
 2                  else the average of the last 3 known values; none known -> unknown
 3  rate  = Q(renewals of each term / residents of the term before)
 4  fresh = Q(residents - renewals of each term)
 5  if rate, fresh or the current term is unknown:
 6      total = Q(residents); split it over the cells as people lived in the last 3 terms
 7  else:
 8      renewals = residents now x rate, split as people live now
 9      new      = fresh, split as new students came in the last 3 terms
10  each cell: never below what is paid; once a round is closed, exactly what is paid
11  round to whole people by largest remainder so that the cells add up to the rounded total
12  residents of a cell = min(wanted, beds); short = wanted - residents
13  confidence MEDIUM only when both rules used the same season a year before, else LOW
14  range = rate +- average error of forecasting each past term from the terms before it (3 checks or more)
```

Unknown stays unknown at every step and is never read as 0. With n past terms and c cells the cost is O(n x c). The expected fee is each cell's residents times the price of its room type; a room type without a price is named instead of being counted as 0.

**Statement matching (`StatementMatcher`, BR-TT-16).** *Problem:* pair the money-in lines of a bank statement with the recorded transfers without ever guessing. *Input:* the lines of the range and the transfers of the range one day wider on each side. *Output:* matched transfers and three kinds of difference.

```text
1  by bank reference and the same amount              -> matched
2  by bank reference, another amount                  -> AMOUNT_DIFFERS
3  by the one invoice code in the content and the amount, within 1 day,
   only when each side has exactly one candidate      -> matched
4  lines left in the range                            -> MISSING
5  transfers left in the range                        -> NOT_IN_BANK
```

A pair whose two days both lie outside the range is not counted. Two lines exactly alike are never closed by one earlier note (BR-TT-18). With l lines and t transfers the cost is O(l + t) with hash maps.

**Automatic ticket assignment (`TicketQueue.assignWaiting`, BR-NV-05).** Every minute, each OPEN ticket nobody holds, urgent first and then oldest, goes to the staff member of its building who is on duty now and holds the fewest unfinished tickets, then the lowest id. A building with nobody assigned keeps the tickets in the queue for anyone to take. The ticket stays OPEN and the student is not told until somebody takes it. Who is on duty comes from the week's own shifts, or else the newest template, counting a shift of the week before that runs past midnight into this week (`StaffRoster.onDuty`).

### 3.4 Interface / API Contract

The full contract is generated from the code by springdoc-openapi: on a development machine at `http://localhost:8080/v3/api-docs` (Swagger UI at `/swagger-ui.html`), and as a file generated on 15/12/2026, generated again on 23/12/2026 and kept with the sources of this report. Production returns 404 for both paths. The backend has 270 handler methods; the OpenAPI file lists 267 operations on 218 paths, because the 3 demo endpoints exist only with the `demo` profile. The rows after "Set the second round" belong to the modules added after v3.0.0.

<!-- src: grep -rhoE "@(Get|Post|Put|Patch|Delete)Mapping" backend/src/main/java | wc -l → 270 (ngày 23/12/2026; bản 15/12/2026: 165); node -e "const o=require('./docs/ho-so/r4-sinh/openapi.json');let n=0;for(const p in o.paths)n+=Object.keys(o.paths[p]).length;console.log(Object.keys(o.paths).length,n)" → 218 267 (bản 15/12/2026: 129 162); 3 endpoint demo: DemoController.advance, DemoController.run, DemoPaymentController.simulate (@Profile("demo")) -->

Access is decided in two places: path rules in `SecurityConfig` (`/api/v1/me/**` for students, `/api/v1/admin/**` for the three staff roles, sign-in, OTP and the webhook open to all) and `@PreAuthorize` on each method that only some staff roles may call. All paths start with `/api/v1`. The table lists the endpoints of the core workflows; the role column names who may call it.

| Method | Path | Purpose | FR | Role |
|---|---|---|---|---|
| POST | /auth/otp/request, /auth/otp/verify | Student sign-in with OTP | FR-01 | Anyone |
| POST | /auth/login | Staff sign-in | FR-02 | Anyone |
| GET | /me/registration | Registration phase and options of the next term | FR-05, FR-06 | Student |
| POST | /me/applications | Create a new or renewal application | FR-06, FR-07, FR-09 | Student |
| POST | /me/applications/{id}/group | Join a roommate group | FR-08 | Student |
| POST | /me/applications/{id}/cancel | Cancel an unpaid application | FR-13 | Student |
| GET | /me/invoices/{id} | Invoice with VietQR data | FR-10 | Student |
| POST | /payments/webhook/{gateway} | Bank transfer from SePay | FR-11, FR-12 | SePay (key) |
| POST | /admin/applications/{id}/cancel | Cancel a paid application | FR-13 | Dorm manager |
| POST | /admin/terms/{id}/allocation-batches | Preview an allocation | FR-14 | Dorm manager |
| POST | /admin/allocation-batches/{id}/commit | Commit a preview | FR-15, FR-16 | Dorm manager |
| POST | /admin/allocation-batches/{id}/rooms/{roomId}/explanation | AI explanation of one previewed room | FR-49 | Dorm manager |
| POST | /admin/applications/{id}/assign | Assign a bed by hand | FR-17 | Dorm manager |
| POST | /admin/bookings/{id}/check-in | Check a student in | FR-18 | Dorm staff, Dorm manager |
| POST | /me/bookings/{id}/check-in, /me/bookings/{id}/inspections | Self check-in with own record | FR-19 | Student |
| GET | /me/door-code | Door code of the student's room | FR-20 | Student |
| POST | /admin/bookings/{id}/transfer | Transfer to another bed | FR-21 | Dorm manager |
| POST | /admin/bookings/{id}/checkout-review | Send the checkout statement | FR-22 | Dorm staff, Dorm manager |
| POST | /me/bookings/{id}/settlement/accept, /settlement/dispute | Accept or dispute the statement | FR-23 | Student |
| POST | /admin/bookings/{id}/dispute/decision | Decide a dispute | FR-25 | Dorm manager |
| PUT | /me/refund-account | Refund bank account | FR-27 | Student |
| GET | /admin/refund-queue.csv | Export the refund queue | FR-29 | Dorm manager |
| POST | /admin/refunds/{id}/refund | Mark a refund item paid | FR-29 | Dorm manager |
| POST | /admin/payments/transactions/{id}/match | Match a transfer to an invoice | FR-30 | Dorm manager |
| POST | /admin/utility-periods/{id}/readings/import | Import meter readings | FR-31 | Dorm staff, Dorm manager |
| POST | /admin/utility-runs/{id}/issue | Issue utility invoices | FR-32 | Dorm manager |
| POST | /admin/invoices/{id}/write-off | Write off a debt | FR-34 | Dorm manager, System administrator |
| POST | /admin/students/{id}/violations | Record a violation | FR-35 | Dorm manager |
| POST | /admin/terms/{id}/status | Move a term forward | FR-38 | Dorm manager |
| POST | /admin/students/import | Import students | FR-39 | Dorm manager, System administrator |
| POST | /admin/accounts | Create a staff account | FR-40 | System administrator |
| PUT | /admin/settings | Change business settings | FR-41 | Dorm manager |
| POST | /admin/audit-log/check | Check the audit log | FR-42 | Dorm manager, System administrator |
| POST | /demo/clock/advance | Move business time (demo build) | FR-47 | Dorm manager, System administrator |
| POST | /demo/payments/simulate | Simulate a transfer (demo build) | FR-47 | Staff for any invoice, Student for their own |
| GET, POST | /me/maintenance-requests; /me/maintenance-requests/{id}/confirm, /reopen, /cancel | Report, follow, confirm or reopen a ticket | FR-50 | Student |
| POST | /admin/maintenance-requests/{id}/take, /assign, /notes, /resolve, /cancel | Handle a ticket | FR-51 | Dorm staff, Dorm manager, System administrator (assign and cancel: manager or administrator) |
| GET, POST | /me/room-changes; /me/room-changes/{id}/accept, /decline, /cancel | Move request, swap invitation and answer | FR-52, FR-53 | Student |
| POST | /admin/room-changes/{id}/approve, /reject | Decide a room change | FR-52, FR-53 | Dorm manager |
| POST | /admin/announcements; /admin/announcements/{id}/pin, /unpin, /remove | Post and manage announcements | FR-54 | Dorm manager |
| GET | /me/announcements | Announcements of the student | FR-55 | Student |
| POST | /admin/terminations; /admin/terminations/{id}/cancel | Issue or cancel a leave decision | FR-56 | Dorm manager |
| PUT | /admin/room-types/{id}/items; POST /admin/rooms/{id}/assets; POST /admin/assets/{id}/condition | Standard items, items of a room, condition | FR-58, FR-59 | Dorm manager (condition: also dorm staff) |
| POST, PUT | /admin/check-schedules; /admin/check-runs/{id}/rooms/{roomId}; /admin/check-runs/{id}/submit | Schedule checks, save a room, submit a run | FR-60, FR-61 | Dorm manager (runs: also dorm staff) |
| PUT, DELETE | /admin/terms/{id}/round2 | Set or remove the second round | FR-62 | Dorm manager |
| POST | /me/late-checkin; /admin/late-checkins; /admin/late-checkins/{id}/approve, /reject | Late check-in request and decision | FR-63 | Student; Dorm staff; Dorm manager decides |
| POST | /me/invoices/{id}/payment-report | Report a transfer | FR-64 | Student |
| POST | /admin/payment-reports/{id}/record, /reject | Record or refuse a report | FR-65 | Dorm manager |
| GET, POST | /me/privacy; /me/privacy/notice; /me/privacy/export; /me/privacy/erasure | Notice, own data file, erasure request | FR-66, FR-67 | Student |
| POST | /admin/erasure-requests/{id}/approve, /reject | Decide an erasure request | FR-67 | Dorm manager |
| POST | /admin/family-days; /me/family-days/{id}/registration; /admin/family-day-guests/{id}/check-in, /check-out | Family day, registration, guest desk | FR-69, FR-70, FR-71 | Dorm manager; Student; Dorm staff |
| PUT, POST | /admin/staffing/{userId}/buildings, /template, /weeks/{monday}, /tickets/transfer | Buildings, shifts, hand-over of tickets | FR-72, FR-74 | Dorm manager, System administrator |
| GET | /forecast | Next-term forecast | FR-75 | Dorm manager |
| POST, PUT, DELETE | /admin/past-terms | Past-term figures | FR-76 | Dorm manager |
| POST | /forecast/comment | AI comment on the forecast | FR-77 | Dorm manager |
| POST, GET | /admin/reconciliations; /admin/reconciliations/template | Compare a statement; download the template | FR-78 | Dorm manager |
| POST | /admin/reconciliations/items/{id}/record, /close | Record or close a difference | FR-79 | Dorm manager |

Table: Main API endpoints

Errors use one format, `{ code, message, details }`, with the HTTP status of the cause: 400 invalid input, 401 not signed in or bad webhook key, 403 role not allowed, 404 not found, 409 conflict with the current state (for example `QUOTA_EXHAUSTED`, `STALE_PREVIEW`, `DISPUTE_OPEN`), 422 a business rule refuses (for example `CREDIT_TOO_LOW`).

### 3.5 UI Design

**Design base.** Both web applications follow `DESIGN.md`: the dark FPT orange `#B04709` as the primary colour (5.6:1 contrast with white text; the brand orange `#F37021` is kept for accents because it reaches only 2.94:1), the Be Vietnam Pro font, 8-pixel corners, and Ant Design 6 components themed once in `frontend/src/theme.ts`. The Android app uses the same colour and status labels through `mobile/lib/theme.dart`. Status names come from one list of Vietnamese labels on each side (`labels.dart` in the app), so a status looks the same on every screen.

**Shared components.** Each staff screen is built from the shared parts of `frontend/src/components/ui`: `PageHeader` (title and main action), `StatCard` (one figure), `StatusTag` (coloured status label), `DataTable` (table with search, paging and an empty text) and `QueryState`. In the app, `widgets.dart` gives `Notice`, `LoadError`, `Skeleton` and `StoreList`.

**States.** Every screen that loads data shows three states besides its content, as required by DESIGN.md section 7:

| State | Web (`QueryState`) | App (`widgets.dart`) |
|---|---|---|
| Loading | Ant Design `Skeleton` in the shape of the content | `Skeleton` |
| Empty | `Empty` with one sentence saying why it is empty | `Notice` with the reason |
| Error | Red `Alert` "Không tải được dữ liệu." with a "Thử lại" (retry) button; a failed refresh keeps the last good data under the error instead of showing 0 | `Notice` of kind error with "Thử lại", inside `StoreList` with pull to refresh |

Table: Screen states

<!-- src: grep -rl "QueryState" frontend/src/pages | wc -l → 20 file trang; grep -rlE "StoreList|LoadError|Skeleton\(|Notice\(" mobile/lib/screens | wc -l → 13 trên 14 màn (camera.dart không tải dữ liệu) -->

**Screens.** The 58 screens UI-01 to UI-58 are listed with their actors and requirements in Report 3 section 5, with the screen flows and screenshots of the core workflows; this report does not repeat them. Their design follows from the parts above:

| Screens | Design |
|---|---|
| UI-01, UI-28 | One sign-in page with a staff tab (email, password) and a student tab (student code, OTP) |
| UI-03 to UI-21 | Staff layout with a menu that shows only the screens the user's roles allow (`StaffLayout`); list screens are `PageHeader` plus `DataTable`, detail screens use tabs (UI-12 term detail) or a side drawer (damage, room check) |
| UI-22 to UI-27 | Student layout (`StudentLayout`); each page answers one question: what to do next, how much to pay, which room |
| UI-29 to UI-40 | One task per screen with the next step on the home screen; the camera of UI-34 stamps time on each photo and keeps a draft if the app closes |
| UI-41 to UI-51, UI-58 | Added after v3.0.0 in the same layouts and parts: staff screens in `StaffLayout`, shown by role; the student notifications page in `StudentLayout`; repairs, room changes, late check-in and family days of the student are cards of UI-24, the payment report is part of the invoice detail and privacy is part of UI-26 |
| UI-52 to UI-57 | App screens added after v3.0.0, one task per screen like the others; the app reads the privacy notice and sends erasure requests, but the personal data file is downloaded on the web only |

Table: Screen design by group

All staff screens work from 1366 pixels down to 375 pixels wide without sideways scrolling (UIR-03); screenshots at both widths are kept in the project repository.

**Representative screens.** Four screens show the design at work on the core workflows; the other screens are in Report 3 section 5 and Report 6.

![UI-03: Dashboard with a failed block | Each block of the dashboard fails on its own with a message and a retry button, while the other blocks keep their figures.](../thiet-ke/chup/lat-27/tong-quan-loi-1366.png){width=16cm}

![UI-12: Room explained by AI | The drawer of a previewed room puts the pair scores first and the AI explanation below, labelled as written by AI and for information only.](../thiet-ke/chup/lat-32/giai-thich-ai-1366.png){width=16cm}

![UI-23: Registration page | The student sees only the room types they may hold, with price and places left, in the same card and tag style as the staff screens.](../thiet-ke/chup/lat-29/dang-ky-1366.png){width=16cm}

![UI-34: Inspection record in the app | The app asks for one task per screen: each room item, its photos with a time stamp, then submit.](../thiet-ke/chup/lat-30/bien-ban.png){height=14cm}

**Design process and prototype.** The team did not use Figma, so there is no Figma link. The design was decided in code. First, one HTML sample of the dashboard in three directions (A, B and C, with different fonts, backgrounds and colours) was compared, and the project Leader chose direction A on 14/12/2026 without remarks; the result is written in DESIGN.md. Then the design was applied to the staff web, the student web and the app, with screenshots of the web screens at 1366 and 375 pixels wide, screenshots of the app screens, and a script that checks the web pages for sideways scrolling. No test with students was held, so no design change comes from user testing.

### 3.6 AI Component Design

**Role.** Two AI features use the Claude API. This section first describes AI-01; AI-02, added after v3.0.0, is at its end. AI-01 (Report 3 section 4.6) explains to the dorm manager why the students of one previewed room match. Room matching stays the deterministic algorithm of section 3.3. The explanation is made from the finished result and nothing reads it back, so it cannot change who gets which bed (BR-XP-08).

**Flow.** The manager opens a room of the preview and presses "Giải thích bằng AI". `ExplanationService` takes the room and its pair scores from the saved preview, reads the current survey answers, and lets `ExplanationPrompt` build the text to send. It computes SHA-256 over the model name, the instructions and that text. A row of `ai_explanations` with the same hash is returned at once; otherwise `ExplanationClient` asks Claude, and a usable answer is saved and returned. No transaction is open and no database connection is held while waiting. If two managers ask at the same moment, the answer saved first is kept.

| Item | Design |
|---|---|
| Model | `claude-opus-5-5` through the official Java SDK, set by `AI_MODEL` (this is its default in the code and in `docker-compose.prod.yml`). Effort `low`, at most 4,000 output tokens, including the model's own thinking. Chosen because it was the only model that met the quality threshold of AI-01 in the measurement of 19/12/2026 (see below) |
| Data sent | Weights of the score; active survey questions with labels and weights; for each student "Bạn 1", "Bạn 2"…, whether they already live there and their answers 1 to 5, each followed in brackets by its meaning (the label of that end of the scale for 1 or 5, "near" that label for 2 or 4, "in the middle" for 3), or "survey not done"; for each pair, the lifestyle and total scores and whether cohort and major are the same |
| Data not sent | Name, student code, email, gender, cohort, major, room, building and every id. The order of "Bạn 1", "Bạn 2"… depends on the content, not on ids. The backend returns the list of students in that order and the web shows who is who |
| Instructions | Fixed text in the system prompt: use only the given data, do not guess gender, character or circumstances, do not advise moving anyone, write short plain Vietnamese. Survey questions can be edited by the manager, so they travel as data in the user message, never in the instructions |
| Answer format | Structured output with a JSON schema: `tomTat` (summary), `diemHop` (matching points), `canLuuY` (points to watch) |
| Guardrails | 20-second limit and no automatic retry. An answer is dropped when it did not end normally (refused, cut off), the summary is empty or over 400 characters, a list has more than 3 points, a point is empty or over 160 characters, or it names a "Bạn" who is not in the room. The web shows plain text only |
| Fallback | Every failure gives the same result, "no explanation": the drawer says "Chưa có giải thích của AI" with "Thử lại" (try again), nothing is saved, and preview, commit and manual assignment work as before. With an empty `ANTHROPIC_API_KEY` the backend never calls out. With fewer than two surveys in the room the button is disabled with the reason, and the API answers 422 |
| Access | Dorm manager only, because each new call costs money |
| Monitoring | One log line per call: model, tokens in and out, milliseconds, and the result or the kind of error. The key, the data and the answer are never logged |
| Cost | Measured at about 0.02 USD per room with `claude-opus-5-5`, answered in 5.5 to 8.5 seconds, inside the 20-second limit. Saved answers cost nothing and a saved answer is found only by the same model, instructions and text; `deploy/demo-reset.sh` keeps them across a demonstration reset. The spending limit is set in the Claude account |

Table: Design of the AI explanation

The automated tests use a local stand-in for the service (`FakeClaude`), so they need no key and no network. The quality threshold of AI-01 was measured on 19/12/2026 on the production server with 10 rooms of the demonstration data, each explanation read by hand against the survey answers. `claude-opus-5-5` gave 10 of 10 consistent explanations in 5.5 to 8.5 seconds. `claude-sonnet-5-5` gave 8 of 10, and `claude-haiku-5-5` gave 8 of 10 and then 4 of 10 after the meaning of each answer was added, so neither is used. The figures are in Report 3 section 4.6.

<!-- src: từ 23/12/2026 TIMEOUT, MAX_TOKENS, maxRetries, Effort và lưu câu trả lời nằm ở ai/ClaudeClient.java, ai/SavedAnswers.java (dùng chung cho AI-01 và AI-02); forecast/ForecastComment.java (MAX_SUMMARY 400, MAX_POINTS 3, MAX_POINT 200). Bản trước: allocation/ExplanationClient.java (TIMEOUT 20 s, MAX_TOKENS 4000, MAX_SUMMARY 400, MAX_POINTS 3, MAX_POINT 160, maxRetries 0, Effort.LOW); ExplanationPrompt.java; ExplanationService.java; V27__ai_explanations.sql; application.yml app.ai; chi phí: đặc tả lát 32 mục 4.3 -->

**AI comment on the forecast (AI-02, added after v3.0.0).** The manager presses "Nhận xét bằng AI" on the forecast page. `ForecastComment` builds the data from the forecast figures only and asks Claude through the shared `ClaudeClient`; `SavedAnswers` keeps the answer in `ai_explanations` under the SHA-256 of the model, the instructions and the data, so the same figures never call the AI twice. The comment never changes a figure: every number on the page comes from `Forecaster` (section 3.3).

| Item | Design |
|---|---|
| Model | The model of `AI_MODEL`, as for AI-01; effort `low`, at most 4,000 output tokens, 20-second limit, no automatic retry (`ClaudeClient`) |
| Data sent | The totals of the forecast and of each past term, written the way the page writes them: term, terms used, confidence, residents, the change since the last term (computed by the server, since the AI may not subtract), beds, rates and range, renewals, new students, the rules used, the phases of the rounds, late utility payments, the expected fee, room types without a price, and per room type and gender the beds, forecast, free, short, paid and price |
| Data not sent | No student, student code, email, id, room number or source note typed by staff |
| Instructions | Fixed system prompt: the data are only data; copy each number as written and compute nothing; "không rõ" means unknown, not 0; do not guess causes; say the figures are only for reference when confidence is low; short plain Vietnamese |
| Answer format | Structured output: `tomTat` (summary), `dangChuY` (points that stand out), `nenChuanBi` (things to prepare) |
| Guardrails | The comment is dropped when a number in it is not one of the numbers sent, written the same way, when the summary is empty or over 400 characters, or when a list has more than 3 points or a point over 200 characters |
| Fallback | Without a key, on an error, a timeout or a dropped comment, the page says "Chưa có nhận xét của AI"; the figures are not affected |
| Access | Dorm manager |
| Tests | `ForecastCommentTest` (the number check and the limits) and `ForecastCommentIT` (saved answer, fallback) with the local stand-in; not measured on the production server |

Table: Design of the AI comment on the forecast

## 4. Design Traceability

The matrix extends the traceability of Report 3 section 9 from each functional requirement to its screens, the classes that implement it and the tables that store it. Screens are those of Report 3 section 5 whose "Linked FR" column names the requirement.

| FR | UI | Class / Service | Entity |
|---|---|---|---|
| FR-01 | UI-01, UI-28 | `AuthService`, `OtpService`, `JwtService` | users, otp_codes, students |
| FR-02 | UI-01, UI-02 | `AuthService`, `AccountService` | users |
| FR-03 | None of its own: applies to every screen (UIR-02) | `SecurityConfig`, `JwtService` | users (roles) |
| FR-04 | UI-27, UI-39 | `SurveyService` | students (lifestyle), survey_questions |
| FR-05 | UI-22, UI-23, UI-29, UI-30 | `RegistrationService` | room_applications, academic_terms |
| FR-06 | UI-23, UI-30 | `RegistrationService` | room_applications, bookings |
| FR-07 | UI-23, UI-30 | `RegistrationService`, `QuotaService` | room_applications, bed_spaces, bookings |
| FR-08 | UI-23, UI-30 | `GroupService` | roommate_groups, group_code_failures |
| FR-09 | UI-23, UI-30 | `RegistrationService`, `InvoiceService` | invoices, room_applications |
| FR-10 | UI-25, UI-32, UI-33 | `InvoiceService` | invoices |
| FR-11 | None: called by SePay (NS-10 in Report 3) | `WebhookController`, `SepayAdapter`, `PaymentService` | payment_transactions, invoices |
| FR-12 | None: done by the server | `PaymentService`, `RegistrationService` | payment_transactions, room_applications, invoices |
| FR-13 | UI-12, UI-23 | `RegistrationService` | room_applications, invoices, refunds |
| FR-14 | UI-12 | `AllocationService`, `AllocationLoader`, `Allocator`, `Compatibility` | allocation_batches |
| FR-15 | UI-12 | `AllocationService`, `QuotaService` | allocation_batches, bookings, room_applications |
| FR-16 | None: an email after commit | `AllocationMailer` | room_applications (email only) |
| FR-17 | UI-12 | `AllocationService` | bookings, room_applications |
| FR-18 | UI-04 | `StayService`, `InspectionService` | bookings, inspection_records |
| FR-19 | UI-31, UI-34, UI-35 | `SelfStayService`, `CaptureService` | capture_tokens, uploaded_files, inspection_records |
| FR-20 | UI-24, UI-31 | `DoorCodeService`, `DoorCodeCipher` | rooms (encrypted door code) |
| FR-21 | UI-12 | `StayService`, `MoneyPolicy` | bookings, invoices, refunds |
| FR-22 | UI-04, UI-18 | `CheckoutReviewService`, `DamageChargeService`, `StayService` | checkout_reviews, damage_charges, damage_charge_shares |
| FR-23 | UI-36 | `SelfStayService`, `DisputeService`, `CheckoutReviewService` | checkout_reviews, settlement_disputes |
| FR-24 | None: done by the server | `CheckoutReviewService`, `StayService`, `RefundService` | checkout_settlements, refunds, invoices |
| FR-25 | UI-04, UI-05 | `DisputeService` | settlement_disputes, damage_charges, damage_charge_shares |
| FR-26 | UI-04 | `StayService` | bookings, refunds |
| FR-27 | UI-26, UI-37, UI-38 | `RefundAccountService` | refund_accounts |
| FR-28 | UI-36 | `SelfStayService`, `RefundService` | refunds |
| FR-29 | UI-13 | `RefundService` | refunds, payment_transactions |
| FR-30 | UI-13 | `PaymentService` | payment_transactions |
| FR-31 | UI-15 | `ReadingService`, `UtilityPeriodService` | meter_readings, utility_periods |
| FR-32 | UI-09, UI-16 | `UtilityRunService` | utility_runs, utility_room_results, utility_shares, invoices |
| FR-33 | UI-14 | `DashboardService` | invoices |
| FR-34 | UI-14 | `InvoiceService` | invoices |
| FR-35 | UI-07 | `CreditService` | credit_violations |
| FR-36 | UI-07, UI-22, UI-29 | `CreditService` | credit_violations |
| FR-37 | UI-11, UI-12 | `TermService`, `TermPriceService` | academic_terms, term_room_prices |
| FR-38 | UI-11, UI-12 | `TermService`, `TermStatusJob` | academic_terms |
| FR-39 | UI-06 | `StudentImportService`, `StudentService` | students |
| FR-40 | UI-21 | `AccountService` | users |
| FR-41 | UI-19 | `SettingsService` | system_settings |
| FR-42 | UI-20 | `AuditService`, `AuditCheckService` | audit_log, audit_checks |
| FR-43 | UI-05 | `StaffTaskService`, `DoorCodeService` | staff_tasks |
| FR-44 | None: scheduled jobs (NS-01 to NS-12 in Report 3) | `JobScheduler`, `JobRunner` and the 9 jobs of v3.0.0 | job_runs |
| FR-45 | UI-29, UI-40 | `NotificationService`, `PushClient` | notifications, device_tokens |
| FR-46 | UI-03 | `DashboardService` | None of its own: reads bookings, applications, invoices and staff_tasks |
| FR-47 | UI-03, UI-13, UI-23, UI-25 | `DemoClockService`, `DemoPaymentController` | demo_clock |
| FR-48 | UI-08, UI-09, UI-10, UI-17, UI-18 | `BuildingService`, `RoomTypeService`, `RoomService`, `InspectionItemService`, `SurveyService` | buildings, room_types, rooms, bed_spaces, inspection_items, survey_questions |
| FR-49 | UI-12 | `ExplanationService`, `ExplanationPrompt`, `ExplanationClient` | ai_explanations; reads allocation_batches, students (lifestyle), survey_questions |
| FR-50 | UI-24, UI-52 | `MaintenanceService` | maintenance_requests, maintenance_request_photos, room_assets |
| FR-51 | UI-24, UI-41, UI-52 | `MaintenanceService`, `TicketQueue`, `MaintenanceAutoCloseJob` | maintenance_requests, maintenance_request_events |
| FR-52 | UI-24, UI-42, UI-53 | `RoomChangeService`, `StayService` | room_change_requests, bookings |
| FR-53 | UI-24, UI-42, UI-53 | `RoomChangeService`, `RoomChangeExpireJob` | room_change_requests, bookings |
| FR-54 | UI-43 | `AnnouncementService` | announcements, announcement_buildings |
| FR-55 | UI-40, UI-43, UI-58 | `AnnouncementService` | announcements, announcement_reads |
| FR-56 | UI-44 | `TerminationService`, `RegistrationService` | terminations, room_applications, refunds |
| FR-57 | UI-24, UI-31, UI-44 | `TerminationService`, `StayService`, `TerminationReminderJob` | terminations, bookings |
| FR-58 | UI-45 | `RoomAssetService` | room_type_items, room_assets |
| FR-59 | UI-45 | `RoomAssetService`, `InspectionService` | room_assets, room_asset_events, inspection_records |
| FR-60 | UI-46 | `CheckScheduleService`, `RoomCheckJob` | check_schedules, check_runs |
| FR-61 | UI-47 | `CheckRunService` | check_runs, check_run_rooms, check_run_photos, room_assets, maintenance_requests |
| FR-62 | UI-12, UI-23, UI-30 | `TermService`, `RegistrationService` | academic_terms, room_applications, bookings |
| FR-63 | UI-04, UI-24, UI-54 | `LateCheckInService` | late_checkin_requests, bookings |
| FR-64 | UI-25, UI-55 | `PaymentReportService` | payment_reports, room_applications |
| FR-65 | UI-13 | `PaymentReportService`, `PaymentService` | payment_reports, payment_transactions |
| FR-66 | UI-26, UI-56 | `PrivacyService`, `PersonalDataExport` | privacy_notice_reads; reads every table of the student |
| FR-67 | UI-26, UI-51, UI-56 | `PrivacyService` | erasure_requests, students |
| FR-68 | None: scheduled job (NS-20 in Report 3) | `RefundAccountPurgeJob` | refund_accounts |
| FR-69 | UI-49 | `FamilyDayService` | family_days, family_day_slots, family_day_buildings |
| FR-70 | UI-24, UI-57 | `StudentFamilyDayService` | family_day_registrations, family_day_guests |
| FR-71 | UI-04 | `GuestDeskService`, `GuestOverdueJob`, `GuestPurgeJob` | family_day_guests |
| FR-72 | UI-48 | `StaffingService`, `StaffRoster` | staff_buildings, staff_schedules, staff_shifts |
| FR-73 | UI-41 | `TicketQueue`, `MaintenanceAssignJob`, `StaffRoster` | maintenance_requests |
| FR-74 | UI-41, UI-48 | `TicketQueue`, `StaffingService`, `AccountService` | maintenance_requests, users |
| FR-75 | UI-50 | `ForecastService`, `Forecaster` | term_beds, past_terms, past_term_rooms; reads applications, bookings, invoices |
| FR-76 | UI-50 | `PastTermService` | past_terms, past_term_rooms |
| FR-77 | UI-50 | `ForecastComment`, `ClaudeClient`, `SavedAnswers` | ai_explanations |
| FR-78 | UI-13 | `ReconciliationService`, `BankStatement`, `StatementMatcher` | bank_reconciliations, bank_reconciliation_items |
| FR-79 | UI-13 | `ReconciliationService`, `PaymentService` | bank_reconciliation_items, payment_transactions |

Table: Design traceability

<!-- src: grep -c '^| FR-' (bảng trên) → 79, khớp 79 FR của R3 mục 4.3; cột UI đảo từ cột "Linked FR" ở R3 mục 5; tên class kiểm bằng find backend/src/main/java -name "<Class>.java" -->

Empty cells are explained in the cells themselves: FR-11, FR-12, FR-16, FR-24, FR-44 and FR-68 have no screen because the server does the work on a webhook, inside another request, by email or on a schedule (Report 3 section 4.5); FR-03 is enforced on every request rather than on one screen; FR-46 has no table of its own because the dashboard only reads.
