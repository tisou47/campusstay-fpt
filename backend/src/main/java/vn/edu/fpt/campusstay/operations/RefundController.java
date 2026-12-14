package vn.edu.fpt.campusstay.operations;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.payment.AdminPaymentController.RefundRequest;

import java.nio.charset.StandardCharsets;
import java.util.List;

/** "Cần hoàn" (spec slice 7 §9): any staff member reads; the accountant and the manager record refunds. */
@RestController
@RequestMapping("/api/v1/admin")
public class RefundController {

    private final RefundService refunds;

    public RefundController(RefundService refunds) {
        this.refunds = refunds;
    }

    @GetMapping("/refund-queue")
    List<RefundService.QueueItem> queue(@RequestParam(defaultValue = "false") boolean missingAccount) {
        return refunds.queue(missingAccount);
    }

    @GetMapping("/refund-queue.csv")
    @PreAuthorize("hasRole('ACCOUNTANT')")
    ResponseEntity<byte[]> queueCsv() {
        return ResponseEntity.ok().contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"can-hoan.csv\"").body(refunds.queueCsv());
    }

    @PostMapping("/refunds/{id}/refund")
    @PreAuthorize("hasAnyRole('ACCOUNTANT', 'DORM_MANAGER')")
    RefundService.RefundView refund(@PathVariable long id, @Valid @RequestBody RefundRequest r) {
        return refunds.markRefunded(id, r.refundedOn(), r.reference(), r.note());
    }

    public record BounceRequest(@NotBlank @Size(max = 500) String reason) {}

    @PostMapping("/refunds/{id}/bounce")
    @PreAuthorize("hasAnyRole('ACCOUNTANT', 'DORM_MANAGER')")
    RefundService.RefundView bounce(@PathVariable long id, @Valid @RequestBody BounceRequest r) {
        return refunds.bounce(id, r.reason());
    }
}
