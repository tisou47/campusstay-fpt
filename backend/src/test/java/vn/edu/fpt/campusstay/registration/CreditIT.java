package vn.edu.fpt.campusstay.registration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.settings.SettingKey;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Lát 25 spec §4.1–4.2: violations, the credit score, who may do what. Clock 09/12/2026 (RegistrationTestBase.NOW). */
class CreditIT extends RegistrationTestBase {

    static final String COOKING = "Nấu ăn bằng bếp điện trong phòng";

    long an;
    long binh;

    @BeforeEach
    void students() {
        an = student("SE180001", Gender.MALE);
        binh = student("SE180002", Gender.MALE);
    }

    @AfterEach
    void resetCredit() {
        jdbc.sql("TRUNCATE credit_violations").update();
        for (SettingKey k : List.of(SettingKey.CREDIT_START, SettingKey.CREDIT_MIN_TO_REGISTER)) {
            jdbc.sql("UPDATE system_settings SET value = ? WHERE key = ?").params(k.defaultValue(), k.name()).update();
        }
    }

    ResultActions record(String token, long studentId, String date, String content, int points) throws Exception {
        return call(token, "POST", "/admin/students/" + studentId + "/violations", """
                {"occurredOn":"%s","content":"%s","points":%d}""".formatted(date, content, points));
    }

    ResultActions cancel(String token, long studentId, long violationId, String reason) throws Exception {
        return call(token, "POST", "/admin/students/" + studentId + "/violations/" + violationId + "/cancel", """
                {"reason":"%s"}""".formatted(reason));
    }

    long violationId(long studentId) {
        return jdbc.sql("SELECT max(id) FROM credit_violations WHERE student_id = ?").param(studentId).query(Long.class).single();
    }

    int score(long studentId) throws Exception {
        return read(call(manager, "GET", "/admin/students/" + studentId + "/credit", null), "$.score");
    }

    List<Map<String, Object>> notifications(long studentId) {
        return jdbc.sql("SELECT title, body FROM notifications WHERE student_id = ? ORDER BY id").param(studentId)
                .query().listOfRows();
    }

