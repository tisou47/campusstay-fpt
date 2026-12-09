package vn.edu.fpt.campusstay.operations;

import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.payment.AdminPaymentController.RefundRequest;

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
    List<RefundService.QueueItem> queue() {
        return refunds.queue();
    }

    @PostMapping("/refunds/{id}/refund")
    @PreAuthorize("hasAnyRole('ACCOUNTANT', 'DORM_MANAGER')")
    RefundService.RefundView refund(@PathVariable long id, @Valid @RequestBody RefundRequest r) {
        return refunds.markRefunded(id, r.refundedOn(), r.reference(), r.note());
    }
}
