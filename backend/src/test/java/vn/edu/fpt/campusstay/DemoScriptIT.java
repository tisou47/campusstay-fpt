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
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HexFormat;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The defence script (docs/demo/kich-ban-bao-ve.md): one life cycle of four students, A–D, on a freshly loaded demo seed,
 * through the API only, time moved with the demo-clock API. The test reads the database to check, never writes.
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

    /** A photo taken in the app: a capture token, then the file. */
    String photo(String student, long booking, String kind, int n) throws Exception {
        String token = JsonPath.read(ok(student, "POST", "/me/capture-tokens",
                "{\"bookingId\":%d,\"recordKind\":\"%s\"}".formatted(booking, kind)), "$.token");
        byte[] jpeg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F', 0, (byte) n};
        String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(jpeg));
        return JsonPath.read(body(mvc.perform(multipart("/api/v1/me/photos").file(new MockMultipartFile("file", "p.jpg", "image/jpeg", jpeg))
                .param("token", token).param("sha256", sha).header("Authorization", student)).andExpect(status().isCreated())), "$.id");
    }

    String deskPhoto() throws Exception {
        return JsonPath.read(body(mvc.perform(multipart("/api/v1/admin/files")
                .file(new MockMultipartFile("file", "anh.png", "image/png", PNG)).header("Authorization", staff))
                .andExpect(status().is2xxSuccessful())), "$.id");
    }

    /** What the student files in the app; a broken thing carries a note and a photo of its own. */
    String appRecord(String student, long booking, String kind, String broken) throws Exception {
        String items = allOk(booking, "", Map.of());
        if (broken != null) {
            items = items.replace("{\"code\":\"%s\",\"condition\":\"OK\"}".formatted(broken),
                    "{\"code\":\"%s\",\"condition\":\"DAMAGED\",\"note\":\"Bị rách một đoạn dài\",\"photoIds\":[\"%s\"]}"
                            .formatted(broken, photo(student, booking, kind, 3)));
        }
        return "\"items\":%s,\"overviewPhotoIds\":[\"%s\",\"%s\"]".formatted(items, photo(student, booking, kind, 1), photo(student, booking, kind, 2));
    }

    long bed(String building, String room, String label) {
        return jdbc.sql("""
                        SELECT bs.id FROM bed_spaces bs JOIN rooms r ON r.id = bs.room_id JOIN buildings b ON b.id = r.building_id
                        WHERE b.code = ? AND r.room_number = ? AND bs.label = ?""").params(building, room, label).query(Long.class).single();
    }

    /** The student's live stay of the term. */
    long stay(String code, long term) {
        return jdbc.sql("""
                        SELECT b.id FROM bookings b JOIN students s ON s.id = b.student_id
                        WHERE s.student_code = ? AND b.term_id = ? AND b.status NOT IN ('TRANSFERRED', 'CANCELLED')""")
                .params(code, term).query(Long.class).single();
    }

    String assetState(long bed, String item) {
        return jdbc.sql("""
                        SELECT a.condition FROM room_assets a JOIN inspection_items i ON i.id = a.item_id JOIN bed_spaces bs ON bs.id = ?
                        WHERE a.removed_at IS NULL AND i.code = ? AND (a.bed_space_id = bs.id OR a.room_id = bs.room_id AND a.bed_space_id IS NULL)""")
                .params(bed, item).query(String.class).single();
    }

    String rowStatus(String table, long id) {
        return jdbc.sql("SELECT status FROM " + table + " WHERE id = ?").param(id).query(String.class).single();
    }

    // ---------------------------------------------------------------- the script

    // R5: TC-141, TC-142, TC-144
    @Test
    void demoScript_fourStudents_throughTheApiOnly() throws Exception {
        manager = bearer(Role.DORM_MANAGER);
        staff = bearer(Role.DORM_STAFF);
        assertThat(today()).isEqualTo(LocalDate.of(2026, 11, 3));
        String terms = ok(manager, "GET", "/admin/terms", null);
        long fall = ((Number) JsonPath.<List<Object>>read(terms, "$[?(@.code == 'FALL_2026')].id").getFirst()).longValue();
        long spring = ((Number) JsonPath.<List<Object>>read(terms, "$[?(@.code == 'SPRING_2027')].id").getFirst()).longValue();
        long r4 = ((Number) JsonPath.<List<Object>>read(ok(manager, "GET", "/admin/room-types", null), "$[?(@.code == 'R4_AC')].id").getFirst()).longValue();
        assertThat(id(ok(manager, "GET", "/dashboard/occupancy", null), "$.total.checkedIn")).isEqualTo(120);
        long bedOfB = bed("DOM_B", "102", "B2");
        long bedOfC = bed("DOM_A", "101", "B3");

        // 03/11 — C asks for a room of 4, the manager checks the old room and approves, C pays the difference and renews.
        String c = login("IA200017");
        long c0 = stay("IA200017", fall);
        String oldRoom = allOk(c0, "", Map.of());
        long request = id(ok(c, "POST", "/me/room-changes",
                "{\"kind\":\"MOVE\",\"reason\":\"Muốn ở phòng ít người để ôn thi\",\"wantedRoomTypeId\":" + r4 + "}"), "$.request.id");
        ok(manager, "POST", "/admin/room-changes/" + request + "/approve", """
                {"bedSpaceId":%d,"inspection":{"items":%s,"photoIds":[]},"oldRoom":{"items":%s,"photoIds":[]}}"""
                .formatted(bedOfC, allOk(c0, "?bedSpaceId=" + bedOfC, Map.of()), oldRoom));
        assertThat(rowStatus("bookings", c0)).isEqualTo("TRANSFERRED");
        payNewestInvoice(c);
        ok(c, "POST", "/me/applications", "{\"type\":\"RENEWAL\"}");
        payNewestInvoice(c);
        assertThat(jdbc.sql("SELECT bed_space_id FROM bookings WHERE id = ?").param(stay("IA200017", spring)).query(Long.class).single()).isEqualTo(bedOfC);

        // A renews; B may not.
        String a = login("AI200001");
        ok(a, "POST", "/me/applications", "{\"type\":\"RENEWAL\"}");
        payNewestInvoice(a);
        String b = login("IA190012");
        call(b, "POST", "/me/applications", "{\"type\":\"RENEWAL\",\"termId\":" + spring + "}").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("CREDIT_TOO_LOW"));

        // 06/11 — D answers the survey, registers, pays and is given B's bed; the other 40 are allocated by the engine.
        advanceDays(3);
        String d = login("AI190036");
        mvc.perform(put("/api/v1/me/survey").header("Authorization", d).contentType(MediaType.APPLICATION_JSON).content("""
                {"answers":{"SLEEP_TIME":2,"WAKE_TIME":2,"CLEANLINESS":4,"NOISE":2,"GUESTS":2,"STUDY_IN_ROOM":4}}""")).andExpect(status().isOk());
        ok(d, "POST", "/me/applications", "{\"type\":\"NEW\",\"roomTypeId\":" + r4 + "}");
        payNewestInvoice(d);
        long application = id(ok(d, "GET", "/me/registration", null), "$.current.id");
        ok(manager, "POST", "/admin/applications/" + application + "/assign", "{\"bedSpaceId\":" + bedOfB + "}");
        long bookingD = stay("AI190036", spring);
        String preview = ok(manager, "POST", "/admin/terms/" + spring + "/allocation-batches", "{}");
        assertThat(JsonPath.<List<String>>read(preview, "$.result.clusters[*].exceptions[*].code")).hasSize(7).containsOnly("GROUP_TOO_LARGE");
        ok(manager, "POST", "/admin/allocation-batches/" + id(preview, "$.id") + "/discard", null);
        preview = ok(manager, "POST", "/admin/terms/" + spring + "/allocation-batches", "{\"splitOversizedGroups\":true}");
        assertThat(id(preview, "$.exceptionCount")).isZero();
        assertThat(id(preview, "$.bookingCount")).isEqualTo(40);
        ok(manager, "POST", "/admin/allocation-batches/" + id(preview, "$.id") + "/commit", null);

        // 04/01 — B is still in the bed, so D cannot move in; staff check B out: the wardrobe is broken, the desk goes unnoticed.
        advanceDays(59);
        assertThat(today()).isEqualTo(LocalDate.of(2027, 1, 4));
        long bookingB = stay("IA190012", fall);
        assertThat(jdbc.sql("SELECT s.student_code FROM bookings b JOIN students s ON s.id = b.student_id WHERE b.status = 'OVERSTAY'")
                .query(String.class).list()).containsExactly("IA190012");
        call(d, "POST", "/me/bookings/" + bookingD + "/check-in", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BED_STILL_OCCUPIED"));
        ok(staff, "POST", "/admin/bookings/" + bookingB + "/check-out",
                "{\"leaveReason\":\"VOLUNTARY\",\"items\":%s,\"photoIds\":[\"%s\"],\"note\":\"Sinh viên ở quá hạn, không tự làm thủ tục trả phòng\"}"
                        .formatted(allOk(bookingB, "", Map.of("WARDROBE", "DAMAGED")), deskPhoto()));

        // B has 72 hours to answer the statement; until then the bed is not handed on.
        call(d, "POST", "/me/bookings/" + bookingD + "/check-in", null).andExpect(jsonPath("$.code").value("BED_STILL_OCCUPIED"));

        // Fall's electricity and water, billed once; B's room is over the norm.
        long run = id(ok(manager, "POST", "/admin/utility-runs", "{\"termId\":" + fall + "}"), "$.id");
        String utility = ok(manager, "POST", "/admin/utility-runs/" + run + "/preview", null);
        assertThat(id(utility, "$.roomsOver")).isBetween(5L, 10L);
        ok(manager, "POST", "/admin/utility-runs/" + run + "/issue", null);
        assertThat(jdbc.sql("""
                        SELECT i.amount FROM invoices i JOIN students s ON s.id = i.student_id
                        WHERE s.student_code = 'IA190012' AND i.kind = 'UTILITY' AND i.utility_run_id = ?""").param(run)
                .query(BigDecimal.class).single()).isPositive();

        // 07/01 — B never answered: settled by itself after 72 hours.
        advanceDays(3);
        assertThat(rowStatus("bookings", bookingB)).isEqualTo("CHECKED_OUT");
        String settledB = ok(b, "GET", "/me/bookings/" + bookingB + "/settlement", null);
        assertThat(money(settledB, "$.statement.damageAmount")).isEqualByComparingTo("1200000");
        assertThat(money(settledB, "$.statement.overstayAmount")).isPositive();

        // The bed is free only now. D says everything is fine: the wardrobe is known to be broken before, the desk is now D's.
        ok(d, "POST", "/me/bookings/" + bookingD + "/check-in", null);
        ok(d, "POST", "/me/bookings/" + bookingD + "/inspections", "{\"kind\":\"CHECK_IN\"," + appRecord(d, bookingD, "CHECK_IN", null) + "}");
        assertThat(assetState(bedOfB, "WARDROBE")).isEqualTo("DAMAGED");
        assertThat(assetState(bedOfB, "DESK")).isEqualTo("OK");

        // 01/03 — D finds the desk broken: reported, repaired, confirmed.
        advanceDays(53);
        assertThat(today()).isEqualTo(LocalDate.of(2027, 3, 1));
        long desk = jdbc.sql("""
                        SELECT a.id FROM room_assets a JOIN inspection_items i ON i.id = a.item_id
                        WHERE a.bed_space_id = ? AND i.code = 'DESK' AND a.removed_at IS NULL""").param(bedOfB).query(Long.class).single();
        long ticket = id(ok(d, "POST", "/me/maintenance-requests", """
                {"category":"FURNITURE","description":"Chân bàn học bị gãy, bàn nghiêng","urgency":"NORMAL","staffMayEnter":true,"photoIds":[],"assetId":%d}"""
                .formatted(desk)), "$.request.id");
        if (rowStatus("maintenance_requests", ticket).equals("OPEN")) {
            ok(manager, "POST", "/admin/maintenance-requests/" + ticket + "/take", null);
        }
        ok(manager, "POST", "/admin/maintenance-requests/" + ticket + "/confirm-damage", null);
        ok(manager, "POST", "/admin/maintenance-requests/" + ticket + "/resolve", "{\"note\":\"Đã thay chân bàn\"}");
        ok(d, "POST", "/me/maintenance-requests/" + ticket + "/confirm", null);
        assertThat(assetState(bedOfB, "DESK")).isEqualTo("OK");

        // A leaves half-way through the term with the shared curtain torn: split among three, C objects, the manager waives it.
        long bookingA = stay("AI200001", spring);
        ok(a, "POST", "/me/bookings/" + bookingA + "/check-out", "{" + appRecord(a, bookingA, "CHECK_OUT", "CURTAIN") + "}");
        ok(staff, "POST", "/admin/bookings/" + bookingA + "/checkout-review",
                "{\"items\":%s,\"photoIds\":[],\"leaveReason\":\"VOLUNTARY\"}".formatted(allOk(bookingA, "", Map.of("CURTAIN", "DAMAGED"))));
        String charges = ok(manager, "GET", "/admin/bookings/" + bookingA + "/damage-charges", null);
        assertThat(JsonPath.<List<Object>>read(charges, "$[0].shares")).hasSize(3);
        long bookingC = stay("IA200017", spring);
        ok(c, "POST", "/me/bookings/" + bookingC + "/settlement/dispute", "{\"reason\":\"Rèm do bạn cùng phòng làm rách lúc dọn đồ, tôi không có mặt\"}");
        String settledA = ok(manager, "POST", "/admin/bookings/" + bookingA + "/dispute/decision",
                "{\"charges\":[{\"chargeId\":%d,\"action\":\"WAIVE\",\"reason\":\"Rèm đã cũ, hết hạn sử dụng\"}]}".formatted(id(charges, "$[0].id")));
        assertThat(money(settledA, "$.refundAmount")).isZero(); // REFUND_PERCENT_VOLUNTARY 0
        assertThat(rowStatus("bookings", bookingA)).isEqualTo("CHECKED_OUT");

        // 30/04 — D leaves and pays for the repair: the desk was fine in the record D signed.
        advanceDays(60);
        assertThat(today()).isEqualTo(LocalDate.of(2027, 4, 30));
        ok(d, "POST", "/me/bookings/" + bookingD + "/check-out", "{" + appRecord(d, bookingD, "CHECK_OUT", "WARDROBE") + "}");
        ok(staff, "POST", "/admin/bookings/" + bookingD + "/checkout-review", """
                {"items":%s,"photoIds":[],"leaveReason":"VOLUNTARY","damageAmount":150000,"damageReason":"Phí thay chân bàn học, biên bản nhận phòng ghi bàn Tốt"}"""
                .formatted(allOk(bookingD, "", Map.of("WARDROBE", "DAMAGED"))));
        String settledD = ok(d, "POST", "/me/bookings/" + bookingD + "/settlement/accept", null);
        assertThat(money(settledD, "$.damageAmount")).isEqualByComparingTo("150000"); // not the wardrobe
        assertThat(rowStatus("bookings", bookingD)).isEqualTo("CHECKED_OUT");
    }
}
