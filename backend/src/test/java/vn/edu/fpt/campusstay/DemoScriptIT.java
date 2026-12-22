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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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

    /** Everything the stay's bed and room hold; {@code query} names another bed when moving there. */
    String allOk(long booking, String query, Map<String, String> overrides) throws Exception {
        List<String> codes = JsonPath.read(ok(staff, "GET", "/admin/bookings/" + booking + "/inspection-items" + query, null), "$[*].code");
        return codes.stream().map(c -> "{\"code\":\"%s\",\"condition\":\"%s\"}".formatted(c, overrides.getOrDefault(c, "OK")))
                .collect(Collectors.joining(",", "[", "]"));
    }

    long id(String json, String path) {
        return ((Number) JsonPath.read(json, path)).longValue();
    }

    BigDecimal money(String json, String path) {
        return new BigDecimal(JsonPath.read(json, path).toString());
    }

    String importReadings(long periodId, String file) throws Exception {
        byte[] csv = Files.readAllBytes(Path.of("../docs/demo/" + file));
        return body(mvc.perform(multipart("/api/v1/admin/utility-periods/" + periodId + "/readings/import")
                        .file(new MockMultipartFile("file", file, "text/csv", csv)).header("Authorization", staff))
                .andExpect(status().isOk()));
    }

    BigDecimal utilityOf(String demoUser, long runId) {
        return jdbc.sql("""
                        SELECT i.amount FROM invoices i JOIN students s ON s.id = i.student_id
                        WHERE s.email = ? AND i.kind = 'UTILITY' AND i.utility_run_id = ?""")
                .params(demoUser + "@demo.campusstay.local", runId).query(BigDecimal.class).single();
    }

    String rowStatus(String table, long id) {
        return jdbc.sql("SELECT status FROM " + table + " WHERE id = ?").param(id).query(String.class).single();
    }

    // ---------------------------------------------------------------- the script

    // R5: TC-141, TC-142, TC-144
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

        // Step 2b (lát 25) — the manager records 10 points on sv002; sv012 (seeded score 45) cannot renew.
        long sv002 = jdbc.sql("SELECT id FROM students WHERE student_code = 'IA190002'").query(Long.class).single();
        String recorded = body(call(manager, "POST", "/admin/students/" + sv002 + "/violations", """
                {"occurredOn":"2026-11-02","content":"Phơi quần áo ở hành lang sau khi đã được nhắc","points":10}""")
                .andExpect(status().isCreated()));
        assertThat((Integer) JsonPath.read(recorded, "$.score")).isEqualTo(90);
        String sv012 = login("IA170012");
        assertThat((Integer) JsonPath.read(ok(sv012, "GET", "/me/credit", null), "$.score")).isEqualTo(45);
        String reg012 = ok(sv012, "GET", "/me/registration", null);
        assertThat((Integer) JsonPath.read(reg012, "$.creditScore")).isEqualTo(45);
        assertThat((Integer) JsonPath.read(reg012, "$.creditMinToRegister")).isEqualTo(50);
        call(sv012, "POST", "/me/applications", "{\"type\":\"RENEWAL\",\"termId\":" + spring + "}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("CREDIT_TOO_LOW"))
                .andExpect(jsonPath("$.message").value("Điểm uy tín của bạn là 45, dưới mức tối thiểu 50 để đăng ký ở KTX"));

        // Step 3 — past the renewal close: sv035 registers new for R6_AC, gets the QR invoice, pays.
        advanceDays(3);
        String sv035 = login("SE200035");
        assertThat((String) JsonPath.read(ok(sv035, "GET", "/me/registration", null), "$.phase")).isEqualTo("REGISTRATION");
        call(sv035, "POST", "/me/applications", "{\"type\":\"NEW\",\"roomTypeId\":" + r6 + "}").andExpect(status().isCreated());
        String inv = ok(sv035, "GET", "/me/invoices", null);
        assertThat(money(inv, "$[0].amount")).isEqualByComparingTo("2000000"); // room only, no deposit since lát 23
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

        // Step 9 (moved before 6, plan ruling 2) — past the end of November: November's readings by CSV (lát 24: the
        // term is billed once, at step 6b).
        advanceDays(25);
        assertThat(today()).isEqualTo(LocalDate.of(2026, 12, 1));
        long period = id(ok(accountant, "POST", "/admin/utility-periods", "{\"month\":\"2026-11-01\"}"), "$.id");
        String report = importReadings(period, "chi-so-dien-nuoc-thang-11-2026.csv");
        assertThat(JsonPath.<List<Object>>read(report, "$.errors")).isEmpty();
        assertThat(id(report, "$.saved")).isEqualTo(8);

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
                "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[\"%s\"],\"note\":\"Nhận phòng demo\"}".formatted(allOk(b035, "", Map.of()), photo));
        assertThat(rowStatus("bookings", b035)).isEqualTo("CHECKED_IN");

        // Step 6b (lát 24) — Fall's last month has ended: December's readings, then the term's run (plan, Task 8).
        assertThat(JsonPath.<List<String>>read(ok(staff, "GET", "/dashboard/todo", null), "$[?(@.key == 'UTILITY_UNISSUED')].label"))
                .containsExactly("Điện nước kỳ Fall2026 chưa phát hành");
        long december = id(ok(accountant, "POST", "/admin/utility-periods", "{\"month\":\"2026-12-01\"}"), "$.id");
        assertThat(id(importReadings(december, "chi-so-dien-nuoc-thang-12-2026.csv"), "$.saved")).isEqualTo(8);
        long run = id(ok(accountant, "POST", "/admin/utility-runs", "{\"termId\":" + fall + "}"), "$.id");
        String previewed = ok(accountant, "POST", "/admin/utility-runs/" + run + "/preview", null);
        assertThat(money(previewed, "$.totalAmount")).isEqualByComparingTo("12382000");
        assertThat(id(previewed, "$.roomsOver")).isEqualTo(8);
        assertThat(id(previewed, "$.invoiceCount")).isEqualTo(30);
        ok(accountant, "POST", "/admin/utility-runs/" + run + "/issue", null);
        assertThat(utilityOf("sv004", run)).isEqualByComparingTo("691500");
        assertThat(utilityOf("sv003", run)).isEqualByComparingTo("245150");
        assertThat(jdbc.sql("""
                        SELECT count(*) FROM invoice_lines l JOIN invoices i ON i.id = l.invoice_id JOIN students s ON s.id = i.student_id
                        WHERE s.email = 'sv003@demo.campusstay.local' AND i.utility_run_id = ?""").param(run)
                .query(Long.class).single()).isEqualTo(2);
        assertThat(JsonPath.<List<Number>>read(ok(staff, "GET", "/dashboard/todo", null), "$[?(@.key == 'UTILITY_UNISSUED')].count"))
                .containsExactly(0);

        // Step 7 — transfer to a pricier room type (R4_AC), with a check-in record at the new bed → ROOM_DIFF invoice.
        List<Map<String, Object>> targets = JsonPath.read(ok(manager, "GET", "/admin/bookings/" + b035 + "/transfer-targets", null),
                "$[?(@.diff > 0)]");
        assertThat(targets).isNotEmpty();
        String moved = ok(manager, "POST", "/admin/bookings/" + b035 + "/transfer",
                "{\"bedSpaceId\":%s,\"reason\":\"Xin đổi sang phòng 4 người\",\"inspection\":{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[]}}"
                        .formatted(targets.getFirst().get("bedSpaceId"),
                                allOk(b035, "?bedSpaceId=" + targets.getFirst().get("bedSpaceId"), Map.of())));
        BigDecimal diff = money(moved, "$.diff");
        assertThat(diff).isPositive();
        long newBooking = id(moved, "$.booking.id");
        assertThat(rowStatus("invoices", id(moved, "$.roomDiffInvoiceId"))).isEqualTo("UNPAID");
        assertThat(JsonPath.<List<Object>>read(ok(staff, "GET", "/admin/bookings/" + newBooking + "/inspections", null), "$"))
                .hasSize(1);

        // Step 8 — past the no-show deadline (start + 14 days): untaken bookings cancelled, beds back (no deposit since lát 23).
        advanceDays(15);
        assertThat(jdbc.sql("""
                        SELECT b.status FROM bookings b JOIN students s ON s.id = b.student_id JOIN academic_terms t ON t.id = b.term_id
                        WHERE t.code = 'SPRING_2027' AND s.student_code IN ('AI200031', 'IA170032', 'GD180033', 'MC190034')""")
                .query(String.class).list()).hasSize(4).containsOnly("NO_SHOW");
        String queue = ok(accountant, "GET", "/admin/refund-queue", null);
        assertThat(JsonPath.<List<Object>>read(queue, "$[?(@.studentCode == 'AI200031')]")).isEmpty(); // REFUND_PERCENT_NO_SHOW 0

        // Step 10 — sv004 checks out with a missing lamp: the damage and the overstay are each invoiced in full (lát 23).
        // Slice 14: FALL ended 30/12, so sv004 overstays from 01/01; staff checking out for them leave a photo and a reason.
        String fallStays = ok(staff, "GET", "/admin/terms/" + fall + "/bookings?status=OVERSTAY", null);
        long b004 = ((Number) JsonPath.<List<Object>>read(fallStays, "$[?(@.studentCode == 'MC170004')].id").getFirst()).longValue();
        String lampPhoto = JsonPath.read(body(mvc.perform(multipart("/api/v1/admin/files")
                        .file(new MockMultipartFile("file", "den.png", "image/png", PNG)).header("Authorization", staff))
                .andExpect(status().is2xxSuccessful())), "$.id");
        ok(staff, "POST", "/admin/bookings/" + b004 + "/check-out",
                "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[\"%s\"],\"note\":\"Sinh viên ở quá hạn, đã dọn đồ và giao lại phòng\"}"
                        .formatted(allOk(b004, "", Map.of("CEILING_LIGHT", "MISSING")), lampPhoto));
        // Slice 13: the check-out sends a statement; sv004 accepts it and only then is it settled.
        String settlement = ok(login("MC170004"), "POST", "/me/bookings/" + b004 + "/settlement/accept", null);
        assertThat(money(settlement, "$.damageAmount")).isEqualByComparingTo("75000"); // slice 14: the ceiling light is shared, split among the 4 in the room
        // 18 days (01/01–18/01) × 21.000 × 1,5 = 567.000, all of it an OVERSTAY invoice; Fall's utility bill (691.500) stays
        // open on its own.
        assertThat(money(settlement, "$.overstayDays")).isEqualByComparingTo("18");
        assertThat(money(settlement, "$.overstayAmount")).isEqualByComparingTo("567000");
        assertThat(money(settlement, "$.overstayInvoiceAmount")).isEqualByComparingTo("567000");
        assertThat(money(settlement, "$.unpaidUtilityAmount")).isZero();
        assertThat(money(settlement, "$.refundAmount")).isZero();

        // Step 11 — the dashboard reflects all of it.
        occ = ok(manager, "GET", "/dashboard/occupancy", null);
        assertThat(id(occ, "$.term.id")).isEqualTo(spring);
        assertThat(id(occ, "$.total.checkedIn")).isEqualTo(2); // sv001 rolled over + sv035
        assertThat(id(occ, "$.total.assigned")).isZero();
        String revenue = ok(accountant, "GET", "/dashboard/revenue", null);
        // Spring cash: the seeded fees + sv001's renewal (R4_AC 2.500.000) + sv035's room fee (2.000.000).
        assertThat(money(revenue, "$.total")).isEqualByComparingTo(springRevenue0.add(new BigDecimal(4_500_000)));
        assertThat(money(revenue, "$.byKind.ROOM_DIFF")).isZero(); // invoiced, not paid
        // Slice 14: Fall's utility bill is still owed and the OVERSTAY invoice is open; neither is Fall revenue yet.
        String fallRevenue = ok(accountant, "GET", "/dashboard/revenue?termId=" + fall, null);
        assertThat(money(fallRevenue, "$.byKind.UTILITY")).isZero();
        assertThat(money(fallRevenue, "$.byKind.OVERSTAY")).isZero();
        String debts = ok(accountant, "GET", "/dashboard/debts?overdue=true", null);
        assertThat(JsonPath.<List<Number>>read(debts, "$.debtors.items[?(@.studentCode == 'SE200035')].amount"))
                .singleElement().satisfies(a -> assertThat(new BigDecimal(a.toString())).isEqualByComparingTo(diff));
        String todo = ok(staff, "GET", "/dashboard/todo", null);
        assertThat(JsonPath.<List<Number>>read(todo, "$[?(@.key == 'UTILITY_UNISSUED')].count")).containsExactly(0);
        // 30 utility invoices of Fall (due 14/01) + SE200035's room difference.
        assertThat(JsonPath.<List<Number>>read(todo, "$[?(@.key == 'OVERDUE_INVOICES')].count").getFirst().longValue())
                .isEqualTo(31);
    }
}
