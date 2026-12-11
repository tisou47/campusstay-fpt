package vn.edu.fpt.campusstay.settings;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.stream.Collectors;

/** System parameters. Later slices read them with getMoney / getInt / getDecimal / getString. */
@Service
public class SettingsService {

    /** {@code value} is a BigDecimal for numeric types and a String for TEXT; min/max are null for TEXT. */
    public record SettingView(String key, SettingType type, String group, Object value, BigDecimal min,
                              BigDecimal max, String description, Instant updatedAt) {}

    private record Row(String key, String value, Instant updatedAt) {}

    private static final List<SettingKey> WEIGHTS =
            List.of(SettingKey.MATCH_WEIGHT_LIFESTYLE, SettingKey.MATCH_WEIGHT_COHORT, SettingKey.MATCH_WEIGHT_MAJOR);
    private static final int MAX_TEXT_LENGTH = 200;

    private final JdbcClient jdbc;
    private final AuditService audit;

    public SettingsService(JdbcClient jdbc, AuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    public BigDecimal getMoney(SettingKey key) {
        return getDecimal(key);
    }

    public int getInt(SettingKey key) {
        return getDecimal(key).intValueExact();
    }

    public BigDecimal getDecimal(SettingKey key) {
        return new BigDecimal(getString(key));
    }

    public String getString(SettingKey key) {
        return jdbc.sql("SELECT value FROM system_settings WHERE key = ?")
                .param(key.name()).query(String.class).optional().orElse(key.defaultValue());
    }

    @Transactional(readOnly = true)
    public List<SettingView> list() {
        Map<String, Row> rows = rows();
        return Arrays.stream(SettingKey.values()).map(k -> {
            Row row = rows.get(k.name());
            String raw = row == null ? k.defaultValue() : row.value();
            return new SettingView(k.name(), k.type(), k.group(),
                    k.type() == SettingType.TEXT ? raw : new BigDecimal(raw), k.min(), k.max(), k.description(),
                    row == null ? null : row.updatedAt());
        }).toList();
    }

    /** Validates every value (and the weight total after the update) before writing any; 422 lists each problem. */
    @Transactional
    public List<SettingView> update(Map<String, Object> values) {
        Map<String, Object> errors = new LinkedHashMap<>();
        Map<SettingKey, String> parsed = new EnumMap<>(SettingKey.class);
        values.forEach((name, raw) -> {
            SettingKey key = Arrays.stream(SettingKey.values()).filter(k -> k.name().equals(name)).findFirst().orElse(null);
            if (key == null) {
                errors.put(name, "Khóa cấu hình không tồn tại");
                return;
            }
            String problem = key.type() == SettingType.TEXT ? textProblem(key, raw) : problem(key, raw);
            if (problem != null) {
                errors.put(name, problem);
            } else {
                parsed.put(key, key.type() == SettingType.TEXT ? raw.toString().trim()
                        : new BigDecimal(raw.toString().trim()).stripTrailingZeros().toPlainString());
            }
        });
        if (errors.isEmpty()) {
            BigDecimal total = WEIGHTS.stream().map(k -> parsed.containsKey(k) ? new BigDecimal(parsed.get(k)) : getDecimal(k))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            if (total.compareTo(BigDecimal.valueOf(100)) != 0) {
                errors.put("MATCH_WEIGHT_TOTAL", "Tổng ba trọng số ghép phòng phải bằng 100 (hiện là " + total.toPlainString() + ")");
            }
        }
        if (!errors.isEmpty()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_SETTINGS", "Cấu hình không hợp lệ", errors);
        }
        Map<String, Row> old = rows();
        parsed.forEach((key, value) -> {
            jdbc.sql("UPDATE system_settings SET value = ?, updated_at = now(), updated_by = ? WHERE key = ?")
                    .params(value, CurrentUser.id(), key.name()).update();
            Row before = old.get(key.name());
            audit.record("SETTING_UPDATE", AuditTarget.setting(key.name()),
                    Map.of("value", before == null ? key.defaultValue() : before.value()), Map.of("value", value), null);
        });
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

    // A TEXT key either has a format of its own, or is itself a regex and must compile.
    private static String textProblem(SettingKey key, Object raw) {
        if (!(raw instanceof String s) || s.isBlank()) {
            return "Không được để trống";
        }
        if (s.trim().length() > MAX_TEXT_LENGTH) {
            return "Tối đa " + MAX_TEXT_LENGTH + " ký tự";
        }
        if (key.textPattern() != null) {
            return s.trim().matches(key.textPattern()) ? null : key.textProblem();
        }
        try {
            Pattern.compile(s.trim());
        } catch (PatternSyntaxException e) {
            return "Biểu thức chính quy không hợp lệ";
        }
        return null;
    }

    private Map<String, Row> rows() {
        return jdbc.sql("SELECT key, value, updated_at FROM system_settings").query(Row.class).list().stream()
                .collect(Collectors.toMap(Row::key, r -> r));
    }
}
