package vn.edu.fpt.campusstay.student;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.edu.fpt.campusstay.MutableClock;
import vn.edu.fpt.campusstay.auth.JwtService;
import vn.edu.fpt.campusstay.auth.UserAccountRepository;

import java.time.Duration;
import java.time.Instant;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SurveyIT extends StudentTestBase {

    static final String FULL = """
            "SLEEP_TIME":4,"WAKE_TIME":2,"CLEANLINESS":5,"NOISE":1,"GUESTS":3,"STUDY_IN_ROOM":%s""";

    @Autowired UserAccountRepository users;
    @Autowired JwtService jwtService;
    @Autowired MutableClock clock;

    String student;
    long studentId;

    @BeforeEach
    void defaultQuestionsAndAStudent() throws Exception {
        // Same 6 rows as migration V3.
        jdbc.sql("DELETE FROM survey_questions").update();
        jdbc.sql("""
                INSERT INTO survey_questions (code, text, low_label, high_label, weight, sort_order) VALUES
                ('SLEEP_TIME', 'Bạn thường đi ngủ lúc nào?', 'Trước 22h', 'Sau 1h sáng', 1, 10),
                ('WAKE_TIME', 'Bạn thường thức dậy lúc nào?', 'Trước 6h', 'Sau 9h', 1, 20),
                ('CLEANLINESS', 'Mức độ gọn gàng của bạn?', 'Rất bừa bộn', 'Rất ngăn nắp', 1, 30),
                ('NOISE', 'Bạn chịu được tiếng ồn trong phòng tới đâu?', 'Cần yên tĩnh tuyệt đối', 'Không để ý', 1, 40),
                ('GUESTS', 'Bạn có hay mời bạn bè tới phòng?', 'Không bao giờ', 'Rất thường xuyên', 1, 50),
                ('STUDY_IN_ROOM', 'Bạn học bài ở phòng nhiều không?', 'Hầu như không', 'Gần như mỗi tối', 1, 60)""")
                .update();
        studentId = createStudent("SE180123", "an@fpt.edu.vn");
        student = "Bearer " + jwtService.issue(users.findByStudentId(studentId).orElseThrow()).token();
    }

    String answers(String studyInRoom, String extra) {
        return "{\"answers\":{" + FULL.formatted(studyInRoom) + extra + "}}";
    }

    @Test
    void submit_rejectsMissingOutOfRangeAndUnknown_thenSavesAndReturnsAnswers() throws Exception {
        call(student, "GET", "/me/survey", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions", hasSize(6)))
                .andExpect(jsonPath("$.questions[0].code").value("SLEEP_TIME"))
                .andExpect(jsonPath("$.questions[0].lowLabel").value("Trước 22h"))
                .andExpect(jsonPath("$.missing", hasSize(6)))
                .andExpect(jsonPath("$.updatedAt").doesNotExist());

        call(student, "PUT", "/me/survey", "{\"answers\":{\"SLEEP_TIME\":3}}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_SURVEY"))
                .andExpect(jsonPath("$.details.missing").value(
                        containsInAnyOrder("WAKE_TIME", "CLEANLINESS", "NOISE", "GUESTS", "STUDY_IN_ROOM")));
        for (String bad : new String[]{"0", "6", "3.5", "\"3\"", "null"}) {
            call(student, "PUT", "/me/survey", answers(bad, ""))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.details.invalid").value(contains("STUDY_IN_ROOM")));
        }
        call(student, "PUT", "/me/survey", answers("3", ",\"FOO\":3"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.details.unknown").value(contains("FOO")));
        call(student, "GET", "/me/survey", null).andExpect(jsonPath("$.updatedAt").doesNotExist());

        call(student, "PUT", "/me/survey", answers("3", "")).andExpect(status().isOk());
        call(student, "GET", "/me/survey", null)
                .andExpect(jsonPath("$.answers.SLEEP_TIME").value(4))
                .andExpect(jsonPath("$.answers.STUDY_IN_ROOM").value(3))
                .andExpect(jsonPath("$.missing", hasSize(0)))
                .andExpect(jsonPath("$.updatedAt").exists());

        call(student, "PUT", "/me/survey", answers("5", "")).andExpect(status().isOk())
                .andExpect(jsonPath("$.answers.STUDY_IN_ROOM").value(5));
        call(manager, "GET", "/admin/students/" + studentId, null)
                .andExpect(jsonPath("$.surveyDone").value(true))
                .andExpect(jsonPath("$.lifestyle.STUDY_IN_ROOM").value(5));
    }

    @Test
    void questions_answeredCannotBeDeleted_deactivatedHiddenFromForm_newOneReminded() throws Exception {
        call(student, "PUT", "/me/survey", answers("3", "")).andExpect(status().isOk());
        Integer sleepId = read(call(manager, "GET", "/admin/survey-questions", null), "$[0].id");
        call(manager, "DELETE", "/admin/survey-questions/" + sleepId, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IN_USE"));

        String newQuestion = """
                {"code":"PETS","text":"Bạn có nuôi thú cưng?","lowLabel":"Không","highLabel":"Rất thích","weight":2,"active":true}""";
        long petsId = id(call(manager, "POST", "/admin/survey-questions", newQuestion)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sortOrder").value(70)));
        call(manager, "POST", "/admin/survey-questions", newQuestion)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_CODE"));
        call(student, "GET", "/me/survey", null).andExpect(jsonPath("$.missing").value(contains("PETS")));

        call(manager, "PUT", "/admin/survey-questions/" + petsId, newQuestion.replace("\"active\":true", "\"active\":false"))
                .andExpect(status().isOk());
        call(student, "GET", "/me/survey", null)
                .andExpect(jsonPath("$.questions[*].code").value(not(hasItem("PETS"))))
                .andExpect(jsonPath("$.missing", hasSize(0)));
        call(student, "PUT", "/me/survey", answers("3", ",\"PETS\":2"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.details.unknown").value(contains("PETS")));
        call(manager, "DELETE", "/admin/survey-questions/" + petsId, null).andExpect(status().isNoContent());
    }

    @Test
    void editingQuestionText_keepsAnswers() throws Exception {
        call(student, "PUT", "/me/survey", answers("3", "")).andExpect(status().isOk());
        Integer sleepId = read(call(manager, "GET", "/admin/survey-questions", null), "$[0].id");
        call(manager, "PUT", "/admin/survey-questions/" + sleepId, """
                {"code":"SLEEP_TIME","text":"Giờ đi ngủ?","lowLabel":"Sớm","highLabel":"Muộn","weight":3,"sortOrder":10,"active":true}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weight").value(3));
        call(student, "GET", "/me/survey", null)
                .andExpect(jsonPath("$.questions[0].text").value("Giờ đi ngủ?"))
                .andExpect(jsonPath("$.answers.SLEEP_TIME").value(4));
    }

    /** Dòng 31 (lát 29): the student home page shows this time, so it must be business time (BR-KY-06), not real time. */
    @Test
    void updatedAt_isBusinessTime() throws Exception {
        try {
            clock.set(Instant.parse("2027-03-01T00:00:00Z"));
            clock.setOffset(Duration.ofDays(30));
            call(student, "PUT", "/me/survey", answers("3", "")).andExpect(status().isOk());
            call(student, "GET", "/me/survey", null).andExpect(jsonPath("$.updatedAt").value("2027-03-31T00:00:00Z"));
        } finally {
            clock.reset();
        }
    }
}
