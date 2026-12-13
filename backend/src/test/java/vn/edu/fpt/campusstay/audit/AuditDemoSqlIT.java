package vn.edu.fpt.campusstay.audit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.mock.web.MockMultipartFile;
import vn.edu.fpt.campusstay.operations.OperationsTestBase;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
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

    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D};

    /** A staff photo upload: its "Tải ảnh lên" row has no reason, as in the demo (lát 23: no refund row to tamper). */
    long photo() throws Exception {
        mvc.perform(multipart("/api/v1/admin/files").file(new MockMultipartFile("file", "a.png", "image/png", PNG))
                .header("Authorization", staff)).andExpect(status().is2xxSuccessful());
        return jdbc.sql("SELECT max(id) FROM audit_log").query(Long.class).single();
    }

    String log() {
        return jdbc.sql("SELECT string_agg(a::text, E'\\n' ORDER BY id) FROM audit_log a").query(String.class).single();
    }

    @Test
    void tamperThenRestore() throws Exception {
        call(manager, "PUT", "/admin/settings", "{\"HOLD_HOURS\":12}").andExpect(status().isOk());
        long row = photo();
        photo();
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
