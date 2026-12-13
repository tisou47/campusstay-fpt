package vn.edu.fpt.campusstay;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.auth.Role;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Spec slice 9 §5.3, §9 test 9: the demo script (docs/demo/kich-ban-demo.md) steps 2–10 on a freshly loaded demo
 * seed, through the API only, time moved with the demo-clock API. The test reads the database to check, never writes.
 * Its own context, so a fresh container and a fresh seed.
 */
@ActiveProfiles("demo")
@TestPropertySource(properties = "app.test.context=demo-script")
class DemoScriptIT extends IntegrationTest {

    static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    static final Pattern SIX_DIGITS = Pattern.compile("(\\d{6})");
    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D};

    @Autowired JdbcClient jdbc;

    String manager;
    String staff;
    String accountant;

    // ---------------------------------------------------------------- helpers (HTTP only)

    String body(ResultActions r) throws Exception {
        return r.andReturn().getResponse().getContentAsString();
    }

    ResultActions call(String token, String method, String path, String json) throws Exception {
        var req = method.equals("GET") ? get("/api/v1" + path) : post("/api/v1" + path);
        if (json != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        if (token != null) {
            req.header("Authorization", token);
        }
        return mvc.perform(req);
    }

    String ok(String token, String method, String path, String json) throws Exception {
        return body(call(token, method, path, json).andExpect(status().is2xxSuccessful()));
    }

    LocalDate today() throws Exception {
        String now = JsonPath.read(ok(manager, "GET", "/clock", null), "$.now");
        return java.time.Instant.parse(now).atZone(VN).toLocalDate();
    }

    void advanceDays(int days) throws Exception {
        ok(manager, "POST", "/demo/clock/advance", "{\"days\":" + days + "}");
    }

    /** OTP login like the student does: request a code, read it from the (mock) mail, verify. */
    String login(String studentCode) throws Exception {
        call(null, "POST", "/auth/otp/request", "{\"studentCode\":\"" + studentCode + "\"}").andExpect(status().isAccepted());
        ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, atLeastOnce()).send(mail.capture());
        Matcher m = SIX_DIGITS.matcher(mail.getValue().getText());
        assertThat(m.find()).isTrue();
        String token = JsonPath.read(ok(null, "POST", "/auth/otp/verify",
                "{\"studentCode\":\"" + studentCode + "\",\"code\":\"" + m.group(1) + "\"}"), "$.accessToken");
        return "Bearer " + token;
    }

    /** Pays the student's newest invoice in full through the demo payment simulator (the webhook path). */
    void payNewestInvoice(String student) throws Exception {
        String invoices = ok(student, "GET", "/me/invoices", null);
        String code = JsonPath.read(invoices, "$[0].code");
        Number remaining = JsonPath.read(invoices, "$[0].remaining");
        String result = ok(student, "POST", "/demo/payments/simulate",
                "{\"invoiceCode\":\"" + code + "\",\"amount\":" + remaining + "}");
        assertThat((String) JsonPath.read(result, "$.result")).isEqualTo("MATCHED");
    }

    String allOk(Map<String, String> overrides) throws Exception {
        List<String> codes = JsonPath.read(ok(staff, "GET", "/admin/inspection-items", null), "$[?(@.active == true)].code");
        return codes.stream().map(c -> "{\"code\":\"%s\",\"condition\":\"%s\"}".formatted(c, overrides.getOrDefault(c, "OK")))
                .collect(Collectors.joining(",", "[", "]"));
    }

    long id(String json, String path) {
        return ((Number) JsonPath.read(json, path)).longValue();
    }

    BigDecimal money(String json, String path) {
        return new BigDecimal(JsonPath.read(json, path).toString());
    }

    String rowStatus(String table, long id) {
        return jdbc.sql("SELECT status FROM " + table + " WHERE id = ?").param(id).query(String.class).single();
    }

    // ---------------------------------------------------------------- the script

    @Test
    void demoScript_steps2to10_throughTheApiOnly() throws Exception {
        manager = bearer(Role.DORM_MANAGER);
        staff = bearer(Role.DORM_STAFF);
        accountant = bearer(Role.ACCOUNTANT);
        assertThat(today()).isEqualTo(LocalDate.of(2026, 11, 3));

        String terms = ok(manager, "GET", "/admin/terms", null);
        long fall = ((Number) JsonPath.<List<Object>>read(terms, "$[?(@.code == 'FALL_2026')].id").getFirst()).longValue();
        long spring = ((Number) JsonPath.<List<Object>>read(terms, "$[?(@.code == 'SPRING_2027')].id").getFirst()).longValue();
        String roomTypes = ok(manager, "GET", "/admin/room-types", null);
        long r6 = ((Number) JsonPath.<List<Object>>read(roomTypes, "$[?(@.code == 'R6_AC')].id").getFirst()).longValue();

        // Step 1 — the dashboard is alive from the first minute.
        String occ = ok(manager, "GET", "/dashboard/occupancy", null);
        assertThat(id(occ, "$.term.id")).isEqualTo(fall);
        assertThat(id(occ, "$.total.checkedIn")).isEqualTo(30);
        BigDecimal springRevenue0 = money(ok(accountant, "GET", "/dashboard/revenue?termId=" + spring, null), "$.total");
        assertThat(springRevenue0).isPositive();

        // Step 2 — sv001 logs in by OTP, renews the same bed, pays.
        String sv001 = login("AI180001");
        call(sv001, "POST", "/me/applications", "{\"type\":\"RENEWAL\"}").andExpect(status().isCreated());
        payNewestInvoice(sv001);
        assertThat((String) JsonPath.read(ok(sv001, "GET", "/me/registration", null), "$.current.status")).isEqualTo("ALLOCATED");

        // Step 3 — past the renewal close: sv035 registers new for R6_AC, gets the QR invoice, pays.
        advanceDays(3);
        String sv035 = login("SE200035");
        assertThat((String) JsonPath.read(ok(sv035, "GET", "/me/registration", null), "$.phase")).isEqualTo("REGISTRATION");
        call(sv035, "POST", "/me/applications", "{\"type\":\"NEW\",\"roomTypeId\":" + r6 + "}").andExpect(status().isCreated());
        String inv = ok(sv035, "GET", "/me/invoices", null);
        assertThat(money(inv, "$[0].amount")).isEqualByComparingTo("2500000"); // 2.000.000 room + 500.000 deposit
        payNewestInvoice(sv035);
        assertThat((String) JsonPath.read(ok(sv035, "GET", "/me/registration", null), "$.current.status"))
                .isEqualTo("PAID_WAITING_ALLOCATION");

        // Step 5 — allocation: the 7-man group is the exception; rerun splitting it, then commit.
        String preview = body(call(manager, "POST", "/admin/terms/" + spring + "/allocation-batches", "{}")
                .andExpect(status().isCreated()));
        assertThat(JsonPath.<List<String>>read(preview, "$.result.clusters[*].exceptions[*].code"))
                .hasSize(7).containsOnly("GROUP_TOO_LARGE");
        ok(manager, "POST", "/admin/allocation-batches/" + id(preview, "$.id") + "/discard", null);
        preview = body(call(manager, "POST", "/admin/terms/" + spring + "/allocation-batches",
                "{\"splitOversizedGroups\":true}").andExpect(status().isCreated()));
        assertThat(id(preview, "$.exceptionCount")).isZero();
        assertThat(id(preview, "$.bookingCount")).isEqualTo(41);
        ok(manager, "POST", "/admin/allocation-batches/" + id(preview, "$.id") + "/commit", null);
        assertThat((String) JsonPath.read(ok(sv035, "GET", "/me/registration", null), "$.current.status")).isEqualTo("ALLOCATED");

        // Step 9 (moved before 6, plan ruling 2) — past the end of November: readings by CSV, preview, issue.
        advanceDays(25);
        assertThat(today()).isEqualTo(LocalDate.of(2026, 12, 1));
        long period = id(ok(accountant, "POST", "/admin/utility-periods", "{\"month\":\"2026-11-01\"}"), "$.id");
        byte[] csv = Files.readAllBytes(Path.of("../docs/demo/chi-so-dien-nuoc-thang-11-2026.csv"));
        String report = body(mvc.perform(multipart("/api/v1/admin/utility-periods/" + period + "/readings/import")
                        .file(new MockMultipartFile("file", "chi-so.csv", "text/csv", csv)).header("Authorization", staff))
                .andExpect(status().isOk()));
        assertThat(JsonPath.<List<Object>>read(report, "$.errors")).isEmpty();
        assertThat(id(report, "$.saved")).isEqualTo(8);
        String previewed = ok(accountant, "POST", "/admin/utility-periods/" + period + "/preview", null);
        assertThat(id(previewed, "$.roomsOver")).isPositive();
        ok(accountant, "POST", "/admin/utility-periods/" + period + "/issue", null);
        assertThat(rowStatus("utility_periods", period)).isEqualTo("ISSUED");
        BigDecimal sv004Utility = jdbc.sql("""
                        SELECT i.amount FROM invoices i JOIN students s ON s.id = i.student_id
                        WHERE s.student_code = 'MC170004' AND i.kind = 'UTILITY' AND i.utility_period_id = ?""")
                .param(period).query(BigDecimal.class).single();
        assertThat(sv004Utility).isPositive();

        // Step 6 — the term starts: Fall closed, Spring running, the renewer rolled over; sv035 checks in with a photo.
        advanceDays(34);
        assertThat(today()).isEqualTo(LocalDate.of(2027, 1, 4));
        terms = ok(manager, "GET", "/admin/terms", null);
        assertThat(JsonPath.<List<String>>read(terms, "$[?(@.code == 'FALL_2026')].status")).containsExactly("CLOSED");
        assertThat(JsonPath.<List<String>>read(terms, "$[?(@.code == 'SPRING_2027')].status")).containsExactly("ACTIVE");
        assertThat(JsonPath.<List<String>>read(ok(manager, "GET", "/admin/terms/" + spring + "/bookings?status=CHECKED_IN", null),
                "$[*].studentCode")).contains("AI180001");
        String desk = ok(staff, "GET", "/admin/front-desk?q=SE200035", null);
        long b035 = id(desk, "$[0].id");
        assertThat((String) JsonPath.read(desk, "$[0].status")).isEqualTo("ASSIGNED");
        String photo = JsonPath.read(body(mvc.perform(multipart("/api/v1/admin/files")
                        .file(new MockMultipartFile("file", "giuong.png", "image/png", PNG)).header("Authorization", staff))
                .andExpect(status().is2xxSuccessful())), "$.id");
        ok(staff, "POST", "/admin/bookings/" + b035 + "/check-in",
                "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[\"%s\"],\"note\":\"Nhận phòng demo\"}".formatted(allOk(Map.of()), photo));
        assertThat(rowStatus("bookings", b035)).isEqualTo("CHECKED_IN");

        // Step 7 — transfer to a pricier room type (R4_AC), with a check-in record at the new bed → ROOM_DIFF invoice.
        List<Map<String, Object>> targets = JsonPath.read(ok(manager, "GET", "/admin/bookings/" + b035 + "/transfer-targets", null),
                "$[?(@.diff > 0)]");
        assertThat(targets).isNotEmpty();
        String moved = ok(manager, "POST", "/admin/bookings/" + b035 + "/transfer",
                "{\"bedSpaceId\":%s,\"reason\":\"Xin đổi sang phòng 4 người\",\"inspection\":{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[]}}"
                        .formatted(targets.getFirst().get("bedSpaceId"), allOk(Map.of())));
        BigDecimal diff = money(moved, "$.diff");
        assertThat(diff).isPositive();
        long newBooking = id(moved, "$.booking.id");
        assertThat(rowStatus("invoices", id(moved, "$.roomDiffInvoiceId"))).isEqualTo("UNPAID");
        assertThat(JsonPath.<List<Object>>read(ok(staff, "GET", "/admin/bookings/" + newBooking + "/inspections", null), "$"))
                .hasSize(1);

        // Step 8 — past the no-show deadline (start + 14 days): untaken bookings cancelled, beds back, deposits refunded.
        advanceDays(15);
        assertThat(jdbc.sql("""
                        SELECT b.status FROM bookings b JOIN students s ON s.id = b.student_id JOIN academic_terms t ON t.id = b.term_id
                        WHERE t.code = 'SPRING_2027' AND s.student_code IN ('AI200031', 'IA170032', 'GD180033', 'MC190034')""")
                .query(String.class).list()).hasSize(4).containsOnly("NO_SHOW");
        String queue = ok(accountant, "GET", "/admin/refund-queue", null);
        assertThat(JsonPath.<List<Number>>read(queue, "$[?(@.studentCode == 'AI200031' && @.kind == 'DEPOSIT')].amount"))
                .singleElement().satisfies(a -> assertThat(a.longValue()).isEqualTo(500_000));

        // Step 10 — sv004 checks out with a missing lamp: the deposit pays the damage, then the overstay; the accountant
        // records a refund as sent.
        // Slice 14: FALL ended 31/12, so sv004 overstays from 02/01; staff checking out for them leave a photo and a reason.
        String fallStays = ok(staff, "GET", "/admin/terms/" + fall + "/bookings?status=OVERSTAY", null);
        long b004 = ((Number) JsonPath.<List<Object>>read(fallStays, "$[?(@.studentCode == 'MC170004')].id").getFirst()).longValue();
        String lampPhoto = JsonPath.read(body(mvc.perform(multipart("/api/v1/admin/files")
                        .file(new MockMultipartFile("file", "den.png", "image/png", PNG)).header("Authorization", staff))
                .andExpect(status().is2xxSuccessful())), "$.id");
        ok(staff, "POST", "/admin/bookings/" + b004 + "/check-out",
                "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[\"%s\"],\"note\":\"Sinh viên ở quá hạn, đã dọn đồ và giao lại phòng\"}"
                        .formatted(allOk(Map.of("CEILING_LIGHT", "MISSING")), lampPhoto));
        // Slice 13: the check-out sends a statement; sv004 accepts it and only then is it settled.
        String settlement = ok(login("MC170004"), "POST", "/me/bookings/" + b004 + "/settlement/accept", null);
        assertThat(money(settlement, "$.damageAmount")).isEqualByComparingTo("75000"); // slice 14: the ceiling light is shared, split among the 4 in the room
        // 17 days (02/01–18/01) × 21.000 × 1,5 = 535.000: the deposit left after the light (425.000) pays part of it, the
        // rest is an OVERSTAY invoice; nothing is left for the November utility bill, which stays open.
        assertThat(money(settlement, "$.overstayDays")).isEqualByComparingTo("17");
        assertThat(money(settlement, "$.overstayAmount")).isEqualByComparingTo("535000");
        assertThat(money(settlement, "$.overstayInvoiceAmount")).isEqualByComparingTo("110000");
        assertThat(money(settlement, "$.unpaidUtilityAmount")).isZero();
        assertThat(money(settlement, "$.refundAmount")).isZero();
        // The accountant sends the no-show deposit of step 8 instead.
        queue = ok(accountant, "GET", "/admin/refund-queue", null);
        long refundId = ((Number) JsonPath.<List<Object>>read(queue,
                "$[?(@.studentCode == 'AI200031' && @.kind == 'DEPOSIT')].id").getFirst()).longValue();
        ok(accountant, "POST", "/admin/refunds/" + refundId + "/refund",
                "{\"refundedOn\":\"%s\",\"reference\":\"UNC-DEMO-01\"}".formatted(today()));

        // Step 11 — the dashboard reflects all of it.
        occ = ok(manager, "GET", "/dashboard/occupancy", null);
        assertThat(id(occ, "$.term.id")).isEqualTo(spring);
        assertThat(id(occ, "$.total.checkedIn")).isEqualTo(2); // sv001 rolled over + sv035
        assertThat(id(occ, "$.total.assigned")).isZero();
        String revenue = ok(accountant, "GET", "/dashboard/revenue", null);
        // Spring cash: the seeded fees + sv001's renewal (R4_AC 2.500.000) + sv035's room fee (deposit kept apart).
        assertThat(money(revenue, "$.total")).isEqualByComparingTo(springRevenue0.add(new BigDecimal(4_500_000)));
        assertThat(money(revenue, "$.byKind.ROOM_DIFF")).isZero(); // invoiced, not paid
        assertThat(money(revenue, "$.deposits.refunded")).isEqualByComparingTo("500000"); // AI200031's no-show deposit
        // Slice 14: sv004's deposit went to the light and the overstay, so the November bill is still owed and the OVERSTAY
        // invoice is open; neither is Fall revenue yet.
        String fallRevenue = ok(accountant, "GET", "/dashboard/revenue?termId=" + fall, null);
        assertThat(money(fallRevenue, "$.byKind.UTILITY")).isZero();
        assertThat(money(fallRevenue, "$.byKind.OVERSTAY")).isZero();
        String debts = ok(accountant, "GET", "/dashboard/debts?overdue=true", null);
        assertThat(JsonPath.<List<Number>>read(debts, "$.debtors.items[?(@.studentCode == 'SE200035')].amount"))
                .singleElement().satisfies(a -> assertThat(new BigDecimal(a.toString())).isEqualByComparingTo(diff));
        String todo = ok(staff, "GET", "/dashboard/todo", null);
        assertThat(JsonPath.<List<Number>>read(todo, "$[?(@.key == 'UTILITY_UNISSUED')].count")).containsExactly(1);
        assertThat(JsonPath.<List<Number>>read(todo, "$[?(@.key == 'OVERDUE_INVOICES')].count").getFirst().longValue())
                .isPositive();
    }
}
