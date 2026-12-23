package vn.edu.fpt.campusstay;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import vn.edu.fpt.campusstay.auth.Role;

import java.util.List;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("demo")
class DemoSeedIT extends IntegrationTest {

    /** Business time the fresh demo seed starts at (slice 9 plan ruling 1). */
    static final java.time.Instant ANCHOR = java.time.Instant.parse("2026-11-03T01:00:00Z");

    @org.junit.jupiter.api.BeforeEach
    void pinTheDemoAnchor() {
        clock.set(ANCHOR);
        clock.setOffset(java.time.Duration.ZERO);
    }

    @org.junit.jupiter.api.AfterEach
    void unpin() {
        pinTheDemoAnchor();
    }

    @Test
    void clockPinnedAtSeedAnchor() throws Exception {
        java.time.Instant seeded = jdbc.sql("SELECT now() + offset_seconds * INTERVAL '1 second' FROM demo_clock")
                .query(java.time.OffsetDateTime.class).single().toInstant();
        org.assertj.core.api.Assertions.assertThat(seeded).isBetween(ANCHOR.minusSeconds(5), ANCHOR.plusSeconds(1800)); // H11: JVM clock vs database now() differ by under a second
        String terms = mvc.perform(get("/api/v1/admin/terms").header("Authorization", bearer(Role.DORM_MANAGER)))
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(java.time.Instant.parse(JsonPath.read(terms, "$[1].renewalCloseAt")))
                .isEqualTo(java.time.Instant.parse("2026-11-05T10:00:00Z"));
        org.assertj.core.api.Assertions.assertThat(java.time.Instant.parse(JsonPath.read(terms, "$[1].registrationOpenAt")))
                .isEqualTo(java.time.Instant.parse("2026-11-05T11:00:00Z"));
    }

    @Test
    void clockPinnedOnlyWhenNeverAdvanced() throws Exception {
        String seed = new String(getClass().getResourceAsStream("/db/demo/R__demo_data.sql").readAllBytes(),
                java.nio.charset.StandardCharsets.UTF_8);
        int at = seed.indexOf("UPDATE demo_clock");
        org.assertj.core.api.Assertions.assertThat(at).isNotNegative();
        String pin = seed.substring(at, seed.indexOf(';', at));
        long before = jdbc.sql("SELECT offset_seconds FROM demo_clock").query(Long.class).single();
        try {
            jdbc.sql("UPDATE demo_clock SET offset_seconds = offset_seconds - 100000, updated_by = 1").update();
            jdbc.sql(pin).update();
            org.assertj.core.api.Assertions.assertThat(jdbc.sql("SELECT offset_seconds FROM demo_clock").query(Long.class).single())
                    .isEqualTo(before - 100000);
        } finally {
            jdbc.sql("UPDATE demo_clock SET offset_seconds = ?, updated_by = NULL").param(before).update();
        }
    }

    /** The account linked to SePay, so a demo reset needs no setup. A value staff changed on screen must survive a rerun. */
    @Test
    void demoBank_isTheLinkedAccount_andKeepsStaffChanges() throws Exception {
        String bank = "SELECT string_agg(value, ' ' ORDER BY key DESC) FROM system_settings WHERE key LIKE 'BANK%'";
        org.assertj.core.api.Assertions.assertThat(jdbc.sql(bank).query(String.class).single()).isEqualTo("970415 106878677708 LE THANH MINH TRUNG");

        String seed = new String(getClass().getResourceAsStream("/db/demo/R__demo_bank.sql").readAllBytes(),
                java.nio.charset.StandardCharsets.UTF_8);
        try {
            jdbc.sql("UPDATE system_settings SET value = '1234567890', updated_by = (SELECT min(id) FROM users) WHERE key = 'BANK_ACCOUNT_NO'").update();
            jdbc.sql(seed).update();
            org.assertj.core.api.Assertions.assertThat(jdbc.sql(bank).query(String.class).single()).isEqualTo("970415 1234567890 LE THANH MINH TRUNG");

            // A database made before this file (VPS, old backups) still holds the placeholder, untouched by staff.
            jdbc.sql("UPDATE system_settings SET value = '0000000000', updated_by = NULL WHERE key = 'BANK_ACCOUNT_NO'").update();
            jdbc.sql(seed).update();
            org.assertj.core.api.Assertions.assertThat(jdbc.sql(bank).query(String.class).single()).isEqualTo("970415 106878677708 LE THANH MINH TRUNG");
        } finally {
            jdbc.sql("UPDATE system_settings SET value = '106878677708', updated_by = NULL WHERE key = 'BANK_ACCOUNT_NO'").update();
        }
    }

    /** Lát 26 dòng 36: running the seed again keeps a bed that staff changed. */
    @Test
    void reseed_keepsBedChangedByStaff() throws Exception {
        String bed = """
                SELECT bs.status FROM bed_spaces bs JOIN rooms r ON r.id = bs.room_id JOIN buildings b ON b.id = r.building_id
                WHERE b.code = 'DOM_A' AND r.room_number = '101' AND bs.label = 'B1'""";
        String seed = new String(getClass().getResourceAsStream("/db/demo/R__demo_data.sql").readAllBytes(),
                java.nio.charset.StandardCharsets.UTF_8);
        int start = seed.indexOf("UPDATE bed_spaces bs SET status = s.status");
        String beds = seed.substring(start, seed.indexOf(";", start));
        String fix = "UPDATE bed_spaces SET status = ?, note = ? WHERE id = (SELECT bs.id " + bed.substring(bed.indexOf("FROM")) + ")";
        try {
            jdbc.sql(fix).params("ACTIVE", "Đã sửa").update();
            jdbc.sql(beds).update();
            org.assertj.core.api.Assertions.assertThat(jdbc.sql(bed).query(String.class).single()).isEqualTo("ACTIVE");
        } finally {
            jdbc.sql(fix).params("MAINTENANCE", "Gãy thanh giường").update();
        }
    }

