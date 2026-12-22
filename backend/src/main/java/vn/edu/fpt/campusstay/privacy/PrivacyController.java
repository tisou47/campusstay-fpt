package vn.edu.fpt.campusstay.privacy;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.student.SurveyService;

import java.util.List;

/** The student's privacy page, and the manager's queue of erasure requests. */
@RestController
@RequestMapping("/api/v1")
public class PrivacyController {

    public record NoticeInput(@NotNull String version) {}

    public record ErasureInput(@Size(max = 500) String reason) {

        public ErasureInput {
            reason = clean(reason);
        }
    }

    public record ApproveInput(@Size(max = 500) String note) {

        public ApproveInput {
            note = clean(note);
        }
    }

    public record RejectInput(@NotNull @Size(min = 10, max = 500) String note) {

        public RejectInput {
            note = clean(note);
        }
    }

    private final PrivacyService privacy;
    private final SurveyService me;

    public PrivacyController(PrivacyService privacy, SurveyService me) {
        this.privacy = privacy;
        this.me = me;
    }

    @GetMapping("/me/privacy")
    PrivacyService.PrivacyView view() {
        return privacy.view(me.currentStudentId());
    }

    @PostMapping("/me/privacy/notice")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void readNotice(@Valid @RequestBody NoticeInput in) {
        privacy.readNotice(me.currentStudentId(), in.version());
    }

    @GetMapping("/me/privacy/export")
    ResponseEntity<byte[]> export() {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"du-lieu-cua-toi.json\"")
                .body(privacy.export(me.currentStudentId()));
    }

    @PostMapping("/me/privacy/erasure")
    @ResponseStatus(HttpStatus.CREATED)
    PrivacyService.PrivacyView request(@Valid @RequestBody ErasureInput in) {
        return privacy.request(me.currentStudentId(), in.reason());
    }

    @GetMapping("/admin/erasure-requests")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    List<PrivacyService.RequestView> list(@RequestParam(defaultValue = "PENDING") @Pattern(regexp = "PENDING|DECIDED") String status) {
        return privacy.list(status.equals("PENDING"));
    }

    @PostMapping("/admin/erasure-requests/{id}/approve")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void approve(@PathVariable long id, @Valid @RequestBody ApproveInput in) {
        privacy.approve(id, in.note());
    }

    @PostMapping("/admin/erasure-requests/{id}/reject")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reject(@PathVariable long id, @Valid @RequestBody RejectInput in) {
        privacy.reject(id, in.note());
    }

    private static String clean(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
