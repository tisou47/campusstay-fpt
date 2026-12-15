package vn.edu.fpt.campusstay.selfservice;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import vn.edu.fpt.campusstay.common.Gender;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Slice 13 end to end, through HTTP only, with the amounts worked out by hand in the plan: FALL 115 days, R4
 * 3,000,000, leave 11/12 (20 days left) at 50% → room refund 260,000; damage set to 300,000; statement 200,000;
 * a UTILITY bill of 80,000 issued while waiting → deposit refund 120,000 at settlement.
 */
class SelfServiceFlowIT extends SelfServiceTestBase {

    @org.springframework.beans.factory.annotation.Autowired vn.edu.fpt.campusstay.jobs.JobRunner jobs;

    static final Instant DEC_11 = Instant.parse("2026-12-11T03:00:00Z");
    static final Instant DEC_12 = Instant.parse("2026-12-12T03:00:00Z");

    // R5: TC-029, TC-143
    @Test
    void wholeLoop() throws Exception {
        setting(vn.edu.fpt.campusstay.settings.SettingKey.REFUND_PERCENT_VOLUNTARY, "50"); // tỷ lệ là cấu hình (lát 23); test giữ số của 50%
        long room = room(r4, "101", Gender.MALE);
        long a = student("SE130001", Gender.MALE);
        long b = student("SE130002", Gender.MALE);
        long booking = booking(a, bed(room, "B1"), fall, "ASSIGNED");
        booking(b, bed(room, "B2"), fall, "CHECKED_IN");
        heldDeposit(a);

        // 1–2: the code is set; A checks in, sees it, and sends an all-OK check-in record.
        call(staff, "PUT", "/admin/rooms/" + room + "/door-code", "{\"code\":\"4821\"}").andExpect(status().isNoContent());
        call(token(a), "POST", "/me/bookings/" + booking + "/check-in", null).andExpect(status().isOk());
        call(token(a), "GET", "/me/door-code", null).andExpect(status().isOk()).andExpect(jsonPath("$.code").value("4821"));
        call(token(a), "POST", "/me/bookings/" + booking + "/inspections",
                withKind(studentRecord(Map.of(), Map.of(), photos(a, booking, "CHECK_IN", 2)), "CHECK_IN"))
                .andExpect(status().isCreated());

        // 3: on 11/12 A checks out, the wardrobe key missing.
        clock.set(DEC_11);
        List<String> overview = photos(a, booking, "CHECK_OUT", 2);
        String key = photo(a, booking, "CHECK_OUT");
        call(token(a), "POST", "/me/bookings/" + booking + "/check-out",
                studentRecord(Map.of("WARDROBE_KEY", "MISSING"), Map.of("WARDROBE_KEY", key), overview))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CHECKOUT_PENDING"));
        call(token(a), "GET", "/me/door-code", null).andExpect(status().isForbidden());

        // 4: the clerk sees the task, adds a damaged desk with a photo, and sets damage to 300,000 with a reason.
        call(staff, "GET", "/admin/tasks", null).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].type", hasItem("ROOM_CHECK")));
        String desk = read(mvc.perform(multipart(API + "/admin/files")
                .file(new MockMultipartFile("file", "desk.jpg", "image/jpeg", jpeg(9))).header("Authorization", staff))
                .andExpect(status().isCreated()), "$.id");
        String keyPhoto = read(mvc.perform(multipart(API + "/admin/files")
                .file(new MockMultipartFile("file", "key.jpg", "image/jpeg", jpeg(10))).header("Authorization", staff))
                .andExpect(status().isCreated()), "$.id");
        call(staff, "POST", "/admin/bookings/" + booking + "/checkout-review",
                "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[],\"itemPhotoIds\":{\"DESK\":[\"%s\"],\"WARDROBE_KEY\":[\"%s\"]},\"damageAmount\":300000,\"damageReason\":\"Giảm do bàn cũ\"}"
                        .formatted(items(Map.of("WARDROBE_KEY", "MISSING", "DESK", "DAMAGED")), desk, keyPhoto))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.review.statement.defaultDamage").value(700000))
                .andExpect(jsonPath("$.review.statement.damageAmount").value(300000))
                .andExpect(jsonPath("$.review.statement.roomRefundAmount").value(260000))
                .andExpect(jsonPath("$.review.statement.unpaidUtilityAmount").value(0))
                .andExpect(jsonPath("$.review.statement.refundAmount").value(0))
                .andExpect(jsonPath("$.review.statement.damageInvoiceAmount").value(300000));

