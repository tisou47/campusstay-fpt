package vn.edu.fpt.campusstay.settings;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Inserts missing keys with their defaults; refreshes type and description from code, never the value. */
@Component
public class SettingsInitializer implements ApplicationRunner {

    private final JdbcClient jdbc;

    public SettingsInitializer(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        for (SettingKey key : SettingKey.values()) {
            jdbc.sql("""
                            INSERT INTO system_settings (key, value, value_type, description) VALUES (?, ?, ?, ?)
                            ON CONFLICT (key) DO UPDATE SET value_type = EXCLUDED.value_type, description = EXCLUDED.description""")
                    .params(key.name(), key.defaultValue(), key.type().name(), key.description()).update();
        }
    }
}
