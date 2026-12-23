package vn.edu.fpt.campusstay.staffing;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.maintenance.TicketQueue;
import vn.edu.fpt.campusstay.staffing.Shifts.Shift;

import java.time.LocalDate;
import java.util.List;

/** Staff by building and their shifts (plan nhan-vien-theo-khu, "Hợp đồng API"); roles are checked in {@link StaffingService}. */
@RestController
@RequestMapping("/api/v1/admin/staffing")
public class AdminStaffingController {

    public record BuildingsInput(@NotNull List<Long> buildingIds) {}

    public record ShiftsInput(@NotNull List<Shift> shifts) {}

    public record TransferInput(Long toUserId) {}

    public record Moved(int moved) {}

    private final StaffingService staffing;
    private final TicketQueue queue;

    AdminStaffingController(StaffingService staffing, TicketQueue queue) {
        this.queue = queue;
        this.staffing = staffing;
    }

    @GetMapping
    StaffingService.Board board(@RequestParam(required = false) LocalDate week) {
        return staffing.board(week);
    }

    @GetMapping("/me")
    StaffingService.Mine me() {
        return staffing.mine();
    }

    @PutMapping("/{userId}/buildings")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void buildings(@PathVariable long userId, @Valid @RequestBody BuildingsInput in) {
        staffing.setBuildings(userId, in.buildingIds());
    }

    @PutMapping("/{userId}/template")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void template(@PathVariable long userId, @Valid @RequestBody ShiftsInput in) {
        staffing.setTemplate(userId, in.shifts());
    }

    @PutMapping("/{userId}/weeks/{monday}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void week(@PathVariable long userId, @PathVariable LocalDate monday, @Valid @RequestBody ShiftsInput in) {
        staffing.setWeek(userId, monday, in.shifts());
    }

    @DeleteMapping("/{userId}/weeks/{monday}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reset(@PathVariable long userId, @PathVariable LocalDate monday) {
        staffing.resetWeek(userId, monday);
    }

    /** All of their unfinished tickets to {@code toUserId}, or back to the queue when null (5.4.2). */
    @PostMapping("/{userId}/tickets/transfer")
    Moved transfer(@PathVariable long userId, @RequestBody TransferInput in) {
        return new Moved(queue.transfer(userId, in.toUserId()));
    }
}
