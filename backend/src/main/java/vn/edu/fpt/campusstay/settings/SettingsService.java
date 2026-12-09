package vn.edu.fpt.campusstay.settings;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** System parameters. Later slices read them with getMoney / getInt / getDecimal. */
@Service
public class SettingsService {

    public record SettingView(String key, SettingType type, String group, BigDecimal value, BigDecimal min,
                              BigDecimal max, String description, Instant updatedAt) {}

    private record Row(String key, String value, Instant updatedAt) {}

    private static final List<SettingKey> WEIGHTS =
            List.of(SettingKey.MATCH_WEIGHT_LIFESTYLE, SettingKey.MATCH_WEIGHT_COHORT, SettingKey.MATCH_WEIGHT_MAJOR);

    private final JdbcClient jdbc;

    public SettingsService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public BigDecimal getMoney(SettingKey key) {
        return getDecimal(key);
    }

    public int getInt(SettingKey key) {
        return getDecimal(key).intValueExact();
    }

    public BigDecimal getDecimal(SettingKey key) {
        return new BigDecimal(jdbc.sql("SELECT value FROM system_settings WHERE key = ?")
                .param(key.name()).query(String.class).optional().orElse(key.defaultValue()));
    }

    @Transactional(readOnly = true)
    public List<SettingView> list() {
        Map<String, Row> rows = rows();
        return Arrays.stream(SettingKey.values()).map(k -> {
            Row row = rows.get(k.name());
            return new SettingView(k.name(), k.type(), k.group(),
                    new BigDecimal(row == null ? k.defaultValue() : row.value()), k.min(), k.max(), k.description(),
                    row == null ? null : row.updatedAt());
        }).toList();
    }

    /** Validates every value (and the weight total after the update) before writing any; 422 lists each problem. */
    @Transactional
    public List<SettingView> update(Map<String, Object> values) {
        Map<String, Object> errors = new LinkedHashMap<>();
        Map<SettingKey, BigDecimal> parsed = new EnumMap<>(SettingKey.class);
        values.forEach((name, raw) -> {
            SettingKey key = Arrays.stream(SettingKey.values()).filter(k -> k.name().equals(name)).findFirst().orElse(null);
            if (key == null) {
                errors.put(name, "Khóa cấu hình không tồn tại");
                return;
            }
            String problem = problem(key, raw);
            if (problem != null) {
                errors.put(name, problem);
            } else {
                parsed.put(key, new BigDecimal(raw.toString().trim()));
            }
        });
        if (errors.isEmpty()) {
            BigDecimal total = WEIGHTS.stream().map(k -> parsed.containsKey(k) ? parsed.get(k) : getDecimal(k))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            if (total.compareTo(BigDecimal.valueOf(100)) != 0) {
                errors.put("MATCH_WEIGHT_TOTAL", "Tổng ba trọng số ghép phòng phải bằng 100 (hiện là " + total.toPlainString() + ")");
            }
        }
        if (!errors.isEmpty()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_SETTINGS", "Cấu hình không hợp lệ", errors);
        }
        parsed.forEach((key, value) -> jdbc.sql(
                        "UPDATE system_settings SET value = ?, updated_at = now(), updated_by = ? WHERE key = ?")
                .params(value.stripTrailingZeros().toPlainString(), CurrentUser.id(), key.name()).update());
        return list();
    }

    private static String problem(SettingKey key, Object raw) {
        if (!(raw instanceof Number) && !(raw instanceof String)) {
            return "Phải là số";
        }
        BigDecimal value;
        try {
            value = new BigDecimal(raw.toString().trim());
        } catch (NumberFormatException e) {
            return "Phải là số";
        }
        if (key.type() != SettingType.DECIMAL && value.stripTrailingZeros().scale() > 0) {
            return "Phải là số nguyên";
        }
        if (value.compareTo(key.min()) < 0 || value.compareTo(key.max()) > 0) {
            return "Phải trong khoảng " + key.min().toPlainString() + " – " + key.max().toPlainString();
        }
        return null;
    }

    private Map<String, Row> rows() {
        return jdbc.sql("SELECT key, value, updated_at FROM system_settings").query(Row.class).list().stream()
                .collect(Collectors.toMap(Row::key, r -> r));
    }
}
