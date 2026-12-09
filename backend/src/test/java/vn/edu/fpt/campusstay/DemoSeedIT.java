package vn.edu.fpt.campusstay;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import vn.edu.fpt.campusstay.auth.Role;

import java.util.List;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("demo")
class DemoSeedIT extends IntegrationTest {

    @Test
    void demoSeed_loads() throws Exception {
        String manager = bearer(Role.DORM_MANAGER);
        String buildings = mvc.perform(get("/api/v1/admin/buildings").header("Authorization", manager))
                .andExpect(jsonPath("$[*].code").value(org.hamcrest.Matchers.contains("DOM_A", "DOM_B")))
                .andReturn().getResponse().getContentAsString();
        int domA = JsonPath.read(buildings, "$[0].id");

        mvc.perform(get("/api/v1/admin/buildings/" + domA + "/floor-plan").header("Authorization", manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.floors", hasSize(3)))
                .andExpect(jsonPath("$.floors[*].rooms", everyItem(hasSize(6))))
                .andExpect(jsonPath("$.floors[0].rooms[*].gender", everyItem(org.hamcrest.Matchers.is("MALE"))))
                .andExpect(jsonPath("$.maintenanceBeds", greaterThan(0)))
                .andExpect(jsonPath("$.staffOnlyBeds", greaterThan(0)));

        String terms = mvc.perform(get("/api/v1/admin/terms").header("Authorization", manager))
                .andExpect(jsonPath("$[*].code").value(org.hamcrest.Matchers.contains("FALL_2026", "SPRING_2027")))
                .andExpect(jsonPath("$[0].status").value("CLOSED"))
                .andReturn().getResponse().getContentAsString();
        mvc.perform(get("/api/v1/admin/students?size=100").header("Authorization", manager))
                .andExpect(jsonPath("$.total").value(60))
                .andExpect(jsonPath("$.items[?(@.surveyDone == true)]", hasSize(20)))
                .andExpect(jsonPath("$.items[?(@.gender == 'FEMALE')]", hasSize(30)))
                .andExpect(jsonPath("$.items[?(@.academicStatus == 'RESERVED')]", hasSize(2)))
                .andExpect(jsonPath("$.items[?(@.academicStatus == 'DROPPED')].email").value(
                        org.hamcrest.Matchers.contains("sv060@demo.campusstay.local")))
                .andExpect(jsonPath("$.items[*].cohort").value(org.hamcrest.Matchers.hasItems("K17", "K18", "K19", "K20")));
        mvc.perform(post("/api/v1/auth/otp/request").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentCode\":\"SE180005\"}"))
                .andExpect(status().isAccepted());
        org.mockito.Mockito.verify(mailSender).send(org.mockito.ArgumentMatchers.any(org.springframework.mail.SimpleMailMessage.class));

        List<Integer> ids = JsonPath.read(terms, "$[*].id");
        mvc.perform(post("/api/v1/admin/terms/" + ids.get(1) + "/status").header("Authorization", manager)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"OPEN\"}"))
                .andExpect(status().isOk());
    }
}
