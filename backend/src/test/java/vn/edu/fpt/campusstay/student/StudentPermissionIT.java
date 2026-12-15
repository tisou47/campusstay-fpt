package vn.edu.fpt.campusstay.student;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import vn.edu.fpt.campusstay.auth.JwtService;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.auth.UserAccountRepository;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StudentPermissionIT extends StudentTestBase {

    static final String QUESTION = """
            {"code":"PERM_Q","text":"?","lowLabel":"1","highLabel":"5","weight":1,"active":true}""";

    @Autowired UserAccountRepository users;
    @Autowired JwtService jwtService;

    String studentToken(long id) {
        return "Bearer " + jwtService.issue(users.findByStudentId(id).orElseThrow()).token();
    }

    @Test
    void student_cannotUseAdminApi() throws Exception {
        String student = studentToken(createStudent("SE180123", "an@fpt.edu.vn"));
        call(student, "GET", "/admin/students", null).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        call(student, "GET", "/admin/survey-questions", null).andExpect(status().isForbidden());
    }

    // R5: TC-014
    @Test
    void staff_cannotUseStudentPortal() throws Exception {
        String staff = bearer(Role.DORM_STAFF);
        call(staff, "GET", "/me/survey", null).andExpect(status().isForbidden());
        call(staff, "PUT", "/me/survey", "{\"answers\":{}}").andExpect(status().isForbidden());
        call(manager, "GET", "/me/profile", null).andExpect(status().isForbidden());
        call(null, "GET", "/me/profile", null).andExpect(status().isUnauthorized());
    }

    @Test
    void studentSeesOnlyOwnProfile_andPortalTakesNoStudentId() throws Exception {
        String a = studentToken(createStudent("SE180123", "a@fpt.edu.vn"));
        createStudent("SE180124", "b@fpt.edu.vn");
        call(a, "GET", "/me/profile", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.studentCode").value("SE180123"));
        call(a, "GET", "/me/profile?id=2", null).andExpect(jsonPath("$.studentCode").value("SE180123"));
        assertThat(Arrays.stream(MeController.class.getDeclaredMethods())
                .flatMap(m -> Arrays.stream(m.getParameters()))
                .filter(p -> p.isAnnotationPresent(PathVariable.class) || p.isAnnotationPresent(RequestParam.class)))
                .isEmpty();
    }

    // R5: TC-056
    @Test
    void dormStaff_readsButCannotWriteStudentsOrQuestions() throws Exception {
        long id = createStudent("SE180123", "an@fpt.edu.vn");
        String staff = bearer(Role.DORM_STAFF);
        call(staff, "GET", "/admin/students", null).andExpect(status().isOk());
        call(staff, "GET", "/admin/survey-questions", null).andExpect(status().isOk());
        call(staff, "PUT", "/admin/students/" + id, studentJson("SE180123", "x@fpt.edu.vn", "ACTIVE"))
                .andExpect(status().isForbidden());
        call(staff, "POST", "/admin/students", studentJson("SE180124", "y@fpt.edu.vn", "ACTIVE"))
                .andExpect(status().isForbidden());
        call(staff, "DELETE", "/admin/students/" + id, null).andExpect(status().isForbidden());
        mvc.perform(multipart(API + "/admin/students/import").file(new MockMultipartFile("file", "a.csv", "text/csv",
                        "x".getBytes())).header("Authorization", staff))
                .andExpect(status().isForbidden());
        call(staff, "POST", "/admin/survey-questions", QUESTION).andExpect(status().isForbidden());
    }

    @Test
    void superAdmin_editsStudents_butNotQuestions() throws Exception {
        String admin = bearer(Role.SUPER_ADMIN);
        call(admin, "POST", "/admin/students", studentJson("SE180123", "an@fpt.edu.vn", "ACTIVE"))
                .andExpect(status().isCreated());
        call(admin, "POST", "/admin/survey-questions", QUESTION).andExpect(status().isForbidden());
    }

    @Test
    void surveyAnswers_shownToManagerOnly() throws Exception {
        long id = createStudent("SE180123", "an@fpt.edu.vn");
        jdbc.sql("UPDATE students SET lifestyle = '{\"NOISE\": 2}'::jsonb, lifestyle_updated_at = now() WHERE id = ?")
                .param(id).update();
        call(manager, "GET", "/admin/students/" + id, null).andExpect(jsonPath("$.lifestyle.NOISE").value(2));
        call(bearer(Role.DORM_STAFF), "GET", "/admin/students/" + id, null)
                .andExpect(jsonPath("$.lifestyle").doesNotExist())
                .andExpect(jsonPath("$.surveyDone").value(true));
        call(bearer(Role.SUPER_ADMIN), "GET", "/admin/students/" + id, null)
                .andExpect(jsonPath("$.lifestyle").doesNotExist());
    }
}
