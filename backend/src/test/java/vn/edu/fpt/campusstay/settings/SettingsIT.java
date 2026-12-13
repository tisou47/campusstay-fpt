package vn.edu.fpt.campusstay.settings;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.IntegrationTest;
import vn.edu.fpt.campusstay.auth.Role;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SettingsIT extends IntegrationTest {

    @Autowired
    SettingsService settings;
    @Autowired
    JdbcClient jdbc;

    String accountant;

    @BeforeEach
    void resetToDefaults() {
        for (SettingKey key : SettingKey.values()) {
            jdbc.sql("UPDATE system_settings SET value = ? WHERE key = ?").params(key.defaultValue(), key.name()).update();
        }
        accountant = bearer(Role.ACCOUNTANT);
    }

    private ResultActions putSettings(String json) throws Exception {
        return mvc.perform(put("/api/v1/admin/settings").header("Authorization", accountant)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void defaultsInsertedOnStartup() throws Exception {
        mvc.perform(get("/api/v1/admin/settings").header("Authorization", accountant))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(28)))
                .andExpect(jsonPath("$[0].key").value("ELEC_PRICE_PER_KWH"))
                .andExpect(jsonPath("$[0].value").value(2500))
                .andExpect(jsonPath("$[0].type").value("MONEY"))
                .andExpect(jsonPath("$[0].group").value("FINANCE"))
                .andExpect(jsonPath("$[0].description").isNotEmpty());
        assertThat(settings.getMoney(SettingKey.ELEC_PRICE_PER_KWH)).isEqualByComparingTo("2500");
        assertThat(settings.getInt(SettingKey.HOLD_HOURS)).isEqualTo(24);
        assertThat(settings.getInt(SettingKey.UTILITY_DUE_DAYS)).isEqualTo(10);
        assertThat(settings.getDecimal(SettingKey.MATCH_WEIGHT_LIFESTYLE)).isEqualByComparingTo("60");
    }

    @Test
    void update_valid_persistsAndServiceReadsIt() throws Exception {
        putSettings("""
                {"ELEC_PRICE_PER_KWH":4000,"MATCH_WEIGHT_LIFESTYLE":55,"MATCH_WEIGHT_COHORT":30}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].value").value(4000));
        assertThat(settings.getMoney(SettingKey.ELEC_PRICE_PER_KWH)).isEqualTo(new BigDecimal("4000"));
        assertThat(settings.getInt(SettingKey.MATCH_WEIGHT_COHORT)).isEqualTo(30);
    }

    @Test
    void outOfRange_returns422() throws Exception {
        putSettings("""
                {"ELEC_PRICE_PER_KWH":100001,"HOLD_HOURS":0}""")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_SETTINGS"))
                .andExpect(jsonPath("$.details.ELEC_PRICE_PER_KWH").exists())
                .andExpect(jsonPath("$.details.HOLD_HOURS").exists());
        assertThat(settings.getMoney(SettingKey.ELEC_PRICE_PER_KWH)).isEqualByComparingTo("2500");
    }

    @Test
    void weightsNotSumming100_returns422() throws Exception {
        putSettings("""
                {"MATCH_WEIGHT_LIFESTYLE":70}""")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_SETTINGS"))
                .andExpect(jsonPath("$.details.MATCH_WEIGHT_TOTAL").exists());
        assertThat(settings.getInt(SettingKey.MATCH_WEIGHT_LIFESTYLE)).isEqualTo(60);
    }

    @Test
    void unknownKey_returns422() throws Exception {
        putSettings("""
                {"NO_SUCH_KEY":1}""")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_SETTINGS"))
                .andExpect(jsonPath("$.details.NO_SUCH_KEY").exists());
    }

    @Test
    void numberWithSurroundingSpaces_isAccepted() throws Exception {
        putSettings("""
                {"HOLD_HOURS":" 36 "}""")
                .andExpect(status().isOk());
    }

    @Test
    void nonNumericOrFraction_returns422() throws Exception {
        putSettings("""
                {"ELEC_PRICE_PER_KWH":"abc","HOLD_HOURS":1.5,"NO_SHOW_DAYS":null}""")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_SETTINGS"))
                .andExpect(jsonPath("$.details.ELEC_PRICE_PER_KWH").exists())
                .andExpect(jsonPath("$.details.HOLD_HOURS").exists())
                .andExpect(jsonPath("$.details.NO_SHOW_DAYS").exists());
    }

    @Test
    void studentCodePattern_isText() throws Exception {
        mvc.perform(get("/api/v1/admin/settings").header("Authorization", accountant))
                .andExpect(jsonPath("$[?(@.key=='STUDENT_CODE_PATTERN')].type").value(contains("TEXT")))
                .andExpect(jsonPath("$[?(@.key=='STUDENT_CODE_PATTERN')].value").value(contains("^[A-Z]{2}\\d{6}$")));
        assertThat(settings.getString(SettingKey.STUDENT_CODE_PATTERN)).isEqualTo("^[A-Z]{2}\\d{6}$");
    }

    @Test
    void studentCodePattern_invalidRegexBlankOrNumber_returns422() throws Exception {
        putSettings("""
                {"STUDENT_CODE_PATTERN":"[A-Z"}""")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.details.STUDENT_CODE_PATTERN").exists());
        putSettings("""
                {"STUDENT_CODE_PATTERN":"  "}""")
                .andExpect(status().isUnprocessableContent());
        putSettings("""
                {"STUDENT_CODE_PATTERN":12}""")
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void studentCodePattern_canBeChanged() throws Exception {
        putSettings("""
                {"STUDENT_CODE_PATTERN":"^[A-Z]{2}\\\\d{7}$"}""")
                .andExpect(status().isOk());
        assertThat(settings.getString(SettingKey.STUDENT_CODE_PATTERN)).isEqualTo("^[A-Z]{2}\\d{7}$");
    }

    @Test
    void bankSettings_areFinanceText_andValidated() throws Exception {
        mvc.perform(get("/api/v1/admin/settings").header("Authorization", accountant))
                .andExpect(jsonPath("$[?(@.key=='BANK_BIN')].value").value(contains("970422")))
                .andExpect(jsonPath("$[?(@.key=='BANK_BIN')].group").value(contains("FINANCE")))
                .andExpect(jsonPath("$[?(@.key=='BANK_ACCOUNT_NO')].value").value(contains("0000000000")))
                .andExpect(jsonPath("$[?(@.key=='BANK_ACCOUNT_NAME')].value").value(contains("KTX DAI HOC FPT")));
        putSettings("""
                {"BANK_BIN":"12AB","BANK_ACCOUNT_NO":"12345","BANK_ACCOUNT_NAME":"Ký túc xá"}""")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_SETTINGS"))
                .andExpect(jsonPath("$.details.BANK_BIN").exists())
                .andExpect(jsonPath("$.details.BANK_ACCOUNT_NO").exists())
                .andExpect(jsonPath("$.details.BANK_ACCOUNT_NAME").exists());
        putSettings("""
                {"BANK_BIN":"970436","BANK_ACCOUNT_NO":"1234567890123","BANK_ACCOUNT_NAME":"KTX FPT TAN UYEN"}""")
                .andExpect(status().isOk());
        assertThat(settings.getString(SettingKey.BANK_BIN)).isEqualTo("970436");
    }

    /** Lát 24 BR-DN-04, BR-DN-05: FPT prices by default; the split mode is NIGHTS or EQUAL. */
    @Test
    void lat24_defaultsAndSplitMode() throws Exception {
        assertThat(settings.getMoney(SettingKey.WATER_PRICE_PER_M3)).isEqualByComparingTo("10000");
        assertThat(settings.getString(SettingKey.UTILITY_SPLIT_MODE)).isEqualTo("NIGHTS");
        putSettings("""
                {"UTILITY_SPLIT_MODE":"EQUAL"}""").andExpect(status().isOk());
        assertThat(settings.getString(SettingKey.UTILITY_SPLIT_MODE)).isEqualTo("EQUAL");
        putSettings("""
                {"UTILITY_SPLIT_MODE":"HALF"}""")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.details.UTILITY_SPLIT_MODE").value("Chỉ nhận NIGHTS hoặc EQUAL"));
    }

    /** Lát 25 BR-UT-01, BR-UT-05: BA defaults 100 and 50, group REGISTRATION. */
    @Test
    void lat25_creditDefaultsAndRanges() throws Exception {
        assertThat(settings.getInt(SettingKey.CREDIT_START)).isEqualTo(100);
        assertThat(settings.getInt(SettingKey.CREDIT_MIN_TO_REGISTER)).isEqualTo(50);
        assertThat(SettingKey.CREDIT_START.group()).isEqualTo("REGISTRATION");
        assertThat(SettingKey.CREDIT_MIN_TO_REGISTER.group()).isEqualTo("REGISTRATION");
        putSettings("""
                {"CREDIT_START":0,"CREDIT_MIN_TO_REGISTER":1001}""")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.details.CREDIT_START").exists())
                .andExpect(jsonPath("$.details.CREDIT_MIN_TO_REGISTER").exists());
        putSettings("""
                {"CREDIT_START":1001}""").andExpect(status().isUnprocessableContent());
        putSettings("""
                {"CREDIT_START":1000,"CREDIT_MIN_TO_REGISTER":0}""").andExpect(status().isOk());
        assertThat(settings.getInt(SettingKey.CREDIT_MIN_TO_REGISTER)).isZero();
    }
}
