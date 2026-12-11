package vn.edu.fpt.campusstay.operations;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import vn.edu.fpt.campusstay.IntegrationTest;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Slice 13 spec 8.2: the catalog V12 leaves behind. Other tests rewrite the shared {@code inspection_items}, so this
 * one migrates a fresh schema of its own and reads that.
 */
class CatalogMigrationIT extends IntegrationTest {

    @Autowired DataSource dataSource;
    @Autowired JdbcClient jdbc;

    record Row(long id, String code, String scope, String category, BigDecimal damagePrice, boolean active) {}

    @Test
    void catalogMatchesSpec() {
        jdbc.sql("DROP SCHEMA IF EXISTS catalog_check CASCADE").update();
        Flyway.configure().dataSource(dataSource).schemas("catalog_check").locations("classpath:db/migration").load().migrate();
        List<Row> rows = jdbc.sql("""
                        SELECT id, code, scope, category, damage_price, active FROM catalog_check.inspection_items
                        ORDER BY active DESC, sort_order, id""").query(Row.class).list();
        jdbc.sql("DROP SCHEMA catalog_check CASCADE").update();

        Map<String, String[]> spec = new java.util.LinkedHashMap<>();
        spec.put("BED", new String[] {"Nội thất", "PERSONAL", "1500000"});
        spec.put("DESK", new String[] {"Nội thất", "PERSONAL", "600000"});
        spec.put("WARDROBE", new String[] {"Nội thất", "PERSONAL", "1200000"});
        spec.put("WARDROBE_KEY", new String[] {"Nội thất", "PERSONAL", "100000"});
        spec.put("AIR_CON", new String[] {"Thiết bị", "SHARED", "8000000"});
        spec.put("CURTAIN", new String[] {"Thiết bị", "SHARED", "500000"});
        spec.put("WATER_HEATER", new String[] {"Thiết bị", "SHARED", "2500000"});
        spec.put("CEILING_LIGHT", new String[] {"Chiếu sáng", "SHARED", "300000"});
        spec.put("WALL_LIGHT", new String[] {"Chiếu sáng", "SHARED", "250000"});
        spec.put("FAUCET", new String[] {"Phòng tắm", "SHARED", "300000"});
        spec.put("SHOWER", new String[] {"Phòng tắm", "SHARED", "500000"});
        spec.put("TOILET", new String[] {"Phòng tắm", "SHARED", "2000000"});
        spec.put("SINK", new String[] {"Phòng tắm", "SHARED", "1000000"});
        spec.put("WALLS", new String[] {"Hoàn thiện", "SHARED", "500000"});
        spec.put("FLOOR", new String[] {"Hoàn thiện", "SHARED", "500000"});
        spec.put("DOOR", new String[] {"Hoàn thiện", "SHARED", "3000000"});
        spec.put("WINDOW", new String[] {"Hoàn thiện", "SHARED", "800000"});

        List<Row> active = rows.stream().filter(Row::active).toList();
        assertThat(active).extracting(Row::code).containsExactlyElementsOf(spec.keySet());
        for (Row r : active) {
            String[] s = spec.get(r.code());
            assertThat(r.category()).as(r.code()).isEqualTo(s[0]);
            assertThat(r.scope()).as(r.code()).isEqualTo(s[1]);
            assertThat(r.damagePrice()).as(r.code()).isEqualByComparingTo(s[2]);
        }
        assertThat(rows.stream().filter(r -> !r.active()).map(Row::code))
                .containsExactlyInAnyOrder("MATTRESS", "CHAIR", "FAN", "KEY", "LAMP");
        // V8 seeded BED, MATTRESS, WARDROBE, DESK, CHAIR, FAN, AIR_CON… in this order: kept codes keep their ids.
        Map<String, Long> ids = new java.util.HashMap<>();
        rows.forEach(r -> ids.put(r.code(), r.id()));
        assertThat(ids).containsEntry("BED", 1L).containsEntry("WARDROBE", 3L).containsEntry("DESK", 4L)
                .containsEntry("AIR_CON", 7L);
    }
}
