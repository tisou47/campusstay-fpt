package vn.edu.fpt.campusstay.forecast;

import jakarta.validation.Valid;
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
import vn.edu.fpt.campusstay.forecast.PastTermService.PastTermInput;
import vn.edu.fpt.campusstay.forecast.PastTermService.PastTermView;

import java.util.List;

/** Hand-entered past terms: the manager writes, the accountant reads. */
@RestController
@RequestMapping("/api/v1/admin/past-terms")
public class AdminPastTermController {

    private final PastTermService service;

    AdminPastTermController(PastTermService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('DORM_MANAGER', 'ACCOUNTANT')")
    List<PastTermView> list() {
        return service.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('DORM_MANAGER')")
    PastTermView create(@Valid @RequestBody PastTermInput in) {
        return service.create(in);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    PastTermView update(@PathVariable long id, @Valid @RequestBody PastTermInput in) {
        return service.update(id, in);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('DORM_MANAGER')")
    void delete(@PathVariable long id) {
        service.delete(id);
    }
}
