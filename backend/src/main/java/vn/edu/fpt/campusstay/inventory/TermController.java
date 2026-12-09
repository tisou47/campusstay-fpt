package vn.edu.fpt.campusstay.inventory;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/terms")
public class TermController {

    /** season/year are fixed after creation (they make the code); PUT ignores them. */
    public record TermRequest(
            @NotNull Season season,
            @NotNull @Min(2020) @Max(2100) Integer year,
            @Size(max = 50) String name,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate,
            Instant renewalOpenAt,
            Instant renewalCloseAt,
            Instant registrationOpenAt,
            Instant registrationCloseAt) {}

    public record StatusRequest(@NotNull TermStatus status) {}

    private final TermService service;

    public TermController(TermService service) {
        this.service = service;
    }

    @GetMapping
    List<TermService.TermView> list() {
        return service.list();
    }

    @GetMapping("/{id}")
    TermService.TermView get(@PathVariable long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('DORM_MANAGER')")
    TermService.TermView create(@Valid @RequestBody TermRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    TermService.TermView update(@PathVariable long id, @Valid @RequestBody TermRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('DORM_MANAGER')")
    void delete(@PathVariable long id) {
        service.delete(id);
    }

    @PostMapping("/{id}/status")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    TermService.TermView changeStatus(@PathVariable long id, @Valid @RequestBody StatusRequest request) {
        return service.changeStatus(id, request.status());
    }
}
