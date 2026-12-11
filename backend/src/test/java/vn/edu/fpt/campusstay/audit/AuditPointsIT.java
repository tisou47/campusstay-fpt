package vn.edu.fpt.campusstay.audit;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Slice 15 spec 4.2, 4.3 (BA 8.1 A): the actions on money, catalog, prices and the front desk that slices 13–14 did not log. */
class AuditPointsIT extends OperationsTestBase {

    record Row(String targetType, String targetId, String actorRoles, String before, String after, String reason) {}

    Row only(String action) {
        return jdbc.sql("""
                        SELECT target_type, target_id, actor_roles, before_state::text AS before, after_state::text AS after, reason
                        FROM audit_log WHERE action = ?""").param(action).query(Row.class).single();
    }

    long none() {
        return count("SELECT count(*) FROM audit_log");
    }

    static long num(String json, String path) {
        return ((Number) JsonPath.read(json, path)).longValue();
    }

    long transaction(String result, long amount, long refundDue) {
        return jdbc.sql("""
                        INSERT INTO payment_transactions (gateway, gateway_tx_id, amount, content, received_at, result, refund_due, created_at)
                        VALUES ('SEPAY', ?, ?, 'ck', now(), ?, ?, now()) RETURNING id""")
                .params("T" + System.nanoTime(), amount, result, refundDue).query(Long.class).single();
    }

    @Test
    void matchAudited() throws Exception {
        long s = student("SE180001", Gender.MALE);
        long invoice = jdbc.sql("""
                        INSERT INTO invoices (student_id, term_id, kind, amount, paid_amount, status, due_at, created_at)
                        VALUES (?, ?, 'UTILITY', 80000, 0, 'UNPAID', now(), now()) RETURNING id""")
                .params(s, fall).query(Long.class).single();
        long tx = transaction("UNMATCHED", 80_000, 0);
        call(accountant, "POST", "/admin/payments/transactions/" + tx + "/match", "{\"invoiceId\":" + invoice + "}")
                .andExpect(status().isOk());
        Row r = only("TRANSACTION_MATCH");
        assertThat(r.targetType() + r.targetId()).isEqualTo("TRANSACTION" + tx);
        assertThat(r.actorRoles()).isEqualTo("ACCOUNTANT");
        assertThat((String) JsonPath.read(r.before(), "$.result")).isEqualTo("UNMATCHED");
        assertThat((String) JsonPath.read(r.after(), "$.result")).isEqualTo("MATCHED");
        assertThat(num(r.after(), "$.invoiceId")).isEqualTo(invoice);
    }

    @Test
    void transactionRefundAudited() throws Exception {
        long tx = transaction("OVERPAID", 1_000_000, 200_000);
        String body = "{\"refundedOn\":\"2026-12-09\",\"reference\":\"FT9\"}";
        call(accountant, "POST", "/admin/payments/transactions/" + tx + "/refund", body).andExpect(status().isOk());
        Row r = only("TRANSACTION_REFUND_MARKED");
        assertThat(r.targetType() + r.targetId()).isEqualTo("TRANSACTION" + tx);
        assertThat(num(r.after(), "$.amount")).isEqualTo(200_000);
        assertThat((String) JsonPath.read(r.after(), "$.refundedOn")).isEqualTo("2026-12-09");
        assertThat((String) JsonPath.read(r.after(), "$.reference")).isEqualTo("FT9");
        call(accountant, "POST", "/admin/payments/transactions/" + tx + "/refund", body).andExpect(status().isUnprocessableContent());
        assertThat(none()).isEqualTo(1);
    }

    ResultActions item(String method, String path, String code, long price) throws Exception {
        return call(manager, method, "/admin/inspection-items" + path, """
                {"code":"%s","name":"Bàn","sortOrder":2,"damagePrice":%d,"scope":"PERSONAL","category":"Nội thất"}"""
                .formatted(code, price));
    }

    @Test
    void itemCreateUpdateDeleteAudited() throws Exception {
        long id = id(item("POST", "", "LAMP_2", 600_000).andExpect(status().isCreated()));
        item("PUT", "/" + id, "LAMP_2", 700_000).andExpect(status().isOk());
        call(manager, "DELETE", "/admin/inspection-items/" + id, null).andExpect(status().is2xxSuccessful());

        Row created = only("INSPECTION_ITEM_CREATE");
        assertThat(created.targetType() + created.targetId()).isEqualTo("INSPECTION_ITEM" + id);
        assertThat(created.before()).isNull();
        assertThat(num(created.after(), "$.damagePrice")).isEqualTo(600_000);
        Row updated = only("INSPECTION_ITEM_UPDATE");
        assertThat(num(updated.before(), "$.damagePrice")).isEqualTo(600_000);
        assertThat(num(updated.after(), "$.damagePrice")).isEqualTo(700_000);
        Row deleted = only("INSPECTION_ITEM_DELETE");
        assertThat((String) JsonPath.read(deleted.before(), "$.code")).isEqualTo("LAMP_2");
        assertThat(deleted.after()).isNull();
        assertThat(deleted.actorRoles()).isEqualTo("DORM_MANAGER");
    }

