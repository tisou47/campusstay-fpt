package vn.edu.fpt.campusstay.forecast;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.Gender;

import java.time.Instant;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Plan du-bao-ky-toi, Việc 2: GET /api/v1/forecast. Today is 2026-12-09; Spring 2027 starts 2027-01-04. */
class ForecastIT extends ForecastTestBase {

    private long maleRoom;
    private long femaleRoom;

    /** Fall 2026: 3 men in an R4 room (4 beds), 1 woman in an R2 room (2 beds), nobody applied for it. */
    @BeforeEach
    void fallHasPeople() {
        maleRoom = room(r4, "101", Gender.MALE);
        femaleRoom = room(r2, "201", Gender.FEMALE);
        for (int i = 1; i <= 3; i++) {
            stay(student("SE10000" + i, Gender.MALE), bed(maleRoom, "B" + i), fall, "CHECKED_IN", "2026-09-07");
        }
        stay(student("SE200001", Gender.FEMALE), bed(femaleRoom, "B1"), fall, "CHECKED_IN", "2026-09-07");
    }

    private ResultActions forecast(String token) throws Exception {
        return call(token, "GET", "/forecast", null);
    }

    @Test
    void oneTerm_totalSplitAsTheyLive_withMoneyAndHistory() throws Exception {
        forecast(manager).andExpect(status().isOk())
                .andExpect(jsonPath("$.term.id").value(spring))
                .andExpect(jsonPath("$.term.name").value("SPRING2027"))
                .andExpect(jsonPath("$.term.startDate").value("2027-01-04"))
                .andExpect(jsonPath("$.termsUsed").value(1))
                .andExpect(jsonPath("$.confidence").value("LOW"))
                .andExpect(jsonPath("$.residents").value(4))
                .andExpect(jsonPath("$.beds").value(6))
                .andExpect(jsonPath("$.rate").value(66.7))
                .andExpect(jsonPath("$.renewals").value(nullValue()))
                .andExpect(jsonPath("$.renewalRate").value(nullValue()))
                .andExpect(jsonPath("$.renewalRule.kind").value("TOTAL_ONLY"))
                .andExpect(jsonPath("$.renewalRule.terms[0]").value("FALL2026"))
                .andExpect(jsonPath("$.roomFee").value(13_200_000))
                .andExpect(jsonPath("$.missingPrices").isEmpty())
                .andExpect(jsonPath("$.renewalPhase").value("BEFORE"))
                .andExpect(jsonPath("$.newPhase").value("BEFORE"))
                .andExpect(jsonPath("$.rooms.length()").value(2))
                .andExpect(jsonPath("$.rooms[0].roomTypeId").value(r4))
                .andExpect(jsonPath("$.rooms[0].roomTypeName").value("Phòng 4 người"))
                .andExpect(jsonPath("$.rooms[0].gender").value("MALE"))
                .andExpect(jsonPath("$.rooms[0].beds").value(4))
                .andExpect(jsonPath("$.rooms[0].residents").value(3))
                .andExpect(jsonPath("$.rooms[0].shortBy").value(0))
                .andExpect(jsonPath("$.rooms[0].price").value(3_000_000))
                .andExpect(jsonPath("$.history.length()").value(1))
                .andExpect(jsonPath("$.history[0].name").value("FALL2026"))
                .andExpect(jsonPath("$.history[0].manual").value(false))
                .andExpect(jsonPath("$.history[0].bedsKnown").value(true))
                .andExpect(jsonPath("$.history[0].beds").value(6))
                .andExpect(jsonPath("$.history[0].residents").value(4))
                .andExpect(jsonPath("$.history[0].rate").value(66.7))
                .andExpect(jsonPath("$.checks").isEmpty())
                .andExpect(jsonPath("$.averageError").value(nullValue()))
                .andExpect(jsonPath("$.rateLow").value(nullValue()));
    }

    @Test
    void paidApplicationsCount_holdsDoNot_andAMissingPriceIsNamed() throws Exception {
        jdbc.sql("DELETE FROM term_room_prices WHERE term_id = ? AND room_type_id = ?").params(spring, r2).update();
        application(student("SE200002", Gender.FEMALE), spring, r2, Gender.FEMALE, "NEW", "PAID_WAITING_ALLOCATION", null);
        application(student("SE200003", Gender.FEMALE), spring, r2, Gender.FEMALE, "NEW", "ALLOCATED", null);
        application(student("SE200004", Gender.FEMALE), spring, r2, Gender.FEMALE, "NEW", "PENDING_PAYMENT", null);

        forecast(accountant).andExpect(status().isOk())
                .andExpect(jsonPath("$.rooms[1].gender").value("FEMALE"))
                .andExpect(jsonPath("$.rooms[1].paid").value(2))
                .andExpect(jsonPath("$.rooms[1].residents").value(2))
                .andExpect(jsonPath("$.rooms[1].price").value(nullValue()))
                .andExpect(jsonPath("$.residents").value(5))
                .andExpect(jsonPath("$.rate").value(83.3))
                .andExpect(jsonPath("$.roomFee").value(9_000_000))
                .andExpect(jsonPath("$.missingPrices[0]").value("Phòng 2 người"));
    }

