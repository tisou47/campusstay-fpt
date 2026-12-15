package vn.edu.fpt.campusstay.operations;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.settings.SettingKey;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Lát 24 spec §4–5: one utility run per term. Clock 02/01/2027; prices 2.500/10.000, R4 quota 200 kWh/12 m³ per room
 * per term. Term name in these tests is "FALL2026" (OperationsTestBase.term), building DOM_A.
 * <p>Spec §4.4 in room 101: A, B, D from 07/09 (116 nights each), C from 07/09 to 01/11 (55); electricity
 * 1000→1060→1130→1195→1260, water 100→104→108→111.5→115 over 9..12/2026: 260 kWh, 15 m³.
 */
class UtilityRunIT extends UtilityTestBase {

    static final Instant JAN_2 = Instant.parse("2027-01-02T03:00:00Z");

    long room101;
    long room102;
    long a;
    long b;
    long c;
    long d;
    long bookingD;

    @BeforeEach
    void setUp() {
        clock.set(JAN_2);
        setting(SettingKey.ELEC_PRICE_PER_KWH, "2500");
        setting(SettingKey.WATER_PRICE_PER_M3, "10000");
        setting(SettingKey.UTILITY_SPLIT_MODE, "NIGHTS");
        termQuota(r4, 200, 12);
        room101 = room(r4, "101", Gender.MALE);
        room102 = room(r4, "102", Gender.MALE);
        a = student("SE180001", Gender.MALE);
        b = student("SE180002", Gender.MALE);
        c = student("SE180003", Gender.MALE);
        d = student("SE180004", Gender.MALE);
        stay(a, bed(room101, "B1"), fall, "2026-09-07", null);
        stay(b, bed(room101, "B2"), fall, "2026-09-07", null);
        stay(c, bed(room101, "B3"), fall, "2026-09-07", "2026-11-01");
        bookingD = stay(d, bed(room101, "B4"), fall, "2026-09-07", null);
        readings(room101, "2026-09", 1000, new double[]{60, 70, 65, 65}, 100, new double[]{4, 4, 3.5, 3.5});
    }

    long openFall() throws Exception {
        return id(openRun(accountant, fall).andExpect(status().isOk()));
    }

    List<Map<String, Object>> invoicesOf(long studentId) {
        return jdbc.sql("SELECT id, amount, term_id, due_at, utility_run_id FROM invoices WHERE student_id = ? AND kind = 'UTILITY'")
                .param(studentId).query().listOfRows();
    }

    long invoiceOf(long studentId) {
        return ((Number) invoicesOf(studentId).getFirst().get("id")).longValue();
    }

    long previewedFall() throws Exception {
        long run = openFall();
        preview(accountant, run).andExpect(status().isOk());
        return run;
    }

    long issuedFall() throws Exception {
        long run = previewedFall();
        issue(accountant, run).andExpect(status().isOk());
        return run;
    }

    // ---------------------------------------------------------------- open, preview

