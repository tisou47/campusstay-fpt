package vn.edu.fpt.campusstay.announcement;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.announcement.AnnouncementService.StudentView;
import vn.edu.fpt.campusstay.student.SurveyService;

import java.util.List;

/** The announcements shown to the signed-in student (spec 2026-12-22 bang-tin §4.1). */
@RestController
@RequestMapping("/api/v1/me/announcements")
public class StudentAnnouncementController {
    private final AnnouncementService announcements;
    private final SurveyService students;

    public StudentAnnouncementController(AnnouncementService announcements, SurveyService students) {
        this.announcements = announcements;
        this.students = students;
    }

    @GetMapping
    List<StudentView> list() {
        return announcements.listFor(students.currentStudentId());
    }

    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void read(@PathVariable long id) {
        announcements.markRead(students.currentStudentId(), id);
    }
}
