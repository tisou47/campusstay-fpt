package vn.edu.fpt.campusstay.operations;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.Gender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec slice 8 §3, tests 6, 7 and 12 (readings part). Clock: 2026-12-09. */
class UtilityReadingIT extends UtilityTestBase {

    long room101;
    long room102;

    @BeforeEach
    void rooms() {
        room101 = room(r4, "101", Gender.MALE);
        room102 = room(r4, "102", Gender.MALE);
        stay(student("SE180001", Gender.MALE), bed(room101, "B1"), fall, "2026-09-07", null);
    }

    @Test
    void sheetListsRoomsByNumberValue() throws Exception {
        room(r4, "1001", Gender.MALE);
        long nov = period("2026-11", "OPEN");
        call(staff, "GET", PERIODS + "/" + nov + "/readings?buildingId=" + buildingA, null)
                .andExpect(jsonPath("$[*].roomNumber").value(contains("101", "102", "1001")));
    }

    @Test
    void openNovember_ok_openDecember_422MonthNotEnded() throws Exception {
        open(manager, "2026-11").andExpect(status().isOk())
                .andExpect(jsonPath("$.month").value("2026-11-01")).andExpect(jsonPath("$.status").value("OPEN"));
        open(manager, "2026-12").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("MONTH_NOT_ENDED"));
    }

    @Test
    void openTwice_409PeriodExists() throws Exception {
        open(manager, "2026-11").andExpect(status().isOk());
        open(manager, "2026-11").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PERIOD_EXISTS"));
    }

    @Test
    void currBelowPrev_422() throws Exception {
        long p = period("2026-11", "OPEN");
        save(staff, p, room101, "{\"elecPrev\":100,\"elecCurr\":90,\"waterPrev\":10,\"waterCurr\":12}")
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("READING_DECREASED"));
        save(staff, p, room101, "{\"elecPrev\":100,\"elecCurr\":120,\"waterPrev\":10,\"waterCurr\":9}")
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("READING_DECREASED"));
    }

    @Test
    void prevAutoFilledFromPreviousMonth() throws Exception {
        long oct = period("2026-10", "ISSUED");
        reading(oct, room101, 1000, 1200, 100, 120);
        long nov = period("2026-11", "OPEN");
        call(staff, "GET", PERIODS + "/" + nov + "/readings?buildingId=" + buildingA, null)
                .andExpect(jsonPath("$[0].roomId").value(room101))
                .andExpect(jsonPath("$[0].autoElecPrev").value(1200.0))
                .andExpect(jsonPath("$[0].autoWaterPrev").value(120.0));
        save(staff, nov, room101, "{\"elecCurr\":1300,\"waterCurr\":130}").andExpect(status().isOk())
                .andExpect(jsonPath("$.elecPrev").value(1200.0));
        assertThat(count("SELECT count(*) FROM meter_readings WHERE period_id = ? AND elec_prev = 1200", nov)).isEqualTo(1);
    }

    @Test
    void changePrevWithoutMeterReplaced_422PrevLocked() throws Exception {
        reading(period("2026-10", "ISSUED"), room101, 1000, 1200, 100, 120);
        long nov = period("2026-11", "OPEN");
        save(staff, nov, room101, "{\"elecPrev\":0,\"elecCurr\":50,\"waterCurr\":130}")
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("PREV_LOCKED"));
    }

    // R5: TC-094
    @Test
    void meterReplacedWithNote_acceptsNewPrev() throws Exception {
        reading(period("2026-10", "ISSUED"), room101, 1000, 1200, 100, 120);
        long nov = period("2026-11", "OPEN");
        save(staff, nov, room101, "{\"elecPrev\":0,\"elecCurr\":50,\"waterCurr\":130,\"meterReplaced\":true}")
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("NOTE_REQUIRED"));
        save(staff, nov, room101, "{\"elecPrev\":0,\"elecCurr\":50,\"waterCurr\":130,\"meterReplaced\":true,\"note\":\"Thay công tơ điện 10/11\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.elecPrev").value(0.0))
                .andExpect(jsonPath("$.waterPrev").value(120.0)).andExpect(jsonPath("$.meterReplaced").value(true));
    }

    @Test
    void firstMonthWithoutPrev_422PrevRequired() throws Exception {
        long nov = period("2026-11", "OPEN");
        save(staff, nov, room101, "{\"elecCurr\":50,\"waterCurr\":5}")
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("PREV_REQUIRED"));
        save(staff, nov, room101, "{\"elecPrev\":10,\"elecCurr\":50,\"waterPrev\":1,\"waterCurr\":5}").andExpect(status().isOk());
    }

    @Test
    void listRequiredRooms() throws Exception {
        long nov = period("2026-11", "OPEN");
        call(manager, "GET", PERIODS + "/" + nov + "/readings?buildingId=" + buildingA, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].roomNumber").value(contains("101", "102")))
                .andExpect(jsonPath("$[0].required").value(true)).andExpect(jsonPath("$[0].nights").value(30))
                .andExpect(jsonPath("$[1].required").value(false));
    }

    @Test
    void saveTwice_updates() throws Exception {
        long nov = period("2026-11", "OPEN");
        save(staff, nov, room101, "{\"elecPrev\":10,\"elecCurr\":50,\"waterPrev\":1,\"waterCurr\":5}").andExpect(status().isOk());
        save(manager, nov, room101, "{\"elecPrev\":10,\"elecCurr\":70,\"waterPrev\":1,\"waterCurr\":5}").andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM meter_readings WHERE period_id = ?", nov)).isEqualTo(1);
        assertThat(count("SELECT elec_curr::bigint FROM meter_readings WHERE period_id = ?", nov)).isEqualTo(70);
    }

    // R5: TC-095
    @Test
    void anomaly_warnsButSaves() throws Exception {
        reading(period("2026-08", "ISSUED"), room101, 0, 100, 0, 10);
        reading(period("2026-09", "ISSUED"), room101, 100, 200, 10, 20);
        reading(period("2026-10", "ISSUED"), room101, 200, 300, 20, 30);
        long nov = period("2026-11", "OPEN");
        save(staff, nov, room101, "{\"elecCurr\":900,\"waterCurr\":40}").andExpect(status().isOk())
                .andExpect(jsonPath("$.warnings", hasSize(1)))
                .andExpect(jsonPath("$.warnings[0]", containsString("điện")));
    }

    // R5: TC-097
    @Test
    void csvOneBadRow_nothingSaved() throws Exception {
        long nov = period("2026-11", "OPEN");
        csv(staff, nov, """
                building_code,room_number,elec_curr,water_curr,elec_prev,water_prev,meter_replaced,note
                DOM_A,101,120,12,100,10,,
                DOM_A,102,abc,5,0,0,,
                DOM_A,999,10,1,0,0,,
                """).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3)).andExpect(jsonPath("$.saved").value(0))
                .andExpect(jsonPath("$.errors[*].row").value(contains(3, 4)));
        assertThat(count("SELECT count(*) FROM meter_readings")).isZero();
    }

    // ---------------------------------------------------------------- lát 24: old months, locks, inactive rooms

    long elecPrevOf(long periodId) {
        return count("SELECT elec_prev::bigint FROM meter_readings WHERE period_id = ? AND room_id = ?", periodId, room101);
    }

    @Test
    void editOldMonth_rewritesNextMonthPrev() throws Exception {
        long oct = period("2026-10", "OPEN");
        reading(oct, room101, 1000, 1100, 100, 110);
        long nov = period("2026-11", "OPEN");
        reading(nov, room101, 1100, 1180, 110, 118);
        save(staff, oct, room101, "{\"elecPrev\":1000,\"elecCurr\":1120,\"waterPrev\":100,\"waterCurr\":112}").andExpect(status().isOk());
        assertThat(elecPrevOf(nov)).isEqualTo(1120);
        assertThat(count("SELECT elec_curr::bigint FROM meter_readings WHERE period_id = ?", nov)).isEqualTo(1180);
        assertThat(count("SELECT water_prev::bigint FROM meter_readings WHERE period_id = ?", nov)).isEqualTo(112);
    }

    @Test
    void editOldMonth_nextCurrBelow_422() throws Exception {
        long oct = period("2026-10", "OPEN");
        reading(oct, room101, 1000, 1100, 100, 110);
        long nov = period("2026-11", "OPEN");
        reading(nov, room101, 1100, 1180, 110, 118);
        save(staff, oct, room101, "{\"elecPrev\":1000,\"elecCurr\":1200,\"waterPrev\":100,\"waterCurr\":112}").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("READING_DECREASED"))
                .andExpect(jsonPath("$.message").value("Chỉ số cuối mới lớn hơn chỉ số cuối tháng 11/2026 (1180 kWh)"));
        assertThat(count("SELECT elec_curr::bigint FROM meter_readings WHERE period_id = ?", oct)).isEqualTo(1100);
        assertThat(elecPrevOf(nov)).isEqualTo(1100);
    }

    @Test
    void editOldMonth_nextMeterReplaced_prevKept() throws Exception {
        long oct = period("2026-10", "OPEN");
        reading(oct, room101, 1000, 1100, 100, 110);
        long nov = period("2026-11", "OPEN");
        reading(nov, room101, 0, 80, 110, 118);
        jdbc.sql("UPDATE meter_readings SET meter_replaced = TRUE, note = 'Thay công tơ' WHERE period_id = ?").param(nov).update();
        save(staff, oct, room101, "{\"elecPrev\":1000,\"elecCurr\":1120,\"waterPrev\":100,\"waterCurr\":112}").andExpect(status().isOk());
        assertThat(elecPrevOf(nov)).isZero();
    }

    @Test
    void csvOldMonth_rewritesNextPrev() throws Exception {
        long oct = period("2026-10", "OPEN");
        reading(oct, room101, 1000, 1100, 100, 110);
        long nov = period("2026-11", "OPEN");
        reading(nov, room101, 1100, 1180, 110, 118);
        csv(staff, oct, """
                building_code,room_number,elec_curr,water_curr,elec_prev,water_prev
                DOM_A,101,1120,112,1000,100
                """).andExpect(status().isOk()).andExpect(jsonPath("$.saved").value(1));
        assertThat(elecPrevOf(nov)).isEqualTo(1120);
        csv(staff, oct, """
                building_code,room_number,elec_curr,water_curr,elec_prev,water_prev
                DOM_A,101,1200,112,1000,100
                """).andExpect(status().isOk()).andExpect(jsonPath("$.saved").value(0))
                .andExpect(jsonPath("$.errors[0].row").value(2));
        assertThat(elecPrevOf(nov)).isEqualTo(1120);
    }

    @Test
    void runPreviewed_editAllowed() throws Exception {
        jdbc.sql("UPDATE utility_runs SET status = 'PREVIEWED' WHERE id = ?").param(run(fall)).update();
        long nov = period("2026-11", "OPEN");
        save(staff, nov, room101, "{\"elecPrev\":10,\"elecCurr\":50,\"waterPrev\":1,\"waterCurr\":5}").andExpect(status().isOk());
    }

    @Test
    void runIssued_monthLocked_409_screenAndCsv() throws Exception {
        jdbc.sql("UPDATE utility_runs SET status = 'ISSUED' WHERE id = ?").param(run(fall)).update();
        long sep = period("2026-09", "OPEN");
        save(staff, sep, room101, "{\"elecPrev\":10,\"elecCurr\":50,\"waterPrev\":1,\"waterCurr\":5}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PERIOD_ISSUED"))
                .andExpect(jsonPath("$.message").value("Điện nước kỳ FALL2026 đã phát hành, không sửa chỉ số tháng 09/2026 được"));
        csv(staff, sep, """
                building_code,room_number,elec_curr,water_curr,elec_prev,water_prev
                DOM_A,101,50,5,10,1
                """).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PERIOD_ISSUED"));
        assertThat(count("SELECT count(*) FROM meter_readings")).isZero();
    }

    @Test
    void editMonthBeforeIssuedMonth_nextLocked_409() throws Exception {
        long oct = period("2026-10", "OPEN");
        reading(oct, room101, 1000, 1100, 100, 110);
        long nov = period("2026-11", "ISSUED");
        reading(nov, room101, 1100, 1180, 110, 118);
        save(staff, oct, room101, "{\"elecPrev\":1000,\"elecCurr\":1120,\"waterPrev\":100,\"waterCurr\":112}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PERIOD_ISSUED"));
        save(staff, oct, room101, "{\"elecPrev\":1000,\"elecCurr\":1100,\"waterPrev\":100,\"waterCurr\":110,\"note\":\"ghi chú\"}").andExpect(status().isOk());
    }

    @Test
    void legacyIssuedMonth_locked_409() throws Exception {
        long nov = period("2026-11", "ISSUED");
        save(staff, nov, room101, "{\"elecPrev\":10,\"elecCurr\":50,\"waterPrev\":1,\"waterCurr\":5}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PERIOD_ISSUED"))
                .andExpect(jsonPath("$.message").value("Tháng 11/2026 đã phát hành, không sửa chỉ số được"));
    }

    @Test
    void inactiveRoomWithNights_listed() throws Exception {
        stay(student("SE180002", Gender.MALE), bed(room102, "B1"), fall, "2026-09-07", null);
        jdbc.sql("UPDATE rooms SET status = 'INACTIVE' WHERE id = ?").param(room102).update();
        long nov = period("2026-11", "OPEN");
        call(staff, "GET", PERIODS + "/" + nov + "/readings?buildingId=" + buildingA, null)
                .andExpect(jsonPath("$[*].roomNumber").value(contains("101", "102")))
                .andExpect(jsonPath("$[1].required").value(true));
    }

    @Test
    void inactiveRoomWithNights_requiredByPreview() throws Exception {
        stay(student("SE180002", Gender.MALE), bed(room102, "B1"), fall, "2026-09-07", null);
        jdbc.sql("UPDATE rooms SET status = 'INACTIVE' WHERE id = ?").param(room102).update();
        clock.set(java.time.Instant.parse("2027-01-02T03:00:00Z"));
        preview(manager, run(fall)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("MISSING_READINGS"))
                .andExpect(jsonPath("$.details.rooms[*].roomNumber").value(org.hamcrest.Matchers.hasItem("102")));
    }

    @Test
    void concurrentSaves_sameRoom_noLossNo500() throws Exception {
        long nov = period("2026-11", "OPEN");
        java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            java.util.List<java.util.concurrent.Future<Integer>> results = new java.util.ArrayList<>();
            for (int curr : new int[]{1100, 1110}) {
                results.add(pool.submit(() -> {
                    go.await();
                    return save(staff, nov, room101, "{\"elecPrev\":1000,\"elecCurr\":%d,\"waterPrev\":1,\"waterCurr\":5}"
                            .formatted(curr)).andReturn().getResponse().getStatus();
                }));
            }
            go.countDown();
            for (var r : results) {
                assertThat(r.get()).isEqualTo(200);
            }
        } finally {
            pool.shutdown();
        }
        assertThat(count("SELECT count(*) FROM meter_readings WHERE period_id = ?", nov)).isEqualTo(1);
        assertThat(count("SELECT elec_curr::bigint FROM meter_readings WHERE period_id = ?", nov)).isIn(1100L, 1110L);
    }

    @org.springframework.beans.factory.annotation.Autowired
    javax.sql.DataSource dataSource;

    @Test
    void csvWithGap_locksNextMonthsInOrder_noDeadlockWithIssue() throws Exception {
        // Final review: room 101's next reading is December (no November), room 102's is November. The import must
        // lock November before December, as an issue does, or the two deadlock.
        long oct = period("2026-10", "OPEN");
        long nov = period("2026-11", "OPEN");
        long dec = period("2026-12", "OPEN");
        reading(oct, room101, 1000, 1100, 100, 110);
        reading(dec, room101, 1100, 1300, 110, 130);
        reading(oct, room102, 2000, 2100, 200, 210);
        reading(nov, room102, 2100, 2200, 210, 220);
        try (java.sql.Connection issue = dataSource.getConnection()) {
            issue.setAutoCommit(false);
            issue.createStatement().execute("SET LOCAL lock_timeout = '10s'");
            issue.createStatement().execute("SELECT id FROM utility_periods WHERE id = " + nov + " FOR UPDATE");
            java.util.concurrent.CompletableFuture<Integer> csvStatus = java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                try {
                    return csv(staff, oct, """
                            building_code,room_number,elec_curr,water_curr,elec_prev,water_prev
                            DOM_A,101,1120,112,1000,100
                            DOM_A,102,2120,212,2000,200
                            """).andReturn().getResponse().getStatus();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
            Thread.sleep(1000); // the import is now waiting on November
            issue.createStatement().execute("SELECT id FROM utility_periods WHERE id = " + dec + " FOR UPDATE");
            issue.commit();
            assertThat(csvStatus.get(20, java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(200);
        }
        assertThat(count("SELECT elec_prev::bigint FROM meter_readings WHERE period_id = ? AND room_id = ?", dec, room101)).isEqualTo(1120);
    }

    @Test
    void periodList_showsTermAndLock() throws Exception {
        period("2026-11", "OPEN");
        call(manager, "GET", PERIODS, null).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].termName").value("FALL2026"))
                .andExpect(jsonPath("$[0].locked").value(false));
    }

    @Test
    void csvDuplicateRoom_rowError_nothingSaved() throws Exception {
        long nov = period("2026-11", "OPEN");
        csv(staff, nov, """
                building_code,room_number,elec_curr,water_curr,elec_prev,water_prev
                DOM_A,101,120,12,100,10
                dom_a,101,130,12,100,10
                """).andExpect(status().isOk())
                .andExpect(jsonPath("$.saved").value(0)).andExpect(jsonPath("$.errors[*].row").value(contains(3)));
        assertThat(count("SELECT count(*) FROM meter_readings")).isZero();
    }

    @Test
    void csvAllValid_saved() throws Exception {
        long nov = period("2026-11", "OPEN");
        csv(staff, nov, """
                building_code,room_number,elec_curr,water_curr,elec_prev,water_prev,meter_replaced,note
                DOM_A,101,120,12,100,10,,
                DOM_A,102,15.5,2.5,0,0,,
                """).andExpect(status().isOk())
                .andExpect(jsonPath("$.saved").value(2)).andExpect(jsonPath("$.errors", hasSize(0)));
        assertThat(count("SELECT count(*) FROM meter_readings WHERE period_id = ?", nov)).isEqualTo(2);
    }

    @Test
    void csvPrevWithoutMeterReplaced_whenAutoPrevExists_rowError() throws Exception {
        reading(period("2026-10", "ISSUED"), room101, 1000, 1200, 100, 120);
        long nov = period("2026-11", "OPEN");
        csv(staff, nov, """
                building_code,room_number,elec_curr,water_curr,elec_prev,water_prev
                DOM_A,101,1300,130,0,120
                """).andExpect(jsonPath("$.saved").value(0)).andExpect(jsonPath("$.errors[0].row").value(2));
        csv(staff, nov, """
                building_code,room_number,elec_curr,water_curr
                DOM_A,101,1300,130
                """).andExpect(jsonPath("$.saved").value(1));
    }

    // R5: TC-098
    @Test
    void superAdminSavesReading_403() throws Exception {
        long nov = period("2026-11", "OPEN");
        save(bearer(Role.SUPER_ADMIN), nov, room101, "{\"elecPrev\":10,\"elecCurr\":50,\"waterPrev\":1,\"waterCurr\":5}")
                .andExpect(status().isForbidden());
        csv(bearer(Role.SUPER_ADMIN), nov, "building_code,room_number,elec_curr,water_curr\n").andExpect(status().isForbidden());
        open(staff, "2026-10").andExpect(status().isForbidden());
    }

    @Test
    void studentListsPeriods_403() throws Exception {
        String student = token(student("SE180009", Gender.MALE));
        call(student, "GET", PERIODS, null).andExpect(status().isForbidden());
        open(student, "2026-11").andExpect(status().isForbidden());
    }
}
