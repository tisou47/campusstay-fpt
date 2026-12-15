package vn.edu.fpt.campusstay.inventory;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TermIT extends InventoryTestBase {

    @Autowired
    TermService terms;

    @Test
    void create_generatesCodeAndName() throws Exception {
        postJson("/terms", fall2026()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("FALL_2026"))
                .andExpect(jsonPath("$.name").value("Fall2026"))
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    void list_isOrderedByYearThenSeason() throws Exception {
        postJson("/terms", spring2027()).andExpect(status().isCreated());
        postJson("/terms", fall2026()).andExpect(status().isCreated());
        postJson("/terms", termJson("SUMMER", 2026, "2026-05-01", "2026-08-15", null)).andExpect(status().isCreated());

        getJson("/terms").andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code").value(contains("SUMMER_2026", "FALL_2026", "SPRING_2027")));
    }

    @Test
    void previousTerm_spring2027_isFall2026() throws Exception {
        postJson("/terms", fall2026()).andExpect(status().isCreated());
        long spring = id(postJson("/terms", spring2027()).andExpect(status().isCreated()));

        assertThat(terms.previousTerm(spring)).hasValueSatisfying(t -> assertThat(t.code()).isEqualTo("FALL_2026"));
    }

    @Test
    void previousTerm_isEmptyWhenThatTermWasNotCreated() throws Exception {
        postJson("/terms", termJson("SUMMER", 2026, "2026-05-01", "2026-08-15", null)).andExpect(status().isCreated());
        long spring = id(postJson("/terms", spring2027()).andExpect(status().isCreated()));

        assertThat(terms.previousTerm(spring)).isEmpty();
    }

    // R5: TC-048
    @Test
    void duplicateSeasonYear_returns409() throws Exception {
        postJson("/terms", fall2026()).andExpect(status().isCreated());

        postJson("/terms", termJson("FALL", 2026, "2027-09-01", "2027-12-31", null))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TERM_EXISTS"));
    }

    @Test
    void datesOutOfOrder_returns422InvalidDates() throws Exception {
        postJson("/terms", termJson("FALL", 2026, "2026-12-31", "2026-09-01", null))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_DATES"));
        // renewal closes after registration opens
        postJson("/terms", termJson("FALL", 2026, "2026-09-01", "2026-12-31", """
                "renewalOpenAt":"2026-07-01T00:00:00Z","renewalCloseAt":"2026-07-20T00:00:00Z",
                "registrationOpenAt":"2026-07-10T00:00:00Z","registrationCloseAt":"2026-08-01T00:00:00Z\""""))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_DATES"));
        // registration closes after the term starts (only the milestones given are checked)
        postJson("/terms", termJson("FALL", 2026, "2026-09-01", "2026-12-31", """
                "registrationCloseAt":"2026-09-02T00:00:00Z\""""))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_DATES"));
    }

    // R5: TC-046
    @Test
    void overlappingTerm_returns409TermOverlap() throws Exception {
        postJson("/terms", fall2026()).andExpect(status().isCreated());

        postJson("/terms", termJson("SPRING", 2027, "2026-12-31", "2027-04-30", null))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TERM_OVERLAP"));
    }

    // R5: TC-150
    @Test
    void statusBackwardOrSkip_returns422() throws Exception {
        long term = id(postJson("/terms", spring2027()).andExpect(status().isCreated()));

        postJson("/terms/" + term + "/status", "{\"status\":\"ACTIVE\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_TRANSITION"));
        postJson("/terms/" + term + "/status", "{\"status\":\"OPEN\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"));
        postJson("/terms/" + term + "/status", "{\"status\":\"DRAFT\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_TRANSITION"));
    }

    // R5: TC-151
    @Test
    void openWithoutMilestones_returns422InvalidDates() throws Exception {
        long term = id(postJson("/terms", fall2026()).andExpect(status().isCreated()));

        postJson("/terms/" + term + "/status", "{\"status\":\"OPEN\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_DATES"));
    }

    @Test
    void openWithoutPrices_returns422MissingPricesWithList() throws Exception {
        long building = createBuilding("DOM_A");
        createRoom(building, createRoomType("R4", 4), 1, "101");
        createRoomType("R6_EMPTY", 6); // no rooms: not required to have a price
        long term = id(postJson("/terms", spring2027()).andExpect(status().isCreated()));

        postJson("/terms/" + term + "/status", "{\"status\":\"OPEN\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("MISSING_PRICES"))
                .andExpect(jsonPath("$.details.roomTypes[*].code").value(contains("R4")));
    }

    // R5: TC-152
    @Test
    void deleteOnlyWhileDraft() throws Exception {
        long term = id(postJson("/terms", spring2027()).andExpect(status().isCreated()));
        postJson("/terms/" + term + "/status", "{\"status\":\"OPEN\"}").andExpect(status().isOk());

        deleteJson("/terms/" + term).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TERM_NOT_DELETABLE"));
    }

    @Test
    void updateLockedOnceActive() throws Exception {
        long term = id(postJson("/terms", spring2027()).andExpect(status().isCreated()));
        putJson("/terms/" + term, spring2027().replace("\"year\":2027,", "\"year\":2027,\"name\":\"Xuân 2027\","))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Xuân 2027"));
        postJson("/terms/" + term + "/status", "{\"status\":\"OPEN\"}").andExpect(status().isOk());
        postJson("/terms/" + term + "/status", "{\"status\":\"ACTIVE\"}").andExpect(status().isOk());

        putJson("/terms/" + term, spring2027()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TERM_NOT_EDITABLE"));
    }

    // R5: TC-148
    @Test
    void manualForward_openActiveClosed_oneStepAtATime() throws Exception {
        long term = id(postJson("/terms", spring2027()).andExpect(status().isCreated()));
        for (String s : new String[]{"OPEN", "ACTIVE", "CLOSED"}) {
            postJson("/terms/" + term + "/status", "{\"status\":\"" + s + "\"}").andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value(s));
        }
    }

    // R5: TC-149
    @Test
    void deleteDraftWithoutApplications_removesIt() throws Exception {
        long term = id(postJson("/terms", spring2027()).andExpect(status().isCreated()));
        deleteJson("/terms/" + term).andExpect(status().isNoContent());
        getJson("/terms").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    static String termJson(String season, int year, String start, String end, String milestones) {
        return """
                {"season":"%s","year":%d,"startDate":"%s","endDate":"%s"%s}"""
                .formatted(season, year, start, end, milestones == null ? "" : "," + milestones);
    }

    static String fall2026() {
        return termJson("FALL", 2026, "2026-09-01", "2026-12-31", null);
    }

    /** Complete milestones, so it can go OPEN. */
    static String spring2027() {
        return termJson("SPRING", 2027, "2027-01-05", "2027-04-30", """
                "renewalOpenAt":"2026-11-01T00:00:00Z","renewalCloseAt":"2026-11-15T00:00:00Z",
                "registrationOpenAt":"2026-11-15T00:00:00Z","registrationCloseAt":"2026-12-20T00:00:00Z\"""");
    }
}
