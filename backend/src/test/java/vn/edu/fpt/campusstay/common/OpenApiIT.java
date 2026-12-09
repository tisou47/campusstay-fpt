package vn.edu.fpt.campusstay.common;

import org.junit.jupiter.api.Test;
import vn.edu.fpt.campusstay.IntegrationTest;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OpenApiIT extends IntegrationTest {

    @Test
    void apiDocs_listsLoginEndpoint() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/api/v1/auth/login")))
                .andExpect(content().string(containsString("bearerAuth")));
    }
}
