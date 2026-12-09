package vn.edu.fpt.campusstay.utility;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;

/** Utility periods (spec slice 8 §8). Any staff member reads; writes are narrowed per method. */
@RestController
@RequestMapping("/api/v1/admin/utility-periods")
public class UtilityController {

    public record CreateRequest(@NotNull LocalDate month) {}

    private final UtilityPeriodService periods;
    private final ReadingService readings;
    private final UtilityService utility;

    public UtilityController(UtilityPeriodService periods, ReadingService readings, UtilityService utility) {
        this.utility = utility;
        this.periods = periods;
        this.readings = readings;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ACCOUNTANT', 'DORM_MANAGER')")
    UtilityPeriodService.PeriodView create(@Valid @RequestBody CreateRequest r) {
        return periods.create(r.month());
    }

    @GetMapping
    List<UtilityPeriodService.PeriodView> list() {
        return periods.list();
    }

    @GetMapping("/{id}")
    UtilityPeriodService.PeriodView get(@PathVariable long id) {
        return periods.get(id);
    }

    @PostMapping("/{id}/preview")
    @PreAuthorize("hasRole('ACCOUNTANT')")
    UtilityPeriodService.PeriodView preview(@PathVariable long id) {
        return utility.preview(id);
    }

    @PostMapping("/{id}/issue")
    @PreAuthorize("hasRole('ACCOUNTANT')")
    UtilityPeriodService.PeriodView issue(@PathVariable long id) {
        return utility.issue(id);
    }

    @GetMapping("/{id}/rooms")
    List<UtilityService.RoomResultView> rooms(@PathVariable long id) {
        return utility.rooms(id);
    }

    @GetMapping("/{id}/shares")
    List<UtilityService.ShareView> shares(@PathVariable long id, @RequestParam long roomId) {
        return utility.shares(id, roomId);
    }

    @GetMapping("/{id}/readings")
    List<ReadingService.ReadingRow> readings(@PathVariable long id, @RequestParam long buildingId) {
        return readings.list(id, buildingId);
    }

    @PutMapping("/{id}/readings/{roomId}")
    @PreAuthorize("hasAnyRole('DORM_STAFF', 'DORM_MANAGER')")
    ReadingService.ReadingRow save(@PathVariable long id, @PathVariable long roomId,
                                   @Valid @RequestBody ReadingService.ReadingInput r) {
        return readings.save(id, roomId, r);
    }

    @PostMapping(value = "/{id}/readings/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('DORM_STAFF', 'DORM_MANAGER')")
    ReadingService.CsvReport importCsv(@PathVariable long id, @RequestParam("file") MultipartFile file) {
        return readings.importCsv(id, file);
    }
}
