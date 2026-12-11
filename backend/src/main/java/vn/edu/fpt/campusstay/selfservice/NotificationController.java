package vn.edu.fpt.campusstay.selfservice;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.student.SurveyService;

import java.util.List;

/** The student's own notifications, newest first (at most 100). */
@RestController
@RequestMapping("/api/v1/me/notifications")
public class NotificationController {

    private final NotificationService notifications;
    private final SurveyService students;

    public NotificationController(NotificationService notifications, SurveyService students) {
        this.notifications = notifications;
        this.students = students;
    }

    @GetMapping
    List<NotificationService.NotificationView> list() {
        return notifications.list(students.currentStudentId());
    }

    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void read(@PathVariable long id) {
        notifications.markRead(students.currentStudentId(), id);
    }
}
