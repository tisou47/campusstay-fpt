package vn.edu.fpt.campusstay.student;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.concurrent.Callable;

import static org.assertj.core.api.Assertions.assertThat;
import static vn.edu.fpt.campusstay.registration.ConcurrencyIT.race;

/** Bug 12: two managers creating students with one email (or one student code) at the same moment. */
class StudentRaceIT extends StudentTestBase {

    void oneWins(List<MvcResult> results, String code) throws Exception {
        assertThat(results.stream().map(r -> r.getResponse().getStatus())).containsExactlyInAnyOrder(201, 409);
        for (MvcResult r : results) {
            if (r.getResponse().getStatus() == 409) {
                assertThat((String) JsonPath.read(r.getResponse().getContentAsString(), "$.code")).isEqualTo(code);
            }
        }
        assertThat(jdbc.sql("SELECT count(*) FROM students").query(Long.class).single()).isEqualTo(1);
        assertThat(jdbc.sql("SELECT count(*) FROM users WHERE student_id IS NOT NULL").query(Long.class).single()).isEqualTo(1);
    }

    Callable<MvcResult> create(String code, String email) {
        return () -> call(manager, "POST", "/admin/students", studentJson(code, email, "ACTIVE")).andReturn();
    }

    @RepeatedTest(3)
    void sameEmailAtOnce_differentCase() throws Exception {
        oneWins(race(List.of(create("SE180001", "an@fpt.edu.vn"), create("SE180002", "AN@fpt.edu.vn"))), "DUPLICATE_EMAIL");
    }

    @RepeatedTest(3)
    void sameStudentCodeAtOnce() throws Exception {
        oneWins(race(List.of(create("SE180001", "an@fpt.edu.vn"), create("SE180001", "binh@fpt.edu.vn"))),
                "DUPLICATE_STUDENT_CODE");
    }
}