    @Test
    void noViolation_scoreIsStart() throws Exception {
        call(manager, "GET", "/admin/students/" + an + "/credit", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.score").value(100))
                .andExpect(jsonPath("$.start").value(100))
                .andExpect(jsonPath("$.minToRegister").value(50))
                .andExpect(jsonPath("$.violations").isEmpty());
    }

    @Test
    void record_subtractsAndAudits() throws Exception {
        String manager = bearer(Role.DORM_MANAGER);
        String email = jdbc.sql("SELECT email FROM users ORDER BY id DESC LIMIT 1").query(String.class).single();
        record(manager, an, "2026-12-08", COOKING, 30).andExpect(status().isCreated())
                .andExpect(jsonPath("$.score").value(70))
                .andExpect(jsonPath("$.violations[0].occurredOn").value("2026-12-08"))
                .andExpect(jsonPath("$.violations[0].content").value(COOKING))
                .andExpect(jsonPath("$.violations[0].points").value(30))
                .andExpect(jsonPath("$.violations[0].recordedBy").value(email))
                .andExpect(jsonPath("$.violations[0].cancelled").value(false));
        List<Map<String, Object>> audit = jdbc.sql("""
                        SELECT action, target_type, target_id FROM audit_log WHERE action LIKE 'CREDIT_%' AND target_id = ?""")
                .param(String.valueOf(an)).query().listOfRows();
        assertThat(audit).containsExactly(Map.of("action", "CREDIT_VIOLATION_RECORD", "target_type", "STUDENT",
                "target_id", String.valueOf(an)));
    }

    @Test
    void record_notifiesStudent() throws Exception {
        record(manager, an, "2026-12-08", COOKING, 30).andExpect(status().isCreated());
        assertThat(notifications(an)).containsExactly(Map.of("title", "Bạn bị ghi vi phạm nội quy KTX",
                "body", "Ngày 08/12/2026: " + COOKING + ". Trừ 30 điểm, điểm uy tín còn 70."));
    }

    @Test
    void cancel_restoresScore_keepsRow() throws Exception {
        record(manager, an, "2026-12-08", COOKING, 60).andExpect(status().isCreated());
        assertThat(score(an)).isEqualTo(40);
        cancel(manager, an, violationId(an), "Ghi nhầm sinh viên cùng phòng").andExpect(status().isOk())
                .andExpect(jsonPath("$.score").value(100))
                .andExpect(jsonPath("$.violations[0].cancelled").value(true))
                .andExpect(jsonPath("$.violations[0].cancelledBy").isNotEmpty())
                .andExpect(jsonPath("$.violations[0].cancelledAt").isNotEmpty())
                .andExpect(jsonPath("$.violations[0].cancelReason").value("Ghi nhầm sinh viên cùng phòng"));
        assertThat(jdbc.sql("SELECT reason FROM audit_log WHERE action = 'CREDIT_VIOLATION_CANCEL' AND target_id = ?").param(String.valueOf(an)).query(String.class).list())
                .containsExactly("Ghi nhầm sinh viên cùng phòng");
        assertThat(notifications(an)).hasSize(2).last().isEqualTo(Map.of("title", "Vi phạm nội quy đã được hủy",
                "body", "Vi phạm ngày 08/12/2026 (trừ 60 điểm) đã được hủy. Lý do: Ghi nhầm sinh viên cùng phòng. "
                        + "Điểm uy tín hiện là 100."));
    }

    @Test
    void cancelTwice_409() throws Exception {
        record(manager, an, "2026-12-08", COOKING, 10).andExpect(status().isCreated());
        cancel(manager, an, violationId(an), "Ghi nhầm sinh viên cùng phòng").andExpect(status().isOk());
        cancel(manager, an, violationId(an), "Ghi nhầm sinh viên cùng phòng").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VIOLATION_CANCELLED"))
                .andExpect(jsonPath("$.message").value("Vi phạm này đã được hủy"));
    }

    @Test
    void cancelOtherStudentsViolation_404() throws Exception {
        record(manager, binh, "2026-12-08", COOKING, 10).andExpect(status().isCreated());
        cancel(manager, an, violationId(binh), "Ghi nhầm sinh viên cùng phòng").andExpect(status().isNotFound());
        assertThat(score(binh)).isEqualTo(90);
    }

    @Test
    void scoreCanGoNegative() throws Exception {
        record(manager, an, "2026-12-01", COOKING, 100).andExpect(status().isCreated());
        record(manager, an, "2026-12-02", COOKING, 100).andExpect(status().isCreated());
        record(manager, an, "2026-12-03", COOKING, 20).andExpect(status().isCreated())
                .andExpect(jsonPath("$.score").value(-120));
    }

    @Test
    void changeStart_changesScoreAtOnce() throws Exception {
        record(manager, an, "2026-12-08", COOKING, 30).andExpect(status().isCreated());
        call(manager, "PUT", "/admin/settings", "{\"CREDIT_START\":80}").andExpect(status().isOk());
        assertThat(score(an)).isEqualTo(50);
    }

    @Test
    void futureDate_422() throws Exception {
        record(manager, an, "2026-12-10", COOKING, 10).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VIOLATION_DATE_IN_FUTURE"))
                .andExpect(jsonPath("$.message").value("Ngày vi phạm không được sau hôm nay (09/12/2026)"));
        record(manager, an, "2026-12-09", COOKING, 10).andExpect(status().isCreated());
    }

    @Test
    void contentBlankOrShort_400() throws Exception {
        record(manager, an, "2026-12-08", "          ", 10).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Nội dung vi phạm phải dài 10–500 ký tự"));
        record(manager, an, "2026-12-08", "  123456789  ", 10).andExpect(status().isBadRequest());
        record(manager, an, "2026-12-08", "x".repeat(501), 10).andExpect(status().isBadRequest());
        assertThat(jdbc.sql("SELECT count(*) FROM credit_violations").query(Long.class).single()).isZero();
    }

    @Test
    void contentTrimmed_storedStripped() throws Exception {
        record(manager, an, "2026-12-08", "  Hút thuốc trong phòng  ", 10).andExpect(status().isCreated())
                .andExpect(jsonPath("$.violations[0].content").value("Hút thuốc trong phòng"));
    }

    @Test
    void points_outOfRange_400() throws Exception {
        record(manager, an, "2026-12-08", COOKING, 0).andExpect(status().isBadRequest());
        record(manager, an, "2026-12-08", COOKING, 101).andExpect(status().isBadRequest());
        record(manager, an, "2026-12-08", COOKING, 1).andExpect(status().isCreated());
        record(manager, an, "2026-12-08", COOKING, 100).andExpect(status().isCreated());
    }

    @Test
    void cancelReasonShort_400() throws Exception {
        record(manager, an, "2026-12-08", COOKING, 10).andExpect(status().isCreated());
        cancel(manager, an, violationId(an), "ngắn").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Lý do hủy phải dài 10–500 ký tự"));
        assertThat(score(an)).isEqualTo(90);
    }

    @Test
    void staffAndAccountant_readOnly() throws Exception {
        record(manager, an, "2026-12-08", COOKING, 10).andExpect(status().isCreated());
        long v = violationId(an);
        for (Role role : List.of(Role.DORM_STAFF, Role.ACCOUNTANT)) {
            String token = bearer(role);
            call(token, "GET", "/admin/students/" + an + "/credit", null).andExpect(status().isOk());
            record(token, an, "2026-12-08", COOKING, 10).andExpect(status().isForbidden());
            cancel(token, an, v, "Ghi nhầm sinh viên cùng phòng").andExpect(status().isForbidden());
        }
        assertThat(score(an)).isEqualTo(90);
    }

    @Test
    void superAdmin_403() throws Exception {
        String admin = bearer(Role.SUPER_ADMIN);
        call(admin, "GET", "/admin/students/" + an + "/credit", null).andExpect(status().isForbidden());
        record(admin, an, "2026-12-08", COOKING, 10).andExpect(status().isForbidden());
    }

    @Test
    void student_seesOwnOnly() throws Exception {
        record(manager, an, "2026-12-08", COOKING, 10).andExpect(status().isCreated());
        record(manager, binh, "2026-12-08", COOKING, 40).andExpect(status().isCreated());
        call(token(an), "GET", "/me/credit", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.score").value(90))
                .andExpect(jsonPath("$.violations.length()").value(1));
        call(token(an), "GET", "/admin/students/" + binh + "/credit", null).andExpect(status().isForbidden());
    }

    @Test
    void unknownStudent_404() throws Exception {
        call(manager, "GET", "/admin/students/999999/credit", null).andExpect(status().isNotFound());
        record(manager, 999999, "2026-12-08", COOKING, 10).andExpect(status().isNotFound());
    }

    @Test
    void studentWithViolation_cannotBeDeleted() throws Exception {
        record(manager, an, "2026-12-08", COOKING, 10).andExpect(status().isCreated());
        cancel(manager, an, violationId(an), "Ghi nhầm sinh viên cùng phòng").andExpect(status().isOk());
        call(manager, "DELETE", "/admin/students/" + an, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IN_USE"));
    }
}
