package vn.edu.fpt.campusstay.operations;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.edu.fpt.campusstay.common.Gender;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec slice 9 §6 items 2, 4, 5 (deferred minors of slices 7–8), each reproduced before the fix. */
class SettlementMinorsIT extends OperationsTestBase {

    static final Instant LAST_DAY = Instant.parse("2026-12-31T03:00:00Z");

    @Autowired StayService stays;

    long student;
    long booking;

    @BeforeEach
    void setUp() {
        student = student("SE180001", Gender.MALE);
        booking = booking(student, bed(room(r4, "101", Gender.MALE), "B1"), fall, "CHECKED_IN");
        heldDeposit(student);
        jdbc.sql("""
                        INSERT INTO inspection_records (booking_id, kind, items, created_at)
                        SELECT ?, 'CHECK_IN', jsonb_agg(jsonb_build_object('code', code, 'name', name, 'damagePrice', damage_price,
                                                                          'condition', 'OK')), now()
                        FROM inspection_items""").param(booking).update();
        clock.set(LAST_DAY);
    }

    long openInvoice(String kind, long amount, String note) {
        long id = jdbc.sql("""
                        INSERT INTO invoices (student_id, term_id, booking_id, kind, amount, paid_amount, status, due_at, created_at, note)
                        VALUES (?, ?, ?, ?, ?, 0, 'UNPAID', now(), now(), ?) RETURNING id""")
                .params(student, fall, booking, kind, amount, note).query(Long.class).single();
        jdbc.sql("INSERT INTO invoice_lines (invoice_id, line_type, description, amount) VALUES (?, ?, 'x', ?)")
                .params(id, kind, amount).update();
        return id;
    }

    Map<String, Object> invoice(long id) {
        return jdbc.sql("SELECT status, note FROM invoices WHERE id = ?").param(id).query().singleRow();
    }

    String depositReason() {
        return jdbc.sql("SELECT reason FROM refunds WHERE student_id = ? AND kind = 'DEPOSIT'").param(student)
                .query(String.class).single();
    }

    String checkOut(Map<String, String> conditions) throws Exception {
        return call(staff, "POST", "/admin/bookings/" + booking + "/check-out",
                "{\"items\":%s,\"photoIds\":[]}".formatted(items(conditions))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void unpaidRoomDiffDeductedFromDeposit() throws Exception {
        long diff = openInvoice("ROOM_DIFF", 300_000, null);
        call(staff, "POST", "/admin/bookings/" + booking + "/check-out", "{\"items\":%s,\"photoIds\":[]}".formatted(allOk()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unpaidUtilityAmount").value(300_000))
                .andExpect(jsonPath("$.refundAmount").value(200_000));
        assertThat(invoice(diff)).containsEntry("status", "PAID");
        assertThat(depositReason()).isEqualTo("Hoàn cọc sau khi trừ nợ điện nước/chênh lệch giá chưa trả");
    }

    @Test
    void nothingDeducted_reasonSaysSo() throws Exception {
        checkOut(Map.of());
        assertThat(depositReason()).isEqualTo("Hoàn cọc");
    }

    @Test
    void damageOnly_reasonNamesDamageOnly() throws Exception {
        checkOut(Map.of("CEILING_LIGHT", "MISSING"));
        assertThat(depositReason()).isEqualTo("Hoàn cọc sau khi trừ hư hỏng");
    }

    @Test
    void damageAndUtility_reasonNamesBoth_noteAppended() throws Exception {
        long utility = openInvoice("UTILITY", 50_000, "Ghi chú cũ");
        checkOut(Map.of("CEILING_LIGHT", "MISSING"));
        assertThat(depositReason()).isEqualTo("Hoàn cọc sau khi trừ hư hỏng và nợ điện nước/chênh lệch giá chưa trả");
        assertThat(invoice(utility)).containsEntry("status", "PAID")
                .containsEntry("note", "Ghi chú cũ. Trừ vào cọc khi trả phòng");
    }

    @Test
    void noShowWithoutDebt_reasonHasNoDeduction() {
        long other = student("SE180002", Gender.MALE);
        long assigned = booking(other, bed(room(r4, "102", Gender.MALE), "B1"), spring, "ASSIGNED");
        heldDeposit(other);
        stays.noShow(assigned);
        assertThat(jdbc.sql("SELECT reason FROM refunds WHERE student_id = ? AND kind = 'DEPOSIT'").param(other)
                .query(String.class).single()).isEqualTo("Không đến nhận phòng: hoàn cọc");
    }
}