    @Test
    void itemUpdateRejectedLeavesNothing() throws Exception {
        long desk = jdbc.sql("SELECT id FROM inspection_items WHERE code = 'DESK'").query(Long.class).single();
        item("PUT", "/" + desk, "BED", 1).andExpect(status().isConflict());
        item("POST", "", "BED", 1).andExpect(status().isConflict());
        assertThat(none()).isZero();
    }

    ResultActions prices(long r4Price, long r2Price) throws Exception {
        return call(manager, "PUT", "/admin/terms/" + spring + "/prices",
                "[{\"roomTypeId\":%d,\"price\":%d},{\"roomTypeId\":%d,\"price\":%d}]".formatted(r4, r4Price, r2, r2Price));
    }

    @Test
    void priceChangeLogsOnlyChangedTypes() throws Exception {
        prices(3_000_000, 4_500_000).andExpect(status().isOk());
        Row r = only("TERM_PRICE_UPDATE");
        assertThat(r.targetType() + r.targetId()).isEqualTo("TERM" + spring);
        assertThat(r.before()).isEqualTo("{\"R2\": 4200000}");
        assertThat(r.after()).isEqualTo("{\"R2\": 4500000}");
        assertThat(r.reason()).isNull();
    }

    @Test
    void samePriceLogsNothing() throws Exception {
        prices(3_000_000, 4_200_000).andExpect(status().isOk());
        assertThat(none()).isZero();
    }

    @Test
    void copyPricesAudited() throws Exception {
        jdbc.sql("DELETE FROM term_room_prices WHERE term_id = ? AND room_type_id = ?").params(spring, r2).update();
        jdbc.sql("UPDATE term_room_prices SET price = 3100000 WHERE term_id = ?").param(spring).update();
        call(manager, "POST", "/admin/terms/" + spring + "/prices/copy-from/" + fall, null).andExpect(status().isOk());
        Row r = only("TERM_PRICE_UPDATE");
        assertThat(r.targetId()).isEqualTo(String.valueOf(spring));
        assertThat(num(r.before(), "$.R4")).isEqualTo(3_100_000);
        assertThat((Object) JsonPath.read(r.before(), "$.R2")).isNull();
        assertThat(num(r.after(), "$.R4")).isEqualTo(3_000_000);
        assertThat(num(r.after(), "$.R2")).isEqualTo(4_200_000);
        assertThat(r.reason()).isEqualTo("Chép giá từ kỳ FALL2026");
    }

    @Test
    void staffCheckInAudited() throws Exception {
        long b = booking(student("SE180001", Gender.MALE), bed(room(r4, "101", Gender.MALE), "B1"), fall, "ASSIGNED");
        checkIn(staff, b, allOk(), null).andExpect(status().isOk());
        Row r = only("STAFF_CHECKIN");
        assertThat(r.targetType() + r.targetId()).isEqualTo("BOOKING" + b);
        assertThat(r.actorRoles()).isEqualTo("DORM_STAFF");
        assertThat((String) JsonPath.read(r.before(), "$.status")).isEqualTo("ASSIGNED");
        assertThat((String) JsonPath.read(r.after(), "$.status")).isEqualTo("CHECKED_IN");
        assertThat(num(r.after(), "$.photos")).isZero();
        assertThat(num(r.after(), "$.inspectionId"))
                .isEqualTo(jdbc.sql("SELECT id FROM inspection_records WHERE booking_id = ?").param(b).query(Long.class).single());
    }

    @Test
    void selfCheckInNotStaffCheckIn() throws Exception {
        long s = student("SE180001", Gender.MALE);
        long b = booking(s, bed(room(r4, "101", Gender.MALE), "B1"), fall, "ASSIGNED");
        call(token(s), "POST", "/me/bookings/" + b + "/check-in", null).andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'STAFF_CHECKIN'")).isZero();
    }

    @Test
    void transferAudited() throws Exception {
        long from = bed(room(r4, "101", Gender.MALE), "B1");
        long to = bed(room(r2, "201", Gender.MALE), "B2");
        long b = booking(student("SE180001", Gender.MALE), from, fall, "ASSIGNED");
        String result = call(manager, "POST", "/admin/bookings/" + b + "/transfer",
                "{\"bedSpaceId\":" + to + ",\"reason\":\" Xin đổi phòng \"}").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Row r = only("ROOM_TRANSFER");
        assertThat(r.targetType() + r.targetId()).isEqualTo("BOOKING" + b);
        assertThat(num(r.before(), "$.bedSpaceId")).isEqualTo(from);
        assertThat((String) JsonPath.read(r.before(), "$.status")).isEqualTo("ASSIGNED");
        assertThat(num(r.after(), "$.bedSpaceId")).isEqualTo(to);
        assertThat(num(r.after(), "$.bookingId")).isEqualTo(num(result, "$.booking.id"));
        assertThat(num(r.after(), "$.diff")).isEqualTo(num(result, "$.diff"));
        assertThat(r.reason()).isEqualTo("Xin đổi phòng");
    }
}
