package vn.edu.fpt.campusstay.student;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Student portal. Takes no student id anywhere: the student is always the one in the token (STUDENT role only). */
@RestController
@RequestMapping("/api/v1/me")
public class MeController {

    public record SurveyRequest(Map<String, Object> answers) {}

    private final StudentService students;
    private final SurveyService survey;

    public MeController(StudentService students, SurveyService survey) {
        this.students = students;
        this.survey = survey;
    }

    @GetMapping("/profile")
    StudentService.StudentView profile() {
        return students.get(survey.currentStudentId(), true);
    }

    @GetMapping("/survey")
    SurveyService.SurveyView getSurvey() {
        return survey.survey(survey.currentStudentId());
    }

    @PutMapping("/survey")
    SurveyService.SurveyView submit(@RequestBody SurveyRequest request) {
        return survey.submit(survey.currentStudentId(), request.answers() == null ? Map.of() : request.answers());
    }
}
