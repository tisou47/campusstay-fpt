package vn.edu.fpt.campusstay.common;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import vn.edu.fpt.campusstay.IntegrationTest;
import vn.edu.fpt.campusstay.auth.Role;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec slice 5 §6.1 outside the demo profile: the clock reads real time, time travel does not exist (test 10). */
class ClockApiIT extends IntegrationTest {

    @Test
    void clock_nonDemo_noOffset() throws Exception {
        mvc.perform(get("/api/v1/clock").header("Authorization", bearer(Role.STUDENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.demo").value(false))
                .andExpect(jsonPath("$.offsetSeconds").value(0))
                .andExpect(jsonPath("$.now").exists());
        mvc.perform(get("/api/v1/clock")).andExpect(status().isUnauthorized());
    }

    @Test
    void advance_nonDemo_404() throws Exception {
        mvc.perform(post("/api/v1/demo/clock/advance").header("Authorization", bearer(Role.DORM_MANAGER))
                .contentType(MediaType.APPLICATION_JSON).content("{\"days\":1}")).andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/demo/jobs/run").header("Authorization", bearer(Role.DORM_MANAGER)))
                .andExpect(status().isNotFound());
    }
}
