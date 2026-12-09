package vn.edu.fpt.campusstay.registration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.common.PageResult;

import java.util.List;

/** Staff view of a term's applications and quota (any staff reads); cancelling is for the dorm manager. */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminRegistrationController {

    public record CancelRequest(@NotBlank @Size(max = 500) String reason) {}

    private final RegistrationService service;
    private final QuotaService quota;

    public AdminRegistrationController(RegistrationService service, QuotaService quota) {
        this.service = service;
        this.quota = quota;
    }

    @GetMapping("/terms/{id}/applications")
    PageResult<RegistrationService.ApplicationView> applications(@PathVariable long id,
                                                                @RequestParam(required = false) ApplicationStatus status,
                                                                @RequestParam(required = false) ApplicationType type,
                                                                @RequestParam(required = false) Long roomTypeId,
                                                                @RequestParam(required = false) Gender gender,
                                                                @RequestParam(required = false) String q,
                                                                @RequestParam(defaultValue = "0") int page,
                                                                @RequestParam(defaultValue = "50") int size) {
        return service.search(id, status, type, roomTypeId, gender, q, page, size);
    }

    @GetMapping("/terms/{id}/quota")
    List<QuotaService.QuotaRow> quota(@PathVariable long id) {
        return quota.rows(id);
    }

    @PostMapping("/applications/{id}/cancel")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    RegistrationService.CancelResult cancel(@PathVariable long id, @Valid @RequestBody CancelRequest request) {
        return service.cancelByManager(id, request.reason());
    }
}
