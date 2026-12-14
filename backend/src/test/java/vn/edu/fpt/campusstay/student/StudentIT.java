package vn.edu.fpt.campusstay.student;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.edu.fpt.campusstay.auth.JwtService;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.auth.UserAccount;
import vn.edu.fpt.campusstay.auth.UserAccountRepository;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StudentIT extends StudentTestBase {

    @Autowired UserAccountRepository users;
    @Autowired JwtService jwtService;
    @Autowired PasswordEncoder encoder;
    @Autowired AcademicSystemPort academicSystem;

    @Test
    void search_percentIsLiteral() throws Exception {
        for (String code : new String[]{"SE180001", "SE18_002"}) {
            jdbc.sql("""
                            INSERT INTO students (student_code, email, full_name, gender, cohort, major)
                            VALUES (?, ?, 'Sinh viên', 'MALE', 'K18', 'SE')""")
                    .params(code, "sv" + code.substring(6) + "@fpt.edu.vn").update();
        }
        call(manager, "GET", "/admin/students?q=_", null)
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].studentCode").value("SE18_002"));
        call(manager, "GET", "/admin/students?q=%25", null).andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void create_derivesCohortMajor_andCreatesStudentAccount() throws Exception {
        long id = id(call(manager, "POST", "/admin/students", studentJson(" se180123 ", " An@FPT.edu.vn ", "ACTIVE"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.studentCode").value("SE180123"))
                .andExpect(jsonPath("$.email").value("an@fpt.edu.vn"))
                .andExpect(jsonPath("$.major").value("SE"))
                .andExpect(jsonPath("$.cohort").value("K18"))
                .andExpect(jsonPath("$.surveyDone").value(false)));

        UserAccount account = users.findByStudentId(id).orElseThrow();
        assertThat(account.getRoles()).containsExactly(Role.STUDENT);
        assertThat(account.getEmail()).isEqualTo("an@fpt.edu.vn");
        assertThat(account.getPasswordHash()).isNull();
        assertThat(account.isEnabled()).isTrue();

        call(manager, "GET", "/admin/students?q=se1801", null)
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].fullName").value("Nguyễn Văn An"));
        call(manager, "GET", "/admin/students?major=AI", null).andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void create_explicitCohortMajorKept() throws Exception {
        call(manager, "POST", "/admin/students", """
                {"studentCode":"SE180123","fullName":"A","email":"a@x.vn","gender":"FEMALE","cohort":"K17","major":"AI"}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.major").value("AI"))
                .andExpect(jsonPath("$.cohort").value("K17"))
                .andExpect(jsonPath("$.academicStatus").value("ACTIVE"));
    }

    @Test
    void badCode_orDuplicateCode_rejected() throws Exception {
        call(manager, "POST", "/admin/students", studentJson("SE18012", "a@x.vn", "ACTIVE"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_STUDENT_CODE"));
        createStudent("SE180123", "a@x.vn");
        call(manager, "POST", "/admin/students", studentJson("SE180123", "b@x.vn", "ACTIVE"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_STUDENT_CODE"));
    }

    @Test
    void customPattern_withoutConvention_requiresCohortAndMajor() throws Exception {
        jdbc.sql("UPDATE system_settings SET value = '^\\d{8}$' WHERE key = 'STUDENT_CODE_PATTERN'").update();
        call(manager, "POST", "/admin/students", studentJson("12345678", "a@x.vn", "ACTIVE"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("COHORT_MAJOR_REQUIRED"));
        call(manager, "POST", "/admin/students", """
                {"studentCode":"12345678","fullName":"A","email":"a@x.vn","gender":"MALE","cohort":"K20","major":"SE"}""")
                .andExpect(status().isCreated());
    }

    @Test
    void updateEmail_changesAccountEmail_codeStaysTheSame() throws Exception {
        long id = createStudent("SE180123", "old@fpt.edu.vn");
        call(manager, "PUT", "/admin/students/" + id, studentJson("SE999999", "New@fpt.edu.vn", "ACTIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentCode").value("SE180123"))
                .andExpect(jsonPath("$.email").value("new@fpt.edu.vn"));
        assertThat(users.findByStudentId(id).orElseThrow().getEmail()).isEqualTo("new@fpt.edu.vn");
    }

    @Test
    void updateEmail_takenByAnotherAccount_returns409() throws Exception {
        users.save(new UserAccount("boss@fpt.edu.vn", encoder.encode("x"), Set.of(Role.DORM_MANAGER)));
        long id = createStudent("SE180123", "old@fpt.edu.vn");
        createStudent("SE180124", "other@fpt.edu.vn");

        call(manager, "PUT", "/admin/students/" + id, studentJson("SE180123", " Boss@FPT.edu.vn ", "ACTIVE"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_EMAIL"));
        call(manager, "PUT", "/admin/students/" + id, studentJson("SE180123", "other@fpt.edu.vn", "ACTIVE"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_EMAIL"));
        call(manager, "POST", "/admin/students", studentJson("SE180125", "boss@fpt.edu.vn", "ACTIVE"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_EMAIL"));
        assertThat(users.findByStudentId(id).orElseThrow().getEmail()).isEqualTo("old@fpt.edu.vn");
    }

    @Test
    void dropped_disablesAccount_oldTokenGets401_activeReenables() throws Exception {
        long id = createStudent("SE180123", "an@fpt.edu.vn");
        String token = "Bearer " + jwtService.issue(users.findByStudentId(id).orElseThrow()).token();
        call(token, "GET", "/auth/me", null).andExpect(status().isOk());

        call(manager, "PUT", "/admin/students/" + id, studentJson("SE180123", "an@fpt.edu.vn", "DROPPED"))
                .andExpect(status().isOk());
        assertThat(users.findByStudentId(id).orElseThrow().isEnabled()).isFalse();
        call(token, "GET", "/auth/me", null).andExpect(status().isUnauthorized());

        call(manager, "PUT", "/admin/students/" + id, studentJson("SE180123", "an@fpt.edu.vn", "RESERVED"))
                .andExpect(status().isOk());
        call(token, "GET", "/auth/me", null).andExpect(status().isOk());
    }

    @Test
    void delete_removesProfileAndAccount() throws Exception {
        long id = createStudent("SE180123", "an@fpt.edu.vn");
        call(manager, "DELETE", "/admin/students/" + id, null).andExpect(status().isNoContent());
        assertThat(users.findByStudentId(id)).isEmpty();
        call(manager, "GET", "/admin/students/" + id, null).andExpect(status().isNotFound());
    }

    @Test
    void academicSystemPort_findsImportedStudent() throws Exception {
        createStudent("SE180123", "an@fpt.edu.vn");
        assertThat(academicSystem.findByStudentCode("se180123")).hasValueSatisfying(p -> {
            assertThat(p.fullName()).isEqualTo("Nguyễn Văn An");
            assertThat(p.academicStatus()).isEqualTo(AcademicStatus.ACTIVE);
        });
        assertThat(academicSystem.findByStudentCode("SE000000")).isEmpty();
    }
}
