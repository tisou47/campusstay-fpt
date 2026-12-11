package vn.edu.fpt.campusstay.selfservice;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import vn.edu.fpt.campusstay.common.Gender;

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

    static final Instant DEC_11 = Instant.parse("2026-12-11T03:00:00Z");
    static final Instant DEC_12 = Instant.parse("2026-12-12T03:00:00Z");

    @Test
    void wholeLoop() throws Exception {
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
        call(staff, "POST", "/admin/bookings/" + booking + "/checkout-review",
                "{\"items\":%s,\"photoIds\":[\"%s\"],\"damageAmount\":300000,\"damageReason\":\"Giảm do bàn cũ\"}"
                        .formatted(items(Map.of("WARDROBE_KEY", "MISSING", "DESK", "DAMAGED")), desk))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.review.statement.defaultDamage").value(700000))
                .andExpect(jsonPath("$.review.statement.damageAmount").value(300000))
                .andExpect(jsonPath("$.review.statement.roomRefundAmount").value(260000))
                .andExpect(jsonPath("$.review.statement.unpaidUtilityAmount").value(0))
                .andExpect(jsonPath("$.review.statement.refundAmount").value(200000))
                .andExpect(jsonPath("$.review.statement.damageInvoiceAmount").value(0));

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
                .andExpect(jsonPath("$.statement.refundAmount").value(200000));
        call(token(a), "POST", "/me/bookings/" + booking + "/settlement/accept", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingStatus").value("CHECKED_OUT"));
        Map<String, Object> s = jdbc.sql("""
                        SELECT deposit_amount, damage_amount, unpaid_utility_amount, room_refund_amount, refund_amount,
                               damage_invoice_id, note FROM checkout_settlements WHERE booking_id = ?""")
                .param(booking).query().singleRow();
        assertThat(money(s.get("deposit_amount"))).isEqualByComparingTo("500000");
        assertThat(money(s.get("damage_amount"))).isEqualByComparingTo("300000");
        assertThat(money(s.get("unpaid_utility_amount"))).isEqualByComparingTo("80000");
        assertThat(money(s.get("room_refund_amount"))).isEqualByComparingTo("260000");
        assertThat(money(s.get("refund_amount"))).isEqualByComparingTo("120000");
        assertThat(s.get("damage_invoice_id")).isNull();
        assertThat((String) s.get("note")).contains("Bảng kê thay đổi").contains("80.000");
        assertThat(refunds(a)).extracting(r -> r.get("kind") + " " + money(r.get("amount")).toBigInteger())
                .containsExactly("ROOM_FEE 260000", "DEPOSIT 120000");
        assertThat(jdbc.sql("SELECT status FROM invoices WHERE id = ?").param(utility).query(String.class).single())
                .isEqualTo("PAID");
        assertThat(jdbc.sql("SELECT status FROM deposits WHERE student_id = ?").param(a).query(String.class).single())
                .isEqualTo("SETTLED");
        assertThat(jdbc.sql("SELECT check_out_date FROM bookings WHERE id = ?").param(booking).query(LocalDate.class).single())
                .isEqualTo("2026-12-11");
        String notes = call(token(a), "GET", "/me/notifications", null).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();
        assertThat(notes).contains("Bảng kê").contains("Đã quyết toán");

        // 7: once only; the audit trail in order, never the code itself.
        call(token(a), "POST", "/me/bookings/" + booking + "/settlement/accept", null).andExpect(status().isConflict());
        assertThat(jdbc.sql("SELECT action FROM audit_log ORDER BY id").query(String.class).list()).containsExactly(
                "DOOR_CODE_SET", "DOOR_CODE_VIEW", "INSPECTION_SUBMIT", "INSPECTION_SUBMIT", "SELF_CHECKOUT",
                "CHECKOUT_REVIEW_CONFIRM", "DOOR_CODE_SET", "SETTLEMENT");
        List<String> rows = jdbc.sql("""
                        SELECT coalesce(before_state::text, '') || coalesce(after_state::text, '') || coalesce(reason, '')
                        FROM audit_log""").query(String.class).list();
        assertThat(rows).noneMatch(r -> r.contains("4821") || r.contains("9930"));
    }
}
