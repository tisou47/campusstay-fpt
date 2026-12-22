package vn.edu.fpt.campusstay.selfservice;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** "Việc cần làm": any staff member reads (spec 7). */
@RestController
@RequestMapping("/api/v1/admin/tasks")
public class StaffTaskController {

    private final StaffTaskService tasks;

    public StaffTaskController(StaffTaskService tasks) {
        this.tasks = tasks;
    }

    @GetMapping
    List<StaffTaskService.TaskView> list(@RequestParam(required = false) Long buildingId,
                                         @RequestParam(required = false) String type,
                                         @RequestParam(defaultValue = "OPEN") String status,
                                         @RequestParam(required = false) Boolean overdue,
                                         @RequestParam(defaultValue = "false") boolean myBuildings) {
        return tasks.list(buildingId, type, status, overdue, myBuildings);
    }

    @GetMapping("/{id}")
    StaffTaskService.TaskView get(@PathVariable long id) {
        return tasks.get(id);
    }
}
