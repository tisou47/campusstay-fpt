package vn.edu.fpt.campusstay.familyday;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.familyday.StudentFamilyDayService.GuestInput;
import vn.edu.fpt.campusstay.student.SurveyService;

import java.util.List;

/** The signed-in student's family days (spec ngay-gia-dinh 6.3). */
@RestController
@RequestMapping("/api/v1/me/family-days")
public class StudentFamilyDayController {

    public record RegisterInput(@NotNull Long slotId, @NotEmpty List<@NotNull @Valid GuestInput> guests) {}

    private final StudentFamilyDayService days;
    private final SurveyService me;

    StudentFamilyDayController(StudentFamilyDayService days, SurveyService me) {
        this.days = days;
        this.me = me;
    }

    @GetMapping
    List<StudentFamilyDayService.DayView> list() {
        return days.list(me.currentStudentId());
    }

    @PostMapping("/{id}/registration")
    @ResponseStatus(HttpStatus.CREATED)
    StudentFamilyDayService.DayView register(@PathVariable long id, @Valid @RequestBody RegisterInput in) {
        return days.register(me.currentStudentId(), id, in.slotId(), in.guests());
    }

    @DeleteMapping("/{id}/registration")
    StudentFamilyDayService.DayView cancel(@PathVariable long id) {
        return days.cancel(me.currentStudentId(), id);
    }
}
