package vn.edu.fpt.campusstay.audit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Slice 15 BA 8.3 A: the two SQL files of the defense demo, run here exactly as they are fed to psql. */
class AuditDemoSqlIT extends OperationsTestBase {

    @Autowired AuditCheckService checks;
    @Autowired DataSource dataSource;

    void runFile(String name) throws Exception {
        String sql = Files.readString(Path.of("../docs/demo/" + name));
        try (Connection c = dataSource.getConnection(); Statement s = c.createStatement()) {
            s.execute(sql);
        }
    }

    long refund(String studentCode, String room) throws Exception {
        long s = student(studentCode, Gender.MALE);
        long b = booking(s, bed(room(r4, room, Gender.MALE), "B1"), fall, "CHECKED_OUT");
        long id = jdbc.sql("""
                        INSERT INTO refunds (student_id, booking_id, kind, amount, reason, created_at)
                        VALUES (?, ?, 'DEPOSIT', 500000, 'Hoàn cọc', now()) RETURNING id""")
                .params(s, b).query(Long.class).single();
        call(accountant, "POST", "/admin/refunds/" + id + "/refund",
                "{\"refundedOn\":\"2026-12-09\",\"reference\":\"FT123\"}").andExpect(status().isOk());
        return jdbc.sql("SELECT max(id) FROM audit_log").query(Long.class).single();
    }

    String log() {
        return jdbc.sql("SELECT string_agg(a::text, E'\\n' ORDER BY id) FROM audit_log a").query(String.class).single();
    }

    @Test
    void tamperThenRestore() throws Exception {
        call(manager, "PUT", "/admin/settings", "{\"HOLD_HOURS\":12}").andExpect(status().isOk());
        long row = refund("SE180001", "101");
        refund("SE180002", "102");
        String before = log();
        assertThat(checks.run(null).passed()).isTrue();

        for (int i = 0; i < 2; i++) { // running it twice by accident changes nothing more
            runFile("sua-len-nhat-ky.sql");
            AuditCheckService.CheckView c = checks.run(null);
            assertThat(c.errorKind()).isEqualTo("CONTENT");
            assertThat(c.brokenId()).isEqualTo(row);
        }
        runFile("khoi-phuc-nhat-ky.sql");
        runFile("khoi-phuc-nhat-ky.sql");
        assertThat(log()).isEqualTo(before);
        assertThat(checks.run(null).passed()).isTrue();
        assertThatThrownBy(() -> jdbc.sql("UPDATE audit_log SET reason = 'x'").update()).isInstanceOf(DataAccessException.class);
    }
}
