package vn.edu.fpt.campusstay.selfservice;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.jobs.JobRunner;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Slice 14 spec 5.2–5.3, plan variant (b): FALL 07/09–31/12/2026 (115 days), R4 3,000,000 → 26,000 a day; grace ends
 * 00:00 02/01/2027; rate 1.5. Leaving 05/01 = 3 days = 117,000; leaving 03/01 = 1 day = 39,000.
 */
class OverstaySettlementIT extends SelfServiceTestBase {

    static final Instant JAN_3 = Instant.parse("2027-01-03T03:00:00Z");
    static final Instant JAN_5 = Instant.parse("2027-01-05T03:00:00Z");
    static final String REASON = "Sinh viên đã chuyển đồ đi, không liên lạc được";

    @Autowired JobRunner jobs;

    long room;
    long a;
    long ba;

    @BeforeEach
    void overstaying() {
        room = room(r4, "101", Gender.MALE);
        a = student("SE160001", Gender.MALE);
        ba = booking(a, bed(room, "B1"), fall, "CHECKED_IN");
        heldDeposit(a);
        checkInRecord(ba);
        // checkInRecord stamps the database's real now(); keep it before the business clock
        jdbc.sql("UPDATE inspection_records SET created_at = ?").param(ts(NOW)).update();
        clock.set(Instant.parse("2027-01-01T17:00:00Z"));
        jobs.tick(clock.instant(), true);
        assertThat(openContactTasks()).isEqualTo(1);
        assertThat(bookingStatus(ba)).isEqualTo("OVERSTAY");
    }

    void leaveOn(Instant day) throws Exception {
        clock.set(day);
        call(token(a), "POST", "/me/bookings/" + ba + "/check-out",
                studentRecord(Map.of(), Map.of(), photos(a, ba, "CHECK_OUT", 2))).andExpect(status().isOk());
        assertThat(openContactTasks()).as("the contact task ends when the student leaves").isZero();
    }

    long openContactTasks() {
        return count("SELECT count(*) FROM staff_tasks WHERE type = 'OVERSTAY_CONTACT' AND status = 'OPEN'");
    }

    String review(String extra) throws Exception {
        return body(call(staff, "POST", "/admin/bookings/" + ba + "/checkout-review",
                "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[]%s}".formatted(allOk(), extra)).andExpect(status().isOk()));
    }

    String accept() throws Exception {
        var r = call(token(a), "POST", "/me/bookings/" + ba + "/settlement/accept", null).andReturn().getResponse();
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
        return r.getContentAsString();
    }

    static String body(org.springframework.test.web.servlet.ResultActions r) throws Exception {
        return r.andReturn().getResponse().getContentAsString();
    }

    String staffPhoto() throws Exception {
        return JsonPath.read(body(mvc.perform(multipart(API + "/admin/files")
                .file(new MockMultipartFile("file", "a.jpg", "image/jpeg", jpeg(7))).header("Authorization", staff))
                .andExpect(status().isCreated())), "$.id");
    }

    long invoices(String kind) {
        return count("SELECT count(*) FROM invoices WHERE kind = ?", kind);
    }

    /** Variant (b): damage 450,000 by hand; 50,000 of the deposit pays part of the 117,000 overstay; 67,000 invoiced. */
    @Test
    void depositPaysDamageThenOverstay() throws Exception {
        leaveOn(JAN_5);
        String detail = review(",\"damageAmount\":450000,\"damageReason\":\"Tường bẩn, phải sơn lại toàn bộ\"");
        assertThat(((Number) JsonPath.read(detail, "$.review.statement.overstayDays")).longValue()).isEqualTo(3);
        assertThat(((Number) JsonPath.read(detail, "$.review.statement.overstayAmount")).longValue()).isEqualTo(117_000);
        String done = accept();
        assertThat(((Number) JsonPath.read(done, "$.damageAmount")).longValue()).isEqualTo(450_000);
        assertThat(((Number) JsonPath.read(done, "$.overstayAmount")).longValue()).isEqualTo(117_000);
        assertThat(((Number) JsonPath.read(done, "$.overstayInvoiceAmount")).longValue()).isEqualTo(67_000);
        assertThat(((Number) JsonPath.read(done, "$.damageInvoiceAmount")).longValue()).isZero();
        assertThat(((Number) JsonPath.read(done, "$.refundAmount")).longValue()).isZero();
        assertThat(((Number) JsonPath.read(done, "$.roomRefundAmount")).longValue()).isZero();
        long invoice = ((Number) JsonPath.read(done, "$.overstayInvoiceId")).longValue();
        assertThat(jdbc.sql("SELECT kind || ':' || amount FROM invoices WHERE id = ?").param(invoice).query(String.class).single())
                .isEqualTo("OVERSTAY:67000");
        call(manager, "GET", "/dashboard/debts?kind=OVERSTAY", null).andExpect(status().isOk());
    }

    @Test
    void depositCoversOverstay() throws Exception {
        leaveOn(JAN_3);
        review("");
        String done = accept();
        assertThat(((Number) JsonPath.read(done, "$.overstayAmount")).longValue()).isEqualTo(39_000);
        assertThat(((Number) JsonPath.read(done, "$.refundAmount")).longValue()).isEqualTo(461_000);
        assertThat(invoices("OVERSTAY")).isZero();
        assertThat(jdbc.sql("SELECT reason FROM refunds WHERE kind = 'DEPOSIT'").query(String.class).single())
                .isEqualTo("Hoàn cọc sau khi trừ tiền ở quá hạn");
    }