    @Test
    void demoSeed_loads() throws Exception {
        String manager = bearer(Role.DORM_MANAGER);
        String buildings = mvc.perform(get("/api/v1/admin/buildings").header("Authorization", manager))
                .andExpect(jsonPath("$[*].code").value(org.hamcrest.Matchers.contains("DOM_A", "DOM_B")))
                .andReturn().getResponse().getContentAsString();
        int domA = JsonPath.read(buildings, "$[0].id");

        mvc.perform(get("/api/v1/admin/buildings/" + domA + "/floor-plan").header("Authorization", manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.floors", hasSize(3)))
                .andExpect(jsonPath("$.floors[*].rooms", everyItem(hasSize(6))))
                .andExpect(jsonPath("$.floors[0].rooms[*].gender", everyItem(org.hamcrest.Matchers.is("MALE"))))
                .andExpect(jsonPath("$.maintenanceBeds", greaterThan(0)))
                .andExpect(jsonPath("$.staffOnlyBeds", greaterThan(0)));

        String terms = mvc.perform(get("/api/v1/admin/terms").header("Authorization", manager))
                .andExpect(jsonPath("$[*].code").value(org.hamcrest.Matchers.contains("FALL_2026", "SPRING_2027")))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$[0].endDate").value("2026-12-30"))
                .andExpect(jsonPath("$[1].status").value("OPEN"))
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(strings("""
                SELECT count(*) || ' ' || count(DISTINCT full_name) || ' ' || count(lifestyle) || ' ' || count(*) FILTER (WHERE gender = 'FEMALE') || ' '
                    || count(*) FILTER (WHERE academic_status = 'RESERVED') || ' ' || string_agg(DISTINCT cohort, ',') FROM students"""))
                .containsExactly("190 190 142 95 2 K19,K20,K21,K22");
        mvc.perform(get("/api/v1/admin/students?size=100").header("Authorization", manager))
                .andExpect(jsonPath("$.total").value(190));
        mvc.perform(post("/api/v1/auth/otp/request").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentCode\":\"SE200005\"}"))
                .andExpect(status().isAccepted());
        org.mockito.Mockito.verify(mailSender).send(org.mockito.ArgumentMatchers.any(org.springframework.mail.SimpleMailMessage.class));

        List<Integer> ids = JsonPath.read(terms, "$[*].id");
        List<Integer> booked = JsonPath.read(mvc.perform(get("/api/v1/admin/terms/" + ids.get(0) + "/quota")
                .header("Authorization", manager)).andReturn().getResponse().getContentAsString(), "$[*].booked");
        org.assertj.core.api.Assertions.assertThat(booked.stream().mapToInt(Integer::intValue).sum()).isEqualTo(120);

        // 96 of the 120 renewed on the first two days of the window; every Fall2026 stay has a check-in record.
        mvc.perform(get("/api/v1/admin/terms/" + ids.get(1) + "/bookings?status=ASSIGNED").header("Authorization", manager))
                .andExpect(jsonPath("$.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(96)));
        List<Integer> fallBookings = JsonPath.read(mvc.perform(get("/api/v1/admin/terms/" + ids.get(0) + "/bookings?status=CHECKED_IN")
                .header("Authorization", manager)).andReturn().getResponse().getContentAsString(), "$[*].id");
        org.assertj.core.api.Assertions.assertThat(fallBookings).hasSize(120);
        for (int b : fallBookings) {
            mvc.perform(get("/api/v1/admin/bookings/" + b + "/inspections").header("Authorization", manager))
                    .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].items", hasSize(6)));
        }

        // sv001 (AI200001) lives in FALL_2026 and SPRING_2027's renewal window is open now.
        String sv001 = "Bearer " + jwtService.issue(users.findByEmail("sv001@sv.campusstay.test").orElseThrow()).token();
        mvc.perform(get("/api/v1/me/registration").header("Authorization", sv001))
                .andExpect(jsonPath("$.term.code").value("SPRING_2027"))
                .andExpect(jsonPath("$.phase").value("RENEWAL"))
                .andExpect(jsonPath("$.renewal.eligible").value(true));
    }

    /** Lát 25 §7: sv012 (IA190012) has two violations, score 45 below 50; sv002 (IA210002) starts at 100. */
    @Test
    void demoCredit_sv012Below_others100() throws Exception {
        String manager = bearer(Role.DORM_MANAGER);
        long sv012 = jdbc.sql("SELECT id FROM students WHERE student_code = 'IA190012'").query(Long.class).single();
        long sv002 = jdbc.sql("SELECT id FROM students WHERE student_code = 'IA210002'").query(Long.class).single();
        mvc.perform(get("/api/v1/admin/students/" + sv012 + "/credit").header("Authorization", manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.score").value(45))
                .andExpect(jsonPath("$.violations.length()").value(2))
                .andExpect(jsonPath("$.violations[0].cancelled").value(false))
                .andExpect(jsonPath("$.violations[1].cancelled").value(false));
        mvc.perform(get("/api/v1/admin/students/" + sv002 + "/credit").header("Authorization", manager))
                .andExpect(jsonPath("$.score").value(100))
                .andExpect(jsonPath("$.violations").isEmpty());
        org.assertj.core.api.Assertions.assertThat(jdbc.sql("SELECT count(*) FROM credit_violations").query(Long.class).single())
                .isEqualTo(2);
    }

    @Test
    void demoUtility_septemberAndOctoberEntered_runNotYet() throws Exception {
        String manager = bearer(Role.DORM_MANAGER);
        String periods = mvc.perform(get("/api/v1/admin/utility-periods").header("Authorization", manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].month").value(org.hamcrest.Matchers.contains("2026-10-01", "2026-09-01")))
                .andReturn().getResponse().getContentAsString();
        String buildings = mvc.perform(get("/api/v1/admin/buildings").header("Authorization", manager))
                .andReturn().getResponse().getContentAsString();
        for (int period : JsonPath.<List<Integer>>read(periods, "$[*].id")) {
            for (int building : JsonPath.<List<Integer>>read(buildings, "$[*].id")) {
                String rows = mvc.perform(get("/api/v1/admin/utility-periods/" + period + "/readings?buildingId=" + building)
                        .header("Authorization", manager)).andReturn().getResponse().getContentAsString();
                org.assertj.core.api.Assertions.assertThat(JsonPath.<List<Object>>read(rows, "$[?(@.required == true && @.elecCurr == null)]"))
                        .isEmpty();
                org.assertj.core.api.Assertions.assertThat(JsonPath.<List<Object>>read(rows, "$[?(@.required == true)]")).isNotEmpty();
            }
        }
        // sv003 moved from DOM_A-101 to DOM_A-206 on 15/10: 14 nights in the old room, 17 in the new one.
        int october = JsonPath.read(periods, "$[0].id");
        int domA = jdbc.sql("SELECT id FROM buildings WHERE code = 'DOM_A'").query(Integer.class).single();
        String rows = mvc.perform(get("/api/v1/admin/utility-periods/" + october + "/readings?buildingId=" + domA)
                .header("Authorization", manager)).andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(JsonPath.<List<Integer>>read(rows, "$[?(@.roomNumber == '101')].nights")).containsExactly(76);
        org.assertj.core.api.Assertions.assertThat(JsonPath.<List<Integer>>read(rows, "$[?(@.roomNumber == '206')].nights")).containsExactly(141);
        long fall = jdbc.sql("SELECT id FROM academic_terms WHERE code = 'FALL_2026'").query(Long.class).single();
        mvc.perform(post("/api/v1/admin/utility-runs").header("Authorization", manager)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"termId\":" + fall + "}"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("TERM_NOT_ENDED"));
    }

    @org.springframework.beans.factory.annotation.Autowired
    org.springframework.jdbc.core.simple.JdbcClient jdbc;

    @Test
    void demoSimulator_paysThroughTheWebhookService() throws Exception {
        // sv010 lives in FALL_2026 with a HELD deposit (seed), renews, and "transfers" the room fee.
        String sv010 = "Bearer " + jwtService.issue(users.findByEmail("sv010@sv.campusstay.test").orElseThrow()).token();
        mvc.perform(post("/api/v1/me/applications").header("Authorization", sv010).contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"RENEWAL\"}")).andExpect(status().isCreated());
        String invoices = mvc.perform(get("/api/v1/me/invoices").header("Authorization", sv010))
                .andExpect(jsonPath("$[0].lines.length()").value(1))
                .andExpect(jsonPath("$[0].simulateEnabled").value(true))
                .andReturn().getResponse().getContentAsString();
        String code = JsonPath.read(invoices, "$[0].code");
        Number remaining = JsonPath.read(invoices, "$[0].remaining");

        mvc.perform(post("/api/v1/demo/payments/simulate").header("Authorization", sv010).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"invoiceCode\":\"" + code + "\",\"amount\":" + remaining + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("MATCHED"))
                .andExpect(jsonPath("$.gateway").value("DEMO"));
        mvc.perform(get("/api/v1/me/invoices").header("Authorization", sv010))
                .andExpect(jsonPath("$[0].status").value("PAID"));
        mvc.perform(get("/api/v1/me/registration").header("Authorization", sv010))
                .andExpect(jsonPath("$.current.status").value("ALLOCATED"));
        mvc.perform(post("/api/v1/demo/payments/simulate").header("Authorization", sv010).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"invoiceCode\":\"CS99999999\",\"amount\":1000}"))
                .andExpect(status().isNotFound());
    }

    /** B1 (lát 32, K4): staff may simulate a transfer for any invoice, a student only for their own. */
    @Test
    void demoSimulator_studentPaysOnlyOwnInvoice_staffPayAny() throws Exception {
        String sv010 = "Bearer " + jwtService.issue(users.findByEmail("sv010@sv.campusstay.test").orElseThrow()).token();
        String sv003 = "Bearer " + jwtService.issue(users.findByEmail("sv003@sv.campusstay.test").orElseThrow()).token();
        mvc.perform(post("/api/v1/me/applications").header("Authorization", sv003).contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"RENEWAL\"}")).andExpect(status().isCreated());
        String code = JsonPath.read(mvc.perform(get("/api/v1/me/invoices").header("Authorization", sv003))
                .andReturn().getResponse().getContentAsString(), "$[0].code");
        String body = "{\"invoiceCode\":\"" + code + "\",\"amount\":1000}";
        long before = jdbc.sql("SELECT count(*) FROM payment_transactions").query(Long.class).single();

        mvc.perform(post("/api/v1/demo/payments/simulate").header("Authorization", sv010)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("INVOICE_NOT_FOUND"));
        org.assertj.core.api.Assertions.assertThat(jdbc.sql("SELECT count(*) FROM payment_transactions").query(Long.class).single())
                .isEqualTo(before);

        mvc.perform(post("/api/v1/demo/payments/simulate").header("Authorization", bearer(Role.DORM_MANAGER))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gateway").value("DEMO"));
    }

    /** The new registrations come with the demo clock; rolled back, so the other tests still see 03/11. */
    @Test
    @org.springframework.transaction.annotation.Transactional
    void demoAllocation_previewShowsTheOversizedGroup() throws Exception {
        String waiting = "SELECT count(*) FROM room_applications WHERE status = 'PAID_WAITING_ALLOCATION'";
        org.assertj.core.api.Assertions.assertThat(jdbc.sql(waiting).query(Long.class).single()).isZero();
        jdbc.sql("UPDATE demo_clock SET offset_seconds = offset_seconds + 3 * 86400, updated_by = 1").update();
        String manager = bearer(Role.DORM_MANAGER);
        String terms = mvc.perform(get("/api/v1/admin/terms").header("Authorization", manager))
                .andReturn().getResponse().getContentAsString();
        int spring = JsonPath.read(terms, "$[1].id");
        mvc.perform(get("/api/v1/admin/terms/" + spring + "/applications?status=PAID_WAITING_ALLOCATION")
                        .header("Authorization", manager))
                .andExpect(jsonPath("$.total").value(40));
        // The seeded renewal window is still open: allocation waits until the demo clock passes its close.
        mvc.perform(post("/api/v1/admin/terms/" + spring + "/allocation-batches")
                        .header("Authorization", manager).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("RENEWAL_WINDOW_OPEN"));
        String renewalClose = JsonPath.read(terms, "$[1].renewalCloseAt");
        clock.set(java.time.Instant.parse(renewalClose).plusSeconds(3600));
        try {
            String preview = mvc.perform(post("/api/v1/admin/terms/" + spring + "/allocation-batches")
                            .header("Authorization", manager).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.bookingCount").value(33))
                    .andReturn().getResponse().getContentAsString();
            List<String> codes = JsonPath.read(preview, "$.result.clusters[*].exceptions[*].code");
            org.assertj.core.api.Assertions.assertThat(codes).hasSize(7).containsOnly("GROUP_TOO_LARGE");
            // Leave no live preview behind for the other demo tests.
            int id = JsonPath.read(preview, "$.id");
            mvc.perform(post("/api/v1/admin/allocation-batches/" + id + "/discard").header("Authorization", manager))
                    .andExpect(status().isOk());
        } finally {
            pinTheDemoAnchor();
        }
    }

    @org.springframework.beans.factory.annotation.Autowired MutableClock clock;

    @org.springframework.beans.factory.annotation.Autowired vn.edu.fpt.campusstay.auth.JwtService jwtService;
    @org.springframework.beans.factory.annotation.Autowired vn.edu.fpt.campusstay.auth.UserAccountRepository users;

    @Test
    void demoRound2_ofSpring() {
        org.assertj.core.api.Assertions.assertThat(jdbc.sql("""
                        SELECT to_char(round2_open_at AT TIME ZONE 'Asia/Ho_Chi_Minh', 'DD/MM/YYYY HH24:MI') || ' '
                            || to_char(round2_close_at AT TIME ZONE 'Asia/Ho_Chi_Minh', 'DD/MM/YYYY HH24:MI') || ' ' || round2_move_in_on
                        FROM academic_terms WHERE code = 'SPRING_2027'""").query(String.class).single())
                .isEqualTo("06/01/2027 08:00 20/01/2027 17:00 2027-01-25");
    }

    /** Lát 22, spec 3.3: one account per staff role, none with a password in the repo. */
    @Test
    void demoStaffAccounts_haveRolesButNoPassword() {
        java.util.List<String> rows = jdbc.sql("""
                        SELECT email || ' ' || array_to_string(roles, ',') || ' ' || (password_hash IS NULL) FROM users
                        WHERE email LIKE '%@campusstay.test' ORDER BY email""")
                .query(String.class).list();
        org.assertj.core.api.Assertions.assertThat(rows).containsExactly(
                "quanly2@campusstay.test DORM_MANAGER true",
                "quanly@campusstay.test DORM_MANAGER true",
                "quay2@campusstay.test DORM_STAFF true",
                "quay@campusstay.test DORM_STAFF true");
    }

    /** Nhân viên theo khu: one building and one shift a day each; a rerun keeps what a manager changed. */
    @Test
    void demoStaffing_morningAndAfternoon_andReseedKeepsChanges() throws Exception {
        String plan = """
                SELECT u.email || ' ' || b.code || ' ' || count(*) || ' ' || min(sh.starts_at)::text || '-' || max(sh.ends_at)::text
                FROM users u JOIN staff_buildings sb ON sb.user_id = u.id JOIN buildings b ON b.id = sb.building_id
                JOIN staff_schedules s ON s.user_id = u.id AND s.is_template AND s.week_start = DATE '2026-01-05'
                JOIN staff_shifts sh ON sh.schedule_id = s.id
                WHERE u.email LIKE '%@campusstay.test' GROUP BY u.email, b.code ORDER BY u.email""";
        org.assertj.core.api.Assertions.assertThat(jdbc.sql(plan).query(String.class).list()).containsExactly(
                "quay2@campusstay.test DOM_B 7 14:00:00-22:00:00",
                "quay@campusstay.test DOM_A 7 06:00:00-14:00:00");

        String seed = new String(getClass().getResourceAsStream("/db/demo/R__demo_data.sql").readAllBytes(),
                java.nio.charset.StandardCharsets.UTF_8);
        int start = seed.indexOf("INSERT INTO staff_buildings");
        int withAt = seed.indexOf("WITH seeded AS", start);
        String buildings = seed.substring(start, seed.indexOf(";", start));
        String shifts = seed.substring(withAt, seed.indexOf(";", withAt));
        String quay = "SELECT id FROM users WHERE email = 'quay@campusstay.test'";
        String count = "SELECT count(*) FROM %s WHERE user_id = (" + quay + ")";
        try {
            jdbc.sql("DELETE FROM staff_buildings WHERE user_id = (" + quay + ")").update();
            jdbc.sql("DELETE FROM staff_shifts WHERE schedule_id IN (SELECT id FROM staff_schedules WHERE user_id = (" + quay + "))").update();
            jdbc.sql(buildings).update();
            jdbc.sql(shifts).update();
            org.assertj.core.api.Assertions.assertThat(jdbc.sql(count.formatted("staff_buildings")).query(Long.class).single()).isZero();
            org.assertj.core.api.Assertions.assertThat(jdbc.sql(count.formatted("staff_schedules")).query(Long.class).single()).isEqualTo(1);
            org.assertj.core.api.Assertions.assertThat(jdbc.sql("SELECT count(*) FROM staff_shifts WHERE schedule_id IN (SELECT id FROM staff_schedules WHERE user_id = (" + quay + "))")
                    .query(Long.class).single()).isZero();
        } finally {
            // Back to what the seed made, for the other tests.
            jdbc.sql("DELETE FROM staff_schedules WHERE user_id = (" + quay + ")").update();
            jdbc.sql(buildings).update();
            jdbc.sql(shifts).update();
        }
    }

    @Test
    void demoMaintenance_oneTicketPerStatus_onFallRooms() {
        java.util.List<String> statuses = jdbc.sql("SELECT status FROM maintenance_requests ORDER BY status").query(String.class).list();
        org.assertj.core.api.Assertions.assertThat(statuses).containsExactly("CLOSED", "IN_PROGRESS", "OPEN", "OPEN", "RESOLVED"); // one OPEN comes from the room check
        org.assertj.core.api.Assertions.assertThat(jdbc.sql("""
                        SELECT count(*) FROM maintenance_requests m JOIN bookings b ON b.id = m.booking_id
                        JOIN students s ON s.id = m.reporter_student_id JOIN academic_terms t ON t.id = b.term_id
                        JOIN bed_spaces bs ON bs.id = b.bed_space_id
                        WHERE t.code = 'FALL_2026' AND b.status = 'CHECKED_IN' AND bs.room_id = m.room_id
                          AND s.email ~ '^sv0(0[1-9]|[12][0-9]|30)@sv\\.campusstay\\.test$'""").query(Long.class).single())
                .isEqualTo(4);
        org.assertj.core.api.Assertions.assertThat(jdbc.sql("SELECT confirm_by FROM maintenance_requests WHERE status = 'RESOLVED'")
                .query(java.sql.Timestamp.class).single().toInstant()).isAfter(ANCHOR);
        org.assertj.core.api.Assertions.assertThat(jdbc.sql("""
                        SELECT count(*) FROM maintenance_requests m JOIN users u ON u.id = m.assignee_id
                        WHERE m.status IN ('IN_PROGRESS', 'RESOLVED', 'CLOSED') AND u.email = 'quay@campusstay.test'""")
                .query(Long.class).single()).isEqualTo(3);
        org.assertj.core.api.Assertions.assertThat(jdbc.sql("""
                        SELECT count(*) FROM maintenance_requests m
                        WHERE NOT EXISTS (SELECT 1 FROM maintenance_request_events e WHERE e.request_id = m.id AND e.kind = 'CREATED')""")
                .query(Long.class).single()).isZero();
    }

    @Test
    void demoRoomChanges_threeOpenRequests() {
        org.assertj.core.api.Assertions.assertThat(jdbc.sql("SELECT kind || '/' || status FROM room_change_requests ORDER BY id")
                .query(String.class).list()).containsExactlyInAnyOrder("MOVE/PENDING", "SWAP/INVITED", "SWAP/PENDING");
        org.assertj.core.api.Assertions.assertThat(jdbc.sql("""
                        SELECT count(*) FROM room_change_requests c JOIN bookings a ON a.id = c.booking_id
                        JOIN bookings b ON b.id = c.partner_booking_id
                        JOIN bed_spaces x ON x.id = a.bed_space_id JOIN rooms rx ON rx.id = x.room_id
                        JOIN bed_spaces y ON y.id = b.bed_space_id JOIN rooms ry ON ry.id = y.room_id
                        WHERE a.status = 'CHECKED_IN' AND b.status = 'CHECKED_IN' AND a.term_id = b.term_id AND rx.id <> ry.id
                          AND rx.gender = ry.gender AND rx.room_type_id = ry.room_type_id AND c.bed_space_id = a.bed_space_id
                          AND c.partner_bed_space_id = b.bed_space_id AND c.respond_by > ?""")
                .param(java.sql.Timestamp.from(ANCHOR)).query(Long.class).single()).isEqualTo(2);
        org.assertj.core.api.Assertions.assertThat(jdbc.sql("""
                        SELECT count(*) FROM room_change_requests c JOIN room_applications ra
                          ON ra.renewal_from_booking_id IN (c.booking_id, c.partner_booking_id)""").query(Long.class).single()).isZero();
    }

    @Test
    void demoAnnouncements_threeShownNow() throws Exception {
        org.assertj.core.api.Assertions.assertThat(jdbc.sql("""
                        SELECT a.audience || CASE WHEN a.pinned THEN '/pinned' ELSE '' END
                               || coalesce((SELECT '/' || string_agg(b.code, ',') FROM announcement_buildings x
                                            JOIN buildings b ON b.id = x.building_id WHERE x.announcement_id = a.id), '')
                        FROM announcements a JOIN users u ON u.id = a.created_by AND 'DORM_MANAGER' = ANY (u.roles)
                        WHERE a.removed_at IS NULL AND (a.expires_on IS NULL OR a.expires_on > DATE '2026-11-03')
                          AND a.created_at < ? ORDER BY a.id""")
                .param(java.sql.Timestamp.from(ANCHOR)).query(String.class).list())
                .containsExactly("ALL/pinned", "RESIDENTS", "BUILDINGS/DOM_A");
        String sv027 = "Bearer " + jwtService.issue(users.findByEmail("sv027@sv.campusstay.test").orElseThrow()).token();
        String seen = mvc.perform(get("/api/v1/me/announcements").header("Authorization", sv027))
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(JsonPath.<Integer>read(seen, "$.length()")).isEqualTo(3);
    }

    private List<String> strings(String sql) {
        return jdbc.sql(sql).query(String.class).list();
    }

    private static final String ASSETS = """
            FROM room_assets a JOIN inspection_items i ON i.id = a.item_id JOIN rooms r ON r.id = a.room_id
            JOIN room_types t ON t.id = r.room_type_id WHERE a.removed_at IS NULL""";

    @Test
    void demoRegister_fanRoomsHaveAFan_noAirConditioner() {
        org.assertj.core.api.Assertions.assertThat(strings("SELECT t.code || ' ' || i.code || ' ' || count(DISTINCT r.id) " + ASSETS
                        + " AND i.code IN ('FAN', 'AIR_CON') GROUP BY t.code, i.code"))
                .containsExactlyInAnyOrder("R4_AC AIR_CON 12", "R6_AC AIR_CON 12", "R8_FAN FAN 12");
        org.assertj.core.api.Assertions.assertThat(strings("SELECT DISTINCT i.scope || ' ' || i.category " + ASSETS + " AND i.code = 'FAN'"))
                .containsExactly("SHARED Thiết bị");
    }

    @Test
    void demoRegister_everyBedAndRoom() {
        org.assertj.core.api.Assertions.assertThat(strings("""
                SELECT r.room_number FROM bed_spaces b JOIN rooms r ON r.id = b.room_id WHERE NOT EXISTS
                (SELECT 1 FROM room_assets a JOIN inspection_items i ON i.id = a.item_id WHERE a.bed_space_id = b.id AND i.code = 'DESK')""")).isEmpty();
        org.assertj.core.api.Assertions.assertThat(strings("""
                SELECT a.id::text FROM room_assets a
                WHERE NOT EXISTS (SELECT 1 FROM room_asset_events e WHERE e.asset_id = a.id AND e.kind = 'ADDED')""")).isEmpty();
    }

    /** A demo record lists exactly what its bed and room hold, and a thing broken in it is broken in the register. */
    @Test
    void demoRegister_matchesTheRecords() {
        org.assertj.core.api.Assertions.assertThat(strings("""
                SELECT b.id::text FROM inspection_records n JOIN bookings b ON b.id = n.booking_id JOIN bed_spaces bs ON bs.id = b.bed_space_id
                WHERE (SELECT string_agg(x ->> 'code', ',' ORDER BY x ->> 'code') FROM jsonb_array_elements(n.items) x) IS DISTINCT FROM
                      (SELECT string_agg(i.code, ',' ORDER BY i.code) FROM room_assets a JOIN inspection_items i ON i.id = a.item_id
                       WHERE a.removed_at IS NULL AND (a.bed_space_id = bs.id OR a.room_id = bs.room_id AND a.bed_space_id IS NULL))""")).isEmpty();
        String broken = """
                SELECT DISTINCT b.bed_space_id::text FROM inspection_records n JOIN bookings b ON b.id = n.booking_id
                CROSS JOIN LATERAL jsonb_array_elements(n.items) x WHERE x ->> 'code' = 'DESK' AND x ->> 'condition' = 'DAMAGED'""";
        org.assertj.core.api.Assertions.assertThat(strings("SELECT a.bed_space_id::text " + ASSETS + " AND i.code = 'DESK' AND a.condition = 'DAMAGED'"))
                .isNotEmpty().containsExactlyInAnyOrderElementsOf(strings(broken));
    }

    @Test
    void demoRegister_theOpenRepairNamesTheLight() {
        org.assertj.core.api.Assertions.assertThat(strings("""
                SELECT s.email || ' ' || i.code || ' ' || a.condition || ' ' || (a.room_id = m.room_id)
                FROM maintenance_requests m JOIN students s ON s.id = m.reporter_student_id
                JOIN room_assets a ON a.id = m.asset_id JOIN inspection_items i ON i.id = a.item_id"""))
                .containsExactly("sv007@sv.campusstay.test CEILING_LIGHT DAMAGED true");
    }

    /** Loading the file again adds nothing, and does not bring back what staff took out, repaired or turned off. */
    @Test
    @org.springframework.transaction.annotation.Transactional
    void demoRegister_reseedKeepsStaffChanges() throws Exception {
        String seed = new String(getClass().getResourceAsStream("/db/demo/R__demo_data.sql").readAllBytes(),
                java.nio.charset.StandardCharsets.UTF_8);
        jdbc.sql("UPDATE room_assets SET removed_at = now() WHERE id = (SELECT min(a.id) " + ASSETS + " AND i.code = 'FAN')").update();
        jdbc.sql("UPDATE room_assets SET condition = 'OK' WHERE condition = 'DAMAGED'").update();
        jdbc.sql("DELETE FROM room_type_items ti USING inspection_items i WHERE i.id = ti.item_id AND i.code = 'FAN'").update();
        jdbc.sql("UPDATE inspection_items SET active = FALSE WHERE code = 'FAN'").update();
        String all = "SELECT (SELECT count(*) FROM room_assets) || ' ' || (SELECT count(*) FROM room_assets WHERE removed_at IS NULL) || ' ' "
                + "|| (SELECT count(*) FROM room_assets WHERE condition <> 'OK') || ' ' || (SELECT count(*) FROM room_asset_events) || ' ' "
                + "|| (SELECT count(*) FROM room_type_items) || ' ' || (SELECT active FROM inspection_items WHERE code = 'FAN')";
        List<String> before = strings(all);
        jdbc.sql(seed).update();
        org.assertj.core.api.Assertions.assertThat(strings(all)).isEqualTo(before);
    }

    @Test
    void demoRoomChecks_oneOpenRun() {
        org.assertj.core.api.Assertions.assertThat(strings("""
                SELECT b.code || ' ' || cr.starts_on || ' ' || cr.due_on || ' ' || cr.status || ' ' || x.status || ' ' || count(*)
                FROM check_runs cr JOIN check_schedules s ON s.id = cr.schedule_id JOIN buildings b ON b.id = s.building_id
                JOIN check_run_rooms x ON x.run_id = cr.id GROUP BY b.code, cr.id, x.status"""))
                .containsExactlyInAnyOrder("DOM_A 2026-11-02 2026-11-06 OPEN DONE 3", "DOM_A 2026-11-02 2026-11-06 OPEN UNREACHABLE 1",
                        "DOM_A 2026-11-02 2026-11-06 OPEN PENDING 14");
        // The one broken thing: in the result, in the register and on its ticket alike.
        org.assertj.core.api.Assertions.assertThat(strings("""
                SELECT (e ->> 'itemName') || ' ' || (e ->> 'before') || ' ' || (e ->> 'condition') || ' ' || a.condition || ' ' || m.status
                    || ' ' || (e ->> 'requestCode' = 'SC-' || lpad(m.id::text, 6, '0'))
                FROM check_run_rooms x CROSS JOIN LATERAL jsonb_array_elements(x.items) e
                JOIN room_assets a ON a.id = (e ->> 'assetId')::bigint JOIN maintenance_requests m ON m.asset_id = a.id AND m.check_run_id = x.run_id
                WHERE e ->> 'condition' <> 'OK'""")).containsExactly("Rèm OK DAMAGED DAMAGED OPEN true");
        org.assertj.core.api.Assertions.assertThat(strings("""
                SELECT x.id::text FROM check_run_rooms x WHERE x.status = 'DONE' AND jsonb_array_length(x.items) <>
                    (SELECT count(*) FROM room_assets a WHERE a.room_id = x.room_id AND a.removed_at IS NULL)""")).isEmpty();
    }

    @Test
    void demoRoomChecks_opensTomorrow() {
        org.assertj.core.api.Assertions.assertThat(strings("""
                SELECT b.code || ' ' || s.repeat || ' ' || s.next_on || ' ' || s.status FROM check_schedules s JOIN buildings b ON b.id = s.building_id"""))
                .containsExactlyInAnyOrder("DOM_A MONTHLY 2026-12-02 ACTIVE", "DOM_B WEEKLY 2026-11-04 ACTIVE");
    }

    /** Loading the file again leaves what staff did since: a paused schedule, a handed-in run, a repaired thing. */
    @Test
    @org.springframework.transaction.annotation.Transactional
    void demoRoomChecks_reseedKeepsStaffChanges() throws Exception {
        String seed = new String(getClass().getResourceAsStream("/db/demo/R__demo_data.sql").readAllBytes(),
                java.nio.charset.StandardCharsets.UTF_8);
        jdbc.sql("UPDATE check_schedules SET status = 'PAUSED'").update();
        jdbc.sql("UPDATE check_runs SET status = 'SUBMITTED'").update();
        jdbc.sql("UPDATE maintenance_requests SET status = 'CLOSED' WHERE check_run_id IS NOT NULL").update();
        jdbc.sql("UPDATE room_assets SET condition = 'OK'").update();
        String all = "SELECT (SELECT string_agg(status, ',') FROM check_schedules) || ' ' || (SELECT string_agg(status, ',') FROM check_runs) || ' ' "
                + "|| (SELECT count(*) FROM check_run_rooms) || ' ' || (SELECT count(*) FROM maintenance_requests) || ' ' "
                + "|| (SELECT count(*) FROM room_assets WHERE condition <> 'OK')";
        List<String> before = strings(all);
        jdbc.sql(seed).update();
        org.assertj.core.api.Assertions.assertThat(strings(all)).isEqualTo(before);
    }

    @Test
    void demoTermination_oneOpen() throws Exception {
        String quanly = "Bearer " + jwtService.issue(users.findByEmail("quanly@campusstay.test").orElseThrow()).token();
        String list = mvc.perform(get("/api/v1/admin/terminations").header("Authorization", quanly))
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(JsonPath.<Integer>read(list, "$.total")).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(java.util.List.of(JsonPath.<String>read(list, "$.items[0].reason"),
                JsonPath.<String>read(list, "$.items[0].leaveBy"), JsonPath.<String>read(list, "$.items[0].status")))
                .containsExactly("DISCIPLINE", "2026-11-10", "OPEN");
        org.assertj.core.api.Assertions.assertThat(jdbc.sql("""
                SELECT s.email FROM terminations d JOIN bookings b ON b.id = d.booking_id JOIN students s ON s.id = b.student_id""")
                .query(String.class).list()).containsExactly("sv024@sv.campusstay.test");
    }

    /** Đối soát: the statement file of the demo shows one difference of each kind on fresh data. */
    @Test
    void demoStatement_hasOneDifferenceOfEachKind() throws Exception {
        // To 02/11: other tests here record transfers at the anchor, 03/11.
        byte[] file = java.nio.file.Files.readAllBytes(java.nio.file.Path.of("../docs/demo/sao-ke-gia-lap.csv"));
        try {
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/v1/admin/reconciliations")
                            .file(new org.springframework.mock.web.MockMultipartFile("file", "sao-ke-gia-lap.csv", "text/csv", file))
                            .param("from", "2026-10-31").param("to", "2026-11-02").header("Authorization", bearer(Role.DORM_MANAGER)))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.run.matched").value(95))
                    .andExpect(jsonPath("$.run.missing").value(1)).andExpect(jsonPath("$.run.notInBank").value(1))
                    .andExpect(jsonPath("$.run.amountDiffers").value(1)).andExpect(jsonPath("$.run.outgoing").value(1))
                    .andExpect(jsonPath("$.run.outside").value(1))
                    .andExpect(jsonPath("$.items[?(@.kind == 'MISSING')].suggestedInvoiceCode").value("CS00000140"))
                    .andExpect(jsonPath("$.items[?(@.kind == 'NOT_IN_BANK')].transaction.invoiceCode").value("CS00000135"));
        } finally {
            jdbc.sql("DELETE FROM bank_reconciliations").update();
        }
    }

    /** Dự báo kỳ tới: five hand-entered terms before Fall2026; a rerun adds none twice and keeps a manager's edit. */
    @Test
    void demoForecast_sixTermsForSpring_neverBelowWhatIsPaid_andReseedKeepsChanges() throws Exception {
        org.assertj.core.api.Assertions.assertThat(jdbc.sql("""
                        SELECT p.season || p.year || ' ' || sum(r.residents) || ' ' || coalesce(sum(r.renewals)::text, '-') || ' '
                            || coalesce(p.late_percent::text, '-') || ' ' || sum(r.beds) || ' ' || p.source
                        FROM past_terms p JOIN past_term_rooms r ON r.past_term_id = p.id
                        GROUP BY p.id ORDER BY p.year, array_position(ARRAY['SPRING', 'SUMMER', 'FALL'], p.season::text)""")
                .query(String.class).list()).containsExactly(
                "SPRING2025 96 - 10.0 216 Nhập tay",
                "SUMMER2025 52 38 8.3 216 Nhập tay",
                "FALL2025 108 35 12.5 216 Nhập tay",
                "SPRING2026 114 82 7.7 216 Nhập tay",
                "SUMMER2026 60 47 6.3 216 Nhập tay");

        // At the demo anchor (03/11/2026) the renewal round is open and 96 residents already renewed for Spring2027.
        long paid = jdbc.sql("""
                SELECT count(*) FROM room_applications a JOIN academic_terms t ON t.id = a.term_id
                WHERE t.code = 'SPRING_2027' AND a.status IN ('PAID_WAITING_ALLOCATION', 'ALLOCATED')""").query(Long.class).single();
        String quanly = "Bearer " + jwtService.issue(users.findByEmail("quanly@campusstay.test").orElseThrow()).token();
        String body = mvc.perform(get("/api/v1/forecast").header("Authorization", quanly)).andExpect(status().isOk())
                .andExpect(jsonPath("$.term.name").value("Spring2027"))
                .andExpect(jsonPath("$.termsUsed").value(6))
                .andExpect(jsonPath("$.confidence").value("MEDIUM"))
                .andExpect(jsonPath("$.renewalRule.kind").value("SAME_SEASON"))
                .andExpect(jsonPath("$.renewalRule.terms[0]").value("Spring2026"))
                .andExpect(jsonPath("$.renewalRate").value(75.9))
                .andExpect(jsonPath("$.renewalPhase").value("OPEN"))
                .andExpect(jsonPath("$.history[0].manual").value(true))
                .andExpect(jsonPath("$.history[5].name").value("Fall2026"))
                .andExpect(jsonPath("$.history[5].residents").value(120))
                .andExpect(jsonPath("$.rateLow").isNumber())
                .andReturn().getResponse().getContentAsString();
        int fresh = JsonPath.read(body, "$.fresh");
        int renewals = JsonPath.read(body, "$.renewals");
        List<Integer> roomPaid = JsonPath.read(body, "$.rooms[*].paid");
        List<Integer> wanted = JsonPath.read(body, "$.rooms[*].residents");
        List<Integer> shortBy = JsonPath.read(body, "$.rooms[*].shortBy");
        org.assertj.core.api.Assertions.assertThat(roomPaid.stream().mapToInt(Integer::intValue).sum()).isEqualTo((int) paid);
        org.assertj.core.api.Assertions.assertThat(paid).isGreaterThanOrEqualTo(96);
        org.assertj.core.api.Assertions.assertThat(renewals).isGreaterThanOrEqualTo(96);
        org.assertj.core.api.Assertions.assertThat(renewals + fresh).isGreaterThanOrEqualTo((int) paid);
        for (int i = 0; i < roomPaid.size(); i++) {
            org.assertj.core.api.Assertions.assertThat(wanted.get(i) + shortBy.get(i)).isGreaterThanOrEqualTo(roomPaid.get(i));
        }

        String seed = new String(getClass().getResourceAsStream("/db/demo/R__demo_data.sql").readAllBytes(),
                java.nio.charset.StandardCharsets.UTF_8);
        int start = seed.indexOf("WITH past_plan");
        String pastTerms = seed.substring(start, seed.indexOf(";", start));
        String edited = """
                SELECT r.residents FROM past_term_rooms r JOIN past_terms p ON p.id = r.past_term_id JOIN room_types rt ON rt.id = r.room_type_id
                WHERE p.season = 'SUMMER' AND p.year = 2026 AND rt.code = 'R4_AC' AND r.gender = 'MALE'""";
        try {
            jdbc.sql("UPDATE past_term_rooms SET residents = 12 WHERE (past_term_id, room_type_id, gender) = (SELECT r.past_term_id, r.room_type_id, r.gender "
                    + edited.substring(edited.indexOf("FROM")) + ")").update();
            jdbc.sql(pastTerms).update();
            org.assertj.core.api.Assertions.assertThat(jdbc.sql(edited).query(Integer.class).single()).isEqualTo(12);
            org.assertj.core.api.Assertions.assertThat(jdbc.sql("SELECT count(*) FROM past_terms").query(Long.class).single()).isEqualTo(5);
            org.assertj.core.api.Assertions.assertThat(jdbc.sql("SELECT count(*) FROM past_term_rooms").query(Long.class).single()).isEqualTo(30);
        } finally {
            jdbc.sql("UPDATE past_term_rooms SET residents = 14 WHERE (past_term_id, room_type_id, gender) = (SELECT r.past_term_id, r.room_type_id, r.gender "
                    + edited.substring(edited.indexOf("FROM")) + ")").update();
        }
    }

    /** What the council reads on screen: no note about made-up data, nothing dated after the demo clock. */
    @Test
    void demoText_readsLikeRealData_andNothingIsFromTheFuture() {
        List<String> columns = strings("""
                SELECT c.table_name || '.' || c.column_name FROM information_schema.columns c
                JOIN information_schema.tables t ON t.table_schema = c.table_schema AND t.table_name = c.table_name AND t.table_type = 'BASE TABLE'
                WHERE c.table_schema = 'public' AND c.data_type IN ('text', 'character varying') AND c.table_name NOT IN ('flyway_schema_history', 'system_settings')""");
        org.assertj.core.api.Assertions.assertThat(columns).isNotEmpty();
        for (String column : columns) {
            String[] at = column.split("\\.");
            org.assertj.core.api.Assertions.assertThat(strings("SELECT \"%s\" FROM \"%s\" WHERE \"%s\" ILIKE '%%giả lập%%'".formatted(at[1], at[0], at[1])))
                    .as(column).isEmpty();
        }
        org.assertj.core.api.Assertions.assertThat(strings("""
                SELECT 'application ' || id FROM room_applications WHERE greatest(created_at, paid_at) > TIMESTAMPTZ '2026-11-03 08:30+07'
                UNION ALL SELECT 'payment ' || id FROM payment_transactions WHERE received_at > TIMESTAMPTZ '2026-11-03 08:30+07'
                UNION ALL SELECT 'booking ' || b.id FROM bookings b WHERE b.check_in_date > DATE '2026-11-03'""")).isEmpty();
    }

    /** The two meter files of the demo hold what the demo itself enters at the end of Fall, so importing them changes no bill. */
    @Test
    @org.springframework.transaction.annotation.Transactional
    void demoMeterFiles_importCleanAndChangeNothing() throws Exception {
        jdbc.sql("UPDATE demo_clock SET offset_seconds = offset_seconds + 62 * 86400, updated_by = 1").update();
        String readings = """
                SELECT p.month || ' ' || m.room_id || ' ' || m.elec_prev || ' ' || m.elec_curr || ' ' || m.water_prev || ' ' || m.water_curr
                FROM meter_readings m JOIN utility_periods p ON p.id = m.period_id ORDER BY p.month, m.room_id""";
        List<String> before = strings(readings);
        for (String month : List.of("11", "12")) {
            byte[] file = java.nio.file.Files.readAllBytes(java.nio.file.Path.of("../docs/demo/chi-so-dien-nuoc-thang-" + month + "-2026.csv"));
            long period = jdbc.sql("SELECT id FROM utility_periods WHERE month = ?").param(java.time.LocalDate.parse("2026-" + month + "-01"))
                    .query(Long.class).single();
            long rooms = jdbc.sql("SELECT count(*) FROM meter_readings WHERE period_id = ?").param(period).query(Long.class).single();
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                            .multipart("/api/v1/admin/utility-periods/" + period + "/readings/import")
                            .file(new org.springframework.mock.web.MockMultipartFile("file", "chi-so.csv", "text/csv", file))
                            .header("Authorization", bearer(Role.DORM_MANAGER)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.errors").isEmpty())
                    .andExpect(jsonPath("$.saved").value(rooms));
        }
        org.assertj.core.api.Assertions.assertThat(strings(readings)).isEqualTo(before);
    }

    /** After the end of Fall: everybody but sv012 left, December is metered, and going there twice changes nothing. */
    @Test
    @org.springframework.transaction.annotation.Transactional
    void demoEvents_endOfFall() {
        jdbc.sql("UPDATE demo_clock SET offset_seconds = offset_seconds + 62 * 86400, updated_by = 1").update();
        String now = """
                SELECT (SELECT string_agg(s.email, ',' ORDER BY s.email) FROM bookings b JOIN students s ON s.id = b.student_id
                        JOIN academic_terms t ON t.id = b.term_id AND t.code = 'FALL_2026'
                        WHERE b.status = 'CHECKED_IN' AND NOT EXISTS (SELECT 1 FROM bookings n WHERE n.previous_booking_id = b.id))
                    || ' ' || (SELECT count(*) FROM utility_periods) || ' ' || (SELECT count(*) FROM meter_readings)
                    || ' ' || (SELECT count(*) FROM room_applications) || ' ' || (SELECT count(*) FROM inspection_records)""";
        List<String> first = strings(now);
        org.assertj.core.api.Assertions.assertThat(first.getFirst())
                .startsWith("sv012@sv.campusstay.test 4 ");
        jdbc.sql("UPDATE demo_clock SET offset_seconds = offset_seconds + 86400, updated_by = 1").update();
        org.assertj.core.api.Assertions.assertThat(strings(now)).isEqualTo(first);
    }
}
