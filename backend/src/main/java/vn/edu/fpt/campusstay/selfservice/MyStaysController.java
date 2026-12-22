package vn.edu.fpt.campusstay.selfservice;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.maintenance.MaintenanceService;
import vn.edu.fpt.campusstay.maintenance.MaintenanceViews;
import vn.edu.fpt.campusstay.student.SurveyService;

import java.util.List;

/** What the app needs to let a student check in, make a record and check out (slice 17 spec 6.1). */
@RestController
@RequestMapping("/api/v1/me")
public class MyStaysController {

    private final MyStaysService stays;
    private final SurveyService students;
    private final MaintenanceService maintenance;

    public MyStaysController(MyStaysService stays, SurveyService students, MaintenanceService maintenance) {
        this.maintenance = maintenance;
        this.stays = stays;
        this.students = students;
    }

    @GetMapping("/stays")
    List<MyStaysService.StayView> stays() {
        return stays.list(students.currentStudentId());
    }

    @GetMapping("/assets")
    List<MaintenanceViews.MyAsset> assets() {
        return maintenance.assets(students.currentStudentId());
    }

    @GetMapping("/inspection-items")
    MyStaysService.Catalog catalog(@RequestParam(required = false) Long bookingId) {
        return stays.catalog(students.currentStudentId(), bookingId);
    }
}
