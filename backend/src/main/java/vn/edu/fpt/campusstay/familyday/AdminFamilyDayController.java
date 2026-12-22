package vn.edu.fpt.campusstay.familyday;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.common.PageResult;

/** Family days for the manager, and their front desk for the staff too (spec ngay-gia-dinh 6.3). */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasAnyRole('DORM_STAFF', 'DORM_MANAGER')")
public class AdminFamilyDayController {

    public record CancelInput(@NotNull @Size(min = 10, max = 500) String reason) {

        public CancelInput {
            reason = reason == null ? null : reason.strip();
        }
    }

    public record CheckInInput(@NotNull @AssertTrue Boolean identityChecked) {}

    private final FamilyDayService days;
    private final GuestDeskService desk;

    AdminFamilyDayController(FamilyDayService days, GuestDeskService desk) {
        this.days = days;
        this.desk = desk;
    }

    @GetMapping("/family-days")
    PageResult<FamilyDayService.DayView> list(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return days.list(Math.max(page, 0), Math.clamp(size, 1, 100));
    }

    @GetMapping("/family-days/{id}")
    FamilyDayService.DayView view(@PathVariable long id) {
        return days.view(id);
    }

    @PostMapping("/family-days")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('DORM_MANAGER')")
    FamilyDayService.DayView create(@Valid @RequestBody FamilyDayService.CreateRequest in) {
        return days.create(in);
    }

    @PostMapping("/family-days/{id}/cancel")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    FamilyDayService.DayView cancel(@PathVariable long id, @Valid @RequestBody CancelInput in) {
        return days.cancel(id, in.reason());
    }

    @GetMapping("/family-days/{id}/guests")
    PageResult<GuestDeskService.GuestView> guests(@PathVariable long id, @RequestParam(required = false) String q,
                                                  @RequestParam(required = false) Long slotId, @RequestParam(required = false) String status,
                                                  @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        return desk.list(id, q, slotId, status, Math.max(page, 0), Math.clamp(size, 1, 100));
    }

    @PostMapping("/family-day-guests/{id}/check-in")
    GuestDeskService.GuestView checkIn(@PathVariable long id, @Valid @RequestBody CheckInInput in) {
        return desk.checkIn(id);
    }

    @PostMapping("/family-day-guests/{id}/check-out")
    GuestDeskService.GuestView checkOut(@PathVariable long id) {
        return desk.checkOut(id);
    }

    @PostMapping("/family-day-guests/{id}/undo-check-in")
    GuestDeskService.GuestView undoCheckIn(@PathVariable long id) {
        return desk.undoCheckIn(id);
    }
}
