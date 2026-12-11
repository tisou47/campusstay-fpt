package vn.edu.fpt.campusstay.audit;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.PageResult;

import java.time.LocalDate;

/** The audit log screen (slice 15 spec 6.1). Read only: there is no way to change or remove a row. */
@RestController
@RequestMapping("/api/v1/admin/audit-log")
@PreAuthorize("hasAnyRole('DORM_MANAGER', 'SUPER_ADMIN')")
public class AuditLogController {

    private final AuditLogService log;
    private final AuditCheckService checks;

    public AuditLogController(AuditLogService log, AuditCheckService checks) {
        this.log = log;
        this.checks = checks;
    }

    @GetMapping
    PageResult<AuditLogService.EntryView> search(
            @RequestParam(required = false) Long id,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) String targetId,
            @RequestParam(required = false) String actor,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return log.search(new AuditLogService.Filter(id, action, targetType, targetId, actor, from, to), page, size);
    }

    /** The latest check; 204 when none ran yet. */
    @GetMapping("/check")
    ResponseEntity<AuditCheckService.CheckView> latest() {
        return checks.latest().map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/check")
    AuditCheckService.CheckView check() {
        return checks.run(CurrentUser.id());
    }
}
