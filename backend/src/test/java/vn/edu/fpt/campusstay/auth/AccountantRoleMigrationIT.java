package vn.edu.fpt.campusstay.auth;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import vn.edu.fpt.campusstay.IntegrationTest;

import javax.sql.DataSource;
import java.sql.Connection;

import static org.assertj.core.api.Assertions.assertThat;

/** V42: the manager took over the accountant's work, so accounts from before keep working. Runs on a schema of its own. */
class AccountantRoleMigrationIT extends IntegrationTest {

    static final String SCHEMA = "accountant_check";

    @Autowired DataSource dataSource;
    @Autowired JdbcClient shared;

    Connection conn;
    JdbcClient db;

    @BeforeEach
    void toV41() throws Exception {
        shared.sql("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE").update();
        flyway("41").migrate();
        conn = dataSource.getConnection();
        conn.createStatement().execute("SET search_path TO " + SCHEMA);
        db = JdbcClient.create(new SingleConnectionDataSource(conn, true));
    }

    @AfterEach
    void drop() throws Exception {
        conn.createStatement().execute("RESET search_path"); // the pool hands this connection to later tests
        conn.close();
        shared.sql("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE").update();
    }

    Flyway flyway(String target) {
        return Flyway.configure().dataSource(dataSource).schemas(SCHEMA).locations("classpath:db/migration").target(target).load();
    }

    @Test
    void accountantsBecomeManagers_onceEach_signedOut_andLogged() {
        db.sql("""
                INSERT INTO users (email, roles, token_version) VALUES
                    ('money@x', '{ACCOUNTANT}', 3), ('both@x', '{ACCOUNTANT,DORM_STAFF}', 0),
                    ('boss@x', '{ACCOUNTANT,DORM_MANAGER,DORM_STAFF,SUPER_ADMIN}', 0), ('desk@x', '{DORM_STAFF}', 5)""").update();

        flyway("42").migrate();

        assertThat(db.sql("SELECT email || ' ' || array_to_string(roles, ',') || ' ' || token_version FROM users ORDER BY id")
                .query(String.class).list()).containsExactly("money@x DORM_MANAGER 4", "both@x DORM_MANAGER,DORM_STAFF 1",
                "boss@x DORM_MANAGER,DORM_STAFF,SUPER_ADMIN 1", "desk@x DORM_STAFF 5");
        assertThat(db.sql("""
                        SELECT before_state->>'roles' || ' > ' || (after_state->>'roles') FROM audit_log
                        WHERE action = 'ACCOUNT_UPDATE' ORDER BY id""").query(String.class).list())
                .hasSize(3).first().isEqualTo("[\"ACCOUNTANT\"] > [\"DORM_MANAGER\"]");
        assertThat(db.sql("""
                        SELECT count(*) FROM (SELECT hash, prev_hash, lag(hash, 1, repeat('0', 64)::bpchar) OVER (ORDER BY id) AS before,
                            audit_log_hash(id, occurred_at, actor_id, actor_roles, action, target_type, target_id, before_state,
                                after_state, reason, prev_hash) AS actual FROM audit_log) c
                        WHERE hash <> actual OR prev_hash <> before""").query(Long.class).single()).isZero();
    }
}
