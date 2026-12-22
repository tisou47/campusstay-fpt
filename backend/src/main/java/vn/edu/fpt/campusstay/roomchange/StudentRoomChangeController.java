package vn.edu.fpt.campusstay.roomchange;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.roomchange.RoomChangeViews.Options;
import vn.edu.fpt.campusstay.roomchange.RoomChangeViews.SendRequest;
import vn.edu.fpt.campusstay.roomchange.RoomChangeViews.StudentItem;
import vn.edu.fpt.campusstay.student.SurveyService;

import java.util.List;

/** Đơn đổi phòng of the signed-in student (spec 2026-12-22 doi-phong §4.1). */
@RestController
@RequestMapping("/api/v1/me/room-changes")
public class StudentRoomChangeController {
    private final RoomChangeService changes;
    private final SurveyService students;

    public StudentRoomChangeController(RoomChangeService changes, SurveyService students) {
        this.changes = changes;
        this.students = students;
    }

    @GetMapping
    List<StudentItem> list() {
        return changes.listForStudent(students.currentStudentId());
    }

    @GetMapping("/options")
    Options options() {
        return changes.options(students.currentStudentId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    StudentItem send(@Valid @RequestBody SendRequest body) {
        return changes.send(students.currentStudentId(), body);
    }

    @PostMapping("/{id}/cancel")
    StudentItem cancel(@PathVariable long id) {
        return changes.cancel(students.currentStudentId(), id);
    }

    @PostMapping("/{id}/accept")
    StudentItem accept(@PathVariable long id) {
        return changes.accept(students.currentStudentId(), id);
    }

    @PostMapping("/{id}/decline")
    StudentItem decline(@PathVariable long id) {
        return changes.decline(students.currentStudentId(), id);
    }
}
