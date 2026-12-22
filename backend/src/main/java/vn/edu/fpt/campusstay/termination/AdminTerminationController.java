package vn.edu.fpt.campusstay.termination;

import jakarta.validation.Valid;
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
import vn.edu.fpt.campusstay.termination.TerminationService.CancelRequest;
import vn.edu.fpt.campusstay.termination.TerminationService.CreateRequest;
import vn.edu.fpt.campusstay.termination.TerminationService.TerminationView;

/** Buộc rời: staff read, the dorm manager decides (spec 2026-12-22 cham-dut-giua-ky §5.3). */
@RestController
@RequestMapping("/api/v1/admin/terminations")
@PreAuthorize("hasRole('DORM_MANAGER')")
public class AdminTerminationController {
    private final TerminationService terminations;

    public AdminTerminationController(TerminationService terminations) {
        this.terminations = terminations;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('DORM_STAFF', 'DORM_MANAGER')")
    PageResult<TerminationView> list(@RequestParam(required = false) String status, @RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "20") int size) {
        return terminations.list(status, Math.max(page, 0), Math.clamp(size, 1, 100));
    }

    @GetMapping("/preview")
    TerminationService.Preview preview(@RequestParam long bookingId) {
        return terminations.preview(bookingId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    TerminationView create(@Valid @RequestBody CreateRequest body) {
        return terminations.create(body);
    }

    @PostMapping("/{id}/cancel")
    TerminationView cancel(@PathVariable long id, @Valid @RequestBody CancelRequest body) {
        return terminations.cancel(id, body.reason());
    }
}