    // R5: TC-205
    @Test
    void spec44_preview_nights() throws Exception {
        long run = openFall();
        call(accountant, "GET", RUNS + "/" + run, null)
                .andExpect(jsonPath("$.months").value(contains("2026-09-01", "2026-10-01", "2026-11-01", "2026-12-01")))
                .andExpect(jsonPath("$.status").value("OPEN"));
        preview(accountant, run).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PREVIEWED"))
                .andExpect(jsonPath("$.splitMode").value("NIGHTS"))
                .andExpect(jsonPath("$.totalAmount").value(180000))
                .andExpect(jsonPath("$.roomsOver").value(1))
                .andExpect(jsonPath("$.invoiceCount").value(4));
        call(accountant, "GET", RUNS + "/" + run + "/rooms", null)
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].days").value(122)).andExpect(jsonPath("$[0].totalNights").value(403))
                .andExpect(jsonPath("$[0].elecUsed").value(260.0)).andExpect(jsonPath("$[0].elecQuota").value(200.0))
                .andExpect(jsonPath("$[0].elecExcess").value(60.0)).andExpect(jsonPath("$[0].waterExcess").value(3.0))
                .andExpect(jsonPath("$[0].elecAmount").value(150000)).andExpect(jsonPath("$[0].waterAmount").value(30000))
                .andExpect(jsonPath("$[0].total").value(180000));
        call(accountant, "GET", RUNS + "/" + run + "/shares?roomId=" + room101, null)
                .andExpect(jsonPath("$[*].amount").value(contains(51812, 51811, 24566, 51811)))
                .andExpect(jsonPath("$[*].nights").value(contains(116, 116, 55, 116)));
    }

    // R5: TC-206
    @Test
    void spec44_preview_equal() throws Exception {
        setting(SettingKey.UTILITY_SPLIT_MODE, "EQUAL");
        long run = openFall();
        preview(accountant, run).andExpect(status().isOk()).andExpect(jsonPath("$.splitMode").value("EQUAL"));
        call(accountant, "GET", RUNS + "/" + run + "/shares?roomId=" + room101, null)
                .andExpect(jsonPath("$[*].amount").value(contains(45000, 45000, 45000, 45000)));
        issue(accountant, run).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT description FROM invoice_lines WHERE invoice_id = ?").param(invoiceOf(c)).query(String.class)
                .list()).containsExactly("Điện nước kỳ FALL2026 — phòng DOM_A-101 (chia đều 4 người)");
    }

    // R5: TC-208
    @Test
    void beforeLastMonthEnds_422() throws Exception {
        clock.set(Instant.parse("2026-12-31T03:00:00Z"));
        openRun(accountant, fall).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("TERM_NOT_ENDED"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("12/2026")));
    }

    @Test
    void openTwice_409() throws Exception {
        openFall();
        openRun(accountant, fall).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("RUN_EXISTS"));
    }

    @Test
    void missingReading_422ListsRoomAndMonth() throws Exception {
        jdbc.sql("DELETE FROM meter_readings WHERE period_id = ?").param(periodOf("2026-10")).update();
        preview(accountant, openFall()).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("MISSING_READINGS"))
                .andExpect(jsonPath("$.details.rooms[0].roomNumber").value("101"))
                .andExpect(jsonPath("$.details.rooms[0].month").value("2026-10-01"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("DOM_A-101 tháng 10/2026")));
    }

    @Test
    void monthNeverOpened_422() throws Exception {
        long dec = periodOf("2026-12");
        jdbc.sql("DELETE FROM meter_readings WHERE period_id = ?").param(dec).update();
        jdbc.sql("DELETE FROM utility_periods WHERE id = ?").param(dec).update();
        preview(accountant, openFall()).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.details.rooms[0].month").value("2026-12-01"));
    }

    @Test
    void transferMidTerm_sharePerRoom() throws Exception {
        long s = student("SE180005", Gender.MALE);
        long old = stay(s, bed(room101, "B4"), fall, "2026-09-07", "2026-10-15");
        jdbc.sql("UPDATE bookings SET status = 'TRANSFERRED' WHERE id = ?").param(old).update();
        stay(s, bed(room102, "B1"), fall, "2026-10-15", null);
        readings(room102, "2026-09", 2000, new double[]{0, 100, 100, 100}, 200, new double[]{0, 5, 5, 5});
        long run = previewedFall();
        assertThat(count("SELECT nights FROM utility_shares WHERE run_id = ? AND booking_id = ?", run, old)).isEqualTo(38);
        assertThat(count("SELECT nights FROM utility_shares WHERE run_id = ? AND room_id = ? AND student_id = ?", run, room102, s))
                .isEqualTo(78);
        issue(accountant, run).andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM invoice_lines WHERE invoice_id = ?", invoiceOf(s))).isEqualTo(2);
    }

    @Test
    void overstayIntoJanuary_countsInSpring() throws Exception {
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_OUT', check_out_date = '2027-01-01' WHERE bed_space_id IN "
                + "(SELECT id FROM bed_spaces WHERE room_id = ?) AND check_out_date IS NULL").param(room101).update();
        long x = stay(student("SE180006", Gender.MALE), bed(room102, "B1"), fall, "2026-09-07", "2027-01-19");
        long y = stay(student("SE180007", Gender.MALE), bed(room102, "B2"), spring, "2027-01-04", null);
        readings(room102, "2026-09", 2000, new double[]{50, 50, 50, 50, 50, 50, 50, 50}, 200,
                new double[]{3, 3, 3, 3, 3, 3, 3, 3});
        long fallRun = previewedFall();
        assertThat(count("SELECT nights FROM utility_shares WHERE run_id = ? AND booking_id = ?", fallRun, x)).isEqualTo(116);
        clock.set(Instant.parse("2027-05-01T03:00:00Z"));
        long springRun = id(openRun(accountant, spring).andExpect(status().isOk()));
        preview(accountant, springRun).andExpect(status().isOk());
        assertThat(count("SELECT nights FROM utility_shares WHERE run_id = ? AND booking_id = ?", springRun, x)).isEqualTo(18);
        assertThat(count("SELECT nights FROM utility_shares WHERE run_id = ? AND booking_id = ?", springRun, y)).isEqualTo(117);
    }

    @Test
    void rolloverAcrossTerms_continuousNights() throws Exception {
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_OUT', check_out_date = '2027-01-01' WHERE bed_space_id IN "
                + "(SELECT id FROM bed_spaces WHERE room_id = ?) AND check_out_date IS NULL").param(room101).update();
        long s = student("SE180006", Gender.MALE);
        long old = stay(s, bed(room102, "B1"), fall, "2026-09-07", "2026-12-31");
        long renewed = jdbc.sql("""
                        INSERT INTO bookings (student_id, bed_space_id, term_id, status, check_in_date, previous_booking_id)
                        VALUES (?, ?, ?, 'CHECKED_IN', '2027-01-04', ?) RETURNING id""")
                .params(s, bed(room102, "B1"), spring, old).query(Long.class).single();
        readings(room102, "2026-09", 2000, new double[]{50, 50, 50, 50, 50, 50, 50, 50}, 200,
                new double[]{3, 3, 3, 3, 3, 3, 3, 3});
        long fallRun = previewedFall();
        assertThat(count("SELECT nights FROM utility_shares WHERE run_id = ? AND booking_id = ?", fallRun, old)).isEqualTo(116);
        clock.set(Instant.parse("2027-05-01T03:00:00Z"));
        long springRun = id(openRun(accountant, spring).andExpect(status().isOk()));
        preview(accountant, springRun).andExpect(status().isOk());
        assertThat(count("SELECT nights FROM utility_shares WHERE run_id = ? AND booking_id = ?", springRun, old)).isEqualTo(3);
        assertThat(count("SELECT nights FROM utility_shares WHERE run_id = ? AND booking_id = ?", springRun, renewed)).isEqualTo(117);
    }

    @Test
    void noShowAndAssigned_zeroNights() throws Exception {
        long ns = booking(student("SE180006", Gender.MALE), bed(room102, "B1"), fall, "ASSIGNED");
        jdbc.sql("UPDATE bookings SET status = 'NO_SHOW' WHERE id = ?").param(ns).update();
        booking(student("SE180007", Gender.MALE), bed(room102, "B2"), fall, "ASSIGNED");
        long run = openFall();
        preview(accountant, run).andExpect(status().isOk()); // room 102 needs no reading
        assertThat(count("SELECT count(*) FROM utility_shares WHERE run_id = ? AND room_id = ?", run, room102)).isZero();
    }

    @Test
    void emptyRoomWithUsage_reportedNoShare() throws Exception {
        readings(room102, "2026-09", 2000, new double[]{20, 10, 10, 10}, 200, new double[]{0, 0, 0, 0});
        long run = openFall();
        preview(accountant, run).andExpect(status().isOk())
                .andExpect(jsonPath("$.emptyRoomsWithUsage[*].roomNumber").value(contains("102")));
        assertThat(count("SELECT count(*) FROM utility_shares WHERE run_id = ? AND room_id = ?", run, room102)).isZero();
    }

    @Test
    void previewTwice_replacesResults() throws Exception {
        long run = previewedFall();
        preview(accountant, run).andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM utility_room_results WHERE run_id = ?", run)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM utility_shares WHERE run_id = ?", run)).isEqualTo(4);
    }

    @Test
    void staffPreview_403() throws Exception {
        long run = openFall();
        preview(staff, run).andExpect(status().isForbidden());
        preview(manager, run).andExpect(status().isForbidden());
        openRun(staff, spring).andExpect(status().isForbidden());
    }

    @Test
    void perf_300rooms4months_under3s() throws Exception {
        long r6 = roomType("R6", 6);
        jdbc.sql("""
                INSERT INTO rooms (building_id, room_type_id, floor, room_number, gender)
                SELECT ?, ?, 1, 'P' || n, 'MALE' FROM generate_series(1, 300) n""").params(buildingA, r6).update();
        jdbc.sql("""
                INSERT INTO bed_spaces (room_id, label) SELECT r.id, 'B' || n FROM rooms r
                CROSS JOIN generate_series(1, 6) n WHERE r.room_type_id = ?""").param(r6).update();
        jdbc.sql("""
                INSERT INTO students (student_code, email, full_name, gender, cohort, major, academic_status)
                SELECT 'PF' || lpad(n::text, 6, '0'), 'pf' || n || '@fpt.edu.vn', 'Sinh viên ' || n, 'MALE', 'K18', 'SE', 'ACTIVE'
                FROM generate_series(1, 1800) n""").update();
        jdbc.sql("""
                INSERT INTO bookings (student_id, bed_space_id, term_id, status, check_in_date)
                SELECT s.id, b.id, ?, 'CHECKED_IN', DATE '2026-09-07' + (b.rn % 20)::int
                FROM (SELECT id, row_number() OVER (ORDER BY id) rn FROM students WHERE student_code LIKE 'PF%') s
                JOIN (SELECT bs.id, row_number() OVER (ORDER BY bs.id) rn FROM bed_spaces bs JOIN rooms r ON r.id = bs.room_id
                      WHERE r.room_type_id = ?) b ON b.rn = s.rn""").params(fall, r6).update();
        for (int m = 9; m <= 12; m++) {
            jdbc.sql("""
                    INSERT INTO meter_readings (period_id, room_id, elec_prev, elec_curr, water_prev, water_curr, entered_at)
                    SELECT ?, id, 1000 * ?, 1000 * ? + 100 + id % 150, 100 * ?, 100 * ? + 5 + id % 9, now()
                    FROM rooms WHERE room_type_id = ?""")
                    .params(periodOf(java.time.YearMonth.of(2026, m).toString()), m, m, m, m, r6).update();
        }
        long run = openFall();
        preview(accountant, run).andExpect(status().isOk());
        long start = System.nanoTime();
        preview(accountant, run).andExpect(status().isOk());
        long ms = (System.nanoTime() - start) / 1_000_000;
        assertThat(ms).as("preview took %d ms", ms).isLessThan(3000);
        assertThat(count("SELECT count(*) FROM utility_shares WHERE run_id = ?", run)).isEqualTo(1804);
        assertThat(count("""
                SELECT count(*) FROM utility_room_results rr WHERE rr.run_id = ? AND rr.total_nights > 0
                  AND rr.total <> (SELECT coalesce(sum(amount), 0) FROM utility_shares sh
                                   WHERE sh.run_id = rr.run_id AND sh.room_id = rr.room_id)""", run)).isZero();
    }

    // ---------------------------------------------------------------- issue

    // R5: TC-207
    @Test
    void issue_oneInvoicePerStudent() throws Exception {
        long run = previewedFall();
        issue(accountant, run).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ISSUED"))
                .andExpect(jsonPath("$.elecPrice").value(2500)).andExpect(jsonPath("$.waterPrice").value(10000));
        for (long s : new long[]{a, b, c, d}) {
            assertThat(invoicesOf(s)).singleElement().satisfies(i -> {
                assertThat(i).containsEntry("term_id", fall).containsEntry("utility_run_id", run);
                assertThat(((java.sql.Timestamp) i.get("due_at")).toInstant()).isEqualTo(JAN_2.plus(10, ChronoUnit.DAYS));
            });
        }
        assertThat(money(invoicesOf(c).getFirst().get("amount"))).isEqualByComparingTo("24566");
        assertThat(jdbc.sql("SELECT description FROM invoice_lines WHERE invoice_id = ?").param(invoiceOf(c)).query(String.class)
                .list()).containsExactly("Điện nước kỳ FALL2026 — phòng DOM_A-101 (55/403 đêm)");
        assertThat(count("SELECT count(*) FROM utility_shares WHERE run_id = ? AND invoice_id IS NULL", run)).isZero();
    }

    @Test
    void issue_leaverGetsInvoice() throws Exception {
        issuedFall();
        assertThat(jdbc.sql("SELECT status FROM bookings WHERE student_id = ?").param(c).query(String.class).single())
                .isEqualTo("CHECKED_OUT");
        assertThat(invoicesOf(c)).hasSize(1);
    }

    @Test
    void issue_sendsMailAndInApp() throws Exception {
        long run = previewedFall();
        clearInvocations(mailSender);
        issue(accountant, run).andExpect(status().isOk());
        ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(4)).send(mail.capture());
        assertThat(mail.getAllValues()).allSatisfy(m -> {
            assertThat(m.getSubject()).isEqualTo("Hóa đơn điện nước kỳ FALL2026");
            assertThat(m.getText()).contains("điện nước kỳ FALL2026");
        });
        assertThat(jdbc.sql("SELECT body FROM notifications WHERE title = 'Hóa đơn điện nước kỳ FALL2026'").query(String.class)
                .list()).hasSize(4).allSatisfy(x -> assertThat(x).contains("₫", "Hạn thanh toán"));
    }

    // R5: TC-210
    @Test
    void issueTwice_409() throws Exception {
        long run = issuedFall();
        issue(accountant, run).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_ISSUED"));
        preview(accountant, run).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_ISSUED"));
        assertThat(count("SELECT count(*) FROM invoices WHERE kind = 'UTILITY'")).isEqualTo(4);
    }

    // R5: TC-209
    @Test
    void issueWithoutPreview_422() throws Exception {
        issue(accountant, openFall()).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("PREVIEW_REQUIRED"));
    }

    // R5: TC-104
    @Test
    void editReadingAfterPreview_409() throws Exception {
        long run = previewedFall();
        save(staff, periodOf("2026-12"), room101, "{\"elecCurr\":1300,\"waterCurr\":115}").andExpect(status().isOk());
        issue(accountant, run).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STALE_PREVIEW"));
        assertThat(count("SELECT count(*) FROM invoices WHERE kind = 'UTILITY'")).isZero();
    }

    @Test
    void changeSplitModeAfterPreview_409() throws Exception {
        long run = previewedFall();
        setting(SettingKey.UTILITY_SPLIT_MODE, "EQUAL");
        issue(accountant, run).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STALE_PREVIEW"));
    }

    @Test
    void changeQuotaAfterPreview_409() throws Exception {
        long run = previewedFall();
        termQuota(r4, 250, 12);
        issue(accountant, run).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STALE_PREVIEW"));
    }

    @Test
    void checkOutAfterPreview_409() throws Exception {
        long run = previewedFall();
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_OUT', check_out_date = '2026-12-20' WHERE id = ?").param(bookingD).update();
        issue(accountant, run).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STALE_PREVIEW"));
    }

    @Test
    void changePriceAfterPreview_409() throws Exception {
        long run = previewedFall();
        setting(SettingKey.ELEC_PRICE_PER_KWH, "4000");
        issue(accountant, run).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STALE_PREVIEW"));
    }

    @Test
    void priceChangeAfterIssue_invoicesUnchanged() throws Exception {
        long run = issuedFall();
        setting(SettingKey.ELEC_PRICE_PER_KWH, "9000");
        call(accountant, "GET", RUNS + "/" + run, null).andExpect(jsonPath("$.elecPrice").value(2500));
        assertThat(count("SELECT sum(amount)::bigint FROM invoices WHERE kind = 'UTILITY'")).isEqualTo(180000);
    }

    @Test
    void studentSeesBreakdown_appShape() throws Exception {
        issuedFall();
        call(token(c), "GET", "/me/invoices/" + invoiceOf(c), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.utility", hasSize(1)))
                .andExpect(jsonPath("$.utility[0].room").value("DOM_A-101"))
                .andExpect(jsonPath("$.utility[0].elecUsed").value(260.0))
                .andExpect(jsonPath("$.utility[0].elecQuota").value(200.0))
                .andExpect(jsonPath("$.utility[0].elecExcess").value(60.0))
                .andExpect(jsonPath("$.utility[0].elecPrice").value(2500))
                .andExpect(jsonPath("$.utility[0].waterUsed").value(15.0))
                .andExpect(jsonPath("$.utility[0].waterQuota").value(12.0))
                .andExpect(jsonPath("$.utility[0].waterExcess").value(3.0))
                .andExpect(jsonPath("$.utility[0].waterPrice").value(10000))
                .andExpect(jsonPath("$.utility[0].roomTotal").value(180000))
                .andExpect(jsonPath("$.utility[0].nights").value(55))
                .andExpect(jsonPath("$.utility[0].roomNights").value(403))
                .andExpect(jsonPath("$.utility[0].amount").value(24566));
    }

    @Test
    void legacyMonthlyInvoice_detailStillShown() throws Exception {
        long oct = periodOf("2026-10");
        jdbc.sql("UPDATE utility_periods SET status = 'ISSUED' WHERE id = ?").param(oct).update();
        jdbc.sql("""
                INSERT INTO utility_room_results (period_id, room_id, days, total_nights, elec_used, water_used, elec_quota,
                    water_quota, elec_excess, water_excess, elec_price, water_price, elec_amount, water_amount, total)
                VALUES (?, ?, 31, 124, 260, 16, 200, 16, 60, 0, 3500, 15000, 210000, 0, 210000)""").params(oct, room101).update();
        long invoice = jdbc.sql("""
                        INSERT INTO invoices (student_id, term_id, utility_period_id, kind, amount, status, due_at, created_at)
                        VALUES (?, ?, ?, 'UTILITY', 52500, 'UNPAID', now(), now()) RETURNING id""")
                .params(a, fall, oct).query(Long.class).single();
        jdbc.sql("""
                INSERT INTO utility_shares (period_id, room_id, booking_id, student_id, nights, amount, invoice_id)
                SELECT ?, ?, id, ?, 31, 52500, ? FROM bookings WHERE student_id = ?""").params(oct, room101, a, invoice, a).update();
        call(token(a), "GET", "/me/invoices/" + invoice, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.utility[0].elecQuota").value(200.0))
                .andExpect(jsonPath("$.utility[0].elecPrice").value(3500))
                .andExpect(jsonPath("$.utility[0].nights").value(31))
                .andExpect(jsonPath("$.utility[0].roomNights").value(124))
                .andExpect(jsonPath("$.utility[0].amount").value(52500));
    }

    @Test
    void overpay_excessToRefundQueue() throws Exception {
        issuedFall();
        String code = jdbc.sql("SELECT code FROM invoices WHERE id = ?").param(invoiceOf(c)).query(String.class).single();
        webhook(1, 30000, "CK " + code).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT status FROM invoices WHERE id = ?").param(invoiceOf(c)).query(String.class).single())
                .isEqualTo("PAID");
        assertThat(money(jdbc.sql("SELECT refund_due FROM payment_transactions WHERE invoice_id = ?").param(invoiceOf(c))
                .query(java.math.BigDecimal.class).single())).isEqualByComparingTo("5434");
        call(accountant, "GET", "/admin/refund-queue", null)
                .andExpect(jsonPath("$[?(@.studentCode == 'SE180003')].amount").value(contains(5434)));
    }

    @Test
    void utilityPaidByWebhook_inTwoParts_paid() throws Exception {
        issuedFall();
        String code = jdbc.sql("SELECT code FROM invoices WHERE id = ?").param(invoiceOf(b)).query(String.class).single();
        webhook(1, 1000, "CK " + code).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT status FROM invoices WHERE id = ?").param(invoiceOf(b)).query(String.class).single())
                .isEqualTo("PARTIALLY_PAID");
        webhook(2, 50811, "CK " + code).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT status FROM invoices WHERE id = ?").param(invoiceOf(b)).query(String.class).single())
                .isEqualTo("PAID");
    }

    // R5: TC-105
    @Test
    void staffIssues_403() throws Exception {
        long run = previewedFall();
        issue(staff, run).andExpect(status().isForbidden());
        issue(manager, run).andExpect(status().isForbidden());
        issue(token(a), run).andExpect(status().isForbidden());
    }

    ResultActions webhook(long id, long amount, String content) throws Exception {
        clock.set(Instant.parse("2027-01-05T03:00:00Z"));
        return mvc.perform(post(API + "/payments/webhook/sepay").contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Apikey " + SEPAY_KEY)
                .content("""
                        {"id":%d,"gateway":"MBBank","transactionDate":"2027-01-05 10:00:00","accountNumber":"0000000000",
                         "subAccount":"","code":null,"content":"%s","transferType":"in","description":"","transferAmount":%d,
                         "accumulated":0,"referenceCode":"FT%d"}""".formatted(id, content, amount, id)));
    }
}