        // 5: the clerk changes the code; B is told, A (no longer staying) is not; the room check is done.
        call(staff, "PUT", "/admin/rooms/" + room + "/door-code", "{\"code\":\"9930\"}").andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM notifications WHERE student_id = ? AND title = 'Mã cửa phòng đã đổi'", b))
                .isEqualTo(2);
        assertThat(count("SELECT count(*) FROM notifications WHERE student_id = ? AND title = 'Mã cửa phòng đã đổi'", a))
                .isZero();
        assertThat(jdbc.sql("SELECT status FROM staff_tasks WHERE type = 'ROOM_CHECK' AND booking_id = ?").param(booking)
                .query(String.class).single()).isEqualTo("DONE");

        // 6: an 80,000 utility bill arrives while A waits; A accepts on 12/12 and the settlement is recomputed.
        long utility = jdbc.sql("""
                        INSERT INTO invoices (student_id, term_id, kind, amount, paid_amount, status, due_at, created_at)
                        VALUES (?, ?, 'UTILITY', 80000, 0, 'UNPAID', ?, ?) RETURNING id""")
                .params(a, fall, ts(DEC_12.plusSeconds(7 * 86_400)), ts(DEC_11)).query(Long.class).single();
        clock.set(DEC_12);
        call(token(a), "GET", "/me/bookings/" + booking + "/settlement", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.statement.refundAmount").value(0));
        call(token(a), "POST", "/me/bookings/" + booking + "/settlement/accept", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingStatus").value("CHECKED_OUT"));
        Map<String, Object> s = jdbc.sql("""
                        SELECT deposit_amount, damage_amount, unpaid_utility_amount, room_refund_amount, refund_amount,
                               damage_invoice_id, note FROM checkout_settlements WHERE booking_id = ?""")
                .param(booking).query().singleRow();
        assertThat(money(s.get("deposit_amount"))).isEqualByComparingTo("0");
        assertThat(money(s.get("damage_amount"))).isEqualByComparingTo("300000");
        assertThat(money(s.get("unpaid_utility_amount"))).isEqualByComparingTo("0");
        assertThat(money(s.get("room_refund_amount"))).isEqualByComparingTo("260000");
        assertThat(money(s.get("refund_amount"))).isEqualByComparingTo("0");
        assertThat(s.get("damage_invoice_id")).isNotNull();
        assertThat((String) s.get("note")).contains("Giảm do bàn cũ").doesNotContain("Bảng kê thay đổi"); // the utility bill stays its own debt (lát 23)
        assertThat(refunds(a)).extracting(r -> r.get("kind") + " " + money(r.get("amount")).toBigInteger())
                .containsExactly("ROOM_FEE 260000");
        assertThat(jdbc.sql("SELECT status FROM invoices WHERE id = ?").param(utility).query(String.class).single())
                .isEqualTo("UNPAID");
        assertThat(jdbc.sql("SELECT status FROM deposits WHERE student_id = ?").param(a).query(String.class).single())
                .isEqualTo("HELD");
        assertThat(jdbc.sql("SELECT check_out_date FROM bookings WHERE id = ?").param(booking).query(LocalDate.class).single())
                .isEqualTo("2026-12-11");
        String notes = call(token(a), "GET", "/me/notifications", null).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();
        assertThat(notes).contains("Bảng kê").contains("Đã quyết toán");

        // 7: once only; the audit trail in order, never the code itself.
        call(token(a), "POST", "/me/bookings/" + booking + "/settlement/accept", null).andExpect(status().isConflict());
        assertEveryPhotoAudited();
        assertThat(jdbc.sql("SELECT action FROM audit_log WHERE action <> 'PHOTO_STORE' ORDER BY id").query(String.class).list()).containsExactly(
                "DOOR_CODE_SET", "DOOR_CODE_VIEW", "INSPECTION_SUBMIT", "INSPECTION_SUBMIT", "SELF_CHECKOUT",
                "CHECKOUT_REVIEW_CONFIRM", "DOOR_CODE_SET", "SETTLEMENT");
        List<String> rows = jdbc.sql("""
                        SELECT coalesce(before_state::text, '') || coalesce(after_state::text, '') || coalesce(reason, '')
                        FROM audit_log WHERE action <> 'PHOTO_STORE' -- a hash may hold those four digits by chance
                        """).query(String.class).list();
        assertThat(rows).noneMatch(r -> r.contains("4821") || r.contains("9930"));
    }

    void assertEveryPhotoAudited() {
        assertThat(count("SELECT count(*) FROM uploaded_files")).isPositive()
                .isEqualTo(count("""
                        SELECT count(*) FROM uploaded_files f JOIN audit_log a ON a.action = 'PHOTO_STORE'
                            AND a.target_id = f.id::text AND a.after_state->>'sha256' = f.sha256"""))
                .isEqualTo(count("SELECT count(*) FROM audit_log WHERE action = 'PHOTO_STORE'"));
    }

    /**
     * Slice 14 variant (a), amounts by hand in the plan: AIR_CON (8,000,000) broken in a room of A, B, C → 2,667,000
     * / 2,667,000 / 2,666,000; B disputes; the manager reduces to 6,000,000 → 2,000,000 each; A's deposit 500,000
     * leaves a DAMAGE invoice of 1,500,000; room refund 260,000.
     */
    /**
     * Slice 14 variant (b), the plan's hand-worked amounts: grace ends 00:00 02/01/2027; leaving 05/01 = 3 days ×
     * 26,000 × 1.5 = 117,000; damage set to 450,000 leaves 50,000 of the deposit for it → OVERSTAY invoice 67,000, no refund.
     */
    @Test
    void overstayWithDebt() throws Exception {
        long room = room(r4, "101", Gender.MALE);
        long a = student("SE130001", Gender.MALE);
        long booking = booking(a, bed(room, "B1"), fall, "ASSIGNED");
        heldDeposit(a);
        call(token(a), "POST", "/me/bookings/" + booking + "/check-in", null).andExpect(status().isOk());
        call(token(a), "POST", "/me/bookings/" + booking + "/inspections",
                withKind(studentRecord(Map.of(), Map.of(), photos(a, booking, "CHECK_IN", 2)), "CHECK_IN"))
                .andExpect(status().isCreated());

        // The grace ends on the minute.
        clock.set(Instant.parse("2027-01-01T16:59:59Z"));
        jobs.tick(clock.instant(), true);
        assertThat(bookingStatus(booking)).isEqualTo("CHECKED_IN");
        clock.set(Instant.parse("2027-01-01T17:00:00Z"));
        jobs.tick(clock.instant(), true);
        assertThat(bookingStatus(booking)).isEqualTo("OVERSTAY");
        call(staff, "GET", "/admin/tasks", null).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].type", hasItem("OVERSTAY_CONTACT")));
        assertThat(count("SELECT count(*) FROM notifications WHERE student_id = ? AND title = 'Bạn đang ở quá hạn trả phòng'", a))
                .isEqualTo(1);

        clock.set(Instant.parse("2027-01-05T03:00:00Z"));
        call(token(a), "POST", "/me/bookings/" + booking + "/check-out",
                studentRecord(Map.of(), Map.of(), photos(a, booking, "CHECK_OUT", 2))).andExpect(status().isOk());
        call(staff, "POST", "/admin/bookings/" + booking + "/checkout-review",
                "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[],\"damageAmount\":450000,\"damageReason\":\"Tường bẩn, phải sơn lại toàn bộ\"}"
                        .formatted(allOk()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.review.statement.overstayDays").value(3))
                .andExpect(jsonPath("$.review.statement.overstayAmount").value(117000))
                .andExpect(jsonPath("$.review.statement.overstayInvoiceAmount").value(117000))
                .andExpect(jsonPath("$.review.statement.refundAmount").value(0))
                .andExpect(jsonPath("$.review.statement.roomRefundAmount").value(0));
        call(token(a), "POST", "/me/bookings/" + booking + "/settlement/accept", null).andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM invoices WHERE student_id = ? AND kind = 'OVERSTAY' AND amount = 117000", a))
                .isEqualTo(1);
        assertThat(count("SELECT count(*) FROM refunds WHERE student_id = ?", a)).isZero();
        call(token(a), "GET", "/me/bookings/" + booking + "/refund-progress", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.statement.overstayAmount").value(117000));
    }

    @Test
    void sharedDamageDisputedAndReduced() throws Exception {
        setting(vn.edu.fpt.campusstay.settings.SettingKey.REFUND_PERCENT_VOLUNTARY, "50"); // tỷ lệ là cấu hình (lát 23); test giữ số của 50%
        long room = room(r4, "101", Gender.MALE);
        long[] students = {student("SE130001", Gender.MALE), student("SE130002", Gender.MALE), student("SE130003", Gender.MALE)};
        long[] bookings = new long[3];
        for (int i = 0; i < 3; i++) {
            bookings[i] = booking(students[i], bed(room, "B" + (i + 1)), fall, "ASSIGNED");
            heldDeposit(students[i]);
            call(token(students[i]), "POST", "/me/bookings/" + bookings[i] + "/check-in", null).andExpect(status().isOk());
            call(token(students[i]), "POST", "/me/bookings/" + bookings[i] + "/inspections",
                    withKind(studentRecord(Map.of(), Map.of(), photos(students[i], bookings[i], "CHECK_IN", 2)), "CHECK_IN"))
                    .andExpect(status().isCreated());
        }
        long a = students[0];
        long b = students[1];
        long c = students[2];
        long ba = bookings[0];

        // A leaves on 11/12 with the air-con broken; the clerk confirms.
        clock.set(DEC_11);
        String airCon = photo(a, ba, "CHECK_OUT");
        call(token(a), "POST", "/me/bookings/" + ba + "/check-out",
                studentRecord(Map.of("AIR_CON", "DAMAGED"), Map.of("AIR_CON", airCon), photos(a, ba, "CHECK_OUT", 2)))
                .andExpect(status().isOk());
        call(staff, "POST", "/admin/bookings/" + ba + "/checkout-review",
                "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[]}".formatted(items(Map.of("AIR_CON", "DAMAGED")))).andExpect(status().isOk())
                .andExpect(jsonPath("$.review.statement.roomRefundAmount").value(260000))
                .andExpect(jsonPath("$.review.statement.damageAmount").value(2667000))
                .andExpect(jsonPath("$.review.statement.refundAmount").value(0))
                .andExpect(jsonPath("$.review.statement.damageInvoiceAmount").value(2667000));

        // B disputes through B's own booking; the manager compares the photos and reduces to 6,000,000.
        clock.set(DEC_12);
        call(token(b), "POST", "/me/bookings/" + bookings[1] + "/settlement/dispute",
                "{\"reason\":\"Điều hòa đã kêu to từ đầu kỳ, không phải lỗi của tôi\"}").andExpect(status().isCreated());
        long charge = ((Number) read(call(manager, "GET", "/admin/bookings/" + ba + "/dispute", null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.photos['" + airCon + "'].sha256").value(sha(jpeg(1)))),
                "$.charges[0].id")).longValue();
        call(manager, "POST", "/admin/bookings/" + ba + "/dispute/decision",
                "{\"charges\":[{\"chargeId\":%d,\"action\":\"REDUCE\",\"amount\":6000000,\"reason\":\"Điều hòa đã cũ\"}]}"
                        .formatted(charge))
                .andExpect(status().isOk()).andExpect(jsonPath("$.bookingStatus").value("CHECKED_OUT"));

        Map<String, Object> s = jdbc.sql("""
                        SELECT deposit_amount, damage_amount, room_refund_amount, refund_amount, damage_invoice_id
                        FROM checkout_settlements WHERE booking_id = ?""").param(ba).query().singleRow();
        assertThat(money(s.get("damage_amount"))).isEqualByComparingTo("2000000");
        assertThat(money(s.get("room_refund_amount"))).isEqualByComparingTo("260000");
        assertThat(money(s.get("refund_amount"))).isEqualByComparingTo("0");
        assertThat(jdbc.sql("SELECT amount FROM invoices WHERE id = ?").param(s.get("damage_invoice_id"))
                .query(BigDecimal.class).single()).isEqualByComparingTo("2000000"); // in full, no deposit (lát 23)
        for (long roommate : new long[] {b, c}) {
            assertThat(jdbc.sql("""
                            SELECT i.amount || ' ' || l.description FROM invoices i JOIN invoice_lines l ON l.invoice_id = i.id
                            WHERE i.student_id = ? AND i.kind = 'DAMAGE'""").param(roommate).query(String.class).single())
                    .startsWith("2000000 ").contains("Điều hòa").contains("DOM_A-101").contains("11/12/2026");
        }
        assertThat(jdbc.sql("SELECT status FROM damage_charges").query(String.class).single()).isEqualTo("ISSUED");
        assertThat(count("SELECT count(*) FROM checkout_settlements")).isEqualTo(1);
        assertEveryPhotoAudited();
        assertThat(jdbc.sql("SELECT action FROM audit_log WHERE action <> 'PHOTO_STORE' ORDER BY id").query(String.class).list()).containsExactly(
                "INSPECTION_SUBMIT", "INSPECTION_SUBMIT", "INSPECTION_SUBMIT", "INSPECTION_SUBMIT", "SELF_CHECKOUT",
                "CHECKOUT_REVIEW_CONFIRM", "DAMAGE_CHARGE_CREATE", "DISPUTE", "DISPUTE_DECISION", "SETTLEMENT");
    }
}