    @Test
    void phases_fromTheTermsMilestones() throws Exception {
        jdbc.sql("""
                        UPDATE academic_terms SET renewal_open_at = ?, renewal_close_at = ?, registration_open_at = ?,
                            registration_close_at = ? WHERE id = ?""")
                .params(ts(NOW.minusSeconds(86_400 * 20)), ts(NOW.minusSeconds(86_400 * 10)), ts(NOW.minusSeconds(86_400 * 5)),
                        ts(Instant.parse("2026-12-20T10:00:00Z")), spring).update();
        forecast(manager).andExpect(jsonPath("$.renewalPhase").value("CLOSED")).andExpect(jsonPath("$.newPhase").value("OPEN"));
    }

    @Test
    void theNearestTermNotStartedYet_draftOrOpen() throws Exception {
        long summer = term("SUMMER", 2027, "DRAFT", "2027-05-10", "2027-08-20");
        forecast(manager).andExpect(jsonPath("$.term.id").value(spring));
        jdbc.sql("UPDATE academic_terms SET status = 'ACTIVE' WHERE id = ?").param(spring).update();
        forecast(manager).andExpect(jsonPath("$.term.id").value(summer))
                // Spring is ACTIVE now and started before Summer: it is history, though nobody lives there yet.
                .andExpect(jsonPath("$.termsUsed").value(2));
    }

    @Test
    void noTermAhead_stillShowsHistory() throws Exception {
        jdbc.sql("UPDATE academic_terms SET status = 'ACTIVE' WHERE id = ?").param(spring).update();
        forecast(manager).andExpect(status().isOk())
                .andExpect(jsonPath("$.term").value(nullValue()))
                .andExpect(jsonPath("$.residents").value(nullValue()))
                .andExpect(jsonPath("$.confidence").value(nullValue()))
                .andExpect(jsonPath("$.history.length()").value(2))
                .andExpect(jsonPath("$.checks.length()").value(1));
    }

    @Test
    void noHistory_noNumbers() throws Exception {
        jdbc.sql("UPDATE academic_terms SET status = 'DRAFT' WHERE id = ?").param(fall).update();
        forecast(manager).andExpect(status().isOk())
                .andExpect(jsonPath("$.term.id").value(spring))
                .andExpect(jsonPath("$.termsUsed").value(0))
                .andExpect(jsonPath("$.confidence").value(nullValue()))
                .andExpect(jsonPath("$.residents").value(nullValue()))
                .andExpect(jsonPath("$.rate").value(nullValue()))
                .andExpect(jsonPath("$.roomFee").value(nullValue()))
                .andExpect(jsonPath("$.rooms").isEmpty())
                .andExpect(jsonPath("$.history").isEmpty());
    }

    @Test
    void threeChecks_giveARange() throws Exception {
        pastTerm("SPRING", 2026, 6, 2);
        pastTerm("SUMMER", 2026, 6, 4);
        pastTerm("FALL", 2025, 6, 6);
        // Spring2026: 6 from Fall2025 → 100 vs 33.3. Summer2026: (6 + 2) / 2 = 4 → 66.7 vs 66.7. Fall2026: Fall2025 again
        // (3 values), 6 split 4.5 : 1.5 → 5, 1, men capped at 4 → 83.3 vs 66.7. Mean error (66.7 + 0 + 16.7) / 3 = 27.8.
        // Spring2027: Spring2026 → 2 of 6 = 33.3, ± 27.8.
        forecast(manager).andExpect(status().isOk())
                .andExpect(jsonPath("$.checks.length()").value(3))
                .andExpect(jsonPath("$.checks[0].term").value("Spring2026"))
                .andExpect(jsonPath("$.checks[0].predicted").value(100.0))
                .andExpect(jsonPath("$.checks[0].actual").value(33.3))
                .andExpect(jsonPath("$.checks[0].diff").value(66.7))
                .andExpect(jsonPath("$.averageError").value(27.8))
                .andExpect(jsonPath("$.history[0].manual").value(true))
                .andExpect(jsonPath("$.history[0].source").value("Sổ sách"))
                .andExpect(jsonPath("$.rate").value(33.3))
                .andExpect(jsonPath("$.rateLow").value(5.6))
                .andExpect(jsonPath("$.rateHigh").value(61.1));
    }

    @Test
    void onlyTheManagerAndTheAccountant() throws Exception {
        forecast(staff).andExpect(status().isForbidden());
        forecast(bearer(Role.SUPER_ADMIN)).andExpect(status().isForbidden());
        forecast(token(student("SE300001", Gender.MALE))).andExpect(status().isForbidden());
        forecast(null).andExpect(status().isUnauthorized());
    }

    /** A hand-entered term of 6 beds (R4 men 4, R2 women 2) with {@code residents} split 2:1 as far as it goes. */
    private void pastTerm(String season, int year, int beds, int residents) {
        long id = jdbc.sql("INSERT INTO past_terms (season, year, source) VALUES (?, ?, 'Sổ sách') RETURNING id")
                .params(season, year).query(Long.class).single();
        int women = residents / 3;
        jdbc.sql("""
                        INSERT INTO past_term_rooms (past_term_id, room_type_id, gender, beds, residents)
                        VALUES (?, ?, 'MALE', 4, ?), (?, ?, 'FEMALE', 2, ?)""")
                .params(id, r4, residents - women, id, r2, women).update();
    }
}
