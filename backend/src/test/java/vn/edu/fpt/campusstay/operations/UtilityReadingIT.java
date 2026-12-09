package vn.edu.fpt.campusstay.operations;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
    void openNovember_ok_openDecember_422MonthNotEnded() throws Exception {
        open(accountant, "2026-11").andExpect(status().isOk())
                .andExpect(jsonPath("$.month").value("2026-11-01")).andExpect(jsonPath("$.status").value("OPEN"));
        open(manager, "2026-12").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("MONTH_NOT_ENDED"));
    }

    @Test
    void openTwice_409PeriodExists() throws Exception {
        open(accountant, "2026-11").andExpect(status().isOk());
        open(accountant, "2026-11").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PERIOD_EXISTS"));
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
        call(accountant, "GET", PERIODS + "/" + nov + "/readings?buildingId=" + buildingA, null)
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

    @Test
    void editMonthAfterNextMonthHasReadings_409_andCsvRowError() throws Exception {
        // Review I-1: next month's prev was copied from this month's curr; changing it would bill or drop usage twice.
        long oct = period("2026-10", "OPEN");
        reading(oct, room101, 0, 100, 0, 10);
        long nov = period("2026-11", "OPEN");
        reading(nov, room101, 100, 150, 10, 15);
        save(staff, oct, room101, "{\"elecPrev\":0,\"elecCurr\":120,\"waterPrev\":0,\"waterCurr\":10}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("READING_USED_LATER"));
        csv(staff, oct, """
                building_code,room_number,elec_curr,water_curr,elec_prev,water_prev
                DOM_A,101,120,10,0,0
                DOM_A,102,15,2,0,0
                """).andExpect(status().isOk())
                .andExpect(jsonPath("$.saved").value(0)).andExpect(jsonPath("$.errors[*].row").value(contains(2)));
        assertThat(count("SELECT elec_curr::bigint FROM meter_readings WHERE period_id = ?", oct)).isEqualTo(100);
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

    @Test
    void readingsOnIssuedPeriod_409() throws Exception {
        long nov = period("2026-11", "ISSUED");
        save(staff, nov, room101, "{\"elecPrev\":10,\"elecCurr\":50,\"waterPrev\":1,\"waterCurr\":5}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PERIOD_ISSUED"));
    }

    @Test
    void accountantSavesReading_403() throws Exception {
        long nov = period("2026-11", "OPEN");
        save(accountant, nov, room101, "{\"elecPrev\":10,\"elecCurr\":50,\"waterPrev\":1,\"waterCurr\":5}")
                .andExpect(status().isForbidden());
        csv(accountant, nov, "building_code,room_number,elec_curr,water_curr\n").andExpect(status().isForbidden());
        open(staff, "2026-10").andExpect(status().isForbidden());
    }

    @Test
    void studentListsPeriods_403() throws Exception {
        String student = token(student("SE180009", Gender.MALE));
        call(student, "GET", PERIODS, null).andExpect(status().isForbidden());
        open(student, "2026-11").andExpect(status().isForbidden());
    }
}