    @Test
    void continuingStudentGetsTheWholeOverstayInvoiced() throws Exception {
        booking(a, bed(room, "B2"), spring, "ASSIGNED");
        leaveOn(JAN_3);
        review("");
        String done = accept();
        assertThat(((Number) JsonPath.read(done, "$.overstayInvoiceAmount")).longValue()).isEqualTo(39_000);
        assertThat(invoices("OVERSTAY")).isEqualTo(1);
    }

    @Test
    void staffCheckOutNeedsPhotoAndReason() throws Exception {
        clock.set(JAN_3);
        String path = "/admin/bookings/" + ba + "/check-out";
        call(staff, "POST", path, "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[],\"note\":\"%s\"}".formatted(allOk(), REASON))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("PHOTO_REQUIRED"));
        String photo = staffPhoto();
        call(staff, "POST", path, "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[\"%s\"],\"note\":\"Đã đi\"}".formatted(allOk(), photo))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("REASON_TOO_SHORT"));
        call(staff, "POST", path, "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[\"%s\"],\"note\":\"%s\"}".formatted(allOk(), photo, REASON))
                .andExpect(status().isOk()).andExpect(jsonPath("$.overstayAmount").value(39_000));
        assertThat(bookingStatus(ba)).isEqualTo("CHECKOUT_REVIEW");
        assertThat(openContactTasks()).isZero();
        assertThat(jdbc.sql("SELECT reason FROM audit_log WHERE action = 'STAFF_CHECKOUT_OVERSTAY'").query(String.class).single())
                .isEqualTo(REASON);
    }

    @Test
    void managerReducesOverstayOnDispute() throws Exception {
        leaveOn(JAN_5);
        review("");
        call(token(a), "POST", "/me/bookings/" + ba + "/settlement/dispute",
                "{\"reason\":\"Tôi đã báo nhân viên từ trước Tết, xin miễn bớt\"}").andExpect(status().isCreated());
        call(manager, "POST", "/admin/bookings/" + ba + "/dispute/decision",
                "{\"charges\":[],\"overstay\":{\"action\":\"REDUCE\",\"amount\":117000,\"reason\":\"Giữ nguyên\"}}")
                .andExpect(status().isUnprocessableContent());
        String done = body(call(manager, "POST", "/admin/bookings/" + ba + "/dispute/decision",
                "{\"charges\":[],\"overstay\":{\"action\":\"REDUCE\",\"amount\":39000,\"reason\":\"Có báo trước, tính một ngày\"}}")
                .andExpect(status().isOk()));
        assertThat(((Number) JsonPath.read(done, "$.overstayAmount")).longValue()).isEqualTo(39_000);
        assertThat(((Number) JsonPath.read(done, "$.refundAmount")).longValue()).isEqualTo(461_000);
        assertThat(jdbc.sql("SELECT reason FROM audit_log WHERE action = 'DISPUTE_DECISION'").query(String.class).single())
                .isEqualTo("Có báo trước, tính một ngày");
    }

    @Test
    void managerWaivesOverstay() throws Exception {
        leaveOn(JAN_5);
        review("");
        call(token(a), "POST", "/me/bookings/" + ba + "/settlement/dispute",
                "{\"reason\":\"Tôi đã báo nhân viên từ trước Tết, xin miễn bớt\"}").andExpect(status().isCreated());
        String done = body(call(manager, "POST", "/admin/bookings/" + ba + "/dispute/decision",
                "{\"charges\":[],\"overstay\":{\"action\":\"WAIVE\",\"reason\":\"Lỗi hệ thống nhắc muộn\"}}").andExpect(status().isOk()));
        assertThat(((Number) JsonPath.read(done, "$.overstayAmount")).longValue()).isZero();
        assertThat(((Number) JsonPath.read(done, "$.refundAmount")).longValue()).isEqualTo(500_000);
    }

    /** A statement sent before 14b (no overstay fields) settles without an overstay the student never saw (V15). */
    @Test
    void statementWithoutOverstayFieldsSettles() throws Exception {
        leaveOn(JAN_3);
        review("");
        jdbc.sql("""
                        UPDATE checkout_reviews SET statement = statement - 'overstayDays' - 'overstayAmount'
                            - 'overstayInvoiceAmount' - 'overstayInvoiceId' WHERE booking_id = ?""").param(ba).update();
        jdbc.sql(new String(getClass().getResourceAsStream("/db/migration/V15__old_statements_no_overstay.sql").readAllBytes(),
                StandardCharsets.UTF_8)).update();
        call(token(a), "GET", "/me/bookings/" + ba + "/settlement", null).andExpect(status().isOk());
        String done = accept();
        assertThat(((Number) JsonPath.read(done, "$.overstayAmount")).longValue()).isZero();
        assertThat(((Number) JsonPath.read(done, "$.refundAmount")).longValue()).isEqualTo(500_000);
    }

    @Test
    void dashboardCountsOverstayAndHeldBeds() throws Exception {
        long next = student("SE160002", Gender.MALE);
        booking(next, bed(room, "B1"), spring, "ASSIGNED");
        String todo = body(call(manager, "GET", "/dashboard/todo", null).andExpect(status().isOk()));
        assertThat(JsonPath.<List<Number>>read(todo, "$[?(@.key == 'OVERSTAY')].count")).singleElement()
                .satisfies(n -> assertThat(n.longValue()).isEqualTo(1));
        assertThat(JsonPath.<List<Number>>read(todo, "$[?(@.key == 'OVERSTAY_BED')].count")).singleElement()
                .satisfies(n -> assertThat(n.longValue()).isEqualTo(1));
    }
}
