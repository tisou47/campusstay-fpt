package vn.edu.fpt.campusstay.common;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.IntegrationTest;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WithMockUser
@Import(ErrorFormatIT.Endpoints.class)
class ErrorFormatIT extends IntegrationTest {

    @TestConfiguration
    @RestController
    static class Endpoints {
        record NameBody(@NotBlank String name) {}

        @GetMapping("/api/v1/test-errors/business")
        void business() {
            throw new BusinessException(HttpStatus.CONFLICT, "QUOTA_FULL", "Hết suất");
        }

        @PostMapping("/api/v1/test-errors/validate")
        void validate(@Valid @RequestBody NameBody body) {}

        @GetMapping("/api/v1/test-errors/boom")
        void boom() {
            throw new IllegalStateException("secret");
        }
    }

    @Test
    void businessException_returns409WithCode() throws Exception {
        mvc.perform(get("/api/v1/test-errors/business"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("QUOTA_FULL"))
                .andExpect(jsonPath("$.message").value("Hết suất"));
    }

    @Test
    void invalidBody_returns400ValidationError() throws Exception {
        mvc.perform(post("/api/v1/test-errors/validate")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details.name").exists());
    }

    @Test
    void malformedJson_returns400ValidationError() throws Exception {
        mvc.perform(post("/api/v1/test-errors/validate")
                        .contentType(MediaType.APPLICATION_JSON).content("{bad json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void unexpectedException_returns500WithoutStackTrace() throws Exception {
        mvc.perform(get("/api/v1/test-errors/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(content().string(not(containsString("secret"))));
    }

    @Test
    void wrongContentType_returns415NotInternalError() throws Exception {
        mvc.perform(post("/api/v1/test-errors/validate")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED).content("name=x"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("HTTP_415"));
    }

    @Test
    void wrongMethod_returns405NotInternalError() throws Exception {
        mvc.perform(get("/api/v1/test-errors/validate"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("HTTP_405"));
    }

    @Test
    void unknownRoute_returns404NotFound() throws Exception {
        mvc.perform(get("/api/v1/does-not-exist"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

}
